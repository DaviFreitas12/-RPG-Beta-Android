package com.example.rpgsombrio.engine

import com.example.rpgsombrio.data.CampaignInfo
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Senha pessoal do jogador na campanha (0.10.9): protege a entrada, o envio e a consulta de fichas. */
class UserTokensTest {
    private val info = CampaignInfo("c1", "Campanha", "", "dnd5e", "mestre-1", "", "")
    private val post: (() -> Unit) -> Unit = { it() }

    @Test fun messagesCarryTheTokenOnTheWire() {
        val join = ClientMsg.JoinCampaign("4821", "u|1", "Zé | Ágil", "senha|1")
        assertEquals(join, parseClientMsg(join.encode()))
        val push = ClientMsg.PushSheet("4821", "u1", "Ana", "{\"id\":\"a\"}", "abc")
        assertEquals(push, parseClientMsg(push.encode()))
        val pull = ClientMsg.Pull("4821", "u1", "Ana", "abc")
        assertEquals(pull, parseClientMsg(pull.encode()))
        // sem o campo da senha (app antigo): a linha é recusada
        assertNull(parseClientMsg("JOINC|4821|u1|Ana"))
        assertNull(parseClientMsg("SHEET|4821|u1|Ana|%7B%7D"))
        assertNull(parseClientMsg("PULL|4821|u1|Ana"))
    }

    @Test fun verifyChecksWithoutRegisteringAnyone() {
        val t = PlayerTokens()
        assertFalse(t.verify("u1", "qualquer"))
        assertFalse(t.verify("u1", ""))
        val token = t.check("u1", "", "Ana")!!
        assertTrue(t.verify("u1", token))
        assertFalse(t.verify("u1", ""))
        assertFalse(t.verify("u1", token + "x"))
        assertFalse(t.verify("u2", token))
        assertTrue(t.players().size == 1)
    }

    @Test fun joiningGivesATokenAndComingBackNeedsIt() {
        val host = TableHost("4821", post, { _, _ -> }, { }, info.encode(), userTokens = PlayerTokens())
        assertEquals(null, host.start(0))
        try {
            val results = LinkedBlockingQueue<JoinResult>()
            requestCampaign("127.0.0.1", host.boundPort, ClientMsg.JoinCampaign("4821", "u1", "Ana"), post) { results.add(it) }
            val first = results.poll(5, TimeUnit.SECONDS) as JoinResult.Joined
            assertEquals(info, first.campaign)
            assertTrue(first.token.isNotBlank())

            // mesmo jogador sem a senha: recusado
            requestCampaign("127.0.0.1", host.boundPort, ClientMsg.JoinCampaign("4821", "u1", "Intruso"), post) { results.add(it) }
            assertTrue(results.poll(5, TimeUnit.SECONDS) is JoinResult.Failed)

            // com a senha: entra de novo e continua com a mesma
            requestCampaign("127.0.0.1", host.boundPort, ClientMsg.JoinCampaign("4821", "u1", "Ana", first.token), post) { results.add(it) }
            assertEquals(JoinResult.Joined(info, first.token), results.poll(5, TimeUnit.SECONDS))

            // outro jogador ganha outra senha
            requestCampaign("127.0.0.1", host.boundPort, ClientMsg.JoinCampaign("4821", "u2", "Bia"), post) { results.add(it) }
            val second = results.poll(5, TimeUnit.SECONDS) as JoinResult.Joined
            assertNotEquals(first.token, second.token)
        } finally {
            host.stop()
        }
    }

    @Test fun sheetsAndPullNeedThePersonalToken() {
        val got = LinkedBlockingQueue<ClientMsg.PushSheet>()
        val asked = LinkedBlockingQueue<ClientMsg.Pull>()
        val host = TableHost(
            "4821", post, { _, _ -> }, { }, info.encode(),
            userTokens = PlayerTokens(), onPushSheet = { got.add(it) }, onPull = { asked.add(it); emptyList() }
        )
        assertEquals(null, host.start(0))
        try {
            val joins = LinkedBlockingQueue<JoinResult>()
            requestCampaign("127.0.0.1", host.boundPort, ClientMsg.JoinCampaign("4821", "u1", "Ana"), post) { joins.add(it) }
            val token = (joins.poll(5, TimeUnit.SECONDS) as JoinResult.Joined).token

            val pushes = LinkedBlockingQueue<PushResult>()
            pushSheets("127.0.0.1", host.boundPort, "4821", "u1", "Ana", listOf("{\"id\":\"a\"}"), post, token = token) { pushes.add(it) }
            assertEquals(PushResult.Sent(1), pushes.poll(5, TimeUnit.SECONDS))
            assertEquals("{\"id\":\"a\"}", got.poll(5, TimeUnit.SECONDS)?.json)

            // sem senha, com senha errada, ou se passando pelo mestre (cujo id todos conhecem): recusado e nada chega
            pushSheets("127.0.0.1", host.boundPort, "4821", "u1", "Ana", listOf("{\"id\":\"b\"}"), post) { pushes.add(it) }
            assertEquals(PushResult.Denied, pushes.poll(5, TimeUnit.SECONDS))
            pushSheets("127.0.0.1", host.boundPort, "4821", "u1", "Ana", listOf("{\"id\":\"b\"}"), post, token = "chute") { pushes.add(it) }
            assertEquals(PushResult.Denied, pushes.poll(5, TimeUnit.SECONDS))
            pushSheets("127.0.0.1", host.boundPort, "4821", "mestre-1", "Mestre", listOf("{\"id\":\"m\"}"), post, token = token) { pushes.add(it) }
            assertEquals(PushResult.Denied, pushes.poll(5, TimeUnit.SECONDS))
            assertTrue(got.isEmpty())

            val pulls = LinkedBlockingQueue<PullResult>()
            pullSheetStatus("127.0.0.1", host.boundPort, "4821", "u1", "Ana", post, token = token) { pulls.add(it) }
            assertEquals(PullResult.Lines(emptyList()), pulls.poll(5, TimeUnit.SECONDS))
            assertEquals("u1", asked.poll(5, TimeUnit.SECONDS)?.userId)
            pullSheetStatus("127.0.0.1", host.boundPort, "4821", "u1", "Ana", post) { pulls.add(it) }
            assertEquals(PullResult.Denied, pulls.poll(5, TimeUnit.SECONDS))
            assertTrue(asked.isEmpty())
        } finally {
            host.stop()
        }
    }
}
