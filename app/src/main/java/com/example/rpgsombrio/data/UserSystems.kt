package com.example.rpgsombrio.data

import android.content.SharedPreferences
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

// ---------------------------------------------------------------------------------------------
// Sistemas criados pelo usuário (Etapas 1, 2 e 6 — série 0.11.x).
// Cada sistema guarda atributos (com categoria/grupo), recursos, perícias, fórmulas editáveis,
// especificação de criação ([CreationSpec]), orçamento único ou por grupo e modo bloqueante
// de vantagens/desvantagens, com exportação e importação em JSON.
// ---------------------------------------------------------------------------------------------

data class UserAttribute(
    val key: String,
    val label: String,
    val abbr: String,
    val default: Int = 10,
    val min: Int? = null,
    val max: Int? = null,
    val hasModifier: Boolean = false,
    val modBase: Int = 10,
    val modDivisor: Int = 2,
    /** Categoria ou bloco do atributo (ex.: "Físicos", "Sociais", "Mentais"). Vazio = sem grupo. */
    val group: String = ""
)

data class UserResource(val key: String, val label: String, val defaultMax: Int = 10)

data class UserSkill(val name: String, val attributeKey: String = "")

data class UserSystem(
    val id: String,
    val name: String = "Novo sistema",
    val description: String = "",
    val attributes: List<UserAttribute> = emptyList(),
    val resources: List<UserResource> = emptyList(),
    val skills: List<UserSkill> = emptyList(),
    val usesLevels: Boolean = false,
    val usesArmorClass: Boolean = false,
    val usesSkills: Boolean = true,
    val usesAttacks: Boolean = false,
    val usesSpells: Boolean = false,
    val usesInventory: Boolean = true,
    val usesTraits: Boolean = true,
    /** Pontos disponíveis para vantagens (desvantagens devolvem pontos). 0 = sem orçamento. */
    val traitBudget: Int = 0,
    /** Modo bloqueante para vantagens/desvantagens: impede ultrapassar [traitBudget]. */
    val strictTraitBudget: Boolean = true,
    val conceptLabel: String = "Conceito",
    val originLabel: String = "Origem",
    /** Fórmulas editáveis do sistema. */
    val testFormula: String = "",
    val initiativeFormula: String = "",
    val attackFormula: String = "",
    val damageFormula: String = "",
    val dice: List<Int> = listOf(4, 6, 8, 10, 12, 20, 100),
    val rollStyle: String = ROLL_SUM,
    val poolSides: Int = 10,
    val poolTarget: Int = 6,
    /** Especificação declarativa de criação (Etapa 1). */
    val creationSpec: CreationSpec = CreationSpec()
)

val ALL_DICE_SIDES = listOf(4, 6, 8, 10, 12, 20, 100)

/** Opção exibida nos seletores de sistema (campanha, nova ficha, troca de sistema). */
data class SystemOption(val id: String, val name: String, val builtIn: Boolean)

fun UserSystem.toProfile(): SystemProfile = SystemProfile(
    id = id, name = name,
    attributes = attributes.map {
        SheetAttr(it.key, it.label, it.abbr, it.default, it.hasModifier, it.min, it.max, it.modBase, it.modDivisor, it.group)
    },
    resources = resources.map { SheetResource(it.key, it.label, it.defaultMax) },
    skillTemplates = skills.map { SkillTemplate(it.name, it.attributeKey) },
    usesLevels = usesLevels, usesArmorClass = usesArmorClass, usesSkills = usesSkills,
    autoProficiency = false,
    conceptLabel = conceptLabel.ifBlank { "Conceito" }, originLabel = originLabel.ifBlank { "Origem" },
    usesAttacks = usesAttacks, usesSpells = usesSpells, usesInventory = usesInventory,
    usesTraits = usesTraits, traitBudget = traitBudget, strictTraitBudget = strictTraitBudget,
    testFormula = testFormula, initiativeFormula = initiativeFormula,
    attackFormula = attackFormula, damageFormula = damageFormula,
    rollStyle = rollStyle, poolSides = poolSides, poolTarget = poolTarget,
    dice = dice.ifEmpty { ALL_DICE_SIDES },
    creationSpec = creationSpec.copy(
        traitBudget = creationSpec.traitBudget.takeIf { it > 0 } ?: traitBudget,
        strictTraitBudget = strictTraitBudget
    )
)

object UserSystemStore {
    private const val KEY = "user_systems"

    fun newId(): String = "sys-" + UUID.randomUUID().toString().take(8)
    fun newKey(): String = "k" + UUID.randomUUID().toString().take(6)

    fun blank(): UserSystem = UserSystem(
        id = newId(), name = "Novo sistema",
        attributes = listOf(UserAttribute(newKey(), "Atributo 1", "AT1", default = 1)),
        resources = listOf(UserResource(newKey(), "Vida", 10))
    )

    /** 3 sistemas de exemplo prontos para importar/criar (Etapa 6 — v0.11.5). */
    fun exampleTemplates(): List<UserSystem> = listOf(
        UserSystem(
            id = newId(),
            name = "Fantasia Clássica (Pontos D&D)",
            description = "Exemplo por compra de 27 pontos (8–15), modificadores e PV por dado de vida.",
            attributes = listOf(
                UserAttribute("strength", "Força", "FOR", 10, hasModifier = true),
                UserAttribute("dexterity", "Destreza", "DES", 10, hasModifier = true),
                UserAttribute("constitution", "Constituição", "CON", 10, hasModifier = true),
                UserAttribute("intelligence", "Inteligência", "INT", 10, hasModifier = true),
                UserAttribute("wisdom", "Sabedoria", "SAB", 10, hasModifier = true),
                UserAttribute("charisma", "Carisma", "CAR", 10, hasModifier = true)
            ),
            resources = listOf(ResourceDefinition("hp", "Pontos de vida", 10).let { UserResource(it.key, it.label, it.defaultMaximum) }),
            skills = listOf(UserSkill("Atletismo", "strength"), UserSkill("Furtividade", "dexterity"), UserSkill("Percepção", "wisdom")),
            usesLevels = true, usesArmorClass = true, usesSkills = true, usesAttacks = true, usesSpells = true,
            usesTraits = true, traitBudget = 5, strictTraitBudget = true,
            conceptLabel = "Classe", originLabel = "Raça",
            testFormula = "1d20 + FOR + PROF", initiativeFormula = "1d20 + DES",
            creationSpec = CreationSpec(
                allowedMethods = CreationMethod.all,
                defaultMethod = CreationMethod.POINT_BUY,
                budget = 27, minBase = 8, maxBase = 15, costs = DND_POINT_COSTS, finalCap = 20,
                skillCount = 2, traitBudget = 5, strictTraitBudget = true,
                initialHpFormula = "DADO_VIDA + CON"
            )
        ),
        UserSystem(
            id = newId(),
            name = "Horror Urbano (Pontos por Grupo 7/5/3)",
            description = "Exemplo linear com atributos categorizados em Físicos, Sociais e Mentais e reserva de d10.",
            attributes = listOf(
                UserAttribute("for", "Força", "FOR", 1, min = 1, max = 5, group = "Físicos"),
                UserAttribute("des", "Destreza", "DES", 1, min = 1, max = 5, group = "Físicos"),
                UserAttribute("vig", "Vigor", "VIG", 1, min = 1, max = 5, group = "Físicos"),
                UserAttribute("car", "Carisma", "CAR", 1, min = 1, max = 5, group = "Sociais"),
                UserAttribute("man", "Manipulação", "MAN", 1, min = 1, max = 5, group = "Sociais"),
                UserAttribute("aut", "Autocontrole", "AUT", 1, min = 1, max = 5, group = "Sociais"),
                UserAttribute("int", "Inteligência", "INT", 1, min = 1, max = 5, group = "Mentais"),
                UserAttribute("rac", "Raciocínio", "RAC", 1, min = 1, max = 5, group = "Mentais"),
                UserAttribute("det", "Determinação", "DET", 1, min = 1, max = 5, group = "Mentais")
            ),
            resources = listOf(UserResource("health", "Vitalidade", 5), UserResource("willpower", "Força de Vontade", 5)),
            skills = listOf(UserSkill("Briga", "for"), UserSkill("Furtividade", "des"), UserSkill("Persuasão", "car"), UserSkill("Ocultismo", "int")),
            usesLevels = false, usesArmorClass = false, usesSkills = true, usesAttacks = true, usesSpells = true,
            usesTraits = true, traitBudget = 7, strictTraitBudget = true,
            conceptLabel = "Clã / Arquétipo", originLabel = "Linhagem",
            initiativeFormula = "1d10 + DES + RAC",
            rollStyle = ROLL_POOL, poolSides = 10, poolTarget = 6, dice = listOf(10),
            creationSpec = CreationSpec(
                allowedMethods = listOf(CreationMethod.POINT_BUY, CreationMethod.FREE),
                defaultMethod = CreationMethod.POINT_BUY,
                minBase = 1, maxBase = 5, costPerStep = 1, finalCap = 5,
                groupBudgets = mapOf("Físicos" to 7, "Sociais" to 5, "Mentais" to 3),
                skillCount = 3, traitBudget = 7, strictTraitBudget = true,
                initialHpFormula = "3 + VIG"
            )
        ),
        UserSystem(
            id = newId(),
            name = "Aventura Rápida (Reserva de d6)",
            description = "Exemplo minimalista com reserva de dados d6 (sucesso 5+) e orçamento linear único.",
            attributes = listOf(
                UserAttribute("corpo", "Corpo", "COR", 2, min = 1, max = 6),
                UserAttribute("mente", "Mente", "MEN", 2, min = 1, max = 6),
                UserAttribute("espirito", "Espírito", "ESP", 2, min = 1, max = 6)
            ),
            resources = listOf(UserResource("hp", "Fôlego", 6)),
            skills = listOf(UserSkill("Combate", "corpo"), UserSkill("Conhecimento", "mente"), UserSkill("Vontade", "espirito")),
            usesLevels = false, usesArmorClass = false, usesSkills = true, usesAttacks = true, usesSpells = false,
            usesTraits = true, traitBudget = 4, strictTraitBudget = true,
            conceptLabel = "Papel", originLabel = "Origem",
            rollStyle = ROLL_POOL, poolSides = 6, poolTarget = 5, dice = listOf(6),
            creationSpec = CreationSpec(
                allowedMethods = listOf(CreationMethod.POINT_BUY, CreationMethod.ROLL, CreationMethod.FREE),
                defaultMethod = CreationMethod.POINT_BUY,
                budget = 6, minBase = 1, maxBase = 5, costPerStep = 1, finalCap = 6,
                traitBudget = 4, strictTraitBudget = true,
                initialHpFormula = "4 + COR"
            )
        )
    )

    /** Cópia editável de um sistema de fábrica ou de outro sistema do usuário (leva a CreationSpec junto). */
    private fun copyOptionsToSystem(prefs: SharedPreferences, sourceId: String, targetId: String) {
        val existing = CreationOptionStore.load(prefs)
        val updated = existing.map { opt ->
            if (!opt.isAllSystems && opt.fitsSystem(sourceId)) opt.withSystemToggled(targetId, true)
            else opt
        }
        if (updated != existing) CreationOptionStore.save(prefs, updated)
    }

    fun duplicateOf(prefs: SharedPreferences, sourceId: String): UserSystem {
        val newSystemId = newId()
        copyOptionsToSystem(prefs, sourceId, newSystemId)
        val userSource = load(prefs).firstOrNull { it.id == sourceId }
        if (userSource != null) return userSource.copy(id = newSystemId, name = userSource.name + " (cópia)")
        val profile = SystemProfiles.resolve(prefs, sourceId)
        return UserSystem(
            id = newSystemId, name = profile.name + " (cópia)",
            attributes = profile.attributes.map {
                UserAttribute(it.key, it.label, it.abbr, it.default, it.min, it.max, it.hasModifier, it.modBase, it.modDivisor, it.group)
            },
            resources = profile.resources.map { UserResource(it.key, it.label, it.defaultMax) },
            skills = profile.skillTemplates.map { UserSkill(it.name, it.attributeKey) },
            usesLevels = profile.usesLevels, usesArmorClass = profile.usesArmorClass,
            usesSkills = profile.usesSkills, usesAttacks = profile.usesAttacks,
            usesSpells = profile.usesSpells, usesInventory = profile.usesInventory,
            usesTraits = profile.usesTraits, traitBudget = profile.traitBudget,
            strictTraitBudget = profile.strictTraitBudget,
            conceptLabel = profile.conceptLabel, originLabel = profile.originLabel,
            testFormula = profile.testFormula, initiativeFormula = profile.initiativeFormula,
            attackFormula = profile.attackFormula, damageFormula = profile.damageFormula,
            rollStyle = profile.rollStyle, poolSides = profile.poolSides, poolTarget = profile.poolTarget,
            dice = profile.dice,
            creationSpec = profile.creationSpec
        )
    }

    fun load(prefs: SharedPreferences): List<UserSystem> {
        val raw = prefs.getString(KEY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            List(array.length()) { decode(array.getJSONObject(it)) }
        }.getOrDefault(emptyList())
    }

    fun save(prefs: SharedPreferences, list: List<UserSystem>) {
        val array = JSONArray()
        list.forEach { array.put(encode(it)) }
        prefs.edit().putString(KEY, array.toString()).apply()
    }

    /** Exporta um sistema em JSON formatado para compartilhar/backup (Etapa 2). */
    fun exportJson(system: UserSystem): String = encode(system).toString(2)

    /** Importa um sistema de um texto JSON (gera um novo id para não colidir com existentes). */
    fun importJson(raw: String): UserSystem? = runCatching {
        val obj = JSONObject(raw.trim())
        decode(obj).copy(id = newId(), name = obj.optString("name").ifBlank { "Sistema importado" })
    }.getOrNull()

    fun encode(s: UserSystem): JSONObject = JSONObject()
        .put("id", s.id).put("name", s.name).put("description", s.description)
        .put("attributes", JSONArray().also { a ->
            s.attributes.forEach {
                a.put(JSONObject().put("key", it.key).put("label", it.label).put("abbr", it.abbr)
                    .put("default", it.default).put("hasModifier", it.hasModifier)
                    .put("modBase", it.modBase).put("modDivisor", it.modDivisor)
                    .put("group", it.group)
                    .also { o ->
                        it.min?.let { v -> o.put("min", v) }
                        it.max?.let { v -> o.put("max", v) }
                    })
            }
        })
        .put("resources", JSONArray().also { a ->
            s.resources.forEach { a.put(JSONObject().put("key", it.key).put("label", it.label).put("defaultMax", it.defaultMax)) }
        })
        .put("skills", JSONArray().also { a ->
            s.skills.forEach { a.put(JSONObject().put("name", it.name).put("attr", it.attributeKey)) }
        })
        .put("usesLevels", s.usesLevels).put("usesArmorClass", s.usesArmorClass).put("usesSkills", s.usesSkills)
        .put("usesAttacks", s.usesAttacks).put("usesSpells", s.usesSpells).put("usesInventory", s.usesInventory)
        .put("usesTraits", s.usesTraits).put("traitBudget", s.traitBudget).put("strictTraitBudget", s.strictTraitBudget)
        .put("conceptLabel", s.conceptLabel).put("originLabel", s.originLabel)
        .put("testFormula", s.testFormula).put("initiativeFormula", s.initiativeFormula)
        .put("attackFormula", s.attackFormula).put("damageFormula", s.damageFormula)
        .put("dice", JSONArray(s.dice))
        .put("rollStyle", s.rollStyle).put("poolSides", s.poolSides).put("poolTarget", s.poolTarget)
        .put("creationSpec", encodeCreationSpec(s.creationSpec))

    fun encodeCreationSpec(spec: CreationSpec): JSONObject = JSONObject()
        .put("allowedMethods", JSONArray(spec.allowedMethods))
        .put("defaultMethod", spec.defaultMethod)
        .put("budget", spec.budget)
        .put("minBase", spec.minBase)
        .put("maxBase", spec.maxBase)
        .put("costs", JSONObject().also { c -> spec.costs.forEach { (k, v) -> c.put(k.toString(), v) } })
        .put("costPerStep", spec.costPerStep)
        .put("array", JSONArray(spec.array))
        .put("rollFormula", spec.rollFormula)
        .put("rollMin", spec.rollMin)
        .put("rollMax", spec.rollMax)
        .also { o -> spec.finalCap?.let { o.put("finalCap", it) } }
        .put("groupBudgets", JSONObject().also { g -> spec.groupBudgets.forEach { (k, v) -> g.put(k, v) } })
        .put("skillCount", spec.skillCount)
        .put("traitBudget", spec.traitBudget)
        .put("strictTraitBudget", spec.strictTraitBudget)
        .put("initialHpFormula", spec.initialHpFormula)
        .put("enabledSteps", JSONArray(spec.enabledSteps))

    fun decodeCreationSpec(o: JSONObject?): CreationSpec {
        if (o == null) return CreationSpec()
        val allowed = o.optJSONArray("allowedMethods").let { a ->
            if (a == null) emptyList() else List(a.length()) { CreationMethod.normalize(a.getString(it)) }.filter { it.isNotBlank() }
        }
        val costsObj = o.optJSONObject("costs")
        val costs = if (costsObj == null) emptyMap() else LinkedHashMap<Int, Int>().also { map ->
            costsObj.keys().forEach { k -> k.toIntOrNull()?.let { score -> map[score] = costsObj.optInt(k) } }
        }
        val arr = o.optJSONArray("array").let { a ->
            if (a == null || a.length() == 0) DND_STANDARD_ARRAY else List(a.length()) { a.getInt(it) }
        }
        val gbObj = o.optJSONObject("groupBudgets")
        val gb = if (gbObj == null) emptyMap() else LinkedHashMap<String, Int>().also { map ->
            gbObj.keys().forEach { k -> map[k] = gbObj.optInt(k) }
        }
        val steps = o.optJSONArray("enabledSteps").let { a ->
            if (a == null || a.length() == 0) WizardStep.all else List(a.length()) { a.getString(it) }
        }
        return CreationSpec(
            allowedMethods = allowed,
            defaultMethod = CreationMethod.normalize(o.optString("defaultMethod")),
            budget = o.optInt("budget", 27),
            minBase = o.optInt("minBase", 8),
            maxBase = o.optInt("maxBase", 15),
            costs = costs,
            costPerStep = o.optInt("costPerStep", 1).coerceAtLeast(1),
            array = arr,
            rollFormula = o.optString("rollFormula", "4d6").ifBlank { "4d6" },
            rollMin = o.optInt("rollMin", 3),
            rollMax = o.optInt("rollMax", 18),
            finalCap = if (o.has("finalCap")) o.optInt("finalCap") else 20,
            groupBudgets = gb,
            skillCount = o.optInt("skillCount", 0).coerceAtLeast(0),
            traitBudget = o.optInt("traitBudget", 0).coerceAtLeast(0),
            strictTraitBudget = o.optBoolean("strictTraitBudget", true),
            initialHpFormula = o.optString("initialHpFormula"),
            enabledSteps = steps
        )
    }

    fun decode(o: JSONObject): UserSystem {
        fun objs(name: String): List<JSONObject> = o.optJSONArray(name).let { a ->
            if (a == null) emptyList() else List(a.length()) { a.getJSONObject(it) }
        }
        val traitBudget = o.optInt("traitBudget")
        val strictTrait = o.optBoolean("strictTraitBudget", true)
        val spec = if (o.has("creationSpec")) {
            decodeCreationSpec(o.optJSONObject("creationSpec"))
        } else {
            // Compatibilidade com formato simplificado (ex.: modelo-sistema.json)
            val formulas = o.optJSONObject("formulas")
            CreationSpec(traitBudget = traitBudget, strictTraitBudget = strictTrait)
                .let { if (formulas != null) it else it }
        }
        val formulasObj = o.optJSONObject("formulas")
        return UserSystem(
            id = o.optString("id").ifBlank { newId() },
            name = o.optString("name"),
            description = o.optString("description"),
            attributes = objs("attributes").map {
                UserAttribute(
                    key = it.optString("key").ifBlank { newKey() },
                    label = it.optString("label"),
                    abbr = it.optString("abbr").ifBlank { it.optString("abbreviation") },
                    default = it.optInt("default", it.optInt("defaultValue", 10)),
                    min = if (it.has("min")) it.optInt("min") else null,
                    max = if (it.has("max")) it.optInt("max") else null,
                    hasModifier = it.optBoolean("hasModifier"),
                    modBase = it.optInt("modBase", 10),
                    modDivisor = it.optInt("modDivisor", 2),
                    group = it.optString("group")
                )
            },
            resources = objs("resources").map {
                UserResource(it.optString("key").ifBlank { newKey() }, it.optString("label"), it.optInt("defaultMax", 10))
            },
            skills = objs("skills").map {
                UserSkill(it.optString("name").ifBlank { it.optString("label") }, it.optString("attr").ifBlank { it.optString("attributeKey") })
            },
            usesLevels = o.optBoolean("usesLevels"),
            usesArmorClass = o.optBoolean("usesArmorClass"),
            usesSkills = o.optBoolean("usesSkills", true),
            usesAttacks = o.optBoolean("usesAttacks"),
            usesSpells = o.optBoolean("usesSpells"),
            usesInventory = o.optBoolean("usesInventory", true),
            usesTraits = o.optBoolean("usesTraits", true),
            traitBudget = traitBudget,
            strictTraitBudget = strictTrait,
            conceptLabel = o.optString("conceptLabel", "Conceito"),
            originLabel = o.optString("originLabel", "Origem"),
            testFormula = o.optString("testFormula").ifBlank { formulasObj?.optString("test").orEmpty() },
            initiativeFormula = o.optString("initiativeFormula").ifBlank { formulasObj?.optString("initiative").orEmpty() },
            attackFormula = o.optString("attackFormula").ifBlank { formulasObj?.optString("attack").orEmpty() },
            damageFormula = o.optString("damageFormula").ifBlank { formulasObj?.optString("damage").orEmpty() },
            dice = o.optJSONArray("dice").let { a ->
                if (a == null) ALL_DICE_SIDES else List(a.length()) { a.getInt(it) }
            },
            rollStyle = o.optString("rollStyle", ROLL_SUM).ifBlank { ROLL_SUM },
            poolSides = o.optInt("poolSides", 10),
            poolTarget = o.optInt("poolTarget", 6),
            creationSpec = spec
        )
    }
}

/** Sistemas selecionáveis: modelos de fábrica (D&D, Vampiro) + sistemas do usuário. */
fun systemOptions(prefs: SharedPreferences): List<SystemOption> {
    val builtIn = RuleSystemCatalog.systems
        .filter { it.kind != RuleSystemKind.CUSTOM && it.kind != RuleSystemKind.GENERIC }
        .map { SystemOption(it.id, it.name, true) }
    val user = UserSystemStore.load(prefs).map { SystemOption(it.id, it.name, false) }
    return builtIn + user
}

fun systemDisplayName(prefs: SharedPreferences, systemId: String): String =
    systemOptions(prefs).firstOrNull { it.id == systemId }?.name
        ?: RuleSystemCatalog.systems.firstOrNull { it.id == systemId }?.name
        ?: systemId
