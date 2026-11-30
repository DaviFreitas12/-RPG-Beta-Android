package com.example.rpgsombrio.engine

import com.example.rpgsombrio.data.CharacterSheet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Entrada única (0.10.14): quando o app entra na mesa sozinho e com qual personagem. */
class AutoJoinTest {
    private val ana = CharacterSheet(id = "a", name = "Ana", campaignId = "c1")
    private val bia = CharacterSheet(id = "b", name = "Bia", campaignId = "c1")
    private val other = CharacterSheet(id = "o", name = "Otto", campaignId = "c2")
    private val loose = CharacterSheet(id = "l", name = "Solta")

    private fun plan(
        mode: String = "off", enabled: Boolean = true, master: Boolean = false, address: String = "192.168.1.23", code: String = "4821",
        sheets: List<CharacterSheet> = listOf(ana, other, loose), last: String = ""
    ) = planAutoJoin(mode, enabled, master, address, code, sheets, "c1", last)

    @Test fun joinsWithTheOnlyCharacterOfTheCampaign() {
        val target = plan()!!
        assertEquals("192.168.1.23", target.address)
        assertEquals("4821", target.code)
        assertEquals("a", target.sheet.id)
    }

    @Test fun trimsTheAddressAndKeepsAPort() {
        assertEquals("192.168.1.23:8765", plan(address = "  192.168.1.23:8765 ")!!.address)
    }

    @Test fun withSeveralCharactersItUsesTheLastOneTaken() {
        assertEquals("b", plan(sheets = listOf(ana, bia), last = "b")!!.sheet.id)
        assertEquals("a", plan(sheets = listOf(ana, bia), last = "a")!!.sheet.id)
    }

    @Test fun withSeveralCharactersAndNoLastOneItWaitsForTheHand() {
        assertNull(plan(sheets = listOf(ana, bia)))
        assertNull(plan(sheets = listOf(ana, bia), last = "apagada"))
    }

    @Test fun aLastCharacterThatLeftTheCampaignFallsBackToTheOnlyOne() {
        assertEquals("a", plan(last = "o")!!.sheet.id)
    }

    @Test fun neverJoinsWhenAlreadyInATable() {
        assertNull(plan(mode = "client"))
        assertNull(plan(mode = "host"))
    }

    @Test fun neverJoinsAfterThePlayerLeftOnPurpose() {
        assertNull(plan(enabled = false))
    }

    @Test fun theMasterDoesNotJoinAsPlayer() {
        assertNull(plan(master = true))
    }

    @Test fun needsAddressAndAFourDigitCode() {
        assertNull(plan(address = ""))
        assertNull(plan(address = "   "))
        assertNull(plan(code = ""))
        assertNull(plan(code = "482"))
        assertNull(plan(code = "48a1"))
    }

    @Test fun needsACharacterInTheCampaign() {
        assertNull(plan(sheets = listOf(other, loose)))
        assertNull(plan(sheets = emptyList()))
    }

    @Test fun blankCampaignNeverJoins() {
        assertNull(planAutoJoin("off", true, false, "1.2.3.4", "4821", listOf(loose), "", ""))
    }
}
