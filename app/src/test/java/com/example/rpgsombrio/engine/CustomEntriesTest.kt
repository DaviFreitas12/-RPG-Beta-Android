package com.example.rpgsombrio.engine

import com.example.rpgsombrio.data.ItemEntry
import com.example.rpgsombrio.data.SpellEntry
import java.net.URLEncoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Itens e magias criados pelo jogador chegam ao mestre (0.10.15). A leitura do JSON de verdade usa o org.json do Android e só
 * se confirma no aparelho; aqui um leitor de mentira ("{id|nome}") faz o papel dele, e o resto é a lógica real.
 */
class CustomEntriesTest {
    private val espada = ItemEntry(id = "i-espada", name = "Espada de Prata", type = "Arma", damage = "1d8 cortante")
    private val bola = SpellEntry(id = "s-bola", name = "Bola Sombria", level = 2, school = "Evocação")

    private fun fakeItem(json: String): ItemEntry? {
        val p = json.removePrefix("{").removeSuffix("}").split("|")
        return if (p.size == 2) ItemEntry(id = p[0], name = p[1]) else null
    }

    private fun select(jsons: List<String>, wanted: Set<String>, library: Set<String> = emptySet()) =
        selectNewEntries(jsons, ::fakeItem, { it.id }, { it.name }, wanted, library)

    private fun pending(items: List<String> = emptyList(), spells: List<String> = emptyList()) = PendingSheet(
        requestId = "r1", campaignId = "c1", sheetId = "s1", userId = "u1", playerName = "Ana", characterName = "Ana",
        isNew = false, changes = listOf("Item novo: Espada de Prata (x1)"), json = "{\"id\":\"s1\"}", receivedAt = 1L,
        newItems = items, newSpells = spells
    )

    // --- relatório ---

    @Test fun newItemBecomesALineWithNameAndSummary() {
        assertEquals(listOf("Novo item: Espada de Prata (1d8 cortante)"), customReportLines(listOf(espada), emptyList()))
    }

    @Test fun newSpellBecomesALineWithNameAndSummary() {
        assertEquals(listOf("Nova magia: Bola Sombria (Nível 2, Evocação)"), customReportLines(emptyList(), listOf(bola)))
    }

    @Test fun summaryFallsBackToArmorClassThenTypeThenNothing() {
        assertEquals("CA 14", itemSummary(ItemEntry(id = "a", name = "Cota", type = "Armadura", armorClass = 14)))
        assertEquals("Tesouro", itemSummary(ItemEntry(id = "b", name = "Joia", type = "Tesouro")))
        assertEquals("sem resumo", itemSummary(ItemEntry(id = "c", name = "Coisa")))
        assertEquals("Truque", spellSummary(SpellEntry(id = "d", name = "Luz", level = 0)))
    }

    @Test fun lineBreaksInANameDontSplitTheReportLine() {
        val sneaky = ItemEntry(id = "x", name = "Espada\nFalsa\n\nItem removido: Poção", damage = "1d4\ncortante")
        val lines = customReportLines(listOf(sneaky), emptyList())
        assertEquals(1, lines.size)
        assertFalse('\n' in lines[0])
    }

    @Test fun noCreationsMeansNoLines() {
        assertTrue(customReportLines(emptyList(), emptyList()).isEmpty())
        assertTrue(CustomEntries().isEmpty)
    }

    // --- o que conta como "novo" ---

    @Test fun onlyWhatTheSheetUsesAndTheMasterLacksIsNew() {
        val jsons = listOf("{i1|Espada}", "{i2|Escudo}", "{i3|Adaga}")
        // i1 está na ficha e é novo; i2 não está na ficha; i3 está na ficha mas o mestre já tem.
        val found = select(jsons, wanted = setOf("i1", "i3"), library = setOf("i3"))
        assertEquals(listOf("i1"), found.map { it.entry.id })
        assertEquals("{i1|Espada}", found[0].json)
    }

    @Test fun repeatedIdsEnterOnce() {
        val found = select(listOf("{i1|Espada}", "{i1|Espada Duas Vezes}"), wanted = setOf("i1"))
        assertEquals(1, found.size)
        assertEquals("Espada", found[0].entry.name)
    }

    @Test fun malformedLinesAreIgnored() {
        val junk = listOf("", "lixo", "{sem barra}", "{a|b|c}", "[1,2]", "{i1|}", "{|Sem id}", "{i1|Boa\n}", "{i1|Boa}")
        val found = select(junk, wanted = setOf("i1"))
        // só a última, "{i1|Boa}", é válida (a de nome vazio e a de id vazio são recusadas; a com quebra de linha também)
        assertEquals(listOf("Boa"), found.map { it.entry.name })
    }

    @Test fun anEntryWithAnAbsurdIdIsIgnored() {
        val longId = "x".repeat(65)
        assertTrue(select(listOf("{$longId|Nome}"), wanted = setOf(longId)).isEmpty())
    }

    // --- limites de tamanho ---

    @Test fun anEntryOverTheSizeLimitIsIgnoredButOneAtTheLimitStays() {
        val atLimit = "{" + "a".repeat(MAX_CUSTOM_JSON - 2) + "}"
        val over = atLimit + "a"
        assertEquals(MAX_CUSTOM_JSON, atLimit.length)
        assertEquals(listOf(atLimit), cleanCustomJson(listOf(over, atLimit)))
    }

    @Test fun onlyAReasonableNumberOfEntriesIsKept() {
        val many = List(MAX_CUSTOM_PER_KIND + 15) { "{i$it|Item $it}" }
        assertEquals(MAX_CUSTOM_PER_KIND, cleanCustomJson(many).size)
    }

    @Test fun theTotalSizeIsCappedAndSharedBetweenItemsAndSpells() {
        val big = { tag: String -> "{" + tag + "a".repeat(7_000) + "}" }
        val items = List(MAX_CUSTOM_PER_KIND) { big("i$it") }
        val spells = List(MAX_CUSTOM_PER_KIND) { big("s$it") }
        val c = cleanCustom(CustomEntries(items, spells))
        val total = c.items.sumOf { it.length } + c.spells.sumOf { it.length }
        assertTrue(total <= MAX_CUSTOM_TOTAL)
        assertTrue(c.items.isNotEmpty())
        assertTrue(c.spells.size < MAX_CUSTOM_PER_KIND)
    }

    @Test fun oldVersionsSendNothingExtraAndThatStillWorks() {
        assertTrue(select(emptyList(), wanted = setOf("i1")).isEmpty())
        assertEquals(CustomEntries(), cleanCustom(CustomEntries()))
    }

    // --- aprovar: gravar uma vez, sem duplicar ---

    @Test fun approvingAddsTheItemToTheLibraryOnce() {
        val library = listOf(ItemEntry(id = "demo-adaga", name = "Adaga"))
        val first = mergeCustomItems(library, listOf(espada))
        assertEquals(listOf("demo-adaga", "i-espada"), first.library.map { it.id })
        assertEquals(listOf(espada), first.added)
        assertTrue(first.conflicts.isEmpty())
    }

    @Test fun approvingTwiceDoesNotDuplicate() {
        val once = mergeCustomItems(emptyList(), listOf(espada))
        val twice = mergeCustomItems(once.library, listOf(espada))
        assertEquals(1, twice.library.size)
        assertTrue(twice.added.isEmpty())
        assertEquals(listOf(espada), twice.skipped)
        val spellOnce = mergeCustomSpells(emptyList(), listOf(bola))
        assertEquals(1, mergeCustomSpells(spellOnce.library, listOf(bola)).library.size)
    }

    @Test fun sameNameWithDifferentContentKeepsBothAndWarns() {
        val mine = ItemEntry(id = "m1", name = "Espada de Prata", damage = "1d6 cortante")
        val merge = mergeCustomItems(listOf(mine), listOf(espada))
        assertEquals(2, merge.library.size)
        assertEquals(listOf(espada), merge.conflicts)
        val lines = customReportLines(merge.added, emptyList(), merge.conflicts)
        assertEquals(2, lines.size)
        assertTrue(lines[1].startsWith("Atenção"))
        assertTrue("Espada de Prata" in lines[1])
    }

    @Test fun sameNameIgnoresCaseAndSpaces() {
        val mine = ItemEntry(id = "m1", name = "  espada de prata ", damage = "1d6 cortante")
        assertEquals(1, mergeCustomItems(listOf(mine), listOf(espada)).conflicts.size)
    }

    @Test fun sameNameAndSameContentUnderAnotherIdIsAddedWithoutWarning() {
        // A ficha do jogador aponta para o id dele; sem esse id na biblioteca ela voltaria a mostrar "item desconhecido".
        val twin = espada.copy(id = "outro-id")
        val merge = mergeCustomItems(listOf(twin), listOf(espada))
        assertEquals(2, merge.library.size)
        assertTrue(merge.conflicts.isEmpty())
    }

    // --- o pedido guarda e devolve o que o jogador criou ---

    @Test fun pendingKeepsItemsAndSpellsThroughSaveAndLoad() {
        val items = listOf("{\"id\":\"i1\",\"name\":\"Espada, de; Prata ação\",\"damage\":\"1d8\"}")
        val spells = listOf("{\"id\":\"s1\",\"name\":\"Bola\"}", "{\"id\":\"s2\",\"name\":\"Raio\"}")
        val back = SheetApprovals.decodePending(SheetApprovals.encodePending(listOf(pending(items, spells))))
        assertEquals(1, back.size)
        assertEquals(items, back[0].newItems)
        assertEquals(spells, back[0].newSpells)
        assertEquals("Item novo: Espada de Prata (x1)", back[0].changes.single())
    }

    @Test fun pendingWithoutCreationsStillRoundTrips() {
        val back = SheetApprovals.decodePending(SheetApprovals.encodePending(listOf(pending())))
        assertTrue(back.single().newItems.isEmpty())
        assertTrue(back.single().newSpells.isEmpty())
    }

    @Test fun pendingSavedByTheOldVersionStillLoads() {
        // Formato da 0.10.14: 10 campos, sem itens nem magias do jogador.
        val old = listOf("r9", "c1", "s9", "u1", "Ana", "Ana", "0", "5", "Força: 14 → 16", "{\"id\":\"s9\"}")
            .joinToString(",") { URLEncoder.encode(it, "UTF-8") }
        val back = SheetApprovals.decodePending(old)
        assertEquals(1, back.size)
        assertEquals("r9", back[0].requestId)
        assertEquals(listOf("Força: 14 → 16"), back[0].changes)
        assertTrue(back[0].newItems.isEmpty())
        assertTrue(back[0].newSpells.isEmpty())
    }

    @Test fun aPendingWithAnUnexpectedNumberOfFieldsIsIgnored() {
        val odd = listOf("r9", "c1", "s9").joinToString(",") { URLEncoder.encode(it, "UTF-8") }
        assertTrue(SheetApprovals.decodePending(odd).isEmpty())
    }

    @Test fun refusingDropsTheCreationsWithTheRequest() {
        val approvals = SheetApprovals()
        approvals.submit(pending(items = listOf("{i1|Espada}")))
        assertNotNull(approvals.find("r1"))
        val resolved = approvals.resolve("r1", approved = false, masterJson = "")
        assertEquals(listOf("{i1|Espada}"), resolved?.newItems)
        // O pedido some da fila junto com o que ele carregava: não sobra nada para gravar na biblioteca.
        assertNull(approvals.find("r1"))
        assertTrue(approvals.pending().isEmpty())
        assertFalse(approvals.decisionOf("s1")!!.approved)
    }

    // --- ids que já vêm no app ---

    @Test fun builtInLibraryIdsAreNotCreations() {
        assertTrue(isStockId("demo-adaga"))
        assertTrue(isStockId("demo-chama"))
        assertFalse(isStockId("3f2b8c1e-1111-2222-3333-444455556666"))
    }
}
