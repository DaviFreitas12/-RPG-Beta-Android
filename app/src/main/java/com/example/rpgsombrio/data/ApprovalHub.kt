package com.example.rpgsombrio.data

import android.content.SharedPreferences
import com.example.rpgsombrio.engine.CombatantSource
import com.example.rpgsombrio.engine.CustomEntries
import com.example.rpgsombrio.engine.MasterLevel
import com.example.rpgsombrio.engine.PendingSheet
import com.example.rpgsombrio.engine.SheetApprovals
import com.example.rpgsombrio.engine.SheetLabels
import com.example.rpgsombrio.engine.alignToMaster
import com.example.rpgsombrio.engine.customReportLines
import com.example.rpgsombrio.engine.mergeCustomItems
import com.example.rpgsombrio.engine.mergeCustomSpells
import com.example.rpgsombrio.engine.mergeCustomTraits
import com.example.rpgsombrio.engine.replaceById
import com.example.rpgsombrio.engine.selectChangedEntries
import com.example.rpgsombrio.engine.sameTraitContent
import com.example.rpgsombrio.engine.traitReportLines
import com.example.rpgsombrio.engine.selectNewEntries
import com.example.rpgsombrio.engine.mergeAsiGrants
import com.example.rpgsombrio.engine.primaryResource
import com.example.rpgsombrio.engine.resolveLive
import com.example.rpgsombrio.engine.ruleWarnings
import com.example.rpgsombrio.engine.withWarnings
import com.example.rpgsombrio.engine.approvalChanges
import com.example.rpgsombrio.engine.pullReplyLines

/**
 * Mestre: pedidos de alteração de ficha (0.10.8). Guarda os pedidos pendentes e as decisões no aparelho, recebe as fichas
 * que os jogadores mandam e aplica o que o mestre aprova. A lógica de comparar e relatar está em `engine/SheetApproval.kt`.
 */
object ApprovalHub {
    private const val PENDING_KEY = "approvals_pending"
    private const val DECISIONS_KEY = "approvals_decisions"
    private var cached: SheetApprovals? = null

    /** O que aconteceu com a ficha recebida. */
    enum class Received {
        /** Recusada por regra (id de outra pessoa, ficha inválida): ninguém é avisado. */
        IGNORED,
        /** Nada que afete o jogo mudou: a ficha entrou direto. */
        APPLIED,
        /** Há um pedido novo esperando o mestre. */
        PENDING_NEW,
        /** O mesmo pedido já estava esperando. */
        PENDING_SAME
    }

    @Synchronized
    fun get(prefs: SharedPreferences): SheetApprovals = cached ?: SheetApprovals(
        SheetApprovals.decodePending(prefs.getString(PENDING_KEY, "").orEmpty()),
        SheetApprovals.decodeDecisions(prefs.getString(DECISIONS_KEY, "").orEmpty())
    ) { pending, decisions ->
        prefs.edit()
            .putString(PENDING_KEY, SheetApprovals.encodePending(pending))
            .putString(DECISIONS_KEY, SheetApprovals.encodeDecisions(decisions))
            .apply()
    }.also { cached = it }

    /** Nomes de atributos, recursos, itens, magias e características para o relatório (usa o que o mestre tem). */
    /** Foto que o jogador mandou para esta ficha antes de ela existir aqui (0.10.17); vazio se não chegou nenhuma. */
    fun receivedPhotoOf(prefs: SharedPreferences, userId: String, sheetId: String): String =
        prefs.getString(receivedPhotoKey(userId, sheetId), null).orEmpty()

    /** Onde o aparelho do mestre anota a foto recebida de uma ficha: por dono e ficha, para ninguém tomar a foto de outro. */
    fun receivedPhotoKey(userId: String, sheetId: String) = "recv_photo_${userId}_$sheetId"

    private fun labelsFor(
        prefs: SharedPreferences, systemId: String,
        newItems: List<ItemEntry> = emptyList(), newSpells: List<SpellEntry> = emptyList(),
        newTraits: List<TraitEntry> = emptyList()
    ): SheetLabels {
        val profile = SystemProfiles.resolve(prefs, systemId)
        // 0.10.15: o que o jogador criou neste pedido ainda não está na biblioteca; o nome vem do pedido (a biblioteca vale se o id já existe).
        val items = newItems.associateBy { it.id } + SheetStore.loadItems(prefs).associateBy { it.id }
        val spells = newSpells.associateBy { it.id } + SheetStore.loadSpells(prefs).associateBy { it.id }
        val traits = newTraits.associateBy { it.id } + SheetStore.loadTraits(prefs).associateBy { it.id }
        return SheetLabels(
            attribute = { key -> profile.attributes.firstOrNull { it.key == key }?.label ?: key },
            resource = { key -> profile.resources.firstOrNull { it.key == key }?.label ?: key },
            item = { id -> items[id]?.name?.takeIf { it.isNotBlank() } ?: "item desconhecido" },
            spell = { id -> spells[id]?.name?.takeIf { it.isNotBlank() } ?: "magia desconhecida" },
            trait = { id -> traits[id]?.name?.takeIf { it.isNotBlank() } ?: "característica desconhecida" }
        )
    }

    /**
     * Um jogador mandou uma ficha. Compara com a cópia do mestre: se nada que afete o jogo mudou, a ficha entra direto
     * (e qualquer pedido antigo dela cai); senão vira um pedido com o relatório do que mudou, e a cópia do mestre fica como está.
     */
    fun receive(
        prefs: SharedPreferences, campaignId: String, userId: String, playerName: String, incoming: CharacterSheet,
        custom: CustomEntries = CustomEntries()
    ): Received {
        if (campaignId.isBlank() || userId.isBlank() || incoming.id.isBlank()) return Received.IGNORED
        val sheets = SheetStore.loadCharacters(prefs)
        val old = sheets.firstOrNull { it.id == incoming.id }
        if (old != null && old.ownerUserId != userId) return Received.IGNORED
        val approvals = get(prefs)
        // 0.10.10: o nível é do mestre. Uma ficha que ficou para trás (o jogador ainda não recebeu o nível novo) é alinhada à
        // cópia do mestre antes de comparar: não vira pedido "Nível 4 → 3" e, se entrar direto, não desfaz o nível do mestre.
        val levelAligned = if (old != null) alignToMaster(incoming, MasterLevel.of(old)) else incoming
        // 0.10.13: na luta, a vida, os PV temporários, as salvaguardas e as condições são do mestre; uma ficha antiga do jogador
        // não devolve a vida cheia. Fora da luta vale o que o jogador mandou.
        val aligned = resolveLive(old, levelAligned, inCombat(prefs, incoming.id), old?.let { hpKeyOf(prefs, it) })
        val candidate = aligned.copy(campaignId = campaignId, ownerUserId = userId, imageUri = "")
        // 0.10.15: itens e magias que o jogador criou. Só vale o que a ficha usa e que o mestre ainda não tem (pelo id); nada
        // é gravado agora, só guardado no pedido até o mestre aprovar.
        val libItems = SheetStore.loadItems(prefs)
        val libSpells = SheetStore.loadSpells(prefs)
        val freshItems = selectNewEntries<ItemEntry>(
            custom.items, ::itemFromJson, { it.id }, { it.name },
            incoming.inventory.map { it.itemId }.toSet(), libItems.map { it.id }.toSet()
        )
        val freshSpells = selectNewEntries<SpellEntry>(
            custom.spells, ::spellFromJson, { it.id }, { it.name },
            incoming.spellIds.toSet(), libSpells.map { it.id }.toSet()
        )
        // 0.10.16: características. Criada = o id não existe na biblioteca do mestre; editada = existe com conteúdo diferente.
        val libTraits = SheetStore.loadTraits(prefs)
        val freshTraits = selectNewEntries<TraitEntry>(
            custom.traits, ::traitFromJson, { it.id }, { it.name },
            incoming.traitIds.toSet(), libTraits.map { it.id }.toSet()
        )
        val editedTraits = selectChangedEntries<TraitEntry>(
            custom.traits, ::traitFromJson, { it.id }, { it.name },
            incoming.traitIds.toSet(), libTraits, ::sameTraitContent
        )
        val labels = labelsFor(
            prefs, (old ?: candidate).systemId, freshItems.map { it.entry }, freshSpells.map { it.entry }, freshTraits.map { it.entry }
        )
        // 0.10.11: segunda checagem das regras no aparelho do mestre. Só avisa; quem decide é o mestre. As concessões de atributo
        // valem as do mestre (a ficha do jogador só traz o progresso), como na hora de aprovar.
        val checked = candidate.copy(asiGrants = if (old != null) mergeAsiGrants(old.asiGrants, candidate.asiGrants) else emptyList())
        val camp = CampaignStore.load(prefs).firstOrNull { it.id == campaignId }
        val sysProfile = SystemProfiles.resolve(prefs, (old ?: candidate).systemId)
        val allKnownTraits = libTraits + freshTraits.map { it.entry }
        val warnings = ruleWarnings(
            old = old,
            sheet = checked,
            creationMethod = camp?.creationMethod.orEmpty(),
            attributeLabel = labels.attribute,
            profile = sysProfile,
            budgetOverride = camp?.creationBudgetOverride,
            traitBudgetOverride = camp?.traitBudgetOverride,
            traits = allKnownTraits
        )
        // Uma ficha que passaria direto mas fere uma regra (ex.: valores de criação mexidos) vira pedido, só com o aviso.
        val sheetChanges = withWarnings(approvalChanges(old, candidate, labels), warnings)
        // Uma linha por item/magia novo (e o aviso de nome repetido), logo depois do relatório da ficha.
        val itemMerge = mergeCustomItems(libItems, freshItems.map { it.entry })
        val spellMerge = mergeCustomSpells(libSpells, freshSpells.map { it.entry })
        val traitMerge = mergeCustomTraits(libTraits, freshTraits.map { it.entry })
        val edits = editedTraits.mapNotNull { e -> libTraits.firstOrNull { it.id == e.entry.id }?.let { it to e.entry } }
        val traitLines = traitReportLines(traitMerge.added, edits, traitMerge.conflicts)
        // Uma característica editada pede aprovação mesmo que mais nada na ficha tenha mudado; o resto só aparece junto de uma mudança da ficha.
        val changes = if (sheetChanges.isEmpty() && edits.isEmpty()) sheetChanges
        else sheetChanges + customReportLines(itemMerge.added, spellMerge.added, itemMerge.conflicts, spellMerge.conflicts) + traitLines
        if (changes.isEmpty()) {
            val merged = mergeReceivedSheet(sheets, aligned, campaignId, userId, receivedPhotoOf(prefs, userId, aligned.id)) ?: return Received.IGNORED
            SheetStore.saveCharacters(prefs, merged)
            approvals.cancel(incoming.id)
            return Received.APPLIED
        }
        val json = candidate.toJsonString()
        val itemJsons = freshItems.map { it.json }
        val spellJsons = freshSpells.map { it.json }
        val traitJsons = freshTraits.map { it.json }
        val editedJsons = editedTraits.map { it.json }
        if (approvals.pendingOf(incoming.id)?.let {
                it.json == json && it.newItems == itemJsons && it.newSpells == spellJsons &&
                    it.newTraits == traitJsons && it.changedTraits == editedJsons
            } == true
        ) {
            return Received.PENDING_SAME
        }
        approvals.submit(
            PendingSheet(
                requestId = SheetApprovals.newRequestId(), campaignId = campaignId, sheetId = incoming.id, userId = userId,
                playerName = playerName, characterName = candidate.name.ifBlank { "Sem nome" }, isNew = old == null,
                changes = changes, json = json, receivedAt = System.currentTimeMillis(),
                newItems = itemJsons, newSpells = spellJsons, newTraits = traitJsons, changedTraits = editedJsons
            )
        )
        return Received.PENDING_NEW
    }

    /** A chave do recurso de vida do sistema da ficha (a que a luta mexe), ou nulo se o sistema não tem. */
    fun hpKeyOf(prefs: SharedPreferences, sheet: CharacterSheet): String? = primaryResource(SystemProfiles.resolve(prefs, sheet.systemId))?.key

    /** O personagem está na lista de combate deste aparelho (a luta está em andamento para ele)? */
    private fun inCombat(prefs: SharedPreferences, sheetId: String): Boolean =
        CombatStore.load(prefs).any { it.sheetKind == CombatantSource.CHARACTER && it.sheetId == sheetId }

    /** O mestre aprovou: a ficha do pedido passa a ser a cópia do mestre. Devolve false se o pedido não existe mais. */
    fun approve(prefs: SharedPreferences, requestId: String): Boolean {
        val approvals = get(prefs)
        val pending = approvals.find(requestId) ?: return false
        val stored = SheetStore.loadCharacters(prefs)
        // O mestre pode ter subido ou removido nível enquanto o pedido esperava: o nível dele prevalece (0.10.10).
        val current = stored.firstOrNull { it.id == pending.sheetId }
        val incoming = characterFromJson(pending.json)?.let { sent ->
            if (current == null) sent
            else resolveLive(current, alignToMaster(sent, MasterLevel.of(current)), inCombat(prefs, current.id), hpKeyOf(prefs, current))
        }
        val merged = incoming?.let { mergeReceivedSheet(stored, it, pending.campaignId, pending.userId, receivedPhotoOf(prefs, pending.userId, pending.sheetId)) }
        if (merged == null) {
            // Ficha ilegível ou o id passou a ser de outra pessoa: o pedido não pode ser aplicado.
            approvals.resolve(requestId, false, "")
            return false
        }
        SheetStore.saveCharacters(prefs, merged)
        // 0.10.15: o que o jogador criou passa à biblioteca do mestre. Mesmo id = já está lá, não duplica (aprovar de novo é inofensivo).
        val itemMerge = mergeCustomItems(SheetStore.loadItems(prefs), pending.newItems.mapNotNull(::itemFromJson))
        if (itemMerge.added.isNotEmpty()) SheetStore.saveItems(prefs, itemMerge.library)
        val spellMerge = mergeCustomSpells(SheetStore.loadSpells(prefs), pending.newSpells.mapNotNull(::spellFromJson))
        if (spellMerge.added.isNotEmpty()) SheetStore.saveSpells(prefs, spellMerge.library)
        // 0.10.16: características criadas entram na biblioteca (sem duplicar); as editadas trocam a versão do mestre.
        val libTraits = SheetStore.loadTraits(prefs)
        val traitMerge = mergeCustomTraits(libTraits, pending.newTraits.mapNotNull(::traitFromJson))
        val withEdits = replaceById(traitMerge.library, pending.changedTraits.mapNotNull(::traitFromJson)) { it.id }
        if (withEdits != libTraits) SheetStore.saveTraits(prefs, withEdits)
        approvals.resolve(requestId, true, merged.firstOrNull { it.id == pending.sheetId }?.toJsonString().orEmpty())
        return true
    }

    /** O mestre recusou: a cópia dele fica como está, e o jogador volta a ela quando perguntar. Devolve false se o pedido não existe mais. */
    fun reject(prefs: SharedPreferences, requestId: String): Boolean {
        val approvals = get(prefs)
        val pending = approvals.find(requestId) ?: return false
        val master = SheetStore.loadCharacters(prefs).firstOrNull { it.id == pending.sheetId && it.ownerUserId == pending.userId }
        approvals.resolve(requestId, false, master?.toJsonString().orEmpty())
        return true
    }

    /** As linhas que o mestre devolve quando um jogador pergunta como estão as fichas dele. */
    fun pullReply(prefs: SharedPreferences, userId: String, campaignId: String = ""): List<String> {
        // 0.10.12: junto vai a campanha como ela está agora, para o jogador não depender de entrar de novo.
        val campaign = campaignId.takeIf { it.isNotBlank() }?.let { id -> CampaignStore.load(prefs).firstOrNull { it.id == id } }?.let(::infoOfCampaign)
        return pullReplyLines(userId, get(prefs), SheetStore.loadCharacters(prefs), campaign) { hpKeyOf(prefs, it) }
    }
}
