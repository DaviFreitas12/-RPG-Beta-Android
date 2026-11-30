package com.example.rpgsombrio.data

import android.content.SharedPreferences
import com.example.rpgsombrio.engine.RpgEngine
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

// ---------------------------------------------------------------------------------------------
// Catálogo de classes/conceitos, origens e antecedentes (Etapa 3 — v0.11.2).
// Guardado em chave própria no SharedPreferences para não inchar o JSON das fichas.
// ---------------------------------------------------------------------------------------------

object CreationOptionKind {
    const val CONCEPT = "concept"         // Classe, Clã, Arquétipo...
    const val ORIGIN = "origin"           // Raça, Linhagem, Origem...
    const val BACKGROUND = "background"   // Antecedente, Histórico...

    val all = listOf(CONCEPT, ORIGIN, BACKGROUND)

    fun label(kind: String, profile: SystemProfile? = null): String = when (kind) {
        CONCEPT -> profile?.conceptLabel?.ifBlank { "Classe / conceito" } ?: "Classe / conceito"
        ORIGIN -> profile?.originLabel?.ifBlank { "Origem" } ?: "Origem"
        BACKGROUND -> "Antecedente"
        else -> kind
    }
}

/**
 * Opção estruturada do catálogo de criação (classe, origem ou antecedente).
 * Tudo que o sistema não utiliza é ignorado com segurança na aplicação.
 */
data class CreationOption(
    val id: String,
    val systemId: String = "dnd5e",
    val kind: String = CreationOptionKind.CONCEPT,
    val name: String = "",
    val description: String = "",
    val attributeBonuses: Map<String, Int> = emptyMap(),
    val skillNames: List<String> = emptyList(),
    val saveKeys: List<String> = emptyList(),
    val hitDie: Int = 0,
    val baseHp: Int = 0,
    val resourceBonuses: Map<String, Int> = emptyMap(),
    val traitIds: List<String> = emptyList(),
    val itemIds: List<String> = emptyList(),
    val spellIds: List<String> = emptyList(),
    val languages: String = "",
    val proficiencies: String = ""
) {
    fun fitsSystem(sid: String): Boolean = systemId.isBlank() || systemId == sid
}

/**
 * Aplica uma ou mais opções escolhidas (ex.: Classe + Origem + Antecedente) sobre uma ficha.
 * Lógica pura, sem Android. Qualquer campo que o sistema atual não use é ignorado sem erro.
 */
fun applyCreationOptions(
    sheet: CharacterSheet,
    options: List<CreationOption>,
    profile: SystemProfile,
    rule: CreationRule,
    engine: RpgEngine = RpgEngine()
): CharacterSheet {
    if (options.isEmpty()) return sheet
    val validAttrKeys = profile.attributes.map { it.key }.toSet()
    val validResKeys = profile.resources.map { it.key }.toSet()

    val mergedBonuses = LinkedHashMap<String, Int>()
    val grantedSkills = LinkedHashSet<String>()
    val grantedSaves = LinkedHashSet<String>()
    val grantedTraits = LinkedHashSet<String>()
    val grantedItems = LinkedHashSet<String>()
    val grantedSpells = LinkedHashSet<String>()
    val resAdds = LinkedHashMap<String, Int>()
    val langs = mutableListOf<String>()
    val profs = mutableListOf<String>()
    var chosenHitDie = sheet.hitDie
    var fixedBaseHp = 0
    var conceptName = sheet.concept
    var originName = sheet.origin
    var backgroundName = sheet.background

    options.forEach { opt ->
        when (opt.kind) {
            CreationOptionKind.CONCEPT -> if (opt.name.isNotBlank()) conceptName = opt.name
            CreationOptionKind.ORIGIN -> if (opt.name.isNotBlank()) originName = opt.name
            CreationOptionKind.BACKGROUND -> if (opt.name.isNotBlank()) backgroundName = opt.name
        }
        opt.attributeBonuses.forEach { (k, v) ->
            if (k in validAttrKeys) {
                mergedBonuses[k] = ((mergedBonuses[k] ?: 0) + v).coerceIn(BONUS_MIN, BONUS_MAX)
            }
        }
        opt.skillNames.forEach { if (it.isNotBlank()) grantedSkills.add(it.trim().lowercase()) }
        if (profile.usesProficiency) {
            opt.saveKeys.forEach { if (it in validAttrKeys) grantedSaves.add(it) }
        }
        if (opt.hitDie > 0) chosenHitDie = opt.hitDie
        if (opt.baseHp > 0) fixedBaseHp = opt.baseHp
        opt.resourceBonuses.forEach { (k, v) ->
            if (k in validResKeys) resAdds[k] = (resAdds[k] ?: 0) + v
        }
        if (profile.usesTraits) grantedTraits.addAll(opt.traitIds.filter { it.isNotBlank() })
        if (profile.usesInventory) grantedItems.addAll(opt.itemIds.filter { it.isNotBlank() })
        if (profile.usesSpells) grantedSpells.addAll(opt.spellIds.filter { it.isNotBlank() })
        if (opt.languages.isNotBlank()) langs.add(opt.languages.trim())
        if (opt.proficiencies.isNotBlank()) profs.add(opt.proficiencies.trim())
    }

    val updatedSkills = if (profile.usesSkills && grantedSkills.isNotEmpty()) {
        sheet.skills.map { sk ->
            if (sk.fitsSystem(sheet.systemId) && sk.name.trim().lowercase() in grantedSkills) {
                sk.copy(proficient = true)
            } else sk
        }
    } else sheet.skills

    var next = sheet.copy(
        concept = conceptName,
        origin = originName,
        background = backgroundName,
        attributeBonuses = if (mergedBonuses.isNotEmpty()) mergedBonuses else sheet.attributeBonuses,
        skills = updatedSkills,
        saveProficiencies = (sheet.saveProficiencies + grantedSaves).distinct(),
        hitDie = chosenHitDie,
        traitIds = (sheet.traitIds + grantedTraits).distinct(),
        spellIds = (sheet.spellIds + grantedSpells).distinct(),
        inventory = sheet.inventory + grantedItems
            .filter { id -> sheet.inventory.none { it.itemId == id } }
            .map { InventoryEntry(it, 1, equipped = false) },
        languages = (listOf(sheet.languages) + langs).filter { it.isNotBlank() }.distinct().joinToString(", "),
        proficiencies = (listOf(sheet.proficiencies) + profs).filter { it.isNotBlank() }.distinct().joinToString("; ")
    )

    val attrKeys = profile.attributes.map { it.key }
    next = applyCreationScores(next, rule, attrKeys)

    // Calcula PV iniciais pela fórmula do sistema ou baseHp da opção, se houver recurso de PV
    val primaryRes = profile.resources.firstOrNull()
    if (primaryRes != null) {
        val computedHp = calculateInitialHp(next, profile, rule.initialHpFormula, engine)
            ?: fixedBaseHp.takeIf { it > 0 }
        if (computedHp != null) {
            next = next.copy(resources = next.resources + (primaryRes.key to ResourceValue(computedHp, computedHp)))
        }
    }
    resAdds.forEach { (k, add) ->
        val cur = next.resources[k] ?: ResourceValue(0, 0)
        val newMax = (cur.max + add).coerceAtLeast(1)
        next = next.copy(resources = next.resources + (k to ResourceValue(newMax, newMax)))
    }
    return next
}

/** Pacote inicial SRD de D&D 5e/2024 (classes, origens e antecedentes livres). */
fun srdCreationOptions(): List<CreationOption> = listOf(
    CreationOption(
        id = "srd-opt-guerreiro", systemId = "dnd5e", kind = CreationOptionKind.CONCEPT,
        name = "Guerreiro", description = "Combatente versátil especialista em armas e armaduras (SRD).",
        saveKeys = listOf("strength", "constitution"), hitDie = 10,
        proficiencies = "Todas as armaduras, escudos, armas simples e marciais"
    ),
    CreationOption(
        id = "srd-opt-mago", systemId = "dnd5e", kind = CreationOptionKind.CONCEPT,
        name = "Mago", description = "Estudioso da magia arcana e grimórios (SRD).",
        saveKeys = listOf("intelligence", "wisdom"), hitDie = 6,
        proficiencies = "Adagas, dardos, fundas, bordões, bestas leves"
    ),
    CreationOption(
        id = "srd-opt-ladino", systemId = "dnd5e", kind = CreationOptionKind.CONCEPT,
        name = "Ladino", description = "Especialista furtivo em perícias e ataques precisos (SRD).",
        saveKeys = listOf("dexterity", "intelligence"), hitDie = 8,
        proficiencies = "Armaduras leves, armas simples, ferramentas de ladrão"
    ),
    CreationOption(
        id = "srd-opt-clerigo", systemId = "dnd5e", kind = CreationOptionKind.CONCEPT,
        name = "Clérigo", description = "Conjurador divino a serviço de uma divindade ou domínio (SRD).",
        saveKeys = listOf("wisdom", "charisma"), hitDie = 8,
        proficiencies = "Armaduras leves e médias, escudos, armas simples"
    ),
    CreationOption(
        id = "srd-opt-humano", systemId = "dnd5e", kind = CreationOptionKind.ORIGIN,
        name = "Humano", description = "Adaptável e ambicioso (+1 em todos os atributos, SRD).",
        attributeBonuses = mapOf(
            "strength" to 1, "dexterity" to 1, "constitution" to 1,
            "intelligence" to 1, "wisdom" to 1, "charisma" to 1
        ),
        languages = "Comum e um idioma adicional"
    ),
    CreationOption(
        id = "srd-opt-elfo", systemId = "dnd5e", kind = CreationOptionKind.ORIGIN,
        name = "Elfo", description = "Ágil, perceptivo e de vida longa (+2 Destreza, SRD).",
        attributeBonuses = mapOf("dexterity" to 2),
        skillNames = listOf("Percepção"),
        languages = "Comum, Élfico"
    ),
    CreationOption(
        id = "srd-opt-anao", systemId = "dnd5e", kind = CreationOptionKind.ORIGIN,
        name = "Anão", description = "Resistente como a pedra das montanhas (+2 Constituição, SRD).",
        attributeBonuses = mapOf("constitution" to 2),
        languages = "Comum, Anão"
    ),
    CreationOption(
        id = "srd-opt-acolito", systemId = "dnd5e", kind = CreationOptionKind.BACKGROUND,
        name = "Acólito", description = "Criado em um templo ou ordem religiosa (SRD).",
        skillNames = listOf("Intuição", "Religião"),
        languages = "Dois idiomas à escolha"
    ),
    CreationOption(
        id = "srd-opt-soldado", systemId = "dnd5e", kind = CreationOptionKind.BACKGROUND,
        name = "Soldado", description = "Treinado na disciplina e tática militar (SRD).",
        skillNames = listOf("Atletismo", "Intimidação"),
        proficiencies = "Kit de jogo, veículos terrestres"
    )
)

object CreationOptionStore {
    private const val KEY = "creation_options_v1"

    fun newId(): String = "opt-" + UUID.randomUUID().toString().take(8)

    fun load(prefs: SharedPreferences): List<CreationOption> {
        val raw = prefs.getString(KEY, null)
        if (raw == null) {
            val defaults = srdCreationOptions()
            save(prefs, defaults)
            return defaults
        }
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { decode(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())
    }

    fun save(prefs: SharedPreferences, list: List<CreationOption>) {
        val arr = JSONArray()
        list.forEach { arr.put(encode(it)) }
        prefs.edit().putString(KEY, arr.toString()).apply()
    }

    fun encode(o: CreationOption): JSONObject = JSONObject()
        .put("id", o.id)
        .put("systemId", o.systemId)
        .put("kind", o.kind)
        .put("name", o.name)
        .put("description", o.description)
        .put("attributeBonuses", JSONObject().also { b -> o.attributeBonuses.forEach { (k, v) -> b.put(k, v) } })
        .put("skillNames", JSONArray(o.skillNames))
        .put("saveKeys", JSONArray(o.saveKeys))
        .put("hitDie", o.hitDie)
        .put("baseHp", o.baseHp)
        .put("resourceBonuses", JSONObject().also { b -> o.resourceBonuses.forEach { (k, v) -> b.put(k, v) } })
        .put("traitIds", JSONArray(o.traitIds))
        .put("itemIds", JSONArray(o.itemIds))
        .put("spellIds", JSONArray(o.spellIds))
        .put("languages", o.languages)
        .put("proficiencies", o.proficiencies)

    fun decode(o: JSONObject): CreationOption {
        fun intMap(obj: JSONObject?): Map<String, Int> {
            if (obj == null) return emptyMap()
            val out = LinkedHashMap<String, Int>()
            obj.keys().forEach { k -> out[k] = obj.optInt(k) }
            return out
        }
        fun strList(arr: JSONArray?): List<String> =
            if (arr == null) emptyList() else List(arr.length()) { arr.getString(it) }

        return CreationOption(
            id = o.optString("id").ifBlank { newId() },
            systemId = o.optString("systemId", "dnd5e"),
            kind = o.optString("kind", CreationOptionKind.CONCEPT),
            name = o.optString("name"),
            description = o.optString("description"),
            attributeBonuses = intMap(o.optJSONObject("attributeBonuses")),
            skillNames = strList(o.optJSONArray("skillNames")),
            saveKeys = strList(o.optJSONArray("saveKeys")),
            hitDie = o.optInt("hitDie"),
            baseHp = o.optInt("baseHp"),
            resourceBonuses = intMap(o.optJSONObject("resourceBonuses")),
            traitIds = strList(o.optJSONArray("traitIds")),
            itemIds = strList(o.optJSONArray("itemIds")),
            spellIds = strList(o.optJSONArray("spellIds")),
            languages = o.optString("languages"),
            proficiencies = o.optString("proficiencies")
        )
    }
}
