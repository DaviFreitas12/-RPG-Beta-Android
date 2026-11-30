package com.example.rpgsombrio.engine

import com.example.rpgsombrio.data.CharacterSheet
import com.example.rpgsombrio.data.CreationState
import com.example.rpgsombrio.data.LevelEntry
import com.example.rpgsombrio.data.ResourceValue
import com.example.rpgsombrio.data.completeLevelUp
import com.example.rpgsombrio.data.freeSetLevel
import com.example.rpgsombrio.data.grantLevelUp
import com.example.rpgsombrio.data.levelRulesFor
import com.example.rpgsombrio.data.pendingLevelUp
import com.example.rpgsombrio.data.removeLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** O nível que o mestre dá chega ao jogador (0.10.10): linha `LV` da rede e alinhamento da ficha ao nível do mestre. */
class MasterLevelSyncTest {
    private val rules = levelRulesFor("dnd5e")!!
    private val keys = rules.attributeKeys
    private val start = CharacterSheet(
        id = "s1", name = "Ana", systemId = "dnd5e", level = 1, proficiencyBonus = 2, creation = CreationState.DONE,
        ownerUserId = "u1", campaignId = "c1", hitDie = 8,
        attributes = keys.associateWith { 10 },
        resources = mapOf("hp" to ResourceValue(10, 10))
    )

    /** O jogador conclui o level up pendente (média fixa, d8, pontos no atributo da vez). */
    private fun complete(sheet: CharacterSheet): CharacterSheet {
        val entry = pendingLevelUp(sheet)!!
        val asi = if (entry.asiGranted > 0) mapOf(keys[(sheet.level / 4) % keys.size] to entry.asiGranted) else emptyMap()
        return completeLevelUp(sheet, rules, "AVERAGE", 8, null, asi).also { assertNotNull(it.error, it.sheet) }.sheet!!
    }

    // --- rede ---

    @Test fun historyRoundTripsWithAwkwardText() {
        val list = listOf(
            LevelEntry(2, 6, 0, emptyMap(), true, "a,b;c|d%e é"),
            LevelEntry(4, 9, 2, mapOf("strength" to 2, "con|stitution" to 1), true),
            LevelEntry(5, 0, 0, emptyMap(), false)
        )
        assertEquals(list, decodeLevelHistory(encodeLevelHistory(list)))
        assertEquals(emptyList<LevelEntry>(), decodeLevelHistory(""))
        assertEquals(listOf(LevelEntry(3)), decodeLevelHistory("x;" + encodeLevelHistory(listOf(LevelEntry(3))) + ";3,1"))
    }

    @Test fun levelLinesGoOnlyForTheOwnersSheetsWithLevelRules() {
        val mine = start.copy(level = 4, proficiencyBonus = 3, levelHistory = listOf(LevelEntry(4, asiGranted = 2)))
        val free = start.copy(id = "s2", systemId = "vampiro")
        val other = start.copy(id = "s3", ownerUserId = "u2")
        val lines = pullReplyLines("u1", SheetApprovals(), listOf(mine, free, other))
        assertEquals(1, lines.count { it.startsWith("LV|") })
        val got = parsePullReply(lines).levels
        assertEquals(setOf("s1"), got.keys)
        assertEquals(MasterLevel(4, 3, mine.levelHistory), got["s1"])
    }

    @Test fun malformedLevelLinesAreIgnored() {
        val reply = parsePullReply(listOf("LV|s1|x|2|", "LV|s1|3|2", "LV||3|2|", "LV|s1|3|2|%zz", "LV|s9|3|2|"))
        assertEquals(setOf("s9"), reply.levels.keys)
    }

    // --- alinhar ao mestre ---

    @Test fun masterRaisesAndPlayerGetsTheLevelUpAssistant() {
        val master = grantLevelUp(start, rules)!!
        val player = alignToMaster(start, MasterLevel.of(master))
        assertEquals(2, player.level)
        assertEquals(master.levelHistory, player.levelHistory)
        assertNotNull(pendingLevelUp(player))
        assertEquals(master.proficiencyBonus, player.proficiencyBonus)
        assertEquals(start.attributes, player.attributes)
    }

    @Test fun alignmentKeepsEverythingElseOfThePlayersSheet() {
        val master = grantLevelUp(start, rules)!!
        val player = start.copy(armorClass = 17, concept = "Ladina")
        val aligned = alignToMaster(player, MasterLevel.of(master))
        assertEquals(17, aligned.armorClass)
        assertEquals("Ladina", aligned.concept)
    }

    @Test fun sameLevelKeepsThePlayersCompletedLevelUp() {
        val masterPending = grantLevelUp(start, rules)!!
        val playerDone = complete(masterPending)
        assertEquals(playerDone, alignToMaster(playerDone, MasterLevel.of(masterPending)))
    }

    @Test fun fullJourneyBetweenTwoDevicesFromLevel1To20AndBack() {
        var master = start
        var player = start
        for (level in 2..20) {
            master = grantLevelUp(master, rules)!!
            player = alignToMaster(player, MasterLevel.of(master))
            assertEquals(level, player.level)
            assertEquals(master.levelHistory, player.levelHistory)
            assertNotNull(pendingLevelUp(player))
            player = complete(player)
            // O mestre aprova o pedido do jogador: a cópia dele passa a ser a ficha do jogador.
            master = player
            assertEquals(player, alignToMaster(player, MasterLevel.of(master)))
        }
        assertEquals(20, player.level)
        assertEquals(6, player.proficiencyBonus)
        for (level in 19 downTo 1) {
            master = removeLevel(master, rules)!!
            player = alignToMaster(player, MasterLevel.of(master))
            assertEquals(level, player.level)
            assertEquals(master.level, player.level)
            assertEquals(master.levelHistory, player.levelHistory)
            assertEquals(master.attributes, player.attributes)
            assertEquals(master.resources, player.resources)
            assertEquals(master.proficiencyBonus, player.proficiencyBonus)
        }
        assertEquals(start.attributes, player.attributes)
        assertEquals(start.resources, player.resources)
    }

    @Test fun removalReachesPlayerWhoHadNotYetBeenApproved() {
        // Mestre tem o nível 4 pendente; o jogador já concluiu o assistente (ainda sem aprovação). O mestre remove o nível.
        var master = start
        var player = start
        for (i in 2..3) { master = grantLevelUp(master, rules)!!; player = complete(alignToMaster(player, MasterLevel.of(master))); master = player }
        master = grantLevelUp(master, rules)!!
        player = complete(alignToMaster(player, MasterLevel.of(master)))
        master = removeLevel(master, rules)!!
        val aligned = alignToMaster(player, MasterLevel.of(master))
        assertEquals(3, aligned.level)
        assertEquals(master.attributes, aligned.attributes)
        assertEquals(master.resources, aligned.resources)
        assertEquals(master.levelHistory, aligned.levelHistory)
    }

    @Test fun removalToTwoLevelsAtOnce() {
        var master = start
        for (i in 2..5) { master = grantLevelUp(master, rules)!!; master = complete(master) }
        val player = master
        master = freeSetLevel(master, rules, 3)
        val aligned = alignToMaster(player, MasterLevel.of(master))
        assertEquals(master.level, aligned.level)
        assertEquals(master.levelHistory, aligned.levelHistory)
        assertEquals(master.attributes, aligned.attributes)
        assertEquals(master.resources, aligned.resources)
        assertEquals(master.proficiencyBonus, aligned.proficiencyBonus)
    }

    @Test fun freeLevelRaiseWithoutHistoryRaisesLevelAndProficiency() {
        val master = freeSetLevel(start, rules, 9)
        val player = alignToMaster(start, MasterLevel.of(master))
        assertEquals(9, player.level)
        assertEquals(proficiencyOf(9), player.proficiencyBonus)
        assertTrue(player.levelHistory.isEmpty())
        assertNull(pendingLevelUp(player))
    }

    private fun proficiencyOf(level: Int) = 2 + (level - 1) / 4

    @Test fun systemsWithoutLevelRulesAreLeftAlone() {
        val free = start.copy(systemId = "vampiro", level = 2)
        assertEquals(free, alignToMaster(free, MasterLevel(5, 4, emptyList())))
    }

    @Test fun completedEntriesTheMasterHasAndThePlayerLacksAreNotInvented() {
        val master = start.copy(level = 2, proficiencyBonus = 2, levelHistory = listOf(LevelEntry(2, hpGained = 6, done = true)))
        assertEquals(start, alignToMaster(start, MasterLevel.of(master)))
    }

    // --- o que o mestre vê ---

    @Test fun staleSheetDoesNotBecomeALevelDownRequest() {
        val master = grantLevelUp(start, rules)!!            // mestre: nível 2
        val stale = start.copy(armorClass = 15)              // jogador ainda no nível 1 e mexeu na CA
        val aligned = alignToMaster(stale, MasterLevel.of(master))
        assertEquals(listOf("Classe de Armadura: 10 → 15"), approvalChanges(master, aligned))
        // Sem alinhar, o jogador pediria para BAIXAR de nível.
        assertTrue(approvalChanges(master, stale).any { it.startsWith("Nível: 2 → 1") })
    }

    @Test fun staleSheetThatChangedNothingElseEntersAndKeepsTheMastersLevel() {
        val master = grantLevelUp(start, rules)!!
        val aligned = alignToMaster(start, MasterLevel.of(master))
        assertEquals(emptyList<String>(), approvalChanges(master, aligned))
        assertEquals(master.level, aligned.level)
    }
}
