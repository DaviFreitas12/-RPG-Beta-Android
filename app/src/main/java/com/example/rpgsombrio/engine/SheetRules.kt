package com.example.rpgsombrio.engine

import com.example.rpgsombrio.data.CharacterSheet
import com.example.rpgsombrio.data.CreationMethod
import com.example.rpgsombrio.data.CreationState
import com.example.rpgsombrio.data.applyCreationScores
import com.example.rpgsombrio.data.asiPointsAt
import com.example.rpgsombrio.data.checkCreation
import com.example.rpgsombrio.data.conModifier
import com.example.rpgsombrio.data.creationRuleFor
import com.example.rpgsombrio.data.levelRulesFor
import com.example.rpgsombrio.data.pointsSpent
import com.example.rpgsombrio.data.proficiencyForLevel

// ---------------------------------------------------------------------------------------------
// Conferência das regras no aparelho do mestre (0.10.11). Kotlin puro, sem Android: tudo aqui roda nos testes.
//
// As travas de criação e de nível existem na tela do jogador, mas quem mexe no arquivo da ficha as ignora. Quando uma ficha chega,
// o mestre confere de novo ([ruleWarnings]) e os avisos entram no relatório do pedido ("Atenção: Gasta 29 pontos (limite 27)").
// Os avisos NÃO bloqueiam nada: o mestre continua decidindo, só já vê o alerta. Só se confere o que mudou em relação à cópia do
// mestre, para não repetir o mesmo aviso a cada pedido.
// ---------------------------------------------------------------------------------------------

/** Prefixo de toda linha de aviso; a tela usa para destacá-las. */
const val WARNING_PREFIX = "Atenção: "

fun isWarningLine(line: String) = line.startsWith(WARNING_PREFIX)

/**
 * Avisos de regra para a ficha [sheet] que chegou ao mestre. [old] é a cópia do mestre (nulo = ficha nova).
 * [creationMethod] é o método de criação da campanha ("" = padrão do sistema). [attributeLabel] só melhora as mensagens
 * ("strength" vira "Força"). Sistemas sem regra pronta (tudo que não é D&D) não geram aviso.
 */
fun ruleWarnings(
    old: CharacterSheet?, sheet: CharacterSheet, creationMethod: String = "", attributeLabel: (String) -> String = { it }
): List<String> {
    val levelRules = levelRulesFor(sheet.systemId) ?: return emptyList()
    val out = mutableListOf<String>()
    fun warn(text: String) { out += WARNING_PREFIX + text }
    val keys = levelRules.attributeKeys
    val labels = keys.associateWith(attributeLabel)

    // --- ficha nova: nível e histórico são do mestre ---
    if (old == null) {
        if (sheet.level > 1) warn("ficha nova já no nível ${sheet.level} (o nível é dado pelo mestre)")
        if (sheet.levelHistory.isNotEmpty()) warn("ficha nova já traz histórico de nível")
        if (sheet.asiGrants.isNotEmpty()) warn("ficha nova já traz concessões de atributo do mestre")
    }

    // --- atributos: teto e criação ---
    val attributesTouched = old == null || old.attributes != sheet.attributes || old.baseAttributes != sheet.baseAttributes ||
        old.attributeBonuses != sheet.attributeBonuses || old.creation != sheet.creation
    if (attributesTouched) {
        keys.forEach { key ->
            val v = sheet.attributes[key] ?: return@forEach
            if (v > levelRules.attributeCap && (old == null || old.attributes[key] != v)) {
                warn("${labels.getValue(key)}: $v (teto ${levelRules.attributeCap})")
            }
        }
        val rule = creationRuleFor(sheet.systemId, creationMethod)
        if (rule.isFree) {
            // Método livre: nada a conferir.
        } else if (old == null && sheet.creation == CreationState.NONE) {
            warn("ficha nova sem a calculadora de criação: os atributos não foram conferidos")
        } else if (sheet.creation != CreationState.NONE) {
            val check = checkCreation(rule, sheet.baseAttributes, keys, labels)
            if (rule.method == CreationMethod.POINT_BUY && check.spent > check.budget) {
                warn("Gasta ${check.spent} pontos (limite ${check.budget})")
            }
            check.problems.filterNot { it.startsWith("Pontos gastos") }.forEach { warn(it.trimEnd('.')) }
            // O valor final precisa ser base + bônus + aumentos de nível e do mestre (com o teto).
            val expected = applyCreationScores(sheet, rule, keys).attributes
            keys.forEach { key ->
                val v = sheet.attributes[key] ?: return@forEach
                val e = expected[key] ?: return@forEach
                if (v != e && v <= levelRules.attributeCap) warn("${labels.getValue(key)}: $v não bate com a criação (esperado $e)")
            }
        }
    }

    // --- nível, histórico e proficiência ---
    if (sheet.level > levelRules.maxLevel) warn("nível ${sheet.level} (máximo ${levelRules.maxLevel})")
    if (old == null || old.level != sheet.level || old.proficiencyBonus != sheet.proficiencyBonus) {
        val expected = proficiencyForLevel(sheet.level)
        if (sheet.proficiencyBonus != expected) warn("bônus de proficiência +${sheet.proficiencyBonus} (esperado +$expected no nível ${sheet.level})")
    }
    val oldEntries = old?.levelHistory.orEmpty()
    if (sheet.levelHistory != oldEntries) {
        val history = sheet.levelHistory
        if (history.any { it.level > sheet.level }) warn("o histórico de nível vai além do nível ${sheet.level}")
        if (history.zipWithNext().any { (a, b) -> b.level <= a.level }) warn("o histórico de nível tem níveis repetidos ou fora de ordem")
        if (history.dropLast(1).any { !it.done }) warn("o histórico tem level up sem concluir no meio da lista")
        val hitDie = sheet.hitDie.takeIf { it > 0 } ?: levelRules.hitDice.max()
        history.filter { it !in oldEntries }.forEach { e ->
            val granted = asiPointsAt(levelRules, e.level)
            if (e.asiGranted != granted) warn("nível ${e.level} concede $granted pontos de atributo, mas o histórico diz ${e.asiGranted}")
            val applied = e.asiApplied.values.sum()
            if (applied > e.asiGranted) warn("nível ${e.level}: ${applied} pontos de atributo gastos, só ${e.asiGranted} concedidos")
            if (e.asiApplied.values.any { it < 0 }) warn("nível ${e.level}: pontos de atributo negativos")
            if (e.done) {
                val maxHp = hitDie + conModifier(sheet, levelRules)
                if (e.hpGained > maxHp) warn("nível ${e.level}: ganhou ${e.hpGained} PV (máximo possível $maxHp)")
            }
        }
    }

    // --- concessões de atributo do mestre ---
    sheet.asiGrants.forEach { g ->
        val spent = g.applied.values.sum()
        if (spent > g.points && g !in old?.asiGrants.orEmpty()) warn("concessão do mestre: ${spent} pontos distribuídos, só ${g.points} concedidos")
    }
    return out
}

/** Junta avisos e mudanças num relatório só. Avisos vêm primeiro; numa ficha nova, depois da linha "Ficha nova". */
fun withWarnings(changes: List<String>, warnings: List<String>): List<String> = when {
    warnings.isEmpty() -> changes
    changes.firstOrNull()?.startsWith("Ficha nova") == true -> listOf(changes.first()) + warnings + changes.drop(1)
    else -> warnings + changes
}
