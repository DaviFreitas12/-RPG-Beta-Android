package com.example.rpgsombrio.data

import android.content.SharedPreferences
import com.example.rpgsombrio.engine.RpgEngine
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

// ---------------------------------------------------------------------------------------------
// Catálogo de classes/conceitos, origens e antecedentes (Etapa 3 + Separação por Sistema).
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
 * [systemIds] define em quais sistemas esta opção aparece (vazio = todos os sistemas).
 */
data class CreationOption(
    val id: String,
    val systemId: String = "dnd5e",
    val systemIds: List<String> = emptyList(),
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
    /** Lista efetiva de IDs de sistemas permitidos; vazia significa "Todos os sistemas". */
    fun effectiveSystemIds(): List<String> = when {
        systemIds.isNotEmpty() -> systemIds.filter { it.isNotBlank() }.distinct()
        systemId.isNotBlank() -> if (systemId == "dnd5e") listOf("dnd5e", "dnd2024") else listOf(systemId)
        else -> emptyList()
    }

    val isAllSystems: Boolean get() = effectiveSystemIds().isEmpty()

    fun fitsSystem(sid: String): Boolean {
        val allowed = effectiveSystemIds()
        return allowed.isEmpty() || sid in allowed
    }

    /** Ativa ou desativa um sistema específico nesta opção. */
    fun withSystemToggled(sid: String, enabled: Boolean): CreationOption {
        val current = effectiveSystemIds().toMutableList()
        if (enabled) {
            if (sid !in current) current.add(sid)
        } else {
            current.remove(sid)
        }
        return copy(
            systemId = current.firstOrNull().orEmpty(),
            systemIds = current
        )
    }

    /** Vincula exclusivamente a uma lista de sistemas (vazia = todos os sistemas). */
    fun withSystems(ids: List<String>): CreationOption {
        val clean = ids.filter { it.isNotBlank() }.distinct()
        return copy(systemId = clean.firstOrNull().orEmpty(), systemIds = clean)
    }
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

private val DND_SYSTEM_IDS = listOf("dnd5e", "dnd2024")

/** Pacote completo SRD de D&D 5e/2024 (12 classes, 9 raças/origens e 10 antecedentes), restrito ao D&D. */
fun srdCreationOptions(): List<CreationOption> = listOf(
    // --- 12 CLASSES DO SRD ---
    CreationOption(
        id = "srd-opt-barbaro", systemId = "dnd5e", systemIds = DND_SYSTEM_IDS, kind = CreationOptionKind.CONCEPT,
        name = "Bárbaro", description = "Guerreiro feroz movido pela fúria primal (SRD).",
        saveKeys = listOf("strength", "constitution"), hitDie = 12,
        itemIds = listOf("demo-machado-grande"),
        proficiencies = "Armaduras leves e médias, escudos, armas simples e marciais"
    ),
    CreationOption(
        id = "srd-opt-bardo", systemId = "dnd5e", systemIds = DND_SYSTEM_IDS, kind = CreationOptionKind.CONCEPT,
        name = "Bardo", description = "Conjurador inspirador cuja música tece magia (SRD).",
        saveKeys = listOf("dexterity", "charisma"), hitDie = 8,
        itemIds = listOf("demo-espada-curta", "demo-couro"),
        spellIds = listOf("demo-prestidigitacao", "demo-curar-ferimentos"),
        proficiencies = "Armaduras leves, armas simples, bestas de mão, espadas longas, rapieiras, espadas curtas"
    ),
    CreationOption(
        id = "srd-opt-bruxo", systemId = "dnd5e", systemIds = DND_SYSTEM_IDS, kind = CreationOptionKind.CONCEPT,
        name = "Bruxo", description = "Portador de magia concedida por um pacto sobrenatural (SRD).",
        saveKeys = listOf("wisdom", "charisma"), hitDie = 8,
        itemIds = listOf("demo-adaga", "demo-couro"),
        spellIds = listOf("demo-rajada-mistica", "demo-prestidigitacao"),
        proficiencies = "Armaduras leves, armas simples"
    ),
    CreationOption(
        id = "srd-opt-clerigo", systemId = "dnd5e", systemIds = DND_SYSTEM_IDS, kind = CreationOptionKind.CONCEPT,
        name = "Clérigo", description = "Campeão sacerdotal que empunha magia divina (SRD).",
        saveKeys = listOf("wisdom", "charisma"), hitDie = 8,
        itemIds = listOf("demo-cota-malha", "demo-escudo"),
        spellIds = listOf("demo-chama-sagrada", "demo-curar-ferimentos", "demo-bencao"),
        proficiencies = "Armaduras leves e médias, escudos, armas simples"
    ),
    CreationOption(
        id = "srd-opt-druida", systemId = "dnd5e", systemIds = DND_SYSTEM_IDS, kind = CreationOptionKind.CONCEPT,
        name = "Druida", description = "Sacerdote da natureza capaz de assumir formas animais (SRD).",
        saveKeys = listOf("intelligence", "wisdom"), hitDie = 8,
        itemIds = listOf("demo-couro", "demo-escudo", "demo-bordao"),
        spellIds = listOf("demo-curar-ferimentos"),
        proficiencies = "Armaduras leves e médias (não metálicas), escudos, clavas, adagas, dardos, azagaias, maças, bordões, cimitarras, foices, fundas, lanças"
    ),
    CreationOption(
        id = "srd-opt-feiticeiro", systemId = "dnd5e", systemIds = DND_SYSTEM_IDS, kind = CreationOptionKind.CONCEPT,
        name = "Feiticeiro", description = "Conjurador nato com magia inata no sangue (SRD).",
        saveKeys = listOf("constitution", "charisma"), hitDie = 6,
        itemIds = listOf("demo-adaga"),
        spellIds = listOf("demo-raio-de-fogo", "demo-prestidigitacao", "demo-misseis-magicos", "demo-escudo-arcano"),
        proficiencies = "Adagas, dardos, fundas, bordões, bestas leves"
    ),
    CreationOption(
        id = "srd-opt-guerreiro", systemId = "dnd5e", systemIds = DND_SYSTEM_IDS, kind = CreationOptionKind.CONCEPT,
        name = "Guerreiro", description = "Mestre do combate marcial, táticas e armaduras (SRD).",
        saveKeys = listOf("strength", "constitution"), hitDie = 10,
        itemIds = listOf("demo-espada-longa", "demo-escudo", "demo-cota-malha"),
        proficiencies = "Todas as armaduras, escudos, armas simples e marciais"
    ),
    CreationOption(
        id = "srd-opt-ladino", systemId = "dnd5e", systemIds = DND_SYSTEM_IDS, kind = CreationOptionKind.CONCEPT,
        name = "Ladino", description = "Especialista furtivo em perícias e ataques precisos (SRD).",
        saveKeys = listOf("dexterity", "intelligence"), hitDie = 8,
        itemIds = listOf("demo-espada-curta", "demo-adaga", "demo-couro"),
        proficiencies = "Armaduras leves, armas simples, bestas de mão, espadas longas, rapieiras, espadas curtas, ferramentas de ladrão"
    ),
    CreationOption(
        id = "srd-opt-mago", systemId = "dnd5e", systemIds = DND_SYSTEM_IDS, kind = CreationOptionKind.CONCEPT,
        name = "Mago", description = "Estudioso arcano que domina magias por meio de grimório (SRD).",
        saveKeys = listOf("intelligence", "wisdom"), hitDie = 6,
        itemIds = listOf("demo-bordao", "demo-adaga"),
        spellIds = listOf("demo-raio-de-fogo", "demo-prestidigitacao", "demo-misseis-magicos", "demo-escudo-arcano"),
        proficiencies = "Adagas, dardos, fundas, bordões, bestas leves"
    ),
    CreationOption(
        id = "srd-opt-monge", systemId = "dnd5e", systemIds = DND_SYSTEM_IDS, kind = CreationOptionKind.CONCEPT,
        name = "Monge", description = "Mestre das artes marciais e da energia interior (SRD).",
        saveKeys = listOf("strength", "dexterity"), hitDie = 8,
        itemIds = listOf("demo-espada-curta"),
        proficiencies = "Armas simples, espadas curtas, um tipo de ferramenta de artesão ou instrumento musical"
    ),
    CreationOption(
        id = "srd-opt-paladino", systemId = "dnd5e", systemIds = DND_SYSTEM_IDS, kind = CreationOptionKind.CONCEPT,
        name = "Paladino", description = "Guerreiro sagrado ligado a um juramento divino (SRD).",
        saveKeys = listOf("wisdom", "charisma"), hitDie = 10,
        itemIds = listOf("demo-espada-longa", "demo-escudo", "demo-cota-malha"),
        spellIds = listOf("demo-curar-ferimentos", "demo-bencao"),
        proficiencies = "Todas as armaduras, escudos, armas simples e marciais"
    ),
    CreationOption(
        id = "srd-opt-patrulheiro", systemId = "dnd5e", systemIds = DND_SYSTEM_IDS, kind = CreationOptionKind.CONCEPT,
        name = "Patrulheiro", description = "Caçador e rastreador das fronteiras selvagens (SRD).",
        saveKeys = listOf("strength", "dexterity"), hitDie = 10,
        itemIds = listOf("demo-arco-longo", "demo-espada-curta", "demo-couro"),
        spellIds = listOf("demo-marca-do-cacador"),
        proficiencies = "Armaduras leves e médias, escudos, armas simples e marciais"
    ),

    // --- 9 RAÇAS / ORIGENS DO SRD ---
    CreationOption(
        id = "srd-opt-humano", systemId = "dnd5e", systemIds = DND_SYSTEM_IDS, kind = CreationOptionKind.ORIGIN,
        name = "Humano", description = "Versátil e ambicioso (+1 em todos os atributos, deslocamento 9 m, SRD).",
        attributeBonuses = mapOf(
            "strength" to 1, "dexterity" to 1, "constitution" to 1,
            "intelligence" to 1, "wisdom" to 1, "charisma" to 1
        ),
        languages = "Comum e um idioma adicional"
    ),
    CreationOption(
        id = "srd-opt-elfo", systemId = "dnd5e", systemIds = DND_SYSTEM_IDS, kind = CreationOptionKind.ORIGIN,
        name = "Elfo", description = "Ágil, com visão no escuro e sentidos aguçados (+2 DES, +1 INT, SRD).",
        attributeBonuses = mapOf("dexterity" to 2, "intelligence" to 1),
        skillNames = listOf("Percepção"),
        languages = "Comum, Élfico"
    ),
    CreationOption(
        id = "srd-opt-anao", systemId = "dnd5e", systemIds = DND_SYSTEM_IDS, kind = CreationOptionKind.ORIGIN,
        name = "Anão", description = "Resiliente, com visão no escuro e resistência a veneno (+2 CON, +2 FOR, SRD).",
        attributeBonuses = mapOf("constitution" to 2, "strength" to 2),
        languages = "Comum, Anão"
    ),
    CreationOption(
        id = "srd-opt-halfling", systemId = "dnd5e", systemIds = DND_SYSTEM_IDS, kind = CreationOptionKind.ORIGIN,
        name = "Halfling", description = "Pequeno, ágil e sortudo (+2 DES, +1 CAR, SRD).",
        attributeBonuses = mapOf("dexterity" to 2, "charisma" to 1),
        languages = "Comum, Halfling"
    ),
    CreationOption(
        id = "srd-opt-draconato", systemId = "dnd5e", systemIds = DND_SYSTEM_IDS, kind = CreationOptionKind.ORIGIN,
        name = "Draconato", description = "Descendente de dragões com sopro elemental (+2 FOR, +1 CAR, SRD).",
        attributeBonuses = mapOf("strength" to 2, "charisma" to 1),
        languages = "Comum, Dracônico"
    ),
    CreationOption(
        id = "srd-opt-gnomo", systemId = "dnd5e", systemIds = DND_SYSTEM_IDS, kind = CreationOptionKind.ORIGIN,
        name = "Gnomo", description = "Inventivo e curioso, com visão no escuro (+2 INT, +1 CON, SRD).",
        attributeBonuses = mapOf("intelligence" to 2, "constitution" to 1),
        languages = "Comum, Gnômico"
    ),
    CreationOption(
        id = "srd-opt-meio-elfo", systemId = "dnd5e", systemIds = DND_SYSTEM_IDS, kind = CreationOptionKind.ORIGIN,
        name = "Meio-Elfo", description = "Carismático e adaptável entre dois mundos (+2 CAR, +1 DES, +1 SAB, SRD).",
        attributeBonuses = mapOf("charisma" to 2, "dexterity" to 1, "wisdom" to 1),
        skillNames = listOf("Persuasão"),
        languages = "Comum, Élfico e um idioma adicional"
    ),
    CreationOption(
        id = "srd-opt-meio-orc", systemId = "dnd5e", systemIds = DND_SYSTEM_IDS, kind = CreationOptionKind.ORIGIN,
        name = "Meio-Orc", description = "Vigoroso e implacável em batalha (+2 FOR, +1 CON, SRD).",
        attributeBonuses = mapOf("strength" to 2, "constitution" to 1),
        skillNames = listOf("Intimidação"),
        languages = "Comum, Orc"
    ),
    CreationOption(
        id = "srd-opt-tiefling", systemId = "dnd5e", systemIds = DND_SYSTEM_IDS, kind = CreationOptionKind.ORIGIN,
        name = "Tiefling", description = "Linhagem infernal com afinidade arcana (+2 CAR, +1 INT, SRD).",
        attributeBonuses = mapOf("charisma" to 2, "intelligence" to 1),
        languages = "Comum, Infernal"
    ),

    // --- 10 ANTECEDENTES DO SRD ---
    CreationOption(
        id = "srd-opt-acolito", systemId = "dnd5e", systemIds = DND_SYSTEM_IDS, kind = CreationOptionKind.BACKGROUND,
        name = "Acólito", description = "Criado a serviço de um templo ou ordem religiosa (SRD).",
        skillNames = listOf("Intuição", "Religião"),
        languages = "Dois idiomas à escolha"
    ),
    CreationOption(
        id = "srd-opt-artesao", systemId = "dnd5e", systemIds = DND_SYSTEM_IDS, kind = CreationOptionKind.BACKGROUND,
        name = "Artesão de Guilda", description = "Membro habilidoso de uma corporação de ofício (SRD).",
        skillNames = listOf("Intuição", "Persuasão"),
        languages = "Um idioma adicional",
        proficiencies = "Um tipo de ferramenta de artesão"
    ),
    CreationOption(
        id = "srd-opt-artista", systemId = "dnd5e", systemIds = DND_SYSTEM_IDS, kind = CreationOptionKind.BACKGROUND,
        name = "Artista", description = "Acostumado aos palcos, tavernas e plateias (SRD).",
        skillNames = listOf("Acrobacia", "Atuação"),
        proficiencies = "Kit de disfarce, um instrumento musical"
    ),
    CreationOption(
        id = "srd-opt-charlatao", systemId = "dnd5e", systemIds = DND_SYSTEM_IDS, kind = CreationOptionKind.BACKGROUND,
        name = "Charlatão", description = "Especialista em blefes, identidades falsas e trapaças (SRD).",
        skillNames = listOf("Enganação", "Prestidigitação"),
        proficiencies = "Kit de disfarce, kit de falsificação"
    ),
    CreationOption(
        id = "srd-opt-criminoso", systemId = "dnd5e", systemIds = DND_SYSTEM_IDS, kind = CreationOptionKind.BACKGROUND,
        name = "Criminoso", description = "Vivência no submundo, furtos e contatos ilícitos (SRD).",
        skillNames = listOf("Enganação", "Furtividade"),
        proficiencies = "Um kit de jogo, ferramentas de ladrão"
    ),
    CreationOption(
        id = "srd-opt-eremita", systemId = "dnd5e", systemIds = DND_SYSTEM_IDS, kind = CreationOptionKind.BACKGROUND,
        name = "Eremita", description = "Anos de reclusão em busca de iluminação ou paz (SRD).",
        skillNames = listOf("Medicina", "Religião"),
        languages = "Um idioma adicional",
        proficiencies = "Kit de herbalismo"
    ),
    CreationOption(
        id = "srd-opt-forasteiro", systemId = "dnd5e", systemIds = DND_SYSTEM_IDS, kind = CreationOptionKind.BACKGROUND,
        name = "Forasteiro", description = "Cresceu nas terras selvagens longe da civilização (SRD).",
        skillNames = listOf("Atletismo", "Sobrevivência"),
        languages = "Um idioma adicional",
        proficiencies = "Um instrumento musical"
    ),
    CreationOption(
        id = "srd-opt-nobre", systemId = "dnd5e", systemIds = DND_SYSTEM_IDS, kind = CreationOptionKind.BACKGROUND,
        name = "Nobre", description = "Educado na etiqueta da corte e privilégios aristocráticos (SRD).",
        skillNames = listOf("História", "Persuasão"),
        languages = "Um idioma adicional",
        proficiencies = "Um kit de jogo"
    ),
    CreationOption(
        id = "srd-opt-sabio", systemId = "dnd5e", systemIds = DND_SYSTEM_IDS, kind = CreationOptionKind.BACKGROUND,
        name = "Sábio", description = "Pesquisador dedicado a bibliotecas e pergaminhos antigos (SRD).",
        skillNames = listOf("Arcanismo", "História"),
        languages = "Dois idiomas à escolha"
    ),
    CreationOption(
        id = "srd-opt-soldado", systemId = "dnd5e", systemIds = DND_SYSTEM_IDS, kind = CreationOptionKind.BACKGROUND,
        name = "Soldado", description = "Veterano de campanhas militares e disciplina de batalha (SRD).",
        skillNames = listOf("Atletismo", "Intimidação"),
        proficiencies = "Um kit de jogo, veículos terrestres"
    )
)

object CreationOptionStore {
    private const val KEY = "creation_options_v1"

    fun newId(): String = "opt-" + UUID.randomUUID().toString().take(8)

    fun load(prefs: SharedPreferences): List<CreationOption> {
        val raw = prefs.getString(KEY, null)
        val stock = srdCreationOptions()
        if (raw == null) {
            save(prefs, stock)
            return stock
        }
        val saved = runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { decode(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())
        val existingIds = saved.map { it.id }.toSet()
        val missingStock = stock.filter { it.id !in existingIds }
        if (missingStock.isNotEmpty()) {
            val merged = saved + missingStock
            save(prefs, merged)
            return merged
        }
        return saved
    }

    fun save(prefs: SharedPreferences, list: List<CreationOption>) {
        val arr = JSONArray()
        list.forEach { arr.put(encode(it)) }
        prefs.edit().putString(KEY, arr.toString()).apply()
    }

    fun encode(o: CreationOption): JSONObject {
        val effectiveIds = o.effectiveSystemIds()
        return JSONObject()
            .put("id", o.id)
            .put("systemId", effectiveIds.firstOrNull().orEmpty())
            .put("systemIds", JSONArray(effectiveIds))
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
    }

    fun decode(o: JSONObject): CreationOption {
        fun intMap(obj: JSONObject?): Map<String, Int> {
            if (obj == null) return emptyMap()
            val out = LinkedHashMap<String, Int>()
            obj.keys().forEach { k -> out[k] = obj.optInt(k) }
            return out
        }
        fun strList(arr: JSONArray?): List<String> =
            if (arr == null) emptyList() else List(arr.length()) { arr.getString(it) }

        val legacySid = o.optString("systemId")
        val rawIds = strList(o.optJSONArray("systemIds"))
        val resolvedIds = when {
            rawIds.isNotEmpty() -> rawIds
            legacySid.isNotBlank() -> if (legacySid == "dnd5e") DND_SYSTEM_IDS else listOf(legacySid)
            else -> emptyList()
        }

        return CreationOption(
            id = o.optString("id").ifBlank { newId() },
            systemId = resolvedIds.firstOrNull().orEmpty(),
            systemIds = resolvedIds,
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
