package com.example.rpgsombrio.engine

import com.example.rpgsombrio.data.CampaignInfo
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Transporte da mesa em rede (0.9.16): TCP puro com uma mensagem por linha (ver TableSync.kt). Sem bibliotecas
 * novas e sem Android: [post] entrega os retornos para a thread principal (no app, um Handler); nos testes, executa na hora.
 * Toda escrita na rede sai por uma thread própria, porque o Android proíbe rede na thread principal.
 */

/** Tamanho máximo de uma linha de ficha (0.10.7); as demais mensagens continuam limitadas a 4096. */
private const val MAX_SHEET_LINE = 600_000

private class Conn(val id: String, val socket: Socket) {
    val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
    private val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
    @Volatile var authed = false
    @Volatile var playerId = ""

    /** Envia uma linha; false se a conexão caiu. */
    fun send(line: String): Boolean = synchronized(this) {
        try { writer.write(line); writer.write("\n"); writer.flush(); true } catch (_: IOException) { false }
    }

    fun close() { try { socket.close() } catch (_: IOException) { } }
}

private fun newIoThread(): ExecutorService =
    Executors.newSingleThreadExecutor { r -> Thread(r, "mesa-envio").apply { isDaemon = true } }

/** Lado do mestre: aceita jogadores com o código certo e transmite o retrato da luta. */
class TableHost(
    private val code: String,
    private val post: (() -> Unit) -> Unit,
    /** Recebe (idDaFichaDoJogador, mensagem), já na thread principal. */
    private val onMessage: (String, ClientMsg) -> Unit,
    private val onClientCount: (Int) -> Unit,
    /** Linha `CAMP|...` da campanha aberta (vazia se a mesa não está ligada a uma campanha). */
    private val campaignLine: String = "",
    /** Senhas pessoais dos jogadores (0.10.8): quem não tiver a senha do id que informou é recusado. */
    private val tokens: PlayerTokens = PlayerTokens(),
    /**
     * Senhas pessoais dos jogadores NA CAMPANHA (0.10.9), por id de usuário: a entrada na campanha cadastra, e o envio e a
     * consulta de fichas só valem com a senha certa. Nulo = sem essa conferência (testes antigos).
     */
    private val userTokens: PlayerTokens? = null,
    /** Um jogador mandou uma ficha (código certo), já na thread principal. */
    private val onPushSheet: (ClientMsg.PushSheet) -> Unit = {},
    /** Um jogador perguntou como estão as fichas dele (0.10.8). Roda na thread da conexão (não na principal) e devolve as linhas da resposta. */
    private val onPull: (ClientMsg.Pull) -> List<String> = { emptyList() },
    /** Alguém entrou na campanha com o código, já na thread principal. */
    private val onJoinCampaign: (ClientMsg.JoinCampaign) -> Unit = {},
    /** Um jogador mandou a foto de uma ficha (código e senha certos), já na thread principal (0.10.17). */
    private val onPushPhoto: (ClientMsg.PushPhoto) -> Unit = {}
) {
    private val conns = ConcurrentHashMap<String, Conn>()
    private val io = newIoThread()
    @Volatile private var server: ServerSocket? = null
    @Volatile private var lastSnapshot: String = ""

    val boundPort: Int get() = server?.localPort ?: -1

    /** Abre a porta. Devolve null se deu certo, ou o motivo da falha. */
    fun start(port: Int = TABLE_PORT): String? = try {
        val s = ServerSocket()
        s.reuseAddress = true
        s.bind(InetSocketAddress(port))
        server = s
        Thread({ acceptLoop(s) }, "mesa-aceitar").apply { isDaemon = true }.start()
        null
    } catch (e: IOException) {
        e.message ?: "não foi possível abrir a porta $port"
    }

    private fun acceptLoop(s: ServerSocket) {
        while (!s.isClosed) {
            val socket = try { s.accept() } catch (_: IOException) { break }
            try { socket.tcpNoDelay = true } catch (_: IOException) { }
            val conn = Conn(UUID.randomUUID().toString(), socket)
            Thread({ serve(conn) }, "mesa-jogador").apply { isDaemon = true }.start()
        }
    }

    private fun serve(conn: Conn) {
        try {
            conn.socket.soTimeout = 10_000 // quem não se apresenta em 10 s é dispensado
            while (true) {
                val line = conn.reader.readLine() ?: break
                if (line.length > (if (line.startsWith("SHEET|")) MAX_SHEET_LINE else if (line.startsWith("IMG|")) MAX_PHOTO_LINE else 4096)) break
                val msg = parseClientMsg(line)
                if (!conn.authed) {
                    if (msg is ClientMsg.JoinCampaign) {
                        // Entrada na campanha: uma resposta e a conversa acaba (a conexão fecha no finally).
                        if (msg.code != code || campaignLine.isEmpty()) { conn.send("DENIED|codigo"); break }
                        // Senha pessoal (0.10.9): a primeira entrada ganha uma; quem volta precisa da mesma.
                        val given = userTokens?.check(msg.userId, msg.token, msg.name)
                        if (userTokens != null && given == null) { conn.send("DENIED|ocupado"); break }
                        conn.send(campaignLine)
                        if (given != null) conn.send("TOKEN|$given")
                        post { onJoinCampaign(msg) }
                        break
                    }
                    if (msg is ClientMsg.PushSheet) {
                        // Envio de ficha: responde OK a cada linha e continua ouvindo até o jogador fechar.
                        if (msg.code != code || campaignLine.isEmpty()) { conn.send("DENIED|codigo"); break }
                        if (userTokens != null && !userTokens.verify(msg.userId, msg.token)) { conn.send("DENIED|senha"); break }
                        post { onPushSheet(msg) }
                        conn.send("OK")
                        continue
                    }
                    if (msg is ClientMsg.PushPhoto) {
                        // Foto da ficha (0.10.17): mesma conferência do envio de ficha; responde OK e continua ouvindo.
                        if (msg.code != code || campaignLine.isEmpty()) { conn.send("DENIED|codigo"); break }
                        if (userTokens != null && !userTokens.verify(msg.userId, msg.token)) { conn.send("DENIED|senha"); break }
                        post { onPushPhoto(msg) }
                        conn.send("OK")
                        continue
                    }
                    if (msg is ClientMsg.Pull) {
                        // Estado das fichas do jogador: pedidos pendentes e decisões do mestre; termina com DONE.
                        if (msg.code != code || campaignLine.isEmpty()) { conn.send("DENIED|codigo"); break }
                        if (userTokens != null && !userTokens.verify(msg.userId, msg.token)) { conn.send("DENIED|senha"); break }
                        val lines = try { onPull(msg) } catch (_: Exception) { emptyList() }
                        lines.forEach { conn.send(it) }
                        conn.send("DONE")
                        continue
                    }
                    if (msg !is ClientMsg.Hello) break
                    if (msg.code != code) { conn.send("DENIED|codigo"); break } // esta thread não é a principal, pode escrever direto
                    // Senha pessoal: a primeira entrada ganha uma; depois só quem tem a senha assume aquele jogador.
                    val token = tokens.check(msg.playerId, msg.token, msg.name)
                    if (token == null) { conn.send("DENIED|ocupado"); break }
                    // Reconexão do mesmo jogador: a conexão antiga (talvez já morta) sai.
                    conns.values.filter { it.playerId == msg.playerId }.forEach { old -> conns.remove(old.id); old.close() }
                    conn.authed = true
                    conn.playerId = msg.playerId
                    conn.socket.soTimeout = 0
                    conns[conn.id] = conn
                    val snapshot = lastSnapshot
                    io.execute { conn.send("WELCOME|$token"); if (campaignLine.isNotEmpty()) conn.send(campaignLine); if (snapshot.isNotEmpty()) conn.send(snapshot) }
                    val size = conns.size
                    post { onClientCount(size) }
                    post { onMessage(msg.playerId, msg) }
                } else if (msg != null) {
                    post { onMessage(conn.playerId, msg) }
                }
            }
        } catch (_: IOException) {
        } finally {
            conn.close()
            if (conn.authed && conns.remove(conn.id) != null) {
                val size = conns.size
                post { onClientCount(size) }
            }
        }
    }

    /** Envia o retrato da luta a todos os jogadores (e guarda para quem entrar depois). */
    fun broadcast(line: String) {
        lastSnapshot = line
        io.execute {
            conns.values.forEach { c ->
                if (!c.send(line)) {
                    c.close()
                    if (conns.remove(c.id) != null) { val size = conns.size; post { onClientCount(size) } }
                }
            }
        }
    }

    fun stop() {
        try { server?.close() } catch (_: IOException) { }
        server = null
        conns.values.forEach { it.close() }
        conns.clear()
        io.shutdownNow()
    }
}

/** Lado do jogador: conecta ao mestre, se apresenta e reconecta sozinho se a rede cair. */
class TableClient(
    private val post: (() -> Unit) -> Unit,
    private val onSnapshot: (SyncSnapshot) -> Unit,
    /** "connecting", "connected", "reconnecting", "denied" (código errado) ou "locked" (jogador já tem dono): os dois últimos não tentam de novo. */
    private val onStatus: (String) -> Unit,
    /** A campanha do mestre, recebida logo depois de entrar na mesa (0.10.6). */
    private val onCampaign: (CampaignInfo) -> Unit = {},
    /** A senha pessoal que o mestre deu (0.10.8): o app deve guardá-la e usá-la nas próximas entradas. */
    private val onToken: (String) -> Unit = {}
) {
    @Volatile private var closed = false
    /** Senha atual; atualizada quando o mestre manda uma, para a reconexão automática já usar a nova. */
    @Volatile private var token = ""
    @Volatile private var conn: Conn? = null
    private val io = newIoThread()

    fun connect(host: String, port: Int, hello: ClientMsg.Hello) {
        token = hello.token
        post { onStatus("connecting") }
        Thread({ run(host, port, hello) }, "mesa-conexao").apply { isDaemon = true }.start()
    }

    private fun run(host: String, port: Int, hello: ClientMsg.Hello) {
        while (!closed) {
            try {
                val socket = Socket()
                socket.connect(InetSocketAddress(host, port), 4000)
                socket.tcpNoDelay = true
                val c = Conn("mestre", socket)
                conn = c
                val current = hello.copy(token = token)
                io.execute { c.send(current.encode()) }
                var denied = false
                while (!closed && !denied) {
                    val line = c.reader.readLine() ?: break
                    if (line == "WELCOME" || line.startsWith("WELCOME|")) {
                        val given = line.substringAfter('|', "")
                        if (given.isNotBlank()) { token = given; post { onToken(given) } }
                        post { onStatus("connected") }
                    }
                    else if (line.startsWith("DENIED")) {
                        denied = true
                        val status = if (line.substringAfter('|', "") == "ocupado") "locked" else "denied"
                        post { onStatus(status) }
                    }
                    else if (line.startsWith("SNAP|")) decodeSnapshot(line)?.let { s -> post { onSnapshot(s) } }
                    else if (line.startsWith("CAMP|")) decodeCampaign(line)?.let { info -> post { onCampaign(info) } }
                }
                c.close()
                if (denied) { closed = true; return }
            } catch (_: Exception) {
                // rede fora do ar, mestre ainda não abriu a mesa, endereço inválido...: tenta de novo abaixo
            }
            if (closed) return
            post { onStatus("reconnecting") }
            try { Thread.sleep(3000) } catch (_: InterruptedException) { return }
        }
    }

    fun send(msg: ClientMsg) {
        val c = conn ?: return
        io.execute { c.send(msg.encode()) }
    }

    fun close() {
        closed = true
        conn?.close()
        io.shutdownNow()
    }
}

/** Endereços IPv4 deste aparelho na rede local (Wi-Fi ou zona Wi-Fi do próprio celular). */
fun localIpv4Addresses(): List<String> = try {
    NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && !it.isLoopback }
        .flatMap { it.inetAddresses.toList() }
        .filter { it is Inet4Address && it.isSiteLocalAddress }
        .mapNotNull { it.hostAddress }
} catch (_: Exception) {
    emptyList()
}

/** Resultado do pedido de entrada na campanha. */
sealed class JoinResult {
    data class Joined(val campaign: CampaignInfo, val token: String = "") : JoinResult()
    object Denied : JoinResult()
    data class Failed(val reason: String) : JoinResult()
}

/**
 * Jogador: pede ao mestre para entrar na campanha com o código (0.10.6). É uma conversa curta: manda uma linha, lê a
 * resposta e fecha. Roda em thread própria; [onResult] volta pela thread principal ([post]).
 */
fun requestCampaign(
    host: String, port: Int, msg: ClientMsg.JoinCampaign,
    post: (() -> Unit) -> Unit, onResult: (JoinResult) -> Unit
) {
    Thread({
        val result: JoinResult = try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), 4000)
                socket.soTimeout = 5000
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
                writer.write(msg.encode()); writer.write("\n"); writer.flush()
                val line = reader.readLine()
                when {
                    line == null -> JoinResult.Failed("O mestre fechou a conexão. Confira se a mesa está aberta e se ele está na mesma versão do app.")
                    line.startsWith("DENIED|ocupado") ->
                        JoinResult.Failed("O mestre recusou: este jogador já entrou na campanha por outro aparelho.")
                    line.startsWith("DENIED") -> JoinResult.Denied
                    else -> {
                        val campaign = decodeCampaign(line)
                        if (campaign == null) JoinResult.Failed("Resposta inesperada do mestre.")
                        else {
                            // 0.10.9: logo depois da campanha vem a senha pessoal (`TOKEN|senha`); mestres sem ela só fecham a conversa.
                            val extra = try { reader.readLine() } catch (_: IOException) { null }
                            val token = extra?.takeIf { it.startsWith("TOKEN|") }?.substringAfter("TOKEN|")?.trim().orEmpty()
                            JoinResult.Joined(campaign, token)
                        }
                    }
                }
            }
        } catch (_: java.net.SocketTimeoutException) {
            JoinResult.Failed("O mestre não respondeu a tempo.")
        } catch (_: Exception) {
            JoinResult.Failed("Não consegui falar com o mestre. Confira o endereço, se a mesa está aberta e se os dois estão na mesma rede Wi-Fi.")
        }
        post { onResult(result) }
    }, "mesa-campanha").apply { isDaemon = true }.start()
}

/** Resultado do envio de fichas ao mestre. */
sealed class PushResult {
    data class Sent(val count: Int) : PushResult()
    object Denied : PushResult()
    data class Failed(val reason: String) : PushResult()
}

/**
 * Jogador: manda as fichas (texto JSON) ao mestre da campanha (0.10.7). Uma conexão curta: uma linha por ficha, o
 * mestre responde OK a cada uma. Roda em thread própria; [onResult] volta pela thread principal ([post]).
 */
fun pushSheets(
    host: String, port: Int, code: String, userId: String, name: String, sheets: List<String>,
    post: (() -> Unit) -> Unit, token: String = "", onResult: (PushResult) -> Unit
) {
    Thread({
        val result: PushResult = try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), 4000)
                socket.soTimeout = 8000
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
                var sent = 0
                var denied = false
                for (json in sheets) {
                    writer.write(ClientMsg.PushSheet(code, userId, name, json, token).encode()); writer.write("\n"); writer.flush()
                    val line = reader.readLine() ?: break
                    if (line.startsWith("DENIED")) { denied = true; break }
                    if (line == "OK") sent++
                }
                when {
                    denied -> PushResult.Denied
                    sent == sheets.size -> PushResult.Sent(sent)
                    else -> PushResult.Failed("O mestre recebeu $sent de ${sheets.size} fichas. Tente de novo.")
                }
            }
        } catch (_: java.net.SocketTimeoutException) {
            PushResult.Failed("O mestre não respondeu a tempo.")
        } catch (_: Exception) {
            PushResult.Failed("Não consegui falar com o mestre. Confira se a mesa está aberta e se vocês estão na mesma rede Wi-Fi.")
        }
        post { onResult(result) }
    }, "mesa-fichas").apply { isDaemon = true }.start()
}

/** Resultado do envio de fotos: os ids das fichas cuja foto o mestre confirmou (pode ser nenhuma). */
sealed class PhotoPushResult {
    data class Done(val sheetIds: Set<String>) : PhotoPushResult()
    object Denied : PhotoPushResult()
}

/**
 * Jogador: manda as fotos das fichas ao mestre (0.10.17), numa conexão curta própria, uma mensagem `IMG` por foto ([photos]:
 * id da ficha e dados já codificados por [encodePhoto]). O mestre responde OK a cada uma. Erro de rede, mestre sem esta
 * função (ele fecha a conexão) ou resposta que não veio: só não entram em [PhotoPushResult.Done]; a ficha não é afetada.
 * Roda em thread própria; [onResult] volta pela thread principal ([post]).
 */
fun pushPhotos(
    host: String, port: Int, code: String, userId: String, name: String, photos: List<Pair<String, String>>,
    post: (() -> Unit) -> Unit, token: String = "", onResult: (PhotoPushResult) -> Unit
) {
    Thread({
        val done = mutableSetOf<String>()
        var denied = false
        try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), 4000)
                socket.soTimeout = 8000
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
                for ((sheetId, data) in photos) {
                    writer.write(ClientMsg.PushPhoto(code, userId, name, sheetId, data, token).encode()); writer.write("\n"); writer.flush()
                    val line = reader.readLine() ?: break
                    if (line.startsWith("DENIED")) { denied = true; break }
                    if (line == "OK") done += sheetId
                }
            }
        } catch (_: Exception) {
            // Sem rede, tempo esgotado ou conexão cortada: vale o que já foi confirmado.
        }
        post { onResult(if (denied) PhotoPushResult.Denied else PhotoPushResult.Done(done)) }
    }, "mesa-fotos").apply { isDaemon = true }.start()
}

/** Resultado da pergunta "como estão as minhas fichas?" feita ao mestre. */
sealed class PullResult {
    data class Lines(val lines: List<String>) : PullResult()
    object Denied : PullResult()
    data class Failed(val reason: String) : PullResult()
}

/**
 * Jogador: pergunta ao mestre como estão as fichas dele (0.10.8): quais esperam aprovação e o que foi decidido. Conexão
 * curta; roda em thread própria e [onResult] volta pela thread principal ([post]). As linhas ficam para [parsePullReply].
 */
fun pullSheetStatus(
    host: String, port: Int, code: String, userId: String, name: String,
    post: (() -> Unit) -> Unit, token: String = "", onResult: (PullResult) -> Unit
) {
    Thread({
        val result: PullResult = try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), 4000)
                socket.soTimeout = 8000
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
                writer.write(ClientMsg.Pull(code, userId, name, token).encode()); writer.write("\n"); writer.flush()
                val lines = mutableListOf<String>()
                var finished = false
                var denied = false
                while (lines.size < 500) {
                    val line = reader.readLine() ?: break
                    if (line.startsWith("DENIED")) { denied = true; break }
                    if (line == "DONE") { finished = true; break }
                    lines += line
                }
                when {
                    denied -> PullResult.Denied
                    finished -> PullResult.Lines(lines)
                    else -> PullResult.Failed("O mestre não terminou a resposta.")
                }
            }
        } catch (_: java.net.SocketTimeoutException) {
            PullResult.Failed("O mestre não respondeu a tempo.")
        } catch (_: Exception) {
            PullResult.Failed("Não consegui falar com o mestre.")
        }
        post { onResult(result) }
    }, "mesa-status").apply { isDaemon = true }.start()
}
