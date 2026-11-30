package com.example.rpgsombrio.engine

import com.example.rpgsombrio.data.AsiGrant
import com.example.rpgsombrio.data.CampaignInfo
import com.example.rpgsombrio.data.CharacterSheet
import com.example.rpgsombrio.data.DefenseKind
import com.example.rpgsombrio.data.SkillEntry
import com.example.rpgsombrio.data.levelRulesFor
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.UUID

// ---------------------------------------------------------------------------------------------
// Aprovação de fichas pelo mestre (0.10.8). Kotlin puro, sem Android: tudo aqui roda nos testes.
//
// Fluxo: o jogador mexe na ficha, o app manda a ficha ao mestre sozinho. O mestre compara com a cópia dele
// ([approvalChanges]); se mudou algo que afeta o jogo, vira um pedido ([PendingSheet]) com o relatório do que mudou, e a
// cópia do mestre só muda quando ele aprova. O que não afeta o jogo (vida atual, condições, texto de história...) passa direto.
// O relatório é calculado SEMPRE no aparelho do mestre: o jogador não consegue esconder uma mudança.
// ---------------------------------------------------------------------------------------------

/** Nomes legíveis para o relatório (atributo "str" vira "Força"). O padrão mostra o próprio código. */
class SheetLabels(
    val attribute: (String) -> String = { it },
    val resource: (String) -> String = { it },
    val item: (String) -> String = { "item desconhecido" },
    val spell: (String) -> String = { "magia desconhecida" },
    val trait: (String) -> String = { "característica desconhecida" }
)

private const val MAX_REPORT_LINES = 40

private fun creationLabel(state: String) = when (state) {
    "DRAFT" -> "em criação"
    "DONE" -> "finalizada"
    else -> "sem controle"
}

private fun defenseLabel(kind: String) = when (kind) {
    DefenseKind.RESISTANCE -> "Resistência a"
    DefenseKind.VULNERABILITY -> "Vulnerabilidade a"
    DefenseKind.IMMUNITY -> "Imunidade a"
    else -> kind
}

/**
 * O que mudou na ficha e PRECISA da aprovação do mestre, em frases curtas ("Força: 14 → 16"). Lista vazia = nada que
 * afete o jogo mudou (só vida atual, condições, textos de história, aparência, notas...): essa ficha entra direto.
 * [old] nulo = o mestre ainda não tem essa ficha ("Ficha nova").
 */
fun approvalChanges(old: CharacterSheet?, new: CharacterSheet, labels: SheetLabels = SheetLabels()): List<String> {
    if (old == null) {
        val level = if (new.level > 0) ", nível ${new.level}" else ""
        return listOf("Ficha nova: ${new.name.ifBlank { "sem nome" }}$level")
    }
    val out = mutableListOf<String>()
    fun show(s: String) = s.trim().ifBlank { "vazio" }
    fun text(label: String, a: String, b: String) { if (a.trim() != b.trim()) out += "$label: ${show(a)} → ${show(b)}" }
    fun number(label: String, a: Int, b: Int) { if (a != b) out += "$label: $a → $b" }

    text("Nome", old.name, new.name)
    text("Conceito", old.concept, new.concept)
    text("Origem", old.origin, new.origin)
    text("Sistema", old.systemId, new.systemId)
    text("Papel", old.role, new.role)
    number("Nível", old.level, new.level)
    // 0.10.9: o histórico é o que torna o "remover nível" exato; mexer nele precisa de aprovação como qualquer outra mudança.
    if (old.levelHistory != new.levelHistory) out += "Histórico de nível alterado"
    number("Classe de Armadura", old.armorClass, new.armorClass)
    number("Bônus de proficiência", old.proficiencyBonus, new.proficiencyBonus)
    number("Dado de vida", old.hitDie, new.hitDie)
    text("Deslocamento", old.speed, new.speed)
    text("Imunidades a condições", old.conditionImmunities, new.conditionImmunities)
    if (old.creation != new.creation) out += "Criação: ${creationLabel(old.creation)} → ${creationLabel(new.creation)}"

    for (key in (new.attributes.keys + old.attributes.keys).distinct()) {
        val a = old.attributes[key]
        val b = new.attributes[key]
        if (a != b) out += "${labels.attribute(key)}: ${a ?: "—"} → ${b ?: "—"}"
    }
    // Só o máximo conta; o valor atual (vida de agora) muda toda hora e passa direto.
    for (key in (new.resources.keys + old.resources.keys).distinct()) {
        val a = old.resources[key]?.max
        val b = new.resources[key]?.max
        if (a != b) out += "${labels.resource(key)} máximo: ${a ?: "—"} → ${b ?: "—"}"
    }
    for (key in (new.saveProficiencies + old.saveProficiencies).distinct()) {
        val had = key in old.saveProficiencies
        val has = key in new.saveProficiencies
        if (had != has) out += "Salvaguarda de ${labels.attribute(key)}: ${if (has) "agora com proficiência" else "sem proficiência"}"
    }

    fun skillKey(s: SkillEntry) = s.name.trim().lowercase() + "|" + s.systemId
    val oldSkills = old.skills.associateBy { skillKey(it) }
    val newSkills = new.skills.associateBy { skillKey(it) }
    for ((key, s) in newSkills) {
        val before = oldSkills[key]
        if (before == null) {
            out += "Perícia nova: ${s.name}${if (s.proficient) " (proficiente)" else ""}"
            continue
        }
        if (before.proficient != s.proficient) out += "Perícia ${s.name}: ${if (s.proficient) "agora proficiente" else "sem proficiência"}"
        if (before.extra != s.extra) out += "Perícia ${s.name}: bônus extra ${before.extra} → ${s.extra}"
        if (before.attributeKey != s.attributeKey) out += "Perícia ${s.name}: atributo ${labels.attribute(before.attributeKey)} → ${labels.attribute(s.attributeKey)}"
    }
    for ((key, s) in oldSkills) if (key !in newSkills) out += "Perícia removida: ${s.name}"

    val oldAttacks = old.attacks.associateBy { it.name.trim().lowercase() }
    val newAttacks = new.attacks.associateBy { it.name.trim().lowercase() }
    for ((key, a) in newAttacks) {
        val before = oldAttacks[key]
        if (before == null) { out += "Ataque novo: ${a.name} (${a.bonus} / ${a.damage})"; continue }
        if (before.bonus.trim() != a.bonus.trim()) out += "Ataque ${a.name}: bônus ${show(before.bonus)} → ${show(a.bonus)}"
        if (before.damage.trim() != a.damage.trim()) out += "Ataque ${a.name}: dano ${show(before.damage)} → ${show(a.damage)}"
    }
    for ((key, a) in oldAttacks) if (key !in newAttacks) out += "Ataque removido: ${a.name}"

    for (id in new.spellIds.distinct()) if (id !in old.spellIds) out += "Magia aprendida: ${labels.spell(id)}"
    for (id in old.spellIds.distinct()) if (id !in new.spellIds) out += "Magia removida: ${labels.spell(id)}"
    for (id in new.traitIds.distinct()) if (id !in old.traitIds) out += "Característica nova: ${labels.trait(id)}"
    for (id in old.traitIds.distinct()) if (id !in new.traitIds) out += "Característica removida: ${labels.trait(id)}"

    val oldItems = old.inventory.associateBy { it.itemId }
    val newItems = new.inventory.associateBy { it.itemId }
    for ((id, e) in newItems) {
        val before = oldItems[id]
        val name = labels.item(id)
        if (before == null) { out += "Item novo: $name (x${e.quantity})"; continue }
        if (before.quantity != e.quantity) out += "Item $name: quantidade ${before.quantity} → ${e.quantity}"
        if (before.equipped != e.equipped) out += "Item $name: ${if (e.equipped) "equipou" else "desequipou"}"
    }
    for ((id, _) in oldItems) if (id !in newItems) out += "Item removido: ${labels.item(id)}"

    for (d in new.defenses) if (d !in old.defenses) out += "Defesa nova: ${defenseLabel(d.kind)} ${d.type}"
    for (d in old.defenses) if (d !in new.defenses) out += "Defesa removida: ${defenseLabel(d.kind)} ${d.type}"

    return if (out.size > MAX_REPORT_LINES) out.take(MAX_REPORT_LINES) + "… e mais ${out.size - MAX_REPORT_LINES} mudanças" else out
}

/**
 * Concessões de aumento de atributo (0.10.5) nascem no aparelho do mestre; o jogador só as gasta (applied/done).
 * Devolve as de [base] (quem manda na lista) com o progresso de [progress] nas de mesmo id. Concessões que só existem em
 * [progress] são ignoradas: o jogador não cria concessões.
 */
fun mergeAsiGrants(base: List<AsiGrant>, progress: List<AsiGrant>): List<AsiGrant> =
    base.map { g -> progress.firstOrNull { it.id == g.id }?.let { g.copy(applied = it.applied, done = it.done) } ?: g }

// --- pedidos e decisões ---------------------------------------------------------------------

/** Uma alteração de ficha esperando o mestre. [json] é a ficha inteira como o jogador a mandou. */
data class PendingSheet(
    val requestId: String,
    val campaignId: String,
    val sheetId: String,
    val userId: String,
    val playerName: String,
    val characterName: String,
    val isNew: Boolean,
    val changes: List<String>,
    val json: String,
    val receivedAt: Long,
    /** Itens criados pelo jogador (0.10.15), cada um em JSON de uma linha. Só entram na biblioteca do mestre se ele aprovar. */
    val newItems: List<String> = emptyList(),
    /** Magias criadas pelo jogador (0.10.15), no mesmo formato. */
    val newSpells: List<String> = emptyList(),
    /** Características criadas pelo jogador (0.10.16), em JSON de uma linha. */
    val newTraits: List<String> = emptyList(),
    /** Características que o jogador editou e que o mestre já tinha (0.10.16): a versão nova, em JSON. Substituem a do mestre se ele aprovar. */
    val changedTraits: List<String> = emptyList()
)

/** O que o mestre decidiu. [json] é a cópia do mestre na hora da decisão (vazio se a ficha era nova e foi recusada). */
data class SheetDecision(val sheetId: String, val userId: String, val requestId: String, val approved: Boolean, val json: String)

/**
 * Pedidos pendentes (no máximo um por ficha: o mais novo substitui o antigo) e a última decisão de cada ficha.
 * [onChange] é chamado a cada alteração, para o app gravar; pode vir de qualquer thread.
 */
class SheetApprovals(
    pending: List<PendingSheet> = emptyList(),
    decisions: List<SheetDecision> = emptyList(),
    private val onChange: (List<PendingSheet>, List<SheetDecision>) -> Unit = { _, _ -> }
) {
    private val pendingBySheet = LinkedHashMap<String, PendingSheet>().apply { pending.forEach { put(it.sheetId, it) } }
    private val decisionBySheet = LinkedHashMap<String, SheetDecision>().apply { decisions.forEach { put(it.sheetId, it) } }

    private fun notifyChange() {
        val (p, d) = synchronized(this) { pendingBySheet.values.toList() to decisionBySheet.values.toList() }
        onChange(p, d)
    }

    /** Novo pedido para a ficha; substitui o pedido anterior dela e apaga a decisão antiga (agora vale este pedido). */
    fun submit(p: PendingSheet) {
        synchronized(this) { pendingBySheet[p.sheetId] = p; decisionBySheet.remove(p.sheetId) }
        notifyChange()
    }

    /** O jogador desfez a mudança sozinho: o pedido não faz mais sentido. */
    fun cancel(sheetId: String): Boolean {
        val removed = synchronized(this) { pendingBySheet.remove(sheetId) != null }
        if (removed) notifyChange()
        return removed
    }

    fun pending(campaignId: String? = null): List<PendingSheet> = synchronized(this) {
        pendingBySheet.values.filter { campaignId == null || it.campaignId == campaignId }
    }

    fun find(requestId: String): PendingSheet? = synchronized(this) { pendingBySheet.values.firstOrNull { it.requestId == requestId } }

    fun decisionOf(sheetId: String): SheetDecision? = synchronized(this) { decisionBySheet[sheetId] }

    fun pendingOf(sheetId: String): PendingSheet? = synchronized(this) { pendingBySheet[sheetId] }

    /** Registra a decisão do mestre e tira o pedido da fila. Devolve o pedido, ou null se ele não existe mais. */
    fun resolve(requestId: String, approved: Boolean, masterJson: String): PendingSheet? {
        val found = synchronized(this) {
            val p = pendingBySheet.values.firstOrNull { it.requestId == requestId } ?: return null
            pendingBySheet.remove(p.sheetId)
            decisionBySheet[p.sheetId] = SheetDecision(p.sheetId, p.userId, p.requestId, approved, masterJson)
            p
        }
        notifyChange()
        return found
    }

    fun decisions(): List<SheetDecision> = synchronized(this) { decisionBySheet.values.toList() }

    companion object {
        fun newRequestId(): String = UUID.randomUUID().toString()

        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
        private fun dec(s: String) = URLDecoder.decode(s, "UTF-8")

        fun encodePending(list: List<PendingSheet>): String = list.joinToString(";") {
            listOf(
                it.requestId, it.campaignId, it.sheetId, it.userId, it.playerName, it.characterName,
                if (it.isNew) "1" else "0", it.receivedAt.toString(), it.changes.joinToString("\n"), it.json,
                // O JSON de uma linha nunca tem quebra de linha de verdade, então a quebra separa os itens.
                it.newItems.joinToString("\n"), it.newSpells.joinToString("\n"),
                it.newTraits.joinToString("\n"), it.changedTraits.joinToString("\n")
            ).joinToString(",") { f -> enc(f) }
        }

        fun decodePending(text: String): List<PendingSheet> {
            if (text.isBlank()) return emptyList()
            return text.split(';').mapNotNull { item ->
                try {
                    val f = item.split(',')
                    // 10 campos = gravado até a 0.10.14; 12 = 0.10.15 (itens e magias do jogador); 14 = 0.10.16 (e características).
                    if (f.size != 10 && f.size != 12 && f.size != 14) return@mapNotNull null
                    val v = f.map { dec(it) }
                    if (v[0].isBlank() || v[2].isBlank()) null
                    else PendingSheet(
                        requestId = v[0], campaignId = v[1], sheetId = v[2], userId = v[3], playerName = v[4], characterName = v[5],
                        isNew = v[6] == "1", receivedAt = v[7].toLongOrNull() ?: 0L,
                        changes = if (v[8].isEmpty()) emptyList() else v[8].split("\n"), json = v[9],
                        newItems = if (v.size >= 12 && v[10].isNotEmpty()) v[10].split("\n") else emptyList(),
                        newSpells = if (v.size >= 12 && v[11].isNotEmpty()) v[11].split("\n") else emptyList(),
                        newTraits = if (v.size == 14 && v[12].isNotEmpty()) v[12].split("\n") else emptyList(),
                        changedTraits = if (v.size == 14 && v[13].isNotEmpty()) v[13].split("\n") else emptyList()
                    )
                } catch (_: IllegalArgumentException) {
                    null
                }
            }
        }

        fun encodeDecisions(list: List<SheetDecision>): String = list.joinToString(";") {
            listOf(it.sheetId, it.userId, it.requestId, if (it.approved) "1" else "0", it.json).joinToString(",") { f -> enc(f) }
        }

        fun decodeDecisions(text: String): List<SheetDecision> {
            if (text.isBlank()) return emptyList()
            return text.split(';').mapNotNull { item ->
                try {
                    val f = item.split(',')
                    if (f.size != 5) return@mapNotNull null
                    val v = f.map { dec(it) }
                    if (v[0].isBlank() || v[2].isBlank()) null else SheetDecision(v[0], v[1], v[2], v[3] == "1", v[4])
                } catch (_: IllegalArgumentException) {
                    null
                }
            }
        }
    }
}

// --- concessões na rede ---------------------------------------------------------------------

private fun encField(s: String) = URLEncoder.encode(s, "UTF-8")
private fun decField(s: String) = URLDecoder.decode(s, "UTF-8")

fun encodeGrants(list: List<AsiGrant>): String = list.joinToString(";") { g ->
    val applied = g.applied.entries.joinToString("&") { "${encField(it.key)}=${it.value}" }
    listOf(g.id, g.points.toString(), g.reason, if (g.done) "1" else "0", applied).joinToString(",") { encField(it) }
}

fun decodeGrants(text: String): List<AsiGrant> {
    if (text.isBlank()) return emptyList()
    return text.split(';').mapNotNull { item ->
        try {
            val f = item.split(',')
            if (f.size != 5) return@mapNotNull null
            val v = f.map { decField(it) }
            val applied = if (v[4].isEmpty()) emptyMap() else v[4].split('&').mapNotNull { pair ->
                val key = decField(pair.substringBefore('='))
                val n = pair.substringAfter('=', "").toIntOrNull()
                if (key.isBlank() || n == null) null else key to n
            }.toMap()
            if (v[0].isBlank()) null else AsiGrant(v[0], v[1].toIntOrNull() ?: 0, v[2], applied, v[3] == "1")
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}

// --- resposta do mestre ao "PULL" -------------------------------------------------------------

/** Estado de uma ficha do jogador do ponto de vista do mestre. [state]: "pending", "approved" ou "rejected". */
data class SheetStatus(val sheetId: String, val state: String, val requestId: String, val json: String)

data class PullReply(
    val statuses: List<SheetStatus>,
    val grants: Map<String, List<AsiGrant>>,
    /** Nível de cada ficha do jogador no aparelho do mestre (0.10.10). */
    val levels: Map<String, MasterLevel> = emptyMap(),
    /** A campanha como o mestre a tem agora (0.10.12), para a cópia do jogador não ficar velha. */
    val campaign: CampaignInfo? = null,
    /** Estado ao vivo (PV, PV temporários, salvaguardas, condições) de cada ficha no aparelho do mestre (0.10.13). */
    val live: Map<String, LiveState> = emptyMap()
)

/**
 * As linhas que o mestre devolve a um jogador que pergunta como estão as fichas dele:
 * `ST|ficha|estado|pedido|json` para cada pedido pendente ou decisão, e `GR|ficha|concessões` para as fichas dele que têm
 * concessões do mestre, e `LV|ficha|nível|proficiência|histórico` para as dele em sistemas com regra de nível (0.10.10: o
 * nível é do mestre e chega ao jogador por aqui). [masterSheets] são as fichas guardadas no aparelho do mestre.
 * Com [campaign], a resposta começa com a linha `CAMP|...` da campanha (0.10.12: nome, sistema e regras que o mestre mudar chegam
 * ao jogador sem ele entrar de novo). E, para cada ficha do jogador, `LS|ficha|PV|PVtemp|sucessos|falhas|condições`
 * (0.10.13: o estado da luta chega ao jogador; [hpKeyOf] diz qual recurso é a vida em cada sistema).
 */
fun pullReplyLines(
    userId: String, approvals: SheetApprovals, masterSheets: List<CharacterSheet>, campaign: CampaignInfo? = null,
    hpKeyOf: (CharacterSheet) -> String? = { null }
): List<String> {
    val lines = mutableListOf<String>()
    if (campaign != null) lines += campaign.encode()
    approvals.pending().filter { it.userId == userId }.forEach {
        lines += listOf("ST", encField(it.sheetId), "pending", encField(it.requestId), "").joinToString("|")
    }
    approvals.decisions().filter { it.userId == userId }.forEach {
        lines += listOf("ST", encField(it.sheetId), if (it.approved) "approved" else "rejected", encField(it.requestId), encField(it.json)).joinToString("|")
    }
    masterSheets.filter { it.ownerUserId == userId && it.asiGrants.isNotEmpty() }.forEach {
        lines += listOf("GR", encField(it.id), encField(encodeGrants(it.asiGrants))).joinToString("|")
    }
    masterSheets.filter { it.ownerUserId == userId && levelRulesFor(it.systemId) != null }.forEach { lines += levelLine(it) }
    masterSheets.filter { it.ownerUserId == userId }.forEach { lines += liveLine(it.id, liveStateOf(it, hpKeyOf(it))) }
    return lines
}

fun parsePullReply(lines: List<String>): PullReply {
    val statuses = mutableListOf<SheetStatus>()
    val grants = mutableMapOf<String, List<AsiGrant>>()
    val levels = mutableMapOf<String, MasterLevel>()
    var campaign: CampaignInfo? = null
    val live = mutableMapOf<String, LiveState>()
    for (line in lines) {
        try {
            val p = line.split('|')
            when (p.firstOrNull()) {
                "ST" -> if (p.size == 5 && p[2] in setOf("pending", "approved", "rejected")) {
                    statuses += SheetStatus(decField(p[1]), p[2], decField(p[3]), decField(p[4]))
                }
                "GR" -> if (p.size == 3) grants[decField(p[1])] = decodeGrants(decField(p[2]))
                "LV" -> parseLevelLine(p)?.let { (id, level) -> levels[id] = level }
                "CAMP" -> decodeCampaign(line)?.let { campaign = it }
                "LS" -> parseLiveLine(p)?.let { (id, state) -> live[id] = state }
            }
        } catch (_: IllegalArgumentException) {
            // linha malformada: ignora
        }
    }
    return PullReply(statuses, grants, levels, campaign, live)
}
