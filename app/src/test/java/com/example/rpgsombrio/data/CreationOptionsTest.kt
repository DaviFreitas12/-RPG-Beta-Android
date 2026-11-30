package com.example.rpgsombrio.data

import com.example.rpgsombrio.engine.RpgEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CreationOptionsTest {
    private val dndProfile = SystemProfile(
        id = "dnd5e",
        name = "D&D 5e",
        attributes = listOf(
            SheetAttr("strength", "Força", "FOR", 10, true),
            SheetAttr("dexterity", "Destreza", "DES", 10, true),
            SheetAttr("constitution", "Constituição", "CON", 10, true),
            SheetAttr("intelligence", "Inteligência", "INT", 10, true),
            SheetAttr("wisdom", "Sabedoria", "SAB", 10, true),
            SheetAttr("charisma", "Carisma", "CAR", 10, true)
        ),
        resources = listOf(ResourceDefinition("hp", "PV", 10).let { SheetResource(it.key, it.label, it.defaultMaximum) }),
        skillTemplates = listOf(SkillTemplate("Percepção", "wisdom"), SkillTemplate("Atletismo", "strength")),
        usesLevels = true,
        usesArmorClass = true,
        usesSkills = true,
        autoProficiency = true,
        conceptLabel = "Classe",
        originLabel = "Raça",
        creationSpec = CreationSpec(
            allowedMethods = CreationMethod.all,
            defaultMethod = CreationMethod.POINT_BUY,
            budget = 27, minBase = 8, maxBase = 15, costs = DND_POINT_COSTS, finalCap = 20,
            initialHpFormula = "DADO_VIDA + CON"
        )
    )

    @Test
    fun aplicarClasseOrigemEAntecedenteCalculaBonusPericiasEPv() {
        val rule = creationRuleFor(dndProfile)
        val keys = dndProfile.attributes.map { it.key }
        var sheet = startCreation(buildNewCharacter(dndProfile, "c1", "Thalion"), rule, keys)
        // Coloca CON em 14 (+2)
        repeat(6) { sheet = stepBaseScore(sheet, rule, keys, "constitution", +1) }

        val srd = srdCreationOptions()
        val guerreiro = srd.first { it.id == "srd-opt-guerreiro" }
        val elfo = srd.first { it.id == "srd-opt-elfo" }

        val applied = applyCreationOptions(sheet, listOf(guerreiro, elfo), dndProfile, rule, RpgEngine())
        assertEquals("Guerreiro", applied.concept)
        assertEquals("Elfo", applied.origin)
        assertEquals(2, applied.attributeBonuses["dexterity"])
        assertEquals(10, applied.attributes["dexterity"]) // 8 + 2
        assertEquals(10, applied.hitDie)
        assertTrue(applied.skills.first { it.name == "Percepção" }.proficient)
        assertTrue("strength" in applied.saveProficiencies)
        // PV inicial: DADO_VIDA (10) + CON (+2) = 12
        assertEquals(12, applied.resources["hp"]?.max)
    }

    @Test
    fun opcaoComCamposInexistentesNoSistemaEhIgnoradaSemErro() {
        val minimalProfile = SystemProfile(
            id = "min",
            name = "Minimal",
            attributes = listOf(SheetAttr("corpo", "Corpo", "COR", 2, false)),
            resources = emptyList(),
            skillTemplates = emptyList(),
            usesLevels = false,
            usesArmorClass = false,
            usesSkills = false,
            autoProficiency = false,
            usesSpells = false,
            usesInventory = false,
            usesTraits = false,
            conceptLabel = "Papel",
            originLabel = "Origem"
        )
        val opt = CreationOption(
            id = "o1",
            systemId = "min",
            kind = CreationOptionKind.CONCEPT,
            name = "Explorador",
            attributeBonuses = mapOf("corpo" to 1, "atributo_que_nao_existe" to 5),
            skillNames = listOf("Perícia Inexistente"),
            saveKeys = listOf("corpo"),
            spellIds = listOf("sp-1"),
            itemIds = listOf("it-1"),
            traitIds = listOf("tr-1")
        )
        val base = buildNewCharacter(minimalProfile, "s1", "Lia")
        val result = applyCreationOptions(base, listOf(opt), minimalProfile, FREE_CREATION_RULE)
        assertEquals("Explorador", result.concept)
        assertEquals(emptyList<String>(), result.spellIds)
        assertEquals(emptyList<InventoryEntry>(), result.inventory)
        assertEquals(emptyList<String>(), result.traitIds)
    }
}
