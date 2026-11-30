package com.example.rpgsombrio.engine

import java.net.URLDecoder
import java.net.URLEncoder
import java.util.UUID

/**
 * Senhas pessoais dos jogadores da mesa (0.10.8). Kotlin puro, sem Android.
 *
 * Na primeira vez que um jogador entra, o mestre gera uma senha para o id dele e a devolve no `WELCOME`; o app do
 * jogador a guarda e a manda em todo `HELLO` seguinte. Quem aparecer com o mesmo id sem a senha certa é recusado,
 * então ninguém consegue se passar por outro jogador (nem assumir um monstro). Se o jogador perder a senha (celular
 * novo, dados do app apagados), o mestre usa [release] ("Liberar de novo") e o próximo a entrar com aquele id ganha
 * uma senha nova.
 *
 * [onChange] é chamado a cada alteração, para o app gravar a lista; pode vir de qualquer thread.
 */
class PlayerTokens(
    initial: List<Entry> = emptyList(),
    private val onChange: (List<Entry>) -> Unit = {}
) {
    /** Um jogador conhecido: id da ficha, senha e o último nome informado (só para mostrar ao mestre). */
    data class Entry(val playerId: String, val token: String, val name: String)

    private val entries = LinkedHashMap<String, Entry>().apply { initial.forEach { put(it.playerId, it) } }

    /**
     * Confere quem está entrando. Devolve a senha que vale para este jogador (nova, se ele nunca entrou, ou a que já
     * tinha, se [token] bate), ou null se o id já tem dono e a senha não confere.
     */
    fun check(playerId: String, token: String, name: String): String? {
        val result: String?
        val snapshot: List<Entry>?
        synchronized(this) {
            val known = entries[playerId]
            when {
                known == null -> {
                    val fresh = Entry(playerId, UUID.randomUUID().toString(), name)
                    entries[playerId] = fresh
                    result = fresh.token
                    snapshot = entries.values.toList()
                }
                known.token == token && token.isNotEmpty() -> {
                    result = known.token
                    if (known.name != name) {
                        entries[playerId] = known.copy(name = name)
                        snapshot = entries.values.toList()
                    } else snapshot = null
                }
                else -> { result = null; snapshot = null }
            }
        }
        snapshot?.let(onChange)
        return result
    }

    /** Só confere (não cadastra ninguém): true se [playerId] já tem senha e [token] é ela. Usado no envio e na consulta de fichas (0.10.9). */
    fun verify(playerId: String, token: String): Boolean = synchronized(this) {
        token.isNotEmpty() && entries[playerId]?.token == token
    }

    /** "Liberar de novo": esquece a senha do jogador. Devolve false se ele não era conhecido. */
    fun release(playerId: String): Boolean {
        val snapshot: List<Entry>
        synchronized(this) {
            if (entries.remove(playerId) == null) return false
            snapshot = entries.values.toList()
        }
        onChange(snapshot)
        return true
    }

    /** Jogadores conhecidos, na ordem em que entraram. */
    fun players(): List<Entry> = synchronized(this) { entries.values.toList() }

    companion object {
        /** Uma linha por jogador não é necessária: `id,senha,nome` (cada um codificado) separados por `;`. */
        fun encode(list: List<Entry>): String = list.joinToString(";") {
            listOf(it.playerId, it.token, it.name).joinToString(",") { f -> URLEncoder.encode(f, "UTF-8") }
        }

        /** Lê o que [encode] gravou; entradas malformadas são ignoradas. */
        fun decode(text: String): List<Entry> {
            if (text.isBlank()) return emptyList()
            return text.split(';').mapNotNull { item ->
                try {
                    val f = item.split(',')
                    if (f.size != 3) return@mapNotNull null
                    val id = URLDecoder.decode(f[0], "UTF-8")
                    val token = URLDecoder.decode(f[1], "UTF-8")
                    if (id.isBlank() || token.isBlank()) null else Entry(id, token, URLDecoder.decode(f[2], "UTF-8"))
                } catch (_: IllegalArgumentException) {
                    null
                }
            }
        }
    }
}
