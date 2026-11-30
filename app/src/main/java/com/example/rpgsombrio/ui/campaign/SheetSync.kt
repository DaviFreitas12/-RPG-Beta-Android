package com.example.rpgsombrio.ui.campaign

import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.rpgsombrio.data.ApprovalHub
import com.example.rpgsombrio.data.Campaign
import com.example.rpgsombrio.data.CampaignStore
import com.example.rpgsombrio.data.CharacterSheet
import com.example.rpgsombrio.data.SheetStore
import com.example.rpgsombrio.data.characterFromJson
import com.example.rpgsombrio.data.toJsonString
import com.example.rpgsombrio.data.toJsonStringWithCustom
import com.example.rpgsombrio.engine.PHOTO_RETRY_MS
import com.example.rpgsombrio.engine.PhotoPushResult
import com.example.rpgsombrio.engine.PullReply
import com.example.rpgsombrio.engine.PullResult
import com.example.rpgsombrio.engine.PushResult
import com.example.rpgsombrio.engine.adoptMasterLive
import com.example.rpgsombrio.engine.alignToMaster
import com.example.rpgsombrio.engine.cleanCustomJson
import com.example.rpgsombrio.engine.encodePhoto
import com.example.rpgsombrio.engine.isStockId
import com.example.rpgsombrio.engine.mergeAsiGrants
import com.example.rpgsombrio.engine.parsePullReply
import com.example.rpgsombrio.engine.photoFingerprint
import com.example.rpgsombrio.engine.pullSheetStatus
import com.example.rpgsombrio.engine.pushPhotos
import com.example.rpgsombrio.engine.pushSheets
import com.example.rpgsombrio.engine.splitAddress
import com.example.rpgsombrio.ui.combat.TableSession
import com.example.rpgsombrio.ui.components.portraitBytesForSync

/**
 * Jogador: mantém as fichas da campanha em dia com o mestre (0.10.8).
 *
 * - Sempre que a ficha é gravada, o app a manda ao mestre sozinho (depois de ~2,5 s parado) se ela mudou desde o último envio.
 * - O mestre compara com a cópia dele: o que afeta o jogo vira um pedido que ele aprova ou recusa; o resto entra direto.
 * - Este aparelho pergunta ao mestre, de tempos em tempos, como estão os pedidos: marca "aguardando", "aprovada" ou
 *   "recusada" e, se recusada, devolve a ficha à última versão aprovada. As concessões de atributo do mestre também chegam por aqui.
 *
 * O endereço e o código ficam guardados quando o jogador entra na campanha. Sem endereço guardado (entrou na 0.10.6), é só
 * entrar de novo na campanha. Sem rede ou com a mesa fechada, nada acontece e tenta de novo depois.
 */
internal object SheetSync {
    private val main = Handler(Looper.getMainLooper())
    private val post: (() -> Unit) -> Unit = { action -> main.post { action() } }

    /** Sobe quando o estado de alguma ficha mudou por causa do mestre; as telas de ficha usam para recarregar. */
    var tick by mutableStateOf(0)
        private set

    private fun address(prefs: SharedPreferences, campaign: Campaign) = prefs.getString("join_addr_${campaign.id}", null).orEmpty()
    private fun code(prefs: SharedPreferences, campaign: Campaign) = prefs.getString("join_code_${campaign.id}", null).orEmpty()
    /** Senha pessoal que o mestre deu a este jogador ao entrar na campanha (0.10.9). */
    private fun joinToken(prefs: SharedPreferences, campaign: Campaign) = prefs.getString("join_token_${campaign.id}", null).orEmpty()

    private fun sentKey(sheetId: String) = "sync_sent_$sheetId"
    private fun statusKey(sheetId: String) = "sync_status_$sheetId"
    private fun appliedKey(sheetId: String) = "sync_applied_$sheetId"

    /**
     * A ficha como o mestre a recebe: sem a imagem (o endereço dela só existe aqui), com o dono certo e (0.10.15) com os itens,
     * magias e características que o jogador criou e que a ficha usa. Os que já vêm no app ("demo-...") não vão; o mestre já os tem.
     */
    private fun jsonOf(prefs: SharedPreferences, userId: String, sheet: CharacterSheet): String {
        val itemIds = sheet.inventory.map { it.itemId }.toSet()
        val spellIds = sheet.spellIds.toSet()
        val items = SheetStore.loadItems(prefs).filter { it.id in itemIds && !isStockId(it.id) }.map { it.toJsonString() }
        val spells = SheetStore.loadSpells(prefs).filter { it.id in spellIds && !isStockId(it.id) }.map { it.toJsonString() }
        // 0.10.16: as características que a ficha usa (o mestre separa as novas das editadas comparando com a biblioteca dele).
        val traitIds = sheet.traitIds.toSet()
        val traits = SheetStore.loadTraits(prefs).filter { it.id in traitIds }.map { it.toJsonString() }
        // Mesmos limites que o mestre aplica ao receber: o que passar deles não adianta mandar.
        return sheet.copy(ownerUserId = userId, imageUri = "")
            .toJsonStringWithCustom(cleanCustomJson(items), cleanCustomJson(spells), cleanCustomJson(traits))
    }
    private fun fingerprintOf(json: String) = "${json.length}:${json.hashCode()}"

    /** Há mudança que o mestre ainda não recebeu? */
    private fun isDirty(prefs: SharedPreferences, userId: String, sheet: CharacterSheet): Boolean =
        prefs.getString(sentKey(sheet.id), null) != fingerprintOf(jsonOf(prefs, userId, sheet))

    /** Há para onde enviar? */
    fun canPush(prefs: SharedPreferences, campaign: Campaign): Boolean =
        address(prefs, campaign).isNotBlank() && code(prefs, campaign).length == 4

    /** Campanhas em que este aparelho é jogador e consegue falar com o mestre. */
    private fun playerCampaigns(prefs: SharedPreferences, userId: String): List<Campaign> =
        CampaignStore.load(prefs).filter { it.masterUserId != userId && !it.isArchived && canPush(prefs, it) }

    // --- estado mostrado ao jogador ---

    /**
     * Linha de estado da ficha para o jogador, ou null se não há o que dizer (ficha solta ou campanha em que este aparelho é o
     * mestre). Depende de [tick] (leia-o na tela para ela atualizar).
     */
    fun statusLine(prefs: SharedPreferences, sheet: CharacterSheet): String? {
        if (sheet.campaignId.isBlank()) return null
        val userId = CampaignStore.localUserId(prefs)
        val campaign = CampaignStore.load(prefs).firstOrNull { it.id == sheet.campaignId } ?: return null
        if (campaign.masterUserId == userId || !canPush(prefs, campaign)) return null
        if (isDirty(prefs, userId, sheet)) return "Alterações ainda não enviadas ao mestre"
        return when (prefs.getString(statusKey(sheet.id), "").orEmpty()) {
            "pending" -> "Aguardando aprovação do mestre"
            "approved" -> "Aprovada pelo mestre"
            "rejected" -> "Recusada pelo mestre: a ficha voltou à última versão aprovada"
            else -> null
        }
    }

    // --- envio ---

    /**
     * Manda ao mestre as fichas desta campanha que mudaram desde o último envio ([force]: manda todas). Depois de enviar,
     * já pergunta como ficaram os pedidos.
     */
    fun push(
        prefs: SharedPreferences, campaign: Campaign, sheets: List<CharacterSheet>,
        force: Boolean = false, onResult: (PushResult) -> Unit = {}
    ) {
        val userId = CampaignStore.localUserId(prefs)
        val toSend = sheets.filter { it.campaignId == campaign.id }
            .map { it to jsonOf(prefs, userId, it) }
            .filter { force || prefs.getString(sentKey(it.first.id), null) != fingerprintOf(it.second) }
        if (toSend.isEmpty() || !canPush(prefs, campaign)) { onResult(PushResult.Sent(0)); return }
        val target = splitAddress(address(prefs, campaign))
        val name = prefs.getString("player_display_name", null).orEmpty().ifBlank { "Jogador" }
        pushSheets(target.first, target.second, code(prefs, campaign), userId, name, toSend.map { it.second }, post, token = joinToken(prefs, campaign)) { result ->
            if (result is PushResult.Sent) {
                val edit = prefs.edit()
                toSend.forEach { (sheet, json) -> edit.putString(sentKey(sheet.id), fingerprintOf(json)) }
                edit.apply()
                tick++
            }
            onResult(result)
            if (result is PushResult.Sent) { pull(prefs, campaign); syncPhotos(prefs, campaign, sheets) }
        }
    }

    // --- foto (0.10.17) ---

    private fun photoKey(sheetId: String, code: String) = "sync_photo_${sheetId}_$code"

    /** Última tentativa de enviar cada foto neste processo, para não insistir a cada 20 s quando o mestre não confirma. */
    private val photoTries = mutableMapOf<String, Long>()

    /**
     * Manda ao mestre a foto das fichas desta campanha, SÓ se ela mudou desde a última que ele confirmou (o código da foto fica
     * guardado por ficha e por mesa, então uma mesa nova recebe de novo). Roda depois do envio da ficha e em mensagem própria:
     * uma foto grande nunca atrasa a ficha. Se o mestre não confirmar (sem rede, versão antiga), tenta de novo só depois de
     * [PHOTO_RETRY_MS]. A redução da imagem (256 px, JPEG 70) acontece numa thread própria.
     */
    private fun syncPhotos(prefs: SharedPreferences, campaign: Campaign, sheets: List<CharacterSheet>) {
        val context = TableSession.context() ?: return
        if (!canPush(prefs, campaign)) return
        val code = code(prefs, campaign)
        val now = System.currentTimeMillis()
        val due = sheets
            .filter { it.campaignId == campaign.id && it.imageUri.isNotBlank() }
            .filter { prefs.getString(photoKey(it.id, code), null) != photoFingerprint(it.imageUri) }
            .filter { now - (photoTries[photoKey(it.id, code)] ?: 0L) >= PHOTO_RETRY_MS }
        if (due.isEmpty()) return
        due.forEach { photoTries[photoKey(it.id, code)] = now }
        val userId = CampaignStore.localUserId(prefs)
        val target = splitAddress(address(prefs, campaign))
        val name = prefs.getString("player_display_name", null).orEmpty().ifBlank { "Jogador" }
        val token = joinToken(prefs, campaign)
        Thread({
            val ready = due.mapNotNull { sheet -> portraitBytesForSync(context, sheet.imageUri)?.let { Triple(sheet, photoFingerprint(sheet.imageUri), encodePhoto(it)) } }
            if (ready.isEmpty()) return@Thread
            pushPhotos(target.first, target.second, code, userId, name, ready.map { it.first.id to it.third }, post, token) { result ->
                if (result is PhotoPushResult.Done && result.sheetIds.isNotEmpty()) {
                    val edit = prefs.edit()
                    ready.filter { it.first.id in result.sheetIds }.forEach { (sheet, fingerprint, _) -> edit.putString(photoKey(sheet.id, code), fingerprint) }
                    edit.apply()
                }
            }
        }, "mesa-fotos-reduzir").apply { isDaemon = true }.start()
    }

    /** Ao sair da lista de fichas: manda o que mudou nas campanhas em que este aparelho é jogador. */
    fun pushAll(prefs: SharedPreferences, sheets: List<CharacterSheet>) {
        val userId = CampaignStore.localUserId(prefs)
        playerCampaigns(prefs, userId).forEach { push(prefs, it, sheets) }
    }

    // --- sincronização automática ---

    private var autoPrefs: SharedPreferences? = null
    private var periodicStarted = false
    private val autoRunnable = Runnable { autoPrefs?.let { syncNow(it) } }

    /** Chamado quando as fichas são gravadas (ver `SheetStore.onCharactersSaved`): espera o jogador parar de mexer e sincroniza. */
    fun scheduleAutoSync(prefs: SharedPreferences) {
        autoPrefs = prefs
        main.removeCallbacks(autoRunnable)
        main.postDelayed(autoRunnable, 2500)
    }

    /** Manda o que mudou e pergunta como estão os pedidos, em cada campanha em que este aparelho é jogador. */
    fun syncNow(prefs: SharedPreferences) {
        val userId = CampaignStore.localUserId(prefs)
        val campaigns = playerCampaigns(prefs, userId)
        if (campaigns.isEmpty()) return
        val sheets = SheetStore.loadCharacters(prefs)
        campaigns.forEach { campaign ->
            if (sheets.any { it.campaignId == campaign.id && isDirty(prefs, userId, it) }) push(prefs, campaign, sheets)
            else { pull(prefs, campaign); syncPhotos(prefs, campaign, sheets) }
        }
    }

    /** A cada 20 s, enquanto o app está vivo: é como o jogador fica sabendo da decisão do mestre. */
    fun startPeriodic(prefs: SharedPreferences) {
        autoPrefs = prefs
        if (periodicStarted) return
        periodicStarted = true
        main.postDelayed(object : Runnable {
            override fun run() {
                syncNow(prefs)
                main.postDelayed(this, 20_000)
            }
        }, 5_000)
    }

    // --- resposta do mestre ---

    /** Pergunta ao mestre como estão as fichas deste jogador e aplica a resposta. */
    fun pull(prefs: SharedPreferences, campaign: Campaign, onDone: () -> Unit = {}) {
        if (!canPush(prefs, campaign)) { onDone(); return }
        val userId = CampaignStore.localUserId(prefs)
        val target = splitAddress(address(prefs, campaign))
        val name = prefs.getString("player_display_name", null).orEmpty().ifBlank { "Jogador" }
        pullSheetStatus(target.first, target.second, code(prefs, campaign), userId, name, post, token = joinToken(prefs, campaign)) { result ->
            if (result is PullResult.Lines) {
                applyReply(prefs, campaign, userId, parsePullReply(result.lines))
                // 0.10.14: o mestre respondeu, então a mesa está aberta: entra nela sozinho (se ainda não está e não saiu de propósito).
                TableSession.autoJoin(prefs, campaign)
            }
            onDone()
        }
    }

    /**
     * Aplica o que o mestre respondeu: marca o estado de cada ficha; numa recusa devolve a ficha à cópia do mestre (só se ela
     * não mudou desde o envio, para não apagar o que o jogador fez depois); e traz as concessões de atributo do mestre.
     */
    private fun applyReply(prefs: SharedPreferences, campaign: Campaign, userId: String, reply: PullReply) {
        val sheets = SheetStore.loadCharacters(prefs).toMutableList()
        val edit = prefs.edit()
        var sheetsChanged = false
        var statusChanged = false
        // 0.10.12: o mestre mudou a campanha (nome, sistema, regras)? A cópia daqui acompanha, sem o jogador entrar de novo.
        val campaignChanged = reply.campaign?.takeIf { it.id == campaign.id }?.let { CampaignStore.refreshRemote(prefs, it) } == true
        for (i in sheets.indices) {
            val sheet = sheets[i]
            if (sheet.campaignId != campaign.id) continue
            val clean = !isDirty(prefs, userId, sheet)
            val oldStatus = prefs.getString(statusKey(sheet.id), "").orEmpty()
            val applied = prefs.getString(appliedKey(sheet.id), "").orEmpty()
            val status = reply.statuses.firstOrNull { it.sheetId == sheet.id }
            var newStatus = oldStatus
            var current = sheet

            if (status == null) {
                // O mestre não tem pedido nem decisão: a ficha entrou direto, ou o jogador desfez a mudança.
                if (oldStatus == "pending") newStatus = ""
            } else when (status.state) {
                "pending" -> newStatus = "pending"
                "approved" -> if (status.requestId != applied) {
                    edit.putString(appliedKey(sheet.id), status.requestId)
                    newStatus = "approved"
                }
                "rejected" -> if (status.requestId != applied && clean) {
                    edit.putString(appliedKey(sheet.id), status.requestId)
                    newStatus = "rejected"
                    val master = status.json.takeIf { it.isNotBlank() }?.let { characterFromJson(it) }
                    // Ficha nova recusada (o mestre não tem cópia): fica como está, só marcada como recusada.
                    if (master != null) current = master.copy(imageUri = sheet.imageUri, ownerUserId = userId, campaignId = sheet.campaignId)
                }
            }

            // 0.10.10: nível, histórico de nível e proficiência são do mestre. Subir ou remover nível chega aqui (e o assistente
            // de level up abre); a ficha só muda nesses campos, e isso não vira pedido de aprovação.
            reply.levels[sheet.id]?.let { master -> current = alignToMaster(current, master) }

            // 0.10.13: o estado da luta (PV, PV temporários, salvaguardas, condições) vem do mestre, mas só entra se esta ficha não
            // tem alteração minha ainda não enviada (a cura que acabei de fazer não pode ser apagada pela resposta).
            reply.live[sheet.id]?.let { live ->
                current = adoptMasterLive(current, live, ApprovalHub.hpKeyOf(prefs, current), clean)
            }

            reply.grants[sheet.id]?.let { fromMaster ->
                val merged = mergeAsiGrants(fromMaster, current.asiGrants)
                if (merged != current.asiGrants) current = current.copy(asiGrants = merged)
            }

            if (current != sheet) {
                sheets[i] = current
                sheetsChanged = true
                // Era uma mudança do mestre, não do jogador: não precisa ser reenviada.
                if (clean) edit.putString(sentKey(sheet.id), fingerprintOf(jsonOf(prefs, userId, current)))
            }
            if (newStatus != oldStatus) {
                edit.putString(statusKey(sheet.id), newStatus)
                statusChanged = true
            }
        }
        edit.apply()
        if (sheetsChanged) SheetStore.saveCharacters(prefs, sheets)
        if (sheetsChanged || statusChanged || campaignChanged) tick++
    }
}
