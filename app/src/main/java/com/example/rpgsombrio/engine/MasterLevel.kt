package com.example.rpgsombrio.engine

import com.example.rpgsombrio.data.CharacterSheet
import com.example.rpgsombrio.data.LevelEntry
import com.example.rpgsombrio.data.levelRulesFor
import com.example.rpgsombrio.data.removeLevel
import java.net.URLDecoder
import java.net.URLEncoder

// ---------------------------------------------------------------------------------------------
// O nível que o mestre dá chega ao jogador (0.10.10). Kotlin puro, sem Android: tudo aqui roda nos testes.
//
// O nível, o histórico de nível e o bônus de proficiência são do MESTRE (o jogador só conclui o assistente de level up, e
// quem decide o resultado é o pedido de aprovação). Por isso a ficha é "alinhada" ao que o mestre tem ([alignToMaster]) nos
// dois lados da conversa:
//   • no aparelho do jogador, quando o mestre responde à consulta (linha `LV|...`): o jogador recebe o nível novo e o
//     assistente de level up abre;
//   • no aparelho do mestre, ao receber ou aprovar uma ficha: uma ficha que ficou para trás (o jogador mexeu na ficha antes
//     de receber o nível novo) não vira um pedido "Nível 4 → 3" nem desfaz o nível do mestre ao ser aprovada.
// ---------------------------------------------------------------------------------------------

/** O nível de uma ficha do ponto de vista do mestre. */
data class MasterLevel(val level: Int, val proficiencyBonus: Int, val history: List<LevelEntry>) {
    companion object {
        fun of(sheet: CharacterSheet) = MasterLevel(sheet.level, sheet.proficiencyBonus, sheet.levelHistory)
    }
}

/**
 * Leva o nível de [sheet] ao do mestre, sem tocar no resto da ficha.
 * - Mestre acima: o nível e a proficiência sobem, e entram as entradas novas do histórico (level ups ainda não concluídos,
 *   para o assistente abrir). Se alguma dessas entradas já vier concluída, não há como refazer a vida e os atributos aqui:
 *   a ficha fica como está.
 * - Mestre abaixo (removeu nível): cada nível a mais é desfeito com [removeLevel] na própria ficha, que devolve exatamente o
 *   que aquele nível concedeu (vida e pontos de atributo, mesmo já gastos).
 * - Mesmo nível: nada muda (o histórico do jogador pode ter o level up concluído, que o mestre ainda vai aprovar).
 * Sistemas sem regra de nível (livres) não são alinhados.
 */
fun alignToMaster(sheet: CharacterSheet, master: MasterLevel): CharacterSheet {
    val rules = levelRulesFor(sheet.systemId) ?: return sheet
    val target = master.level.coerceIn(1, rules.maxLevel)
    if (target == sheet.level) return sheet
    if (target < sheet.level) {
        var next = sheet
        while (next.level > target) next = removeLevel(next, rules) ?: break
        return next.copy(proficiencyBonus = master.proficiencyBonus)
    }
    val missing = master.history.filter { it.level in (sheet.level + 1)..target }
    if (missing.any { it.done }) return sheet
    val known = sheet.levelHistory.map { it.level }.toSet()
    return sheet.copy(
        level = target,
        proficiencyBonus = master.proficiencyBonus,
        levelHistory = sheet.levelHistory + missing.filter { it.level !in known }.sortedBy { it.level }
    )
}

// --- na rede ---------------------------------------------------------------------------------

private fun lvEnc(s: String) = URLEncoder.encode(s, "UTF-8")
private fun lvDec(s: String) = URLDecoder.decode(s, "UTF-8")

/** Histórico de nível em texto: uma entrada por `;`, campos separados por `,` e todos codificados. */
fun encodeLevelHistory(list: List<LevelEntry>): String = list.joinToString(";") { e ->
    val applied = e.asiApplied.entries.joinToString("&") { "${lvEnc(it.key)}=${it.value}" }
    listOf(e.level.toString(), e.hpGained.toString(), e.asiGranted.toString(), if (e.done) "1" else "0", e.note, applied)
        .joinToString(",") { lvEnc(it) }
}

fun decodeLevelHistory(text: String): List<LevelEntry> {
    if (text.isBlank()) return emptyList()
    return text.split(';').mapNotNull { item ->
        try {
            val f = item.split(',')
            if (f.size != 6) return@mapNotNull null
            val v = f.map { lvDec(it) }
            val level = v[0].toIntOrNull() ?: return@mapNotNull null
            val applied = if (v[5].isEmpty()) emptyMap() else v[5].split('&').mapNotNull { pair ->
                val key = lvDec(pair.substringBefore('='))
                val n = pair.substringAfter('=', "").toIntOrNull()
                if (key.isBlank() || n == null) null else key to n
            }.toMap()
            LevelEntry(level, v[1].toIntOrNull() ?: 0, v[2].toIntOrNull() ?: 0, applied, v[3] == "1", v[4])
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}

/** Linha da resposta do mestre: `LV|ficha|nível|proficiência|histórico`. */
fun levelLine(sheet: CharacterSheet): String =
    listOf("LV", lvEnc(sheet.id), sheet.level.toString(), sheet.proficiencyBonus.toString(), lvEnc(encodeLevelHistory(sheet.levelHistory))).joinToString("|")

/** Lê as partes de uma linha `LV|...` (já separadas por `|`); nulo se estiver malformada. */
fun parseLevelLine(p: List<String>): Pair<String, MasterLevel>? {
    if (p.size != 5) return null
    return try {
        val id = lvDec(p[1])
        val level = p[2].toIntOrNull() ?: return null
        val prof = p[3].toIntOrNull() ?: return null
        if (id.isBlank()) null else id to MasterLevel(level, prof, decodeLevelHistory(lvDec(p[4])))
    } catch (_: IllegalArgumentException) {
        null
    }
}
