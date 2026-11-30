package com.example.rpgsombrio.engine

import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** O jogador pergunta ao mestre como estão as fichas dele (0.10.8): linha da rede e conversa em localhost. */
class SheetPullTest {
    private val post: (() -> Unit) -> Unit = { it() }

    @Test fun pullLineRoundTrips() {
        val msg = ClientMsg.Pull("4821", "u1", "Zé | Ágil")
        assertEquals(msg, parseClientMsg(msg.encode()))
        assertNull(parseClientMsg("PULL|4821||Ana"))
        assertNull(parseClientMsg("PULL|4821|u1"))
    }

    @Test fun playerReceivesTheMastersAnswer() {
        val asked = LinkedBlockingQueue<ClientMsg.Pull>()
        val lines = listOf("ST|s1|pending|r1|", "GR|s1|x")
        val host = TableHost("4821", post, { _, _ -> }, { }, "CAMP|x", onPull = { asked.add(it); lines })
        assertEquals(null, host.start(0))
        try {
            val results = LinkedBlockingQueue<PullResult>()
            pullSheetStatus("127.0.0.1", host.boundPort, "4821", "u1", "Ana", post) { results.add(it) }
            assertEquals(PullResult.Lines(lines), results.poll(5, TimeUnit.SECONDS))
            assertEquals("u1", asked.poll(5, TimeUnit.SECONDS)?.userId)
        } finally {
            host.stop()
        }
    }

    @Test fun emptyAnswerStillFinishes() {
        val host = TableHost("4821", post, { _, _ -> }, { }, "CAMP|x")
        assertEquals(null, host.start(0))
        try {
            val results = LinkedBlockingQueue<PullResult>()
            pullSheetStatus("127.0.0.1", host.boundPort, "4821", "u1", "Ana", post) { results.add(it) }
            assertEquals(PullResult.Lines(emptyList()), results.poll(5, TimeUnit.SECONDS))
        } finally {
            host.stop()
        }
    }

    @Test fun wrongCodeIsDeniedAndNothingIsAsked() {
        val asked = LinkedBlockingQueue<ClientMsg.Pull>()
        val host = TableHost("4821", post, { _, _ -> }, { }, "CAMP|x", onPull = { asked.add(it); emptyList() })
        assertEquals(null, host.start(0))
        try {
            val results = LinkedBlockingQueue<PullResult>()
            pullSheetStatus("127.0.0.1", host.boundPort, "0000", "u1", "Ana", post) { results.add(it) }
            assertEquals(PullResult.Denied, results.poll(5, TimeUnit.SECONDS))
            assertTrue(asked.isEmpty())
        } finally {
            host.stop()
        }
    }

    @Test fun mesaWithoutCampaignDoesNotAnswer() {
        val host = TableHost("4821", post, { _, _ -> }, { })
        assertEquals(null, host.start(0))
        try {
            val results = LinkedBlockingQueue<PullResult>()
            pullSheetStatus("127.0.0.1", host.boundPort, "4821", "u1", "Ana", post) { results.add(it) }
            assertEquals(PullResult.Denied, results.poll(5, TimeUnit.SECONDS))
        } finally {
            host.stop()
        }
    }
}
