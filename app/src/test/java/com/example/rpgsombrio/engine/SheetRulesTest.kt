package com.example.rpgsombrio.engine

import com.example.rpgsombrio.data.AsiGrant
import com.example.rpgsombrio.data.CharacterSheet
import com.example.rpgsombrio.data.CreationMethod
import com.example.rpgsombrio.data.CreationState
import com.example.rpgsombrio.data.LevelEntry
import com.example.rpgsombrio.data.ResourceValue
import com.example.rpgsombrio.data.completeLevelUp
import com.example.rpgsombrio.data.creationRuleFor
import com.example.rpgsombrio.data.finalizeCreation
import com.example.rpgsombrio.data.grantLevelUp
import com.example.rpgsombrio.data.levelRulesFor
import com.example.rpgsombrio.data.pendingLevelUp
import com.example.rpgsombrio.data.setAttributeBonus
import com.example.rpgsombrio.data.stepBaseScore
import com.example.rpgsombrio.data.startCreation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Conferência das regras no celular do mestre (0.10.11): avisos de criação, atributos, nível e histórico. */
class SheetRulesTest {
    private val rules = levelRulesFor("dnd5e")!!
    private val keys = rules.attributeKeys
    private val creationRule = creationRuleFor("dnd5e", "")
    private val names = mapOf("strength" to "Força", "dexterity" to "Destreza", "constitution" to "Constituição")
    private fun label(k: String) = names[k] ?: k

    /** Ficha de D&D recém-criada pela calculadora de pontos e finalizada: 27 pontos gastos, tudo certo. */
    private fun finished(): CharacterSheet {
        var s = startCreation(CharacterSheet(id = "s1", name = "Ana", systemId = "dnd5e", hitDie = 8, ownerUserId = "u1"), creationRule, keys)
        // 15, 15, 15, 8, 8, 8 = 9 + 9 + 9 = 27
        listOf("strength", "dexterity", "constitution").forEach { k -> repeat(7) { s = stepBaseScore(s, creationRule, keys, k, +1) } }
        s = setAttributeBonus(s, creationRule, keys, "strength", 2)
        return finalizeCreation(s, creationRule, keys)!!.copy(resources = mapOf("hp" to ResourceValue(10, 10)))
    }

    private fun warnings(old: CharacterSheet?, sheet: CharacterSheet, method: String = "") = ruleWarnings(old, sheet, method, ::label)

    @Test fun cleanFinishedSheetHasNoWarnings() {
        val s = finished()
        assertEquals(emptyList<String>(), warnings(null, s))
        assertEquals(emptyList<String>(), warnings(s, s.copy(armorClass = 16)))
    }

    @Test fun overspentPointBuyIsWarned() {
        val s = finished()
        val cheat = s.copy(baseAttributes = s.baseAttributes + ("dexterity" to 15) + ("wisdom" to 14))
        val w = warnings(s, cheat)
        assertTrue(w.toString(), w.contains(WARNING_PREFIX + "Gasta 34 pontos (limite 27)"))
    }

    @Test fun baseOutOfRangeIsWarned() {
        val s = finished()
        val w = warnings(s, s.copy(baseAttributes = s.baseAttributes + ("strength" to 18)))
        assertTrue(w.toString(), w.any { it.contains("Força: 18 fora de 8 a 15") })
    }

    @Test fun finalValueNotMatchingTheCreationIsWarned() {
        val s = finished()
        val w = warnings(s, s.copy(attributes = s.attributes + ("dexterity" to 19)))
        assertEquals(listOf(WARNING_PREFIX + "Destreza: 19 não bate com a criação (esperado 15)"), w)
    }

    @Test fun attributeAboveTheCapIsWarnedOnlyWhenItChanged() {
        val s = finished()
        val w = warnings(s, s.copy(attributes = s.attributes + ("strength" to 22)))
        assertEquals(listOf(WARNING_PREFIX + "Força: 22 (teto 20)"), w)
        val already = s.copy(attributes = s.attributes + ("strength" to 22))
        assertEquals(emptyList<String>(), warnings(already, already.copy(armorClass = 12)))
    }

    @Test fun newSheetAboveLevel1OrWithHistoryIsWarned() {
        val s = finished()
        val w = warnings(null, s.copy(level = 5, proficiencyBonus = 3, levelHistory = listOf(LevelEntry(5, asiGranted = 0))))
        assertTrue(w.toString(), w.any { it.contains("ficha nova já no nível 5") })
        assertTrue(w.toString(), w.any { it.contains("ficha nova já traz histórico de nível") })
    }

    @Test fun newSheetWithoutCreationCalculatorIsWarnedUnlessTheMethodIsFree() {
        val loose = CharacterSheet(id = "s2", name = "Bia", systemId = "dnd5e", ownerUserId = "u1")
        assertTrue(warnings(null, loose).any { it.contains("sem a calculadora de criação") })
        assertEquals(emptyList<String>(), warnings(null, loose, CreationMethod.FREE))
    }

    @Test fun otherMethodsAreChecked() {
        val rule = creationRuleFor("dnd5e", CreationMethod.STANDARD_ARRAY)
        var s = startCreation(CharacterSheet(id = "s3", systemId = "dnd5e", ownerUserId = "u1"), rule, keys)
        s = s.copy(baseAttributes = s.baseAttributes + ("strength" to 15) + ("dexterity" to 15))
        val w = warnings(null, s, CreationMethod.STANDARD_ARRAY)
        assertTrue(w.toString(), w.any { it.contains("não está disponível no array") })
    }

    @Test fun proficiencyThatDoesNotMatchTheLevelIsWarned() {
        val s = finished()
        val w = warnings(s, s.copy(proficiencyBonus = 5))
        assertEquals(listOf(WARNING_PREFIX + "bônus de proficiência +5 (esperado +2 no nível 1)"), w)
        assertEquals(emptyList<String>(), warnings(s.copy(proficiencyBonus = 5), s.copy(proficiencyBonus = 5, armorClass = 13)))
    }

    @Test fun inconsistentHistoryIsWarned() {
        val s = finished()
        val bad = s.copy(
            level = 4, proficiencyBonus = 2,
            levelHistory = listOf(
                LevelEntry(2, hpGained = 40, asiGranted = 0, done = true),
                LevelEntry(4, hpGained = 6, asiGranted = 6, asiApplied = mapOf("strength" to 6), done = true)
            )
        )
        val w = warnings(s, bad).joinToString("\n")
        assertTrue(w, w.contains("nível 2: ganhou 40 PV"))
        assertTrue(w, w.contains("nível 4 concede 2 pontos de atributo, mas o histórico diz 6"))
        // Os pontos gastos (6) não passam dos concedidos que o histórico declara (6): quem acusa é a regra do nível, não esta linha.
        assertFalse(w, w.contains("pontos de atributo gastos"))
    }

    @Test fun historyBeyondTheLevelOrOutOfOrderIsWarned() {
        val s = finished()
        val w = warnings(s, s.copy(level = 2, proficiencyBonus = 2, levelHistory = listOf(LevelEntry(3, done = true), LevelEntry(2)))).joinToString("\n")
        assertTrue(w, w.contains("vai além do nível 2"))
        assertTrue(w, w.contains("repetidos ou fora de ordem"))
    }

    @Test fun overspentMasterGrantIsWarned() {
        val s = finished().copy(asiGrants = listOf(AsiGrant("g1", 2, "bênção", mapOf("strength" to 4), true)))
        val w = warnings(finished(), s)
        assertTrue(w.toString(), w.any { it.contains("4 pontos distribuídos, só 2 concedidos") })
    }

    @Test fun levelAboveTheMaximumIsWarned() {
        val s = finished()
        assertTrue(warnings(s, s.copy(level = 25, proficiencyBonus = 8)).any { it.contains("nível 25 (máximo 20)") })
    }

    @Test fun systemsWithoutRulesNeverWarn() {
        val free = CharacterSheet(id = "v1", systemId = "vampiro", level = 9, attributes = mapOf("x" to 50))
        assertEquals(emptyList<String>(), warnings(null, free))
    }

    @Test fun reportOrdersWarningsFirstButKeepsNewSheetLineOnTop() {
        assertEquals(listOf("A", "B", "x"), withWarnings(listOf("x"), listOf("A", "B")))
        assertEquals(listOf("Ficha nova: Ana", "A", "x"), withWarnings(listOf("Ficha nova: Ana", "x"), listOf("A")))
        assertEquals(listOf("x"), withWarnings(listOf("x"), emptyList()))
        assertTrue(isWarningLine(WARNING_PREFIX + "x"))
        assertFalse(isWarningLine("Força: 14 → 16"))
    }

    // --- nenhum alarme falso em uma ficha correta ---

    @Test fun honestJourneyFromLevel1To20NeverWarns() {
        var master = finished()
        var player = master
        for (level in 2..20) {
            master = grantLevelUp(master, rules)!!
            player = alignToMaster(player, MasterLevel.of(master))
            val entry = pendingLevelUp(player)!!
            val pick = keys[level % keys.size]
            val room = 20 - (player.attributes[pick] ?: 10)
            val asi = if (entry.asiGranted == 0) emptyMap() else {
                val first = minOf(entry.asiGranted, room)
                // Se o atributo escolhido está cheio, o resto vai para outro com folga.
                val other = keys.first { it != pick && (player.attributes[it] ?: 10) + (entry.asiGranted - first) <= 20 }
                mapOf(pick to first, other to (entry.asiGranted - first)).filterValues { it > 0 }
            }
            val done = completeLevelUp(player, rules, "AVERAGE", 8, null, asi)
            assertNotNull(done.error, done.sheet)
            val sent = done.sheet!!
            val w = warnings(master, sent)
            assertEquals("nível $level: $w", emptyList<String>(), w)
            master = sent
            player = sent
        }
        assertEquals(20, player.level)
    }

    @Test fun staleAndAlignedSheetDoesNotWarn() {
        val master = grantLevelUp(finished(), rules)!!
        val stale = finished().copy(armorClass = 15)
        assertEquals(emptyList<String>(), warnings(master, alignToMaster(stale, MasterLevel.of(master))))
    }
}
