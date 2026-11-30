package com.example.rpgsombrio.ui.combat

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.rpgsombrio.data.Campaign
import com.example.rpgsombrio.data.CampaignInfo
import com.example.rpgsombrio.data.ApprovalHub
import com.example.rpgsombrio.data.CampaignStore
import com.example.rpgsombrio.data.SheetStore
import com.example.rpgsombrio.data.SystemProfiles
import com.example.rpgsombrio.data.characterFromJson
import com.example.rpgsombrio.data.customEntriesFromSheetJson
import com.example.rpgsombrio.data.infoOfCampaign
import com.example.rpgsombrio.ui.components.saveReceivedPortrait
import com.example.rpgsombrio.engine.ClientMsg
import com.example.rpgsombrio.engine.RpgEngine
import com.example.rpgsombrio.engine.characterCombatant
import com.example.rpgsombrio.engine.decodePhoto
import com.example.rpgsombrio.engine.planAutoJoin
import com.example.rpgsombrio.engine.PlayerTokens
import com.example.rpgsombrio.engine.encode
import com.example.rpgsombrio.engine.SyncSnapshot
import com.example.rpgsombrio.engine.TABLE_PORT
import com.example.rpgsombrio.engine.TableClient
import com.example.rpgsombrio.engine.TableHost
import com.example.rpgsombrio.engine.localIpv4Addresses
import com.example.rpgsombrio.engine.newJoinCode

/**
 * A mesa em rede do aparelho (0.9.16). É um objeto único para sobreviver à troca de aba do app: o servidor do mestre
 * continua de pé enquanto ele olha uma ficha. Desde a 0.9.17 as mensagens dos jogadores são aplicadas na hora pelo
 * [CombatController], com qualquer aba aberta. No jogador, o celular vibra quando chega a vez dele.
 *
 * Todos os campos observáveis só mudam na thread principal.
 */
object TableSession {
    private val main = Handler(Looper.getMainLooper())
    private val post: (() -> Unit) -> Unit = { action -> main.post { action() } }

    /** "off", "host" (mestre) ou "client" (jogador). */
    var mode by mutableStateOf("off")
        private set
    /** Cliente: "connecting", "connected", "reconnecting" ou "denied". */
    var status by mutableStateOf("")
        private set
    var code by mutableStateOf("")
        private set
    var addresses by mutableStateOf<List<String>>(emptyList())
        private set
    var clients by mutableStateOf(0)
        private set
    /** Mestre: nome da campanha ligada à mesa (o código da mesa é o código de convite dela). */
    var campaignName by mutableStateOf("")
        private set
    /** Sobe a cada jogador que entra na campanha; a aba Campanha usa para recarregar a lista de membros. */
    var membersTick by mutableStateOf(0)
        private set
    /** Sobe quando chega, é aprovado ou é recusado um pedido de alteração de ficha (0.10.8); a aba Campanha usa para recarregar a lista. */
    var approvalsTick by mutableStateOf(0)
        private set
    /** Sobe a cada ficha de jogador recebida; a lista de fichas usa para recarregar. */
    var sheetsTick by mutableStateOf(0)
        private set
    /** Último retrato da luta recebido do mestre (cliente). */
    var snapshot by mutableStateOf<SyncSnapshot?>(null)
        private set
    /** Mestre: jogadores que já entraram e têm senha pessoal (para o botão "Liberar de novo"). */
    var players by mutableStateOf<List<PlayerTokens.Entry>>(emptyList())
        private set
    /** Id da ficha deste jogador (cliente); é também o id dele na lista do mestre. */
    var myId by mutableStateOf("")
        private set

    private var host: TableHost? = null
    private var client: TableClient? = null
    private var tokens: PlayerTokens? = null
    private var appContext: Context? = null

    /** Guarda o contexto do app (usado para vibrar quando chega a vez do jogador). */
    fun bind(context: Context) { appContext = context.applicationContext }

    private fun deliver(playerId: String, msg: ClientMsg) { CombatController.handleRemote(playerId, msg) }

    /** Vibra duas vezes curtas: é a sua vez. */
    @Suppress("DEPRECATION")
    private fun buzz() {
        try {
            val vibrator = appContext?.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
            vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 250, 120, 250), -1))
        } catch (_: Exception) { }
    }

    private fun onSnapshot(next: SyncSnapshot) {
        val wasMyTurn = snapshot?.activeId == myId
        snapshot = next
        if (!wasMyTurn && next.fighters.isNotEmpty() && next.activeId == myId) buzz()
    }

    /** Abre a mesa. Devolve null se deu certo ou o motivo da falha. */
    fun startHost(campaign: Campaign? = null): String? {
        stop()
        // Com campanha, o código da mesa é o de convite dela: um código só para entrar na campanha e na mesa.
        val joinCode = campaign?.inviteCode?.takeIf { it.length == 4 && it.all(Char::isDigit) } ?: newJoinCode()
        val line = campaign?.let { infoOfCampaign(it).encode() }.orEmpty()
        val campaignId = campaign?.id.orEmpty()
        // Senhas pessoais (0.10.8): numa campanha valem de uma sessão para a outra (o código é o mesmo); numa mesa avulsa
        // o código muda a cada abertura, então começam do zero.
        val tokenKey = "table_tokens_$joinCode"
        val savedTokens = if (campaign != null) PlayerTokens.decode(localPrefs()?.getString(tokenKey, "").orEmpty()) else emptyList()
        if (campaign == null) localPrefs()?.edit()?.remove(tokenKey)?.apply()
        val newTokens = PlayerTokens(savedTokens) { list ->
            localPrefs()?.edit()?.putString(tokenKey, PlayerTokens.encode(list))?.apply()
            post { players = list }
        }
        // Senhas pessoais na campanha (0.10.9): protegem o envio e a consulta de fichas. Mesmo esquema: valem entre sessões
        // da mesma campanha e recomeçam numa mesa avulsa.
        val userTokenKey = "user_tokens_$joinCode"
        val savedUserTokens = if (campaign != null) PlayerTokens.decode(localPrefs()?.getString(userTokenKey, "").orEmpty()) else emptyList()
        if (campaign == null) localPrefs()?.edit()?.remove(userTokenKey)?.apply()
        val newUserTokens = PlayerTokens(savedUserTokens) { list ->
            localPrefs()?.edit()?.putString(userTokenKey, PlayerTokens.encode(list))?.apply()
        }
        val newHost = TableHost(
            code = joinCode, post = post, onMessage = { playerId, msg -> deliver(playerId, msg) }, onClientCount = { count -> clients = count },
            campaignLine = line, tokens = newTokens, userTokens = newUserTokens, onPushSheet = { push -> onSheetPushed(campaignId, push) },
            onPull = { pull -> localPrefs()?.let { ApprovalHub.pullReply(it, pull.userId, campaignId) }.orEmpty() },
            onJoinCampaign = { join -> onPlayerJoinedCampaign(campaignId, join) },
            onPushPhoto = { photo -> onPhotoPushed(campaignId, photo) }
        )
        val error = newHost.start(TABLE_PORT)
        if (error != null) return error
        host = newHost
        tokens = newTokens
        players = newTokens.players()
        code = joinCode
        campaignName = campaign?.name.orEmpty()
        addresses = localIpv4Addresses()
        clients = 0
        mode = "host"
        appContext?.let { TableService.start(it, asHost = true) }
        // 0.10.9: pedidos que ficaram esperando de uma sessão anterior voltam a aparecer na barra de notificações.
        localPrefs()?.let { refreshPendingNotice(it) }
        CombatController.publish()
        return null
    }

    fun stop() {
        appContext?.let { TableService.stop(it) }
        host?.stop(); host = null
        client?.close(); client = null
        tokens = null
        mode = "off"; status = ""; code = ""; addresses = emptyList(); clients = 0; snapshot = null; myId = ""; campaignName = ""
        players = emptyList()
    }

    /** Mestre: "Liberar de novo". O jogador perdeu a senha (celular novo, dados apagados): o próximo a entrar com o id dele ganha outra. */
    fun releasePlayer(playerId: String) {
        tokens?.release(playerId)
        players = tokens?.players().orEmpty()
    }

    private fun localPrefs() = appContext?.getSharedPreferences("rpg_local", Context.MODE_PRIVATE)

    /** Mestre: um jogador entrou na campanha pelo código. Guarda o nome na lista de membros. */
    private fun onPlayerJoinedCampaign(campaignId: String, join: ClientMsg.JoinCampaign) {
        val prefs = localPrefs() ?: return
        if (campaignId.isBlank()) return
        CampaignStore.addPlayer(prefs, campaignId, join.userId, join.name)
        membersTick++
    }

    /**
     * Mestre: um jogador mandou uma ficha (0.10.8). Se nada que afete o jogo mudou, ela entra direto; senão vira um pedido
     * com o relatório do que mudou, que o mestre aprova ou recusa (ver [ApprovalHub]).
     */
    private fun onSheetPushed(campaignId: String, push: ClientMsg.PushSheet) {
        val prefs = localPrefs() ?: return
        if (campaignId.isBlank()) return
        val incoming = characterFromJson(push.json) ?: return
        val result = ApprovalHub.receive(prefs, campaignId, push.userId, push.name, incoming, customEntriesFromSheetJson(push.json))
        if (result == ApprovalHub.Received.IGNORED) return
        CampaignStore.addPlayer(prefs, campaignId, push.userId, push.name)
        if (result == ApprovalHub.Received.APPLIED) sheetsTick++
        if (result == ApprovalHub.Received.PENDING_NEW) { approvalsTick++; buzz(); refreshPendingNotice(prefs) }
        membersTick++
    }

    /**
     * Mestre: um jogador mandou a foto de uma ficha (0.10.17). Não precisa de aprovação nem entra no relatório: confere que é uma
     * imagem pequena de verdade, guarda o arquivo e, se a ficha já está aqui e é desse jogador, passa a mostrá-la. Se a ficha
     * ainda espera aprovação, a foto fica anotada e entra com ela. Foto inválida ou de ficha de outra pessoa é ignorada.
     */
    private fun onPhotoPushed(campaignId: String, push: ClientMsg.PushPhoto) {
        val context = appContext ?: return
        val prefs = localPrefs() ?: return
        if (campaignId.isBlank()) return
        val bytes = decodePhoto(push.data) ?: return
        val sheets = SheetStore.loadCharacters(prefs)
        val sheet = sheets.firstOrNull { it.id == push.sheetId }
        if (sheet != null && sheet.ownerUserId != push.userId) return
        val uri = saveReceivedPortrait(context, push.userId, push.sheetId, bytes) ?: return
        prefs.edit().putString(ApprovalHub.receivedPhotoKey(push.userId, push.sheetId), uri).apply()
        if (sheet != null) {
            SheetStore.saveCharacters(prefs, sheets.map { if (it.id == sheet.id) it.copy(imageUri = uri) else it })
            sheetsTick++
        }
        membersTick++
    }

    /** O contexto do aplicativo, para quem precisa ler arquivos (o envio de fotos). Nulo antes de [bind]. */
    fun context(): Context? = appContext

    /** Mestre: avisa na barra de notificações quantos pedidos de ficha esperam (0.10.9); some quando não sobra nenhum. */
    private fun refreshPendingNotice(prefs: android.content.SharedPreferences) {
        val count = ApprovalHub.get(prefs).pending().size
        appContext?.let { TableService.notifyPending(it, count) }
    }

    /** Mestre: aprovou ou recusou um pedido pela tela. Atualiza as listas que dependem disso. */
    fun decideSheetRequest(prefs: android.content.SharedPreferences, requestId: String, approve: Boolean): Boolean {
        val done = if (approve) ApprovalHub.approve(prefs, requestId) else ApprovalHub.reject(prefs, requestId)
        approvalsTick++
        refreshPendingNotice(prefs)
        if (approve && done) sheetsTick++
        return done
    }

    /** Jogador: o mestre mandou a campanha ao entrar na mesa. Guarda (ou atualiza) e deixa ativa. */
    private fun onCampaignReceived(info: CampaignInfo) {
        val prefs = localPrefs() ?: return
        // Entrada automática (0.10.14): a campanha já está aqui, então só acompanha o mestre, sem trocar a campanha ativa do jogador.
        if (clientAuto) CampaignStore.refreshRemote(prefs, info) else CampaignStore.joinRemote(prefs, info)
    }

    /** Envia o retrato da luta aos jogadores (só no modo mestre). */
    fun broadcast(line: String) { host?.broadcast(line) }

    // --- entrada única (0.10.14) ---------------------------------------------------------------

    /** Campanha da mesa em que este aparelho entrou como jogador (vazio = entrada avulsa, sem campanha). */
    private var clientCampaignId = ""
    /** A entrada atual foi automática (não troca a campanha ativa do jogador). */
    private var clientAuto = false

    private fun autoKey(campaignId: String) = "table_auto_$campaignId"
    private fun lastSheetKey(campaignId: String) = "table_last_sheet_$campaignId"

    /** Liga ou desliga a entrada automática desta campanha. O jogador que sai de propósito a desliga; entrar à mão a religa. */
    fun setAutoJoin(prefs: android.content.SharedPreferences, campaignId: String, enabled: Boolean) {
        if (campaignId.isNotBlank()) prefs.edit().putBoolean(autoKey(campaignId), enabled).apply()
    }

    /**
     * Jogador: entra na mesa da campanha sozinho, com endereço e código da entrada na campanha e com o personagem que ele levou
     * da última vez (ou o único da campanha). A iniciativa entra zerada ("INI ?"): o dado é físico e o mestre digita o resultado.
     * Não faz nada se não há mesa para entrar. Devolve true se começou a conectar. Chamar só na thread principal.
     */
    fun autoJoin(prefs: android.content.SharedPreferences, campaign: Campaign): Boolean {
        val target = planAutoJoin(
            mode = mode, enabled = prefs.getBoolean(autoKey(campaign.id), true),
            isMasterHere = campaign.masterUserId == CampaignStore.localUserId(prefs),
            address = prefs.getString("join_addr_${campaign.id}", null).orEmpty(),
            code = prefs.getString("join_code_${campaign.id}", null).orEmpty(),
            sheets = SheetStore.loadCharacters(prefs), campaignId = campaign.id,
            lastSheetId = prefs.getString(lastSheetKey(campaign.id), null).orEmpty()
        ) ?: return false
        val profile = SystemProfiles.resolve(prefs, target.sheet.systemId)
        val me = characterCombatant(RpgEngine(), target.sheet, profile, SheetStore.loadItems(prefs))
        join(target.address, ClientMsg.Hello(target.code, target.sheet.id, me.name, 0, me.currentHp, me.maxHp, me.armorClass), campaign.id, auto = true)
        return true
    }

    /** O jogador saiu da mesa de propósito (botão da tela ou do aviso): não entra de novo sozinho até ele entrar à mão. */
    fun leave() {
        if (mode == "client") localPrefs()?.let { setAutoJoin(it, clientCampaignId, false) }
        stop()
    }

    /** Jogador: conecta ao mestre. [address] pode ser "192.168.1.23" ou "192.168.1.23:8765". */
    fun join(address: String, hello: ClientMsg.Hello, campaignId: String = "", auto: Boolean = false) {
        stop()
        clientCampaignId = campaignId
        clientAuto = auto
        if (campaignId.isNotBlank()) {
            // Entrou (à mão ou sozinho): lembra o personagem e religa a entrada automática.
            localPrefs()?.edit()?.putString(lastSheetKey(campaignId), hello.playerId)?.putBoolean(autoKey(campaignId), true)?.apply()
        }
        val clean = address.trim()
        val host = clean.substringBefore(':')
        val port = clean.substringAfter(':', "").toIntOrNull() ?: TABLE_PORT
        mode = "client"; status = "connecting"; myId = hello.playerId
        // Senha pessoal (0.10.8): a que o mestre deu a este jogador neste código de mesa, se já entrou antes.
        val tokenKey = "table_token_${hello.code}_${hello.playerId}"
        val saved = localPrefs()?.getString(tokenKey, "").orEmpty()
        val c = TableClient(
            post, { onSnapshot(it) },
            { s ->
                status = s
                // Recusado (código errado ou personagem em uso): o app não tenta de novo, então não há o que proteger.
                if (s == "denied" || s == "locked") {
                    appContext?.let { TableService.stop(it) }
                    // Não adianta entrar sozinho de novo com o mesmo código ou personagem: espera o jogador resolver à mão.
                    localPrefs()?.let { setAutoJoin(it, clientCampaignId, false) }
                }
            },
            { onCampaignReceived(it) },
            onToken = { given -> localPrefs()?.edit()?.putString(tokenKey, given)?.apply() }
        )
        client = c
        c.connect(host, port, hello.copy(token = saved))
        appContext?.let { TableService.start(it, asHost = false) }
    }

    /** Jogador: pede ao mestre dano/cura ou troca de iniciativa. */
    fun send(msg: ClientMsg) { client?.send(msg) }
}
