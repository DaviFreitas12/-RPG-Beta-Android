package com.example.rpgsombrio.engine

import com.example.rpgsombrio.data.CharacterSheet
import java.net.URLDecoder
import java.net.URLEncoder

// ---------------------------------------------------------------------------------------------
// A vida volta certa depois da luta (0.10.13). Kotlin puro, sem Android: tudo aqui roda nos testes.
//
// O "estado ao vivo" de um personagem é o que a luta mexe: PV atuais, PV temporários, salvaguardas contra a morte e condições.
// Regra de quem manda:
//   • DURANTE a luta (o personagem está na lista de combate do mestre), vale o do mestre. Uma ficha antiga do jogador que chega
//     (ele mexeu em outra coisa) não devolve a vida cheia nem tira a condição que o mestre pôs.
//   • FORA da luta, vale o que o jogador mandou (cura, descanso), como sempre foi.
//   • O jogador recebe o estado do mestre na consulta de 20 s, mas só o aplica se não tem alteração dele ainda não enviada
//     (para não apagar uma cura que ele acabou de fazer).
// ---------------------------------------------------------------------------------------------

/** PV atuais (nulo se o sistema ou a ficha não têm o recurso de vida), PV temporários, salvaguardas e condições. */
data class LiveState(val hp: Int?, val tempHp: Int, val deathSuccesses: Int, val deathFailures: Int, val conditions: List<String>)

/** O estado ao vivo da ficha. [hpKey] é a chave do recurso de vida do sistema (nulo = sem recurso). */
fun liveStateOf(sheet: CharacterSheet, hpKey: String?): LiveState = LiveState(
    hp = hpKey?.let { sheet.resources[it] }?.takeIf { it.max > 0 }?.current,
    tempHp = sheet.tempHp, deathSuccesses = sheet.deathSuccesses, deathFailures = sheet.deathFailures, conditions = sheet.conditions
)

/** A ficha com o estado ao vivo trocado por [live], sem mexer em mais nada (o máximo de PV da ficha é mantido). */
fun withLiveState(sheet: CharacterSheet, live: LiveState, hpKey: String?): CharacterSheet {
    var resources = sheet.resources
    val resource = hpKey?.let { sheet.resources[it] }
    if (hpKey != null && resource != null && resource.max > 0 && live.hp != null) {
        resources = resources + (hpKey to resource.copy(current = live.hp.coerceIn(0, resource.max)))
    }
    return sheet.copy(
        resources = resources, tempHp = live.tempHp, deathSuccesses = live.deathSuccesses,
        deathFailures = live.deathFailures, conditions = live.conditions
    )
}

/**
 * No aparelho do mestre: a ficha que chegou ([incoming]) com a decisão de quem manda na vida. Na luta, o estado ao vivo é o da
 * cópia do mestre ([old]); fora dela, o do jogador. Ficha nova (sem cópia) fica como veio.
 */
fun resolveLive(old: CharacterSheet?, incoming: CharacterSheet, inCombat: Boolean, hpKey: String?): CharacterSheet =
    if (old != null && inCombat) withLiveState(incoming, liveStateOf(old, hpKey), hpKey) else incoming

/** No aparelho do jogador: aplica o estado do mestre, mas só se a ficha não tem alteração ainda não enviada ([clean]). */
fun adoptMasterLive(sheet: CharacterSheet, live: LiveState, hpKey: String?, clean: Boolean): CharacterSheet =
    if (clean) withLiveState(sheet, live, hpKey) else sheet

// --- na rede ---------------------------------------------------------------------------------

private fun lsEnc(s: String) = URLEncoder.encode(s, "UTF-8")
private fun lsDec(s: String) = URLDecoder.decode(s, "UTF-8")

/** Linha da resposta do mestre: `LS|ficha|PV|PVtemp|sucessos|falhas|condições` (PV vazio = sem recurso; condições separadas por `,`). */
fun liveLine(sheetId: String, live: LiveState): String = listOf(
    "LS", lsEnc(sheetId), live.hp?.toString().orEmpty(), live.tempHp.toString(), live.deathSuccesses.toString(),
    live.deathFailures.toString(), live.conditions.joinToString(",") { lsEnc(it) }
).joinToString("|")

/** Lê as partes de uma linha `LS|...` (já separadas por `|`); nulo se estiver malformada. */
fun parseLiveLine(p: List<String>): Pair<String, LiveState>? {
    if (p.size != 7) return null
    return try {
        val id = lsDec(p[1])
        if (id.isBlank()) return null
        val hp = if (p[2].isEmpty()) null else p[2].toIntOrNull() ?: return null
        val temp = p[3].toIntOrNull() ?: return null
        val successes = p[4].toIntOrNull() ?: return null
        val failures = p[5].toIntOrNull() ?: return null
        val conditions = if (p[6].isEmpty()) emptyList() else p[6].split(',').map { lsDec(it) }.filter { it.isNotBlank() }
        id to LiveState(hp, temp.coerceAtLeast(0), successes.coerceIn(0, 3), failures.coerceIn(0, 3), conditions)
    } catch (_: IllegalArgumentException) {
        null
    }
}
