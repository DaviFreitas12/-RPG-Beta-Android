package com.example.rpgsombrio.data

import com.example.rpgsombrio.engine.RpgEngine
import com.example.rpgsombrio.engine.attributeBonus
import com.example.rpgsombrio.engine.attributeValue
import com.example.rpgsombrio.engine.attributeVariable
import com.example.rpgsombrio.engine.variableName

// Regras de criação de personagem (série 0.11.x — Etapas 1 a 5).
// Kotlin puro, sem Android, para poder ser testado na JVM.

/** Métodos de criação de atributos. O texto vai para o JSON da campanha; "" significa "padrão do sistema". */
object CreationMethod {
    const val POINT_BUY = "POINT_BUY"
    const val STANDARD_ARRAY = "STANDARD_ARRAY"
    const val ROLL = "ROLL"
    const val FREE = "FREE"

    val all = listOf(POINT_BUY, STANDARD_ARRAY, ROLL, FREE)

    fun label(method: String): String = when (method) {
        POINT_BUY -> "Compra de pontos"
        STANDARD_ARRAY -> "Array padrão"
        ROLL -> "Rolagem"
        else -> "Livre"
    }

    fun hint(method: String): String = when (method) {
        POINT_BUY -> "Cada jogador distribui um orçamento de pontos (único ou por grupo) entre os atributos."
        STANDARD_ARRAY -> "Valores fixos distribuídos um para cada atributo."
        ROLL -> "Os valores saem dos dados da mesa e são digitados na ficha."
        else -> "Sem limite: o jogador digita o que quiser."
    }

    /** Texto vindo do JSON: valor desconhecido ou vazio vira "" (usa o padrão do sistema). */
    fun normalize(raw: String?): String = all.firstOrNull { it == raw } ?: ""
}

/** Passos do assistente de criação (Etapa 4). */
object WizardStep {
    const val CONCEPT = "CONCEPT"
    const val ATTRIBUTES = "ATTRIBUTES"
    const val SKILLS = "SKILLS"
    const val TRAITS = "TRAITS"
    const val VITALS = "VITALS"
    const val GEAR = "GEAR"
    const val APPEARANCE = "APPEARANCE"
    const val REVIEW = "REVIEW"

    val all = listOf(CONCEPT, ATTRIBUTES, SKILLS, TRAITS, VITALS, GEAR, APPEARANCE, REVIEW)

    fun label(step: String): String = when (step) {
        CONCEPT -> "Conceito"
        ATTRIBUTES -> "Atributos"
        SKILLS -> "Perícias"
        TRAITS -> "Traços"
        VITALS -> "Vida"
        GEAR -> "Equipamento"
        APPEARANCE -> "Aparência"
        REVIEW -> "Revisão"
        else -> step
    }
}

/** Estado da criação na ficha. "" = ficha sem controle de criação (fichas antigas e sistemas livres): edição livre. */
object CreationState {
    const val NONE = ""
    const val DRAFT = "DRAFT"   // em criação: calculadora / assistente aberto
    const val DONE = "DONE"     // finalizada: atributos travados (nos sistemas com regra)

    fun normalize(raw: String?): String = when (raw) {
        DRAFT -> DRAFT
        DONE -> DONE
        else -> NONE
    }
}

/** Valor mínimo de um bônus de raça/antecedente (raças antigas tinham penalidades) e o máximo. */
const val BONUS_MIN = -2
const val BONUS_MAX = 6

/** Custos da compra de pontos do D&D 5e / 2024 (valores 8 a 15). */
val DND_POINT_COSTS: Map<Int, Int> = mapOf(8 to 0, 9 to 1, 10 to 2, 11 to 3, 12 to 4, 13 to 5, 14 to 7, 15 to 9)

/** Array padrão do D&D 5e / 2024. */
val DND_STANDARD_ARRAY: List<Int> = listOf(15, 14, 13, 12, 10, 8)

/**
 * Especificação declarativa de criação de um sistema (Etapa 1 — v0.11.0).
 * O sistema descreve as regras; o app executa sem testar o id do sistema.
 */
data class CreationSpec(
    val allowedMethods: List<String> = emptyList(),
    val defaultMethod: String = "",
    val budget: Int = 27,
    val minBase: Int = 8,
    val maxBase: Int = 15,
    val costs: Map<Int, Int> = emptyMap(),
    val costPerStep: Int = 1,
    val array: List<Int> = DND_STANDARD_ARRAY,
    val rollFormula: String = "4d6",
    val rollMin: Int = 3,
    val rollMax: Int = 18,
    val finalCap: Int? = 20,
    val groupBudgets: Map<String, Int> = emptyMap(),
    val skillCount: Int = 0,
    val traitBudget: Int = 0,
    val strictTraitBudget: Boolean = true,
    val initialHpFormula: String = "",
    val enabledSteps: List<String> = WizardStep.all
) {
    val isConfigured: Boolean
        get() = allowedMethods.any { it != CreationMethod.FREE } ||
            (defaultMethod.isNotBlank() && defaultMethod != CreationMethod.FREE) ||
            groupBudgets.isNotEmpty() ||
            skillCount > 0 ||
            initialHpFormula.isNotBlank()
}

/**
 * Regra de criação efetiva de uma ficha/campanha.
 */
data class CreationRule(
    val method: String,
    val budget: Int = 27,
    val minBase: Int = 8,
    val maxBase: Int = 15,
    val costs: Map<Int, Int> = DND_POINT_COSTS,
    val costPerStep: Int = 1,
    val array: List<Int> = DND_STANDARD_ARRAY,
    val rollFormula: String = "4d6",
    val rollMin: Int = 3,
    val rollMax: Int = 18,
    val finalCap: Int? = 20,
    val groupBudgets: Map<String, Int> = emptyMap(),
    val attributeGroups: Map<String, String> = emptyMap(),
    val skillCount: Int = 0,
    val traitBudget: Int = 0,
    val strictTraitBudget: Boolean = true,
    val initialHpFormula: String = "",
    val enabledSteps: List<String> = WizardStep.all
) {
    val isFree: Boolean get() = method == CreationMethod.FREE
    val usesGroupBudgets: Boolean get() = method == CreationMethod.POINT_BUY && groupBudgets.isNotEmpty()

    /** Faixa de valores base aceitos (nula no método livre). */
    val baseRange: IntRange?
        get() = when (method) {
            CreationMethod.POINT_BUY -> minBase..maxBase
            CreationMethod.STANDARD_ARRAY -> (array.minOrNull() ?: 0)..(array.maxOrNull() ?: 0)
            CreationMethod.ROLL -> rollMin..rollMax
            else -> null
        }

    /** Custo de um valor na compra de pontos; nulo se está fora da faixa. */
    fun costOf(value: Int): Int? {
        if (value !in minBase..maxBase) return null
        val useTable = costs.isNotEmpty() && minBase == 8 && maxBase == 15
        return if (useTable) costs[value] ?: ((value - minBase) * costPerStep)
        else (value - minBase) * costPerStep
    }

    /** Orçamento total: soma dos orçamentos por grupo quando ativos, ou [budget] único. */
    fun totalBudget(): Int = if (usesGroupBudgets) groupBudgets.values.sum() else budget
}

/** Regra livre: nada é limitado e a ficha não entra em "criação". */
val FREE_CREATION_RULE = CreationRule(method = CreationMethod.FREE, budget = 0, finalCap = null)

/**
 * Compra de pontos genérica com orçamento linear (único ou por grupo), para sistemas personalizados.
 */
fun linearPointBuyRule(
    budget: Int,
    minBase: Int,
    maxBase: Int,
    costPerStep: Int = 1,
    finalCap: Int? = null,
    groupBudgets: Map<String, Int> = emptyMap(),
    attributeGroups: Map<String, String> = emptyMap(),
    skillCount: Int = 0,
    traitBudget: Int = 0,
    strictTraitBudget: Boolean = true,
    initialHpFormula: String = ""
) = CreationRule(
    method = CreationMethod.POINT_BUY,
    budget = budget,
    minBase = minBase,
    maxBase = maxBase,
    costs = emptyMap(),
    costPerStep = costPerStep,
    finalCap = finalCap,
    groupBudgets = groupBudgets,
    attributeGroups = attributeGroups,
    skillCount = skillCount,
    traitBudget = traitBudget,
    strictTraitBudget = strictTraitBudget,
    initialHpFormula = initialHpFormula
)

private fun dndDefaultSpec(): CreationSpec = CreationSpec(
    allowedMethods = CreationMethod.all,
    defaultMethod = CreationMethod.POINT_BUY,
    budget = 27,
    minBase = 8,
    maxBase = 15,
    costs = DND_POINT_COSTS,
    costPerStep = 1,
    array = DND_STANDARD_ARRAY,
    rollFormula = "4d6",
    rollMin = 3,
    rollMax = 18,
    finalCap = 20,
    initialHpFormula = "DADO_VIDA + CON"
)

private fun defaultSpecForSystemId(systemId: String): CreationSpec =
    if (systemId == "dnd5e" || systemId == "dnd2024") dndDefaultSpec() else CreationSpec(defaultMethod = CreationMethod.FREE)

/** Métodos que o perfil de sistema suporta. */
fun availableCreationMethods(profile: SystemProfile): List<String> {
    val spec = profile.creationSpec
    if (spec.allowedMethods.isNotEmpty()) return spec.allowedMethods.distinct()
    if (spec.defaultMethod.isNotBlank() && spec.defaultMethod != CreationMethod.FREE) {
        return listOf(spec.defaultMethod, CreationMethod.FREE).distinct()
    }
    if (spec.isConfigured) return CreationMethod.all
    return listOf(CreationMethod.FREE)
}

/** Compatibilidade por id quando não há [SystemProfile] carregado. */
fun availableCreationMethods(systemId: String): List<String> {
    val spec = defaultSpecForSystemId(systemId)
    return if (spec.allowedMethods.isNotEmpty()) spec.allowedMethods else listOf(CreationMethod.FREE)
}

/** Método padrão do perfil de sistema. */
fun defaultCreationMethod(profile: SystemProfile): String {
    val spec = profile.creationSpec
    val available = availableCreationMethods(profile)
    if (spec.defaultMethod in available) return spec.defaultMethod
    return available.firstOrNull() ?: CreationMethod.FREE
}

/** Compatibilidade por id quando não há [SystemProfile] carregado. */
fun defaultCreationMethod(systemId: String): String =
    defaultSpecForSystemId(systemId).defaultMethod.ifBlank { CreationMethod.FREE }

/** Método efetivo: o escolhido pelo mestre na campanha, se o sistema o suporta; senão o padrão do sistema. */
fun effectiveCreationMethod(profile: SystemProfile, chosen: String): String =
    chosen.takeIf { it in availableCreationMethods(profile) } ?: defaultCreationMethod(profile)

fun effectiveCreationMethod(systemId: String, chosen: String): String =
    chosen.takeIf { it in availableCreationMethods(systemId) } ?: defaultCreationMethod(systemId)

/** Constrói a [CreationRule] a partir de um [SystemProfile] e eventuais ajustes da campanha (Etapas 1 e 5). */
fun creationRuleFor(
    profile: SystemProfile,
    chosenMethod: String = "",
    budgetOverride: Int? = null,
    traitBudgetOverride: Int? = null
): CreationRule {
    val spec = profile.creationSpec
    val method = effectiveCreationMethod(profile, chosenMethod)
    val effectiveTraitBudget = traitBudgetOverride ?: spec.traitBudget.takeIf { it > 0 } ?: profile.traitBudget
    if (method == CreationMethod.FREE) {
        return FREE_CREATION_RULE.copy(
            skillCount = spec.skillCount,
            traitBudget = effectiveTraitBudget,
            strictTraitBudget = spec.strictTraitBudget && profile.strictTraitBudget,
            initialHpFormula = spec.initialHpFormula,
            enabledSteps = spec.enabledSteps.ifEmpty { WizardStep.all }
        )
    }
    val attrGroups = profile.attributes.associate { it.key to it.group.trim().ifBlank { "Geral" } }
    return CreationRule(
        method = method,
        budget = (budgetOverride ?: spec.budget).coerceAtLeast(0),
        minBase = spec.minBase,
        maxBase = spec.maxBase,
        costs = spec.costs,
        costPerStep = spec.costPerStep.coerceAtLeast(1),
        array = spec.array.ifEmpty { DND_STANDARD_ARRAY },
        rollFormula = spec.rollFormula.ifBlank { "4d6" },
        rollMin = spec.rollMin,
        rollMax = spec.rollMax,
        finalCap = spec.finalCap,
        groupBudgets = spec.groupBudgets,
        attributeGroups = attrGroups,
        skillCount = spec.skillCount,
        traitBudget = effectiveTraitBudget,
        strictTraitBudget = spec.strictTraitBudget && profile.strictTraitBudget,
        initialHpFormula = spec.initialHpFormula,
        enabledSteps = spec.enabledSteps.ifEmpty { WizardStep.all }
    )
}

/** Compatibilidade por id de sistema (para testes e chamadas legadas). */
fun creationRuleFor(systemId: String, chosenMethod: String = ""): CreationRule {
    val spec = defaultSpecForSystemId(systemId)
    val method = effectiveCreationMethod(systemId, chosenMethod)
    if (method == CreationMethod.FREE) return FREE_CREATION_RULE
    return CreationRule(
        method = method,
        budget = spec.budget,
        minBase = spec.minBase,
        maxBase = spec.maxBase,
        costs = spec.costs,
        costPerStep = spec.costPerStep,
        array = spec.array,
        rollFormula = spec.rollFormula,
        rollMin = spec.rollMin,
        rollMax = spec.rollMax,
        finalCap = spec.finalCap,
        initialHpFormula = spec.initialHpFormula
    )
}

/** Resultado da conferência da criação (inclui detalhamento por grupo quando aplicável). */
data class CreationCheck(
    val valid: Boolean,
    val spent: Int,
    val budget: Int,
    val problems: List<String>,
    val spentByGroup: Map<String, Int> = emptyMap(),
    val budgetByGroup: Map<String, Int> = emptyMap()
) {
    val remaining: Int get() = budget - spent
    fun remainingForGroup(group: String): Int = (budgetByGroup[group] ?: 0) - (spentByGroup[group] ?: 0)
}

/** Pontos gastos na compra de pontos (valores fora da faixa não contam; a conferência os acusa). */
fun pointsSpent(rule: CreationRule, base: Map<String, Int>, keys: List<String>): Int =
    keys.sumOf { key -> rule.costOf(base[key] ?: rule.minBase) ?: 0 }

/** Pontos gastos agrupados por categoria de atributo. */
fun pointsSpentByGroup(rule: CreationRule, base: Map<String, Int>, keys: List<String>): Map<String, Int> {
    if (!rule.usesGroupBudgets) return emptyMap()
    val totals = LinkedHashMap<String, Int>()
    rule.groupBudgets.keys.forEach { totals[it] = 0 }
    keys.forEach { key ->
        val group = rule.attributeGroups[key].orEmpty()
        if (group.isNotBlank()) {
            val cost = rule.costOf(base[key] ?: rule.minBase) ?: 0
            totals[group] = (totals[group] ?: 0) + cost
        }
    }
    return totals
}

/** Confere se os valores base respeitam a regra. [labels] (chave -> sigla) só melhora as mensagens. */
fun checkCreation(
    rule: CreationRule, base: Map<String, Int>, keys: List<String>, labels: Map<String, String> = emptyMap()
): CreationCheck {
    fun name(key: String) = labels[key] ?: key
    if (rule.isFree) return CreationCheck(true, 0, 0, emptyList())
    val problems = mutableListOf<String>()
    when (rule.method) {
        CreationMethod.POINT_BUY -> {
            keys.forEach { key ->
                val v = base[key] ?: rule.minBase
                if (rule.costOf(v) == null) problems += "${name(key)}: $v fora de ${rule.minBase} a ${rule.maxBase}."
            }
            if (rule.usesGroupBudgets) {
                val spentGroups = pointsSpentByGroup(rule, base, keys)
                rule.groupBudgets.forEach { (group, groupMax) ->
                    val groupSpent = spentGroups[group] ?: 0
                    if (groupSpent > groupMax) {
                        problems += "Grupo $group: $groupSpent de $groupMax pontos."
                    }
                }
                val totalSpent = pointsSpent(rule, base, keys)
                val totalBudget = rule.totalBudget()
                return CreationCheck(
                    valid = problems.isEmpty(),
                    spent = totalSpent,
                    budget = totalBudget,
                    problems = problems,
                    spentByGroup = spentGroups,
                    budgetByGroup = rule.groupBudgets
                )
            } else {
                val spent = pointsSpent(rule, base, keys)
                if (spent > rule.budget) problems += "Pontos gastos: $spent de ${rule.budget}."
                return CreationCheck(problems.isEmpty(), spent, rule.budget, problems)
            }
        }
        CreationMethod.STANDARD_ARRAY -> {
            val pool = rule.array.toMutableList()
            keys.forEach { key ->
                val v = base[key]
                if (v == null || !pool.remove(v)) problems += "${name(key)}: ${v ?: "sem valor"} não está disponível no array (${rule.array.joinToString(", ")})."
            }
        }
        CreationMethod.ROLL -> keys.forEach { key ->
            val v = base[key] ?: rule.rollMin - 1
            if (v !in rule.rollMin..rule.rollMax) problems += "${name(key)}: $v fora de ${rule.rollMin} a ${rule.rollMax}."
        }
    }
    return CreationCheck(problems.isEmpty(), 0, 0, problems)
}

/** Confere limite de perícias proficientes na criação (0 = sem limite). */
fun checkCreationSkills(rule: CreationRule, proficientCount: Int): String? =
    if (rule.skillCount > 0 && proficientCount > rule.skillCount) {
        "Perícias proficientes: $proficientCount de ${rule.skillCount} permitidas."
    } else null

/**
 * Calcula os PV iniciais a partir da fórmula do sistema (ex.: "DADO_VIDA + CON" ou "8 + CON").
 * Retorna null se não houver fórmula configurada ou se ela não puder ser avaliada.
 */
fun calculateInitialHp(
    sheet: CharacterSheet,
    profile: SystemProfile,
    formula: String,
    engine: RpgEngine = RpgEngine()
): Int? {
    val expr = formula.trim()
    if (expr.isEmpty()) return null
    val vars = LinkedHashMap<String, Int>()
    val hitDie = sheet.hitDie.takeIf { it > 0 } ?: 8
    vars["DADO_VIDA"] = hitDie
    vars["NIVEL"] = sheet.level.coerceAtLeast(1)
    profile.attributes.forEach { attr ->
        val raw = attributeValue(sheet.attributes, attr)
        val bonus = attributeBonus(attr, raw)
        val abbr = attributeVariable(attr)
        val lbl = variableName(attr.label)
        if (abbr.isNotEmpty()) {
            vars.putIfAbsent(abbr, bonus)
            vars.putIfAbsent("${abbr}_VAL", raw)
        }
        if (lbl.isNotEmpty()) vars.putIfAbsent(lbl, bonus)
    }
    return runCatching { engine.roll(expr, vars).total.coerceAtLeast(1) }.getOrNull()
}

/** Valor final de um atributo: base + bônus de raça/antecedente, com o teto da regra. */
fun finalScore(rule: CreationRule, base: Int, bonus: Int): Int {
    val total = base + bonus
    val capped = rule.finalCap?.let { minOf(total, it) } ?: total
    return capped.coerceAtLeast(1)
}

/** Valores iniciais de uma criação nova: todo mundo no mínimo (compra), na ordem do array, ou 10 (rolagem). */
fun initialBaseScores(rule: CreationRule, keys: List<String>): Map<String, Int> = when (rule.method) {
    CreationMethod.POINT_BUY -> keys.associateWith { rule.minBase }
    CreationMethod.STANDARD_ARRAY -> keys.withIndex().associate { (i, key) -> key to (rule.array.getOrNull(i) ?: rule.array.last()) }
    CreationMethod.ROLL -> keys.associateWith { 10.coerceIn(rule.rollMin, rule.rollMax) }
    else -> emptyMap()
}

/** Recalcula `attributes` (valor final) a partir de base e bônus para as chaves do sistema. */
fun applyCreationScores(sheet: CharacterSheet, rule: CreationRule, keys: List<String>): CharacterSheet {
    val improvements = attributeImprovements(sheet)
    val finals = keys.associateWith { key ->
        val base = sheet.baseAttributes[key] ?: sheet.attributes[key] ?: rule.minBase
        finalScore(rule, base, (sheet.attributeBonuses[key] ?: 0) + (improvements[key] ?: 0))
    }
    return sheet.copy(attributes = sheet.attributes + finals)
}

/** Abre a criação (calculadora / assistente) numa ficha nova. No método livre não faz nada. */
fun startCreation(sheet: CharacterSheet, rule: CreationRule, keys: List<String>): CharacterSheet {
    if (rule.isFree) return sheet
    return applyCreationScores(
        sheet.copy(
            creation = CreationState.DRAFT,
            wizardStep = 0,
            baseAttributes = initialBaseScores(rule, keys),
            attributeBonuses = emptyMap()
        ),
        rule, keys
    )
}

/** A ficha está com a calculadora / assistente aberta? */
fun inCreation(sheet: CharacterSheet, rule: CreationRule): Boolean = sheet.creation == CreationState.DRAFT && !rule.isFree

/** Os atributos estão travados? Ficha finalizada em sistema com regra. Se a regra virar "livre", destrava. */
fun attributesLocked(sheet: CharacterSheet, rule: CreationRule): Boolean = sheet.creation == CreationState.DONE && !rule.isFree

/** Digitar um valor base (array e rolagem). Só limita o teto bruto; a faixa é conferida na hora de finalizar. */
fun setBaseScore(sheet: CharacterSheet, rule: CreationRule, keys: List<String>, key: String, value: Int): CharacterSheet {
    if (!inCreation(sheet, rule) || key !in keys) return sheet
    return applyCreationScores(sheet.copy(baseAttributes = sheet.baseAttributes + (key to value.coerceIn(0, 99))), rule, keys)
}

/** Dá para subir/descer um passo na compra de pontos sem sair da faixa nem estourar o orçamento (único ou do grupo)? */
fun canStepBase(sheet: CharacterSheet, rule: CreationRule, keys: List<String>, key: String, delta: Int): Boolean {
    if (!inCreation(sheet, rule) || rule.method != CreationMethod.POINT_BUY || key !in keys) return false
    val current = sheet.baseAttributes[key] ?: rule.minBase
    val next = current + delta
    val nextCost = rule.costOf(next) ?: return false
    val currentCost = rule.costOf(current) ?: 0
    if (rule.usesGroupBudgets) {
        val group = rule.attributeGroups[key].orEmpty()
        val groupBudget = rule.groupBudgets[group] ?: return false
        val groupKeys = keys.filter { rule.attributeGroups[it] == group }
        val groupSpent = pointsSpent(rule, sheet.baseAttributes, groupKeys)
        return groupSpent - currentCost + nextCost <= groupBudget
    }
    val spent = pointsSpent(rule, sheet.baseAttributes, keys)
    return spent - currentCost + nextCost <= rule.budget
}

/** Um passo na compra de pontos (+1 ou -1). Sem efeito quando não dá ([canStepBase]). */
fun stepBaseScore(sheet: CharacterSheet, rule: CreationRule, keys: List<String>, key: String, delta: Int): CharacterSheet {
    if (!canStepBase(sheet, rule, keys, key, delta)) return sheet
    val current = sheet.baseAttributes[key] ?: rule.minBase
    return applyCreationScores(sheet.copy(baseAttributes = sheet.baseAttributes + (key to current + delta)), rule, keys)
}

/** Define o bônus de raça/antecedente de um atributo (aplicado depois da compra, com o teto final). */
fun setAttributeBonus(sheet: CharacterSheet, rule: CreationRule, keys: List<String>, key: String, value: Int): CharacterSheet {
    if (!inCreation(sheet, rule) || key !in keys) return sheet
    val bonus = value.coerceIn(BONUS_MIN, BONUS_MAX)
    return applyCreationScores(sheet.copy(attributeBonuses = sheet.attributeBonuses + (key to bonus)), rule, keys)
}

/** Finaliza a criação: trava os atributos. Devolve nulo se a regra não está cumprida. */
fun finalizeCreation(
    sheet: CharacterSheet, rule: CreationRule, keys: List<String>, labels: Map<String, String> = emptyMap()
): CharacterSheet? {
    if (!inCreation(sheet, rule)) return null
    if (!checkCreation(rule, sheet.baseAttributes, keys, labels).valid) return null
    return applyCreationScores(sheet, rule, keys).copy(creation = CreationState.DONE)
}

/**
 * Reabre a criação de uma ficha finalizada, mantendo base e bônus. Se a ficha não tem base guardada, recomeça a
 * criação do zero. Sem efeito em ficha que não está finalizada ou em sistema livre.
 */
fun reopenCreation(sheet: CharacterSheet, rule: CreationRule, keys: List<String>): CharacterSheet {
    if (rule.isFree || sheet.creation != CreationState.DONE) return sheet
    if (keys.any { it !in sheet.baseAttributes }) return startCreation(sheet, rule, keys)
    return sheet.copy(creation = CreationState.DRAFT)
}

/**
 * Só o mestre da campanha (ou o dono de uma ficha solta, que não tem mestre) reabre a criação de uma ficha finalizada.
 */
fun canReopenCreation(campaign: Campaign?, userId: String): Boolean = campaign == null || isCampaignMaster(campaign, userId)
