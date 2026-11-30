package com.example.rpgsombrio.engine

import com.example.rpgsombrio.data.CharacterSheet
import com.example.rpgsombrio.data.TraitEntry
import com.example.rpgsombrio.data.TraitKind
import java.net.URLEncoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Características criadas ou editadas pelo jogador chegam ao mestre (0.10.16). Como em `CustomEntriesTest`, a leitura do JSON
 * de verdade é do Android e só se confirma no aparelho; aqui um leitor de mentira ("{id|nome|custo}") faz o papel dela.
 */
class CustomTraitsTest {
    private val visao = TraitEntry(id = "t-visao", name = "Visão Aguçada", kind = TraitKind.ADVANTAGE, cost = 5, category = "Sentidos", description = "Enxerga bem longe.")
    private val medo = TraitEntry(id = "t-medo", name = "Medo de Altura", kind = TraitKind.DISADVANTAGE, cost = 10, description = "Trava no alto.")

    private fun fakeTrait(json: String): TraitEntry? {
        val p = json.removePrefix("{").removeSuffix("}").split("|")
        return if (p.size == 3) TraitEntry(id = p[0], name = p[1], cost = p[2].toIntOrNull() ?: return null) else null
    }

    private fun changed(jsons: List<String>, wanted: Set<String>, library: List<TraitEntry>) =
        selectChangedEntries(jsons, ::fakeTrait, { it.id }, { it.name }, wanted, library, ::sameTraitContent)

    private fun created(jsons: List<String>, wanted: Set<String>, libraryIds: Set<String>) =
        selectNewEntries(jsons, ::fakeTrait, { it.id }, { it.name }, wanted, libraryIds)

    private val labels = SheetLabels(trait = { mapOf("t-visao" to "Visão Aguçada", "t-medo" to "Medo de Altura")[it] ?: "característica desconhecida" })
    private val base = CharacterSheet(id = "s1", name = "Ana", level = 3)

    // --- adicionar, remover e editar: uma linha clara em cada caso ---

    @Test fun addingATraitGivesAClearLine() {
        val lines = approvalChanges(base, base.copy(traitIds = listOf("t-visao")), labels)
        assertEquals(listOf("Característica nova: Visão Aguçada"), lines)
        assertEquals(
            listOf("Característica criada pelo jogador: Visão Aguçada (Vantagem, 5 pts, Sentidos)"),
            traitReportLines(listOf(visao))
        )
    }

    @Test fun aDisadvantageIsLabelledAsOne() {
        assertEquals(
            listOf("Característica criada pelo jogador: Medo de Altura (Desvantagem, 10 pts)"),
            traitReportLines(listOf(medo))
        )
    }

    @Test fun removingATraitGivesAClearLine() {
        val had = base.copy(traitIds = listOf("t-visao"))
        assertEquals(listOf("Característica removida: Visão Aguçada"), approvalChanges(had, base, labels))
    }

    @Test fun editingATraitGivesOneLinePerChange() {
        val edited = visao.copy(cost = 10, description = "Enxerga muito longe.")
        assertEquals(
            listOf("Característica Visão Aguçada: custo 5 → 10", "Característica Visão Aguçada: texto alterado"),
            traitChangeLines(visao, edited)
        )
        assertEquals(traitChangeLines(visao, edited), traitReportLines(emptyList(), listOf(visao to edited)))
    }

    @Test fun renamingChangingKindAndCategoryAreReported() {
        val edited = visao.copy(name = "Olhar de Águia", kind = TraitKind.DISADVANTAGE, category = "")
        assertEquals(
            listOf(
                "Característica Visão Aguçada: renomeada para Olhar de Águia",
                "Característica Visão Aguçada: vantagem → desvantagem",
                "Característica Visão Aguçada: categoria Sentidos → vazio"
            ),
            traitChangeLines(visao, edited)
        )
    }

    @Test fun anUnchangedTraitReportsNothing() {
        assertTrue(traitChangeLines(visao, visao.copy()).isEmpty())
        assertTrue(traitReportLines(emptyList()).isEmpty())
    }

    @Test fun lineBreaksInATraitNameDontSplitTheReportLine() {
        val sneaky = visao.copy(name = "Boa\nCaracterística removida: Medo", category = "a\nb")
        val lines = traitReportLines(listOf(sneaky))
        assertEquals(1, lines.size)
        assertFalse('\n' in lines[0])
    }

    // --- o que é criado e o que é editado ---

    @Test fun newIsWhatTheMasterLacksAndEditedIsWhatHeHasDifferently() {
        val library = listOf(TraitEntry("t-visao", "Visão Aguçada", cost = 5), TraitEntry("t-medo", "Medo de Altura", cost = 10))
        // t-visao veio com custo diferente (editada), t-novo o mestre não tem (criada), t-medo veio igual (nem uma nem outra).
        val jsons = listOf("{t-visao|Visão Aguçada|10}", "{t-novo|Sorte|3}", "{t-medo|Medo de Altura|10}")
        val wanted = setOf("t-visao", "t-novo", "t-medo")
        assertEquals(listOf("t-novo"), created(jsons, wanted, library.map { it.id }.toSet()).map { it.entry.id })
        assertEquals(listOf("t-visao"), changed(jsons, wanted, library).map { it.entry.id })
    }

    @Test fun aTraitTheSheetDoesNotUseIsIgnored() {
        val library = listOf(TraitEntry("t-visao", "Visão Aguçada", cost = 5))
        assertTrue(changed(listOf("{t-visao|Visão Aguçada|10}"), wanted = emptySet(), library = library).isEmpty())
        assertTrue(created(listOf("{t-novo|Sorte|3}"), wanted = emptySet(), libraryIds = emptySet()).isEmpty())
    }

    @Test fun malformedTraitLinesAreIgnored() {
        val library = listOf(TraitEntry("t1", "Boa", cost = 1))
        val junk = listOf("", "lixo", "{a|b}", "{t1|Boa|x}", "{t1||2}", "{|Sem id|2}", "{t1|Boa|2\n}")
        assertTrue(changed(junk, setOf("t1"), library).isEmpty())
        assertTrue(created(junk, setOf("t1"), emptySet()).isEmpty())
    }

    @Test fun oldVersionsSendNoTraitsAndThatStillWorks() {
        assertTrue(changed(emptyList(), setOf("t1"), emptyList()).isEmpty())
        assertEquals(CustomEntries(), cleanCustom(CustomEntries()))
        assertTrue(CustomEntries().isEmpty)
        assertFalse(CustomEntries(traits = listOf("{a}")).isEmpty)
    }

    // --- aprovar ---

    @Test fun approvingAnEditReplacesTheMastersVersionWithoutDuplicating() {
        val library = listOf(visao, medo)
        val edited = visao.copy(cost = 10)
        val after = replaceById(library, listOf(edited)) { it.id }
        assertEquals(listOf(edited, medo), after)
        // Aprovar de novo dá o mesmo resultado.
        assertEquals(after, replaceById(after, listOf(edited)) { it.id })
    }

    @Test fun anEditForATraitTheMasterLacksAddsNothing() {
        assertEquals(listOf(visao), replaceById(listOf(visao), listOf(medo)) { it.id })
    }

    @Test fun approvingACreatedTraitAddsItOnce() {
        val once = mergeCustomTraits(listOf(medo), listOf(visao))
        assertEquals(listOf("t-medo", "t-visao"), once.library.map { it.id })
        val twice = mergeCustomTraits(once.library, listOf(visao))
        assertEquals(2, twice.library.size)
        assertTrue(twice.added.isEmpty())
    }

    @Test fun sameNameWithDifferentContentKeepsBothAndWarns() {
        val mine = visao.copy(id = "m1", cost = 2)
        val merge = mergeCustomTraits(listOf(mine), listOf(visao))
        assertEquals(2, merge.library.size)
        val lines = traitReportLines(merge.added, emptyList(), merge.conflicts)
        assertEquals(2, lines.size)
        assertTrue(lines[1].startsWith("Atenção"))
    }

    // --- limites ---

    @Test fun theTotalSizeIsSharedBetweenItemsSpellsAndTraits() {
        val big = { tag: String -> "{" + tag + "a".repeat(7_000) + "}" }
        val c = cleanCustom(CustomEntries(List(10) { big("i$it") }, List(10) { big("s$it") }, List(10) { big("t$it") }))
        assertTrue(c.items.sumOf { it.length } + c.spells.sumOf { it.length } + c.traits.sumOf { it.length } <= MAX_CUSTOM_TOTAL)
        assertTrue(c.items.isNotEmpty())
    }

    @Test fun traitsHaveTheSamePerKindCountLimit() {
        val c = cleanCustom(CustomEntries(traits = List(MAX_CUSTOM_PER_KIND + 10) { "{t$it|Nome $it|1}" }))
        assertEquals(MAX_CUSTOM_PER_KIND, c.traits.size)
    }

    // --- o pedido guarda e devolve ---

    private fun pending(created: List<String> = emptyList(), edited: List<String> = emptyList()) = PendingSheet(
        requestId = "r1", campaignId = "c1", sheetId = "s1", userId = "u1", playerName = "Ana", characterName = "Ana",
        isNew = false, changes = listOf("Característica nova: Visão Aguçada"), json = "{\"id\":\"s1\"}", receivedAt = 1L,
        newTraits = created, changedTraits = edited
    )

    @Test fun pendingKeepsCreatedAndEditedTraits() {
        val c = listOf("{\"id\":\"t1\",\"name\":\"Visão, Aguçada; ação\"}")
        val e = listOf("{\"id\":\"t2\",\"name\":\"Medo\"}", "{\"id\":\"t3\",\"name\":\"Sorte\"}")
        val back = SheetApprovals.decodePending(SheetApprovals.encodePending(listOf(pending(c, e)))).single()
        assertEquals(c, back.newTraits)
        assertEquals(e, back.changedTraits)
        assertTrue(back.newItems.isEmpty())
    }

    @Test fun pendingFromThe01015VersionStillLoads() {
        val fields = listOf("r9", "c1", "s9", "u1", "Ana", "Ana", "0", "5", "Força: 14 → 16", "{\"id\":\"s9\"}", "{\"id\":\"i1\"}", "")
        val back = SheetApprovals.decodePending(fields.joinToString(",") { URLEncoder.encode(it, "UTF-8") }).single()
        assertEquals(listOf("{\"id\":\"i1\"}"), back.newItems)
        assertTrue(back.newSpells.isEmpty())
        assertTrue(back.newTraits.isEmpty())
        assertTrue(back.changedTraits.isEmpty())
    }

    @Test fun pendingWithoutTraitsStillRoundTrips() {
        val back = SheetApprovals.decodePending(SheetApprovals.encodePending(listOf(pending()))).single()
        assertTrue(back.newTraits.isEmpty())
        assertTrue(back.changedTraits.isEmpty())
    }

    @Test fun refusingDropsTheTraitsWithTheRequest() {
        val approvals = SheetApprovals()
        approvals.submit(pending(created = listOf("{t1|Sorte|3}"), edited = listOf("{t2|Medo|4}")))
        approvals.resolve("r1", approved = false, masterJson = "")
        assertTrue(approvals.pending().isEmpty())
        assertFalse(approvals.decisionOf("s1")!!.approved)
    }
}
