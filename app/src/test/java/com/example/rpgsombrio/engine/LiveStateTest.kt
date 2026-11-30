package com.example.rpgsombrio.engine

import com.example.rpgsombrio.data.CharacterSheet
import com.example.rpgsombrio.data.ResourceValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A vida volta certa depois da luta (0.10.13): quem manda no estado ao vivo e como ele chega ao jogador. */
class LiveStateTest {
    private val hpKey = "hp"
    private val sheet = CharacterSheet(
        id = "s1", name = "Ana", ownerUserId = "u1", armorClass = 15,
        resources = mapOf("hp" to ResourceValue(12, 12), "hit_dice" to ResourceValue(2, 2)),
        tempHp = 0, deathSuccesses = 0, deathFailures = 0, conditions = emptyList()
    )

    /** A cópia do mestre no meio da luta: apanhou, está caída e com condição. */
    private val masterInFight = sheet.copy(
        resources = sheet.resources + ("hp" to ResourceValue(0, 12)), tempHp = 0, deathSuccesses = 1, deathFailures = 2,
        conditions = listOf("Caído", "Atordoado")
    )

    @Test fun liveStateReadsWhatTheFightMoves() {
        val live = liveStateOf(masterInFight, hpKey)
        assertEquals(LiveState(0, 0, 1, 2, listOf("Caído", "Atordoado")), live)
        assertNull(liveStateOf(sheet, null).hp)
        assertNull(liveStateOf(sheet.copy(resources = emptyMap()), hpKey).hp)
    }

    @Test fun staleSheetDuringTheFightDoesNotBringBackFullHealth() {
        // O jogador mexeu na CA e a ficha dele (com PV cheios, sem condições) chega ao mestre no meio da luta.
        val stale = sheet.copy(armorClass = 17)
        val result = resolveLive(masterInFight, stale, inCombat = true, hpKey = hpKey)
        assertEquals(0, result.resources["hp"]!!.current)
        assertEquals(12, result.resources["hp"]!!.max)
        assertEquals(listOf("Caído", "Atordoado"), result.conditions)
        assertEquals(1, result.deathSuccesses)
        assertEquals(2, result.deathFailures)
        assertEquals(17, result.armorClass)                       // o resto da ficha do jogador entra normalmente
        assertEquals(2, result.resources["hit_dice"]!!.current)    // outros recursos não são do combate
    }

    @Test fun outsideTheFightThePlayersHealingWins() {
        val healed = masterInFight.copy(resources = masterInFight.resources + ("hp" to ResourceValue(9, 12)), conditions = emptyList())
        assertEquals(healed, resolveLive(masterInFight, healed, inCombat = false, hpKey = hpKey))
    }

    @Test fun newSheetIsLeftAsItCame() {
        assertEquals(sheet, resolveLive(null, sheet, inCombat = true, hpKey = hpKey))
    }

    @Test fun currentHpNeverPassesTheSheetsOwnMax() {
        val bigger = masterInFight.copy(resources = masterInFight.resources + ("hp" to ResourceValue(30, 40)))
        val result = resolveLive(bigger, sheet, inCombat = true, hpKey = hpKey)
        assertEquals(ResourceValue(12, 12), result.resources["hp"])  // a vida do mestre (30) é limitada ao máximo da ficha que chegou
    }

    @Test fun playerAdoptsTheMastersFightStateOnlyWhenItHasNothingUnsent() {
        val live = liveStateOf(masterInFight, hpKey)
        val adopted = adoptMasterLive(sheet, live, hpKey, clean = true)
        assertEquals(masterInFight, adopted.copy(armorClass = masterInFight.armorClass))
        assertEquals(sheet, adoptMasterLive(sheet, live, hpKey, clean = false))
    }

    @Test fun systemsWithoutLifeResourceStillCarryConditions() {
        val noHp = sheet.copy(resources = emptyMap())
        val live = LiveState(null, 0, 0, 0, listOf("Envenenado"))
        assertEquals(listOf("Envenenado"), adoptMasterLive(noHp, live, null, clean = true).conditions)
        assertEquals(emptyMap<String, ResourceValue>(), adoptMasterLive(noHp, live, null, clean = true).resources)
    }

    // --- rede ---

    @Test fun liveLineRoundTripsWithAwkwardConditions() {
        val live = LiveState(7, 3, 2, 1, listOf("Caído", "a,b|c%d é", "Atordoado"))
        val parsed = parsePullReply(listOf(liveLine("s|1", live))).live
        assertEquals(mapOf("s|1" to live), parsed)
        val noHp = LiveState(null, 0, 0, 0, emptyList())
        assertEquals(mapOf("s2" to noHp), parsePullReply(listOf(liveLine("s2", noHp))).live)
    }

    @Test fun malformedLiveLinesAreIgnored() {
        val reply = parsePullReply(listOf("LS|s1|x|0|0|0|", "LS|s1|5|0|0", "LS||5|0|0|0|", "LS|s1|5|a|0|0|", "LS|s9|5|0|0|0|"))
        assertEquals(setOf("s9"), reply.live.keys)
        assertEquals(LiveState(5, 0, 0, 0, emptyList()), reply.live["s9"])
    }

    @Test fun outOfRangeValuesAreClamped() {
        val live = parsePullReply(listOf("LS|s1|5|-4|9|7|")).live["s1"]!!
        assertEquals(LiveState(5, 0, 3, 3, emptyList()), live)
    }

    @Test fun pullReplyCarriesTheLiveStateOfTheOwnersSheetsOnly() {
        val other = masterInFight.copy(id = "s2", ownerUserId = "u2")
        val lines = pullReplyLines("u1", SheetApprovals(), listOf(masterInFight, other)) { hpKey }
        assertEquals(1, lines.count { it.startsWith("LS|") })
        assertEquals(liveStateOf(masterInFight, hpKey), parsePullReply(lines).live["s1"])
    }

    // --- a luta inteira entre dois aparelhos ---

    @Test fun wholeFightBetweenMasterAndPlayer() {
        var master = sheet
        var player = sheet
        // 1) Na luta, o mestre tira 12 PV e põe uma condição (a ficha dele segue a luta).
        master = master.copy(resources = master.resources + ("hp" to ResourceValue(0, 12)), conditions = listOf("Caído"))
        // 2) O jogador, sem saber, mexe em outra coisa e envia. O mestre ignora a vida dele na luta.
        player = player.copy(armorClass = 16)
        master = resolveLive(master, player, inCombat = true, hpKey = hpKey).let { merged -> merged }
        assertEquals(0, master.resources["hp"]!!.current)
        assertEquals(listOf("Caído"), master.conditions)
        // 3) A resposta da consulta traz o estado do mestre e o jogador (sem nada pendente) o adota.
        val reply = parsePullReply(pullReplyLines("u1", SheetApprovals(), listOf(master)) { hpKey })
        player = adoptMasterLive(player, reply.live["s1"]!!, hpKey, clean = true)
        assertEquals(0, player.resources["hp"]!!.current)
        assertEquals(listOf("Caído"), player.conditions)
        // 4) A luta acaba. O jogador toma uma poção (9 PV) e envia: fora da luta vale o dele.
        player = player.copy(resources = player.resources + ("hp" to ResourceValue(9, 12)), conditions = emptyList())
        master = resolveLive(master, player, inCombat = false, hpKey = hpKey)
        assertEquals(9, master.resources["hp"]!!.current)
        assertEquals(emptyList<String>(), master.conditions)
    }
}
