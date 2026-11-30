package com.example.rpgsombrio.engine

import com.example.rpgsombrio.data.ItemEntry
import com.example.rpgsombrio.data.SpellEntry
import com.example.rpgsombrio.data.TraitEntry
import com.example.rpgsombrio.data.TraitKind
import com.example.rpgsombrio.data.spellLevelLabel

// ---------------------------------------------------------------------------------------------
// Itens, magias (0.10.15) e características (0.10.16) criados pelo jogador chegam ao mestre. Kotlin puro, sem Android: tudo aqui roda nos testes.
//
// Como viajam: dentro do próprio JSON da ficha, nos campos novos "customItems" e "customSpells" (listas de textos JSON, um por
// item ou magia). Versões antigas leem a ficha pelos campos que conhecem e ignoram estes, então nada quebra. (Uma linha
// nova ITM|... na conversa faria o mestre antigo fechar a conexão, porque ele não conhece a linha.)
//
// O mestre NUNCA grava direto: guarda o que veio no pedido ([PendingSheet.newItems]/[PendingSheet.newSpells]) e só passa à
// biblioteca dele quando aprova. Texto de jogador não é confiável: tamanho, quantidade e formato são limitados aqui.
// ---------------------------------------------------------------------------------------------

/** Tamanho máximo de um item ou magia em JSON (8 KB). Acima disso é ignorado. */
const val MAX_CUSTOM_JSON = 8 * 1024

/** No máximo tantos itens e tantas magias por ficha. */
const val MAX_CUSTOM_PER_KIND = 20

/** Soma máxima dos textos de itens e magias de uma ficha: a linha da ficha tem teto de 600 mil caracteres na rede. */
const val MAX_CUSTOM_TOTAL = 80_000

/** Os itens e as magias criados, ainda como texto JSON (um por item). */
data class CustomEntries(
    val items: List<String> = emptyList(), val spells: List<String> = emptyList(),
    /** Características (0.10.16): as que a ficha usa, novas ou editadas; o mestre decide qual é qual comparando com a biblioteca dele. */
    val traits: List<String> = emptyList()
) {
    val isEmpty: Boolean get() = items.isEmpty() && spells.isEmpty() && traits.isEmpty()
}

/** Itens e magias que já vêm no app ("demo-...") não são criação do jogador. */
fun isStockId(id: String): Boolean = id.startsWith("demo-")

/**
 * Fica só com o que parece um JSON de objeto em uma linha, dentro do tamanho, sem repetidos, até [maxCount] textos e [budget]
 * caracteres no total. O resto é ignorado em silêncio.
 */
fun cleanCustomJson(list: List<String>, maxCount: Int = MAX_CUSTOM_PER_KIND, budget: Int = MAX_CUSTOM_TOTAL): List<String> {
    val out = mutableListOf<String>()
    var used = 0
    for (raw in list) {
        if (out.size >= maxCount) break
        val s = raw.trim()
        if (s.length < 2 || s.length > MAX_CUSTOM_JSON) continue
        if (s.first() != '{' || s.last() != '}' || '\n' in s || '\r' in s) continue
        if (s in out || used + s.length > budget) continue
        out += s
        used += s.length
    }
    return out
}

/** [cleanCustomJson] nos três grupos, dividindo o limite total entre eles. */
fun cleanCustom(c: CustomEntries): CustomEntries {
    val items = cleanCustomJson(c.items)
    val spells = cleanCustomJson(c.spells, budget = MAX_CUSTOM_TOTAL - items.sumOf { it.length })
    val traits = cleanCustomJson(c.traits, budget = MAX_CUSTOM_TOTAL - items.sumOf { it.length } - spells.sumOf { it.length })
    return CustomEntries(items, spells, traits)
}

/** Um item ou uma magia nova já lida, com o texto original (é ele que fica guardado no pedido). */
data class NewEntry<T>(val json: String, val entry: T)

/**
 * Do que o jogador mandou, o que de fato é "novo para o mestre": o texto lê como item/magia ([decode] devolve nulo se não),
 * tem id e nome, o id é de algo que a ficha usa ([wantedIds]: itens do inventário ou magias aprendidas) e o id ainda não
 * existe na biblioteca do mestre ([libraryIds]). Ids repetidos entram uma vez só.
 */
fun <T> selectNewEntries(
    jsons: List<String>, decode: (String) -> T?, idOf: (T) -> String, nameOf: (T) -> String,
    wantedIds: Set<String>, libraryIds: Set<String>
): List<NewEntry<T>> {
    val seen = mutableSetOf<String>()
    return cleanCustomJson(jsons).mapNotNull { json ->
        val e = decode(json) ?: return@mapNotNull null
        val id = idOf(e)
        val ok = id.isNotBlank() && id.length <= 64 && nameOf(e).isNotBlank() &&
            id in wantedIds && id !in libraryIds && seen.add(id)
        if (ok) NewEntry(json, e) else null
    }
}

/**
 * O que o jogador EDITOU (0.10.16): o id já existe na biblioteca do mestre ([library]) e o conteúdo é diferente ([sameContent]).
 * Mesmas conferências de [selectNewEntries]; o que não mudou de fato fica de fora.
 */
fun <T> selectChangedEntries(
    jsons: List<String>, decode: (String) -> T?, idOf: (T) -> String, nameOf: (T) -> String,
    wantedIds: Set<String>, library: List<T>, sameContent: (T, T) -> Boolean
): List<NewEntry<T>> {
    val byId = library.associateBy(idOf)
    val seen = mutableSetOf<String>()
    return cleanCustomJson(jsons).mapNotNull { json ->
        val e = decode(json) ?: return@mapNotNull null
        val id = idOf(e)
        val current = byId[id]
        val ok = id.isNotBlank() && id.length <= 64 && nameOf(e).isNotBlank() && id in wantedIds &&
            current != null && !sameContent(current, e) && seen.add(id)
        if (ok) NewEntry(json, e) else null
    }
}

/** A biblioteca com cada entrada de [changed] no lugar da que tem o mesmo id. Ids que não existem na biblioteca não entram. */
fun <T> replaceById(library: List<T>, changed: List<T>, idOf: (T) -> String): List<T> =
    library.map { l -> changed.firstOrNull { idOf(it) == idOf(l) } ?: l }

/**
 * O que acontece ao juntar [incoming] à biblioteca.
 * [added] entrou; [skipped] já existia com o mesmo id e não duplica; [conflicts] é o que entrou com o nome de outro item
 * da biblioteca mas com conteúdo diferente (os dois ficam, e o relatório avisa).
 */
data class CustomMerge<T>(val library: List<T>, val added: List<T>, val skipped: List<T>, val conflicts: List<T>)

fun <T> mergeCustom(
    library: List<T>, incoming: List<T>, idOf: (T) -> String, nameOf: (T) -> String, sameContent: (T, T) -> Boolean
): CustomMerge<T> {
    fun key(s: String) = s.trim().lowercase()
    val result = library.toMutableList()
    val added = mutableListOf<T>()
    val skipped = mutableListOf<T>()
    val conflicts = mutableListOf<T>()
    for (e in incoming) {
        if (result.any { idOf(it) == idOf(e) }) { skipped += e; continue }
        val sameName = result.filter { key(nameOf(it)) == key(nameOf(e)) }
        if (sameName.isNotEmpty() && sameName.none { sameContent(it, e) }) conflicts += e
        result += e
        added += e
    }
    return CustomMerge(result, added, skipped, conflicts)
}

fun mergeCustomItems(library: List<ItemEntry>, incoming: List<ItemEntry>): CustomMerge<ItemEntry> =
    mergeCustom(library, incoming, { it.id }, { it.name }, { a, b -> a.copy(id = "") == b.copy(id = "") })

fun mergeCustomSpells(library: List<SpellEntry>, incoming: List<SpellEntry>): CustomMerge<SpellEntry> =
    mergeCustom(library, incoming, { it.id }, { it.name }, { a, b -> a.copy(id = "") == b.copy(id = "") })

// --- relatório ---------------------------------------------------------------------------------

/** Uma linha só, sem quebras (o relatório é guardado uma frase por linha) e sem exagero de tamanho. */
private fun oneLine(s: String, max: Int = 80): String = s.replace(Regex("\\s+"), " ").trim().take(max)

/** Resumo curto de um item: o dano, ou a CA, ou o tipo ("1d8 cortante"). */
fun itemSummary(i: ItemEntry): String = oneLine(
    i.damage.trim().ifBlank { if (i.armorClass > 0) "CA ${i.armorClass}" else "" }.ifBlank { i.type.trim() }.ifBlank { "sem resumo" }
)

/** Resumo curto de uma magia ("Nível 1, Evocação"). */
fun spellSummary(s: SpellEntry): String =
    oneLine(listOf(spellLevelLabel(s.level), s.school.trim()).filter { it.isNotBlank() }.joinToString(", "))

/** As linhas do relatório do mestre para o que o jogador criou. [itemConflicts]/[spellConflicts] vêm de [CustomMerge.conflicts]. */
fun customReportLines(
    items: List<ItemEntry>, spells: List<SpellEntry>,
    itemConflicts: List<ItemEntry> = emptyList(), spellConflicts: List<SpellEntry> = emptyList()
): List<String> {
    val out = mutableListOf<String>()
    items.forEach { out += "Novo item: ${oneLine(it.name)} (${itemSummary(it)})" }
    spells.forEach { out += "Nova magia: ${oneLine(it.name)} (${spellSummary(it)})" }
    itemConflicts.forEach { out += "Atenção: já existe um item chamado ${oneLine(it.name)} na biblioteca, com dados diferentes. Os dois ficam." }
    spellConflicts.forEach { out += "Atenção: já existe uma magia chamada ${oneLine(it.name)} na biblioteca, com dados diferentes. As duas ficam." }
    return out
}

// --- características (0.10.16) ---------------------------------------------------------------

fun mergeCustomTraits(library: List<TraitEntry>, incoming: List<TraitEntry>): CustomMerge<TraitEntry> =
    mergeCustom(library, incoming, { it.id }, { it.name }, { a, b -> a.copy(id = "") == b.copy(id = "") })

/** Mesmo conteúdo (o id é o mesmo, então não conta). */
fun sameTraitContent(a: TraitEntry, b: TraitEntry): Boolean = a.copy(id = "") == b.copy(id = "")

private fun traitKindLabel(t: TraitEntry) = if (t.kind == TraitKind.DISADVANTAGE) "Desvantagem" else "Vantagem"

/** Resumo curto de uma característica ("Vantagem, 5 pts, Mental"). */
fun traitSummary(t: TraitEntry): String = oneLine(
    listOf(traitKindLabel(t), if (t.cost > 0) "${t.cost} pts" else "", t.category.trim()).filter { it.isNotBlank() }.joinToString(", ")
)

/** O que mudou numa característica editada, uma frase por mudança ("Característica Visão Aguçada: custo 5 → 10"). */
fun traitChangeLines(old: TraitEntry, new: TraitEntry): List<String> {
    val label = oneLine(old.name.ifBlank { new.name })
    fun show(s: String) = oneLine(s).ifBlank { "vazio" }
    val out = mutableListOf<String>()
    if (old.name.trim() != new.name.trim()) out += "Característica $label: renomeada para ${show(new.name)}"
    if (old.kind != new.kind) out += "Característica $label: ${traitKindLabel(old).lowercase()} → ${traitKindLabel(new).lowercase()}"
    if (old.cost != new.cost) out += "Característica $label: custo ${old.cost} → ${new.cost}"
    if (old.category.trim() != new.category.trim()) out += "Característica $label: categoria ${show(old.category)} → ${show(new.category)}"
    if (old.systemId != new.systemId) out += "Característica $label: sistema ${show(old.systemId)} → ${show(new.systemId)}"
    if (old.description.trim() != new.description.trim()) out += "Característica $label: texto alterado"
    return out
}

/**
 * Linhas do relatório para as características que o jogador criou ([created]) e editou ([edits], pares antes/depois), mais o
 * aviso de nome repetido ([conflicts]). A característica adicionada ou removida da ficha já aparece em `approvalChanges`.
 */
fun traitReportLines(
    created: List<TraitEntry>, edits: List<Pair<TraitEntry, TraitEntry>> = emptyList(), conflicts: List<TraitEntry> = emptyList()
): List<String> {
    val out = mutableListOf<String>()
    created.forEach { out += "Característica criada pelo jogador: ${oneLine(it.name)} (${traitSummary(it)})" }
    edits.forEach { (old, new) -> out += traitChangeLines(old, new) }
    conflicts.forEach { out += "Atenção: já existe uma característica chamada ${oneLine(it.name)} na biblioteca, com dados diferentes. As duas ficam." }
    return out
}
