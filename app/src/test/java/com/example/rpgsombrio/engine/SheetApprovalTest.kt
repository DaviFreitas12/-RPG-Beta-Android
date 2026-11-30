package com.example.rpgsombrio.engine

import com.example.rpgsombrio.data.AsiGrant
import com.example.rpgsombrio.data.AttackEntry
import com.example.rpgsombrio.data.CharacterSheet
import com.example.rpgsombrio.data.DamageDefense
import com.example.rpgsombrio.data.DefenseKind
import com.example.rpgsombrio.data.InventoryEntry
import com.example.rpgsombrio.data.LevelEntry
import com.example.rpgsombrio.data.ResourceValue
import com.example.rpgsombrio.data.SkillEntry
import com.example.rpgsombrio.data.mergeReceivedSheet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Aprovação de fichas pelo mestre (0.10.8): o que entra no relatório, a fila de pedidos e a conversa com o jogador. */
class SheetApprovalTest {
    private val labels = SheetLabels(
        attribute = { mapOf("str" to "Força", "dex" to "Destreza")[it] ?: it },
        resource = { mapOf("hp" to "PV")[it] ?: it },
        item = { mapOf("pocao" to "Poção", "espada" to "Espada")[it] ?: "item desconhecido" },
        spell = { mapOf("bola" to "Bola de Fogo")[it] ?: "magia desconhecida" }
    )
    private val base = CharacterSheet(
        id = "s1", name = "Ana", level = 3, armorClass = 14,
        attributes = mapOf("str" to 14, "dex" to 12),
        resources = mapOf("hp" to ResourceValue(12, 12))
    )

    private fun pending(id: String, sheet: String = "s1", user: String = "u1") = PendingSheet(
        requestId = id, campaignId = "c1", sheetId = sheet, userId = user, playerName = "Ana", characterName = "Ana",
        isNew = false, changes = listOf("Força: 14 → 16"), json = "{\"id\":\"$sheet\"}", receivedAt = 1L
    )

    // --- relatório de mudanças ---

    @Test fun newSheetIsReportedAsNew() {
        assertEquals(listOf("Ficha nova: Ana, nível 3"), approvalChanges(null, base, labels))
    }

    @Test fun levelHistoryChangeNeedsApproval() {
        val withHistory = base.copy(levelHistory = listOf(LevelEntry(level = 3, hpGained = 6)))
        assertEquals(listOf("Histórico de nível alterado"), approvalChanges(base, withHistory, labels))
        assertTrue(approvalChanges(withHistory, withHistory.copy(), labels).isEmpty())
    }

    @Test fun identicalSheetNeedsNoApproval() {
        assertTrue(approvalChanges(base, base.copy(), labels).isEmpty())
    }

    @Test fun thingsThatDontAffectTheGamePassStraightThrough() {
        val played = base.copy(
            resources = mapOf("hp" to ResourceValue(5, 12)), tempHp = 3, conditions = listOf("Caído"), inspiration = true,
            deathFailures = 1, notes = "anotei algo", personality = "calmo", money = "10 po", experience = 900,
            asiGrants = listOf(AsiGrant("g1", 2))
        )
        assertTrue(approvalChanges(base, played, labels).isEmpty())
    }

    @Test fun levelAttributesAndMaxHpAreReportedWithNames() {
        val changed = base.copy(
            level = 4, attributes = mapOf("str" to 16, "dex" to 12), resources = mapOf("hp" to ResourceValue(12, 14)), armorClass = 15
        )
        val report = approvalChanges(base, changed, labels)
        assertTrue("Nível: 3 → 4" in report)
        assertTrue("Força: 14 → 16" in report)
        assertTrue("PV máximo: 12 → 14" in report)
        assertTrue("Classe de Armadura: 14 → 15" in report)
        assertEquals(4, report.size) // Destreza e PV atual não mudaram
    }

    @Test fun skillsAttacksSpellsItemsAndDefensesAreReported() {
        val old = base.copy(
            skills = listOf(SkillEntry("Furtividade", "dex", proficient = false)),
            inventory = listOf(InventoryEntry("pocao", 1)),
            attacks = listOf(AttackEntry("Adaga", "+4", "1d4"))
        )
        val new = old.copy(
            skills = listOf(SkillEntry("Furtividade", "dex", proficient = true), SkillEntry("Atletismo", "str", proficient = true)),
            inventory = listOf(InventoryEntry("pocao", 3), InventoryEntry("espada", 1, equipped = true)),
            attacks = listOf(AttackEntry("Adaga", "+5", "1d4"), AttackEntry("Espada", "+5", "1d8")),
            spellIds = listOf("bola"),
            defenses = listOf(DamageDefense(DefenseKind.RESISTANCE, "Fogo"))
        )
        val report = approvalChanges(old, new, labels)
        assertTrue("Perícia Furtividade: agora proficiente" in report)
        assertTrue("Perícia nova: Atletismo (proficiente)" in report)
        assertTrue("Item Poção: quantidade 1 → 3" in report)
        assertTrue("Item novo: Espada (x1)" in report)
        assertTrue("Ataque Adaga: bônus +4 → +5" in report)
        assertTrue("Ataque novo: Espada (+5 / 1d8)" in report)
        assertTrue("Magia aprendida: Bola de Fogo" in report)
        assertTrue("Defesa nova: Resistência a Fogo" in report)
    }

    @Test fun removalsAreReportedToo() {
        val old = base.copy(spellIds = listOf("bola"), inventory = listOf(InventoryEntry("espada", 1)), skills = listOf(SkillEntry("Furtividade")))
        val report = approvalChanges(old, base, labels)
        assertTrue("Magia removida: Bola de Fogo" in report)
        assertTrue("Item removido: Espada" in report)
        assertTrue("Perícia removida: Furtividade" in report)
    }

    @Test fun hugeReportsAreCut() {
        val many = (1..50).associate { "a$it" to 10 }
        val report = approvalChanges(base.copy(attributes = many), base.copy(attributes = many.mapValues { 12 }), labels)
        assertEquals(41, report.size)
        assertEquals("… e mais 10 mudanças", report.last())
    }

    // --- concessões do mestre ---

    @Test fun grantsKeepMastersListAndPlayersProgress() {
        val master = listOf(AsiGrant("g1", 2, "missão"), AsiGrant("g2", 1))
        val player = listOf(AsiGrant("g1", 99, "inventado", mapOf("str" to 2), done = true), AsiGrant("g9", 5))
        val merged = mergeAsiGrants(master, player)
        assertEquals(listOf("g1", "g2"), merged.map { it.id })
        assertEquals(2, merged[0].points) // pontos e motivo são do mestre
        assertEquals("missão", merged[0].reason)
        assertTrue(merged[0].done)
        assertEquals(mapOf("str" to 2), merged[0].applied)
        assertFalse(merged[1].done)
    }

    @Test fun receivedSheetCannotInventGrantsButKeepsTheMastersOnes() {
        val onMaster = base.copy(ownerUserId = "u1", campaignId = "c1", asiGrants = listOf(AsiGrant("g1", 2)))
        val incoming = base.copy(asiGrants = listOf(AsiGrant("g1", 2, done = true), AsiGrant("g9", 5)))
        val merged = mergeReceivedSheet(listOf(onMaster), incoming, "c1", "u1")!!.single()
        assertEquals(listOf("g1"), merged.asiGrants.map { it.id })
        assertTrue(merged.asiGrants.single().done)
        val fresh = mergeReceivedSheet(emptyList(), incoming, "c1", "u1")!!.single()
        assertTrue(fresh.asiGrants.isEmpty())
    }

    @Test fun grantsRoundTripOnTheWire() {
        val list = listOf(AsiGrant("g;1", 2, "ponto, e; vírgula | barra", mapOf("str" to 1, "dex = 2" to 1), true), AsiGrant("g2", 1))
        assertEquals(list, decodeGrants(encodeGrants(list)))
        assertTrue(decodeGrants("").isEmpty())
        assertTrue(decodeGrants("lixo;%zz,%zz,%zz,%zz,%zz").isEmpty())
    }

    // --- fila de pedidos ---

    @Test fun newerRequestReplacesTheOlderOneOfTheSameSheet() {
        val a = SheetApprovals()
        a.submit(pending("r1"))
        a.submit(pending("r2"))
        a.submit(pending("r3", sheet = "s2"))
        assertEquals(listOf("r2", "r3"), a.pending().map { it.requestId })
        assertEquals(listOf("r3"), a.pending().filter { it.sheetId == "s2" }.map { it.requestId })
        assertEquals("r2", a.pendingOf("s1")?.requestId)
    }

    @Test fun resolvingMovesTheRequestToADecision() {
        val a = SheetApprovals()
        a.submit(pending("r1"))
        val done = a.resolve("r1", approved = true, masterJson = "{\"copia\":1}")
        assertEquals("r1", done?.requestId)
        assertTrue(a.pending().isEmpty())
        val decision = a.decisionOf("s1")!!
        assertTrue(decision.approved)
        assertEquals("{\"copia\":1}", decision.json)
        assertNull(a.resolve("r1", false, "")) // já decidido
        // um pedido novo da mesma ficha apaga a decisão antiga
        a.submit(pending("r2"))
        assertNull(a.decisionOf("s1"))
    }

    @Test fun cancelDropsOnlyThatSheetsRequest() {
        val a = SheetApprovals()
        a.submit(pending("r1"))
        a.submit(pending("r2", sheet = "s2"))
        assertTrue(a.cancel("s1"))
        assertFalse(a.cancel("s1"))
        assertEquals(listOf("r2"), a.pending().map { it.requestId })
    }

    @Test fun changesAreReportedForSavingAndRoundTrip() {
        var savedPending = emptyList<PendingSheet>()
        var savedDecisions = emptyList<SheetDecision>()
        val a = SheetApprovals { p, d -> savedPending = p; savedDecisions = d }
        val awkward = pending("r1").copy(
            playerName = "Zé; a, Ágil", changes = listOf("Força: 14 → 16", "Item Poção, grande; 100% | x"),
            json = "{\"nome\":\"Zé | \\\"Ágil\\\"\",\"x\":\"" + "a,b;c%d ".repeat(500) + "\"}"
        )
        a.submit(awkward)
        a.submit(pending("r2", sheet = "s2"))
        a.resolve("r2", approved = false, masterJson = "")
        assertEquals(1, savedPending.size)
        assertEquals(1, savedDecisions.size)
        val back = SheetApprovals(
            SheetApprovals.decodePending(SheetApprovals.encodePending(savedPending)),
            SheetApprovals.decodeDecisions(SheetApprovals.encodeDecisions(savedDecisions))
        )
        assertEquals(awkward, back.pendingOf("s1"))
        assertEquals(false, back.decisionOf("s2")?.approved)
        assertTrue(SheetApprovals.decodePending("lixo;a,b").isEmpty())
        assertTrue(SheetApprovals.decodeDecisions("lixo;a,b").isEmpty())
    }

    @Test fun requestIdsAreUnique() {
        assertNotEquals(SheetApprovals.newRequestId(), SheetApprovals.newRequestId())
    }

    // --- resposta ao "PULL" ---

    @Test fun playerOnlySeesHisOwnRequestsDecisionsAndGrants() {
        val a = SheetApprovals()
        a.submit(pending("r1", sheet = "s1", user = "u1"))
        a.submit(pending("r2", sheet = "s2", user = "u2"))
        a.submit(pending("r3", sheet = "s3", user = "u1"))
        a.resolve("r3", approved = false, masterJson = "{\"copia\":\"do mestre\"}")
        val masterSheets = listOf(
            base.copy(id = "s1", ownerUserId = "u1", asiGrants = listOf(AsiGrant("g1", 2))),
            base.copy(id = "s2", ownerUserId = "u2", asiGrants = listOf(AsiGrant("g2", 1))),
            base.copy(id = "s4", ownerUserId = "u1")
        )
        val reply = parsePullReply(pullReplyLines("u1", a, masterSheets))
        assertEquals(setOf("s1", "s3"), reply.statuses.map { it.sheetId }.toSet())
        assertEquals("pending", reply.statuses.first { it.sheetId == "s1" }.state)
        val rejected = reply.statuses.first { it.sheetId == "s3" }
        assertEquals("rejected", rejected.state)
        assertEquals("r3", rejected.requestId)
        assertEquals("{\"copia\":\"do mestre\"}", rejected.json)
        assertEquals(setOf("s1"), reply.grants.keys) // só fichas dele com concessões
        assertEquals(listOf(AsiGrant("g1", 2)), reply.grants["s1"])
    }

    @Test fun malformedReplyLinesAreIgnored() {
        val reply = parsePullReply(listOf("ST|a|talvez|r|", "ST|a|pending", "GR|x", "%%%", "ST|%zz|pending|r|", ""))
        assertTrue(reply.statuses.isEmpty())
        assertTrue(reply.grants.isEmpty())
        assertNotNull(reply)
    }
}
