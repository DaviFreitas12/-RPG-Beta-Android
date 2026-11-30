package com.example.rpgsombrio.engine

import com.example.rpgsombrio.data.Campaign
import com.example.rpgsombrio.data.CampaignInfo
import com.example.rpgsombrio.data.CharacterSheet
import com.example.rpgsombrio.data.CreationMethod
import com.example.rpgsombrio.data.infoOfCampaign
import com.example.rpgsombrio.data.campaignFromMaster
import com.example.rpgsombrio.data.refreshFromMaster
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** A campanha do jogador acompanha a do mestre pela consulta (0.10.12), sem entrar de novo. */
class CampaignRefreshTest {
    private val masterCopy = Campaign(
        id = "c1", name = "Sombras de Valen", description = "Campanha de terror", masterUserId = "m1", systemId = "dnd5e",
        inviteCode = "4821", creationMethod = "", hpMethod = ""
    )
    private val playerCopy = campaignFromMaster(infoOfCampaign(masterCopy))

    @Test fun nothingChangedMeansNoUpdate() {
        assertNull(refreshFromMaster(playerCopy, infoOfCampaign(masterCopy)))
    }

    @Test fun nameDescriptionSystemAndRulesFollowTheMaster() {
        val info = infoOfCampaign(masterCopy.copy(name = "Valen, ato 2", description = "Agora com intrigas", systemId = "dnd2024", creationMethod = CreationMethod.STANDARD_ARRAY, hpMethod = "ROLL"))
        val next = refreshFromMaster(playerCopy, info)!!
        assertEquals("Valen, ato 2", next.name)
        assertEquals("Agora com intrigas", next.description)
        assertEquals("dnd2024", next.systemId)
        assertEquals(CreationMethod.STANDARD_ARRAY, next.creationMethod)
        assertEquals("ROLL", next.hpMethod)
    }

    @Test fun whatIsOnlyOfThisDeviceIsKept() {
        val archived = playerCopy.copy(isArchived = true)
        val next = refreshFromMaster(archived, infoOfCampaign(masterCopy.copy(name = "Novo nome")))!!
        assertEquals(true, next.isArchived)
        assertNull(next.inviteCode)
    }

    @Test fun anotherCampaignOrAnotherMasterIsIgnored() {
        assertNull(refreshFromMaster(playerCopy, infoOfCampaign(masterCopy.copy(id = "c2", name = "x"))))
        assertNull(refreshFromMaster(playerCopy, infoOfCampaign(masterCopy.copy(masterUserId = "intruso", name = "x"))))
    }

    @Test fun pullReplyStartsWithTheCampaignLineAndRoundTrips() {
        val info = infoOfCampaign(masterCopy.copy(name = "A|B, \"C\"", description = "linha 1; linha 2"))
        val lines = pullReplyLines("u1", SheetApprovals(), listOf(CharacterSheet(id = "s1", ownerUserId = "u1")), info)
        assertEquals(info.encode(), lines.first())
        assertEquals(info, parsePullReply(lines).campaign)
    }

    @Test fun pullReplyWithoutCampaignKeepsWorkingLikeBefore() {
        val lines = pullReplyLines("u1", SheetApprovals(), emptyList())
        assertEquals(emptyList<String>(), lines)
        assertNull(parsePullReply(lines).campaign)
    }

    @Test fun malformedCampaignLinesAreIgnored() {
        assertNull(parsePullReply(listOf("CAMP|so|tres|campos", "CAMP||n|d|dnd5e|m|x|y")).campaign)
        val good = infoOfCampaign(masterCopy)
        assertNotNull(parsePullReply(listOf("CAMP|oi", good.encode())).campaign)
    }

    @Test fun masterEditThenPullUpdatesThePlayersCopyEndToEnd() {
        // O mestre renomeia e muda o método de criação; a cópia do jogador acompanha só pela resposta da consulta.
        val edited = masterCopy.copy(name = "Valen, ato 2", creationMethod = CreationMethod.ROLL)
        val reply = parsePullReply(pullReplyLines("u1", SheetApprovals(), emptyList(), infoOfCampaign(edited)))
        val next = refreshFromMaster(playerCopy, reply.campaign!!)!!
        assertEquals("Valen, ato 2", next.name)
        assertEquals(CreationMethod.ROLL, next.creationMethod)
        assertNull(refreshFromMaster(next, reply.campaign!!))
    }
}
