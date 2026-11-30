package com.example.rpgsombrio.engine

import com.example.rpgsombrio.data.CharacterSheet

// ---------------------------------------------------------------------------------------------
// Entrada única (0.10.14). Kotlin puro, sem Android: a decisão de "entrar na mesa sozinho" roda nos testes.
//
// Quem entrou numa campanha já tem endereço e código da mesa guardados. Em vez de digitar de novo, o app entra na mesa sozinho
// quando (1) este aparelho não está em nenhuma mesa, (2) o jogador não saiu de propósito, (3) a campanha tem um personagem dele
// para levar e (4) o mestre está de fato com a mesa aberta (a consulta de 20 s respondeu). Sem a mesa aberta nada é tentado, então
// não há laço de tentativas gastando bateria.
// ---------------------------------------------------------------------------------------------

/** Para onde e com quem entrar na mesa. */
data class AutoJoinTarget(val address: String, val code: String, val sheet: CharacterSheet)

/**
 * Decide se este aparelho deve entrar na mesa sozinho e como.
 * @param mode "off", "host" ou "client": só entra quando não está em nenhuma mesa.
 * @param enabled false depois que o jogador saiu de propósito (ou foi recusado) e até ele entrar de novo à mão.
 * @param isMasterHere este aparelho é o mestre da campanha (então não entra como jogador).
 * @param lastSheetId o personagem que o jogador levou da última vez; sem ele, só entra sozinho se há um único personagem na campanha.
 */
fun planAutoJoin(
    mode: String, enabled: Boolean, isMasterHere: Boolean, address: String, code: String,
    sheets: List<CharacterSheet>, campaignId: String, lastSheetId: String
): AutoJoinTarget? {
    if (mode != "off" || !enabled || isMasterHere || campaignId.isBlank()) return null
    if (address.isBlank() || code.length != 4 || !code.all(Char::isDigit)) return null
    val own = sheets.filter { it.campaignId == campaignId }
    val sheet = own.firstOrNull { lastSheetId.isNotBlank() && it.id == lastSheetId } ?: own.singleOrNull() ?: return null
    return AutoJoinTarget(address.trim(), code, sheet)
}
