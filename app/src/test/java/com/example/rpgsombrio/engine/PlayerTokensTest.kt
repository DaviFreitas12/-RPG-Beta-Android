package com.example.rpgsombrio.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Senhas pessoais dos jogadores da mesa (0.10.8). */
class PlayerTokensTest {
    @Test fun firstEntryGetsAToken_sameTokenIsAccepted() {
        val t = PlayerTokens()
        val token = t.check("p1", "", "Ana")
        assertNotNull(token)
        assertEquals(token, t.check("p1", token!!, "Ana"))
    }

    @Test fun emptyOrWrongTokenIsRefusedOnceTheIdHasAnOwner() {
        val t = PlayerTokens()
        val token = t.check("p1", "", "Ana")!!
        assertNull(t.check("p1", "", "Intruso"))
        assertNull(t.check("p1", "chute", "Intruso"))
        assertNull(t.check("p1", token + "x", "Intruso"))
    }

    @Test fun eachPlayerHasHisOwnToken() {
        val t = PlayerTokens()
        val a = t.check("p1", "", "Ana")!!
        val b = t.check("p2", "", "Bia")!!
        assertNotEquals(a, b)
        assertNull(t.check("p2", a, "Bia")) // a senha de um não abre o id do outro
    }

    @Test fun releaseLetsTheNextOneClaimWithANewToken() {
        val t = PlayerTokens()
        val old = t.check("p1", "", "Ana")!!
        assertTrue(t.release("p1"))
        assertFalse(t.release("p1"))
        val fresh = t.check("p1", "", "Ana")!!
        assertNotEquals(old, fresh)
        assertNull(t.check("p1", old, "Ana"))
    }

    @Test fun changeIsReportedForSaving_andRoundTrips() {
        var saved = emptyList<PlayerTokens.Entry>()
        val t = PlayerTokens(onChange = { saved = it })
        val token = t.check("p|1", "", "Ana; a, Rápida")!!
        assertEquals(1, saved.size)
        val back = PlayerTokens(PlayerTokens.decode(PlayerTokens.encode(saved)))
        assertEquals(token, back.check("p|1", token, "Ana; a, Rápida"))
        assertEquals("Ana; a, Rápida", back.players().single().name)
    }

    @Test fun decodeIgnoresGarbage() {
        assertTrue(PlayerTokens.decode("").isEmpty())
        assertTrue(PlayerTokens.decode("lixo;a,b;%zz,%zz,%zz").isEmpty())
    }
}
