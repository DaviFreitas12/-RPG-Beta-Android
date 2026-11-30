package com.example.rpgsombrio.engine

import com.example.rpgsombrio.data.CampaignInfo
import com.example.rpgsombrio.data.CharacterSheet
import com.example.rpgsombrio.data.mergeReceivedSheet
import java.io.ByteArrayOutputStream
import java.net.Socket
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Foto da ficha chega ao mestre (0.10.17): codificação, código (hash), limites, linha da rede e conversa em localhost.
 * Só a redução da imagem (Bitmap do Android) fica de fora e se confirma no aparelho. Os JPEGs daqui são cabeçalhos
 * mínimos montados à mão: têm as medidas e o fim de arquivo, o que basta para o que o mestre confere.
 */
class PhotoSyncTest {
    private val info = CampaignInfo("c1", "Sombras", "", "dnd5e", "mestre-1", "", "")
    private val post: (() -> Unit) -> Unit = { it() }

    /** JPEG mínimo: início, (opcional) comentários que só enchem o arquivo, cabeçalho de quadro com as medidas e fim. */
    private fun jpeg(w: Int, h: Int, pad: Int = 0, sof: Int = 0xC0, end: Boolean = true): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(0xFF); out.write(0xD8)
        var left = pad
        while (left > 0) {
            val chunk = minOf(left, 60_000)
            out.write(0xFF); out.write(0xFE); out.write((chunk + 2) shr 8); out.write((chunk + 2) and 0xFF)
            repeat(chunk) { out.write(0x41) }
            left -= chunk
        }
        out.write(0xFF); out.write(sof); out.write(0); out.write(17); out.write(8)
        out.write(h shr 8); out.write(h and 0xFF); out.write(w shr 8); out.write(w and 0xFF)
        out.write(3); repeat(9) { out.write(1) }
        if (end) { out.write(0xFF); out.write(0xD9) }
        return out.toByteArray()
    }

    private fun sheet(id: String, image: String = "", owner: String = "u1") =
        CharacterSheet(id = id, name = id, ownerUserId = owner, campaignId = "c1", imageUri = image)

    // --- ida e volta ---

    @Test fun encodeAndDecodeRoundTrip() {
        val bytes = jpeg(256, 200, pad = 5_000)
        assertArrayEquals(bytes, decodePhoto(encodePhoto(bytes)))
    }

    @Test fun encodedPhotoSurvivesTheNetworkLine() {
        // Bytes que viram "+" e "/" em base64 comum: o formato seguro para URL não os usa, e a linha não incha.
        val bytes = jpeg(256, 256) + ByteArray(300) { (it * 37).toByte() }
        val data = encodePhoto(bytes)
        assertTrue(data.none { it == '+' || it == '/' || it == '=' })
        val msg = ClientMsg.PushPhoto("4821", "u1", "Ana", "ficha-1", data)
        assertEquals(msg, parseClientMsg(msg.encode()))
    }

    // --- código (hash) ---

    @Test fun hashIsStableAndTellsPhotosApart() {
        val a = jpeg(256, 256)
        val b = jpeg(256, 255)
        assertEquals(photoHash(a), photoHash(a.copyOf()))
        assertNotEquals(photoHash(a), photoHash(b))
        assertEquals(16, photoHash(a).length)
        assertEquals(photoFingerprint("file:///x/portraits/a.jpg"), photoFingerprint("file:///x/portraits/a.jpg"))
        assertNotEquals(photoFingerprint("file:///x/portraits/a.jpg"), photoFingerprint("file:///x/portraits/b.jpg"))
    }

    // --- o mestre confere o que chega ---

    @Test fun smallRealJpegsAreAccepted() {
        assertNotNull(decodePhoto(encodePhoto(jpeg(256, 256))))
        assertNotNull(decodePhoto(encodePhoto(jpeg(PHOTO_ACCEPT_PX, PHOTO_ACCEPT_PX))))
        assertNotNull(decodePhoto(encodePhoto(jpeg(200, 150, sof = 0xC2)))) // JPEG progressivo
    }

    @Test fun garbageIsIgnored() {
        assertNull(decodePhoto(""))
        assertNull(decodePhoto("isto não é base64 !!!"))
        assertNull(decodePhoto(encodePhoto("hello world, não sou uma foto".toByteArray())))
        assertNull(decodePhoto(encodePhoto(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0xFF.toByte(), 0xD9.toByte())))) // PNG
    }

    @Test fun truncatedOrHeaderlessJpegsAreIgnored() {
        assertNull(decodePhoto(encodePhoto(jpeg(256, 256, end = false)))) // sem o fim do arquivo
        val whole = jpeg(256, 256)
        assertNull(decodePhoto(encodePhoto(whole.copyOf(8))))             // cortado antes das medidas
        assertNull(decodePhoto(encodePhoto(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())))) // sem medidas
    }

    @Test fun hugeDimensionsAndZeroAreIgnored() {
        assertNull(decodePhoto(encodePhoto(jpeg(PHOTO_ACCEPT_PX + 1, 100))))
        assertNull(decodePhoto(encodePhoto(jpeg(4000, 4000))))
        assertNull(decodePhoto(encodePhoto(jpeg(0, 0))))
    }

    @Test fun aGiantPhotoIsIgnored() {
        val big = jpeg(256, 256, pad = PHOTO_MAX_BYTES) // passa do limite de bytes mesmo com medidas boas
        assertTrue(big.size > PHOTO_MAX_BYTES)
        assertNull(decodePhoto(encodePhoto(big)))
        assertNull(decodePhoto("A".repeat(MAX_PHOTO_B64 + 1)))
    }

    @Test fun jpegSizeReadsTheHeaderAfterOtherSegments() {
        assertEquals(320 to 240, jpegSize(jpeg(320, 240, pad = 100)))
        assertNull(jpegSize(ByteArray(0)))
        assertNull(jpegSize(byteArrayOf(1, 2, 3, 4, 5)))
    }

    // --- linha e nome de arquivo ---

    @Test fun badPhotoLinesAreIgnored() {
        assertNull(parseClientMsg("IMG|4821|u1|Ana|ficha-1|abc"))                // faltou a senha
        assertNull(parseClientMsg("IMG|4821||Ana|ficha-1|abc|"))                  // sem dono
        assertNull(parseClientMsg("IMG|4821|u1|Ana|..%2F..%2Fetc|abc|"))          // id de ficha com barras
        assertNull(parseClientMsg("IMG|4821|u1|Ana||abc|"))                       // sem id de ficha
        assertNotNull(parseClientMsg("IMG|4821|u1|Ana|ficha-1|abc|"))
    }

    @Test fun onlyPlainIdsBecomeFileNames() {
        assertEquals("abc-123_X", safeId("abc-123_X"))
        assertNull(safeId(""))
        assertNull(safeId("a/b"))
        assertNull(safeId("a..b"))
        assertNull(safeId("ação"))
        assertNull(safeId("x".repeat(65)))
        assertEquals("recv-u1-s1-abcd.jpg", receivedPhotoFileName("u1", "s1", "abcd"))
        assertNull(receivedPhotoFileName("../u1", "s1", "abcd"))
        assertEquals("recv-u1-s1-", receivedPhotoPrefix("u1", "s1"))
        // O nome muda quando a foto muda, e o prefixo é o mesmo (é por ele que as fotos antigas são apagadas).
        val n1 = receivedPhotoFileName("u1", "s1", photoHash(jpeg(10, 10)))!!
        val n2 = receivedPhotoFileName("u1", "s1", photoHash(jpeg(11, 10)))!!
        assertNotEquals(n1, n2)
        assertTrue(n1.startsWith("recv-u1-s1-") && n2.startsWith("recv-u1-s1-"))
    }

    // --- cópia do mestre ---

    @Test fun receivedPhotoStaysWhenTheSheetIsMergedAgain() {
        val master = listOf(sheet("s1", image = "file:///portraits/recv-u1-s1-aa.jpg"))
        // A ficha que o jogador manda nunca leva o endereço da imagem dele; mesmo que levasse, não vale.
        val merged = mergeReceivedSheet(master, sheet("s1", image = "content://galeria/foto").copy(name = "Ana, a Ágil"), "c1", "u1")!!
        assertEquals("file:///portraits/recv-u1-s1-aa.jpg", merged.single().imageUri)
        assertEquals("Ana, a Ágil", merged.single().name)
    }

    @Test fun aNewSheetEntersWithThePhotoThatArrivedFirst() {
        val merged = mergeReceivedSheet(emptyList(), sheet("s9", image = "content://galeria/foto"), "c1", "u1", "file:///portraits/recv-u1-s9-bb.jpg")!!
        assertEquals("file:///portraits/recv-u1-s9-bb.jpg", merged.single().imageUri)
        val without = mergeReceivedSheet(emptyList(), sheet("s9", image = "content://galeria/foto"), "c1", "u1")!!
        assertEquals("", without.single().imageUri)
    }

    @Test fun anotherPlayerCannotTakeOverASheetThroughTheMerge() {
        val master = listOf(sheet("s1", image = "file:///portraits/recv-u1-s1-aa.jpg"))
        assertNull(mergeReceivedSheet(master, sheet("s1"), "c1", "u2", "file:///outra.jpg"))
    }

    // --- conversa em localhost ---

    @Test fun playerPushesPhotosOverTheNetwork() {
        val got = LinkedBlockingQueue<ClientMsg.PushPhoto>()
        val host = TableHost("4821", post, { _, _ -> }, { }, info.encode(), onPushPhoto = { got.add(it) })
        assertEquals(null, host.start(0))
        try {
            val results = LinkedBlockingQueue<PhotoPushResult>()
            val a = encodePhoto(jpeg(256, 256))
            val b = encodePhoto(jpeg(200, 100))
            pushPhotos("127.0.0.1", host.boundPort, "4821", "u1", "Ana", listOf("s-a" to a, "s-b" to b), post) { results.add(it) }
            assertEquals(PhotoPushResult.Done(setOf("s-a", "s-b")), results.poll(5, TimeUnit.SECONDS))
            val first = got.poll(5, TimeUnit.SECONDS)!!
            assertEquals("s-a", first.sheetId)
            assertEquals("u1", first.userId)
            assertNotNull(decodePhoto(first.data))
            assertEquals("s-b", got.poll(5, TimeUnit.SECONDS)?.sheetId)

            pushPhotos("127.0.0.1", host.boundPort, "0000", "u1", "Ana", listOf("s-c" to a), post) { results.add(it) }
            assertEquals(PhotoPushResult.Denied, results.poll(5, TimeUnit.SECONDS))
            assertTrue(got.isEmpty())
        } finally {
            host.stop()
        }
    }

    @Test fun garbagePhotoReachesTheHandlerButFailsTheCheck() {
        val got = LinkedBlockingQueue<ClientMsg.PushPhoto>()
        val host = TableHost("4821", post, { _, _ -> }, { }, info.encode(), onPushPhoto = { got.add(it) })
        assertEquals(null, host.start(0))
        try {
            val results = LinkedBlockingQueue<PhotoPushResult>()
            pushPhotos("127.0.0.1", host.boundPort, "4821", "u1", "Ana", listOf("s-a" to "lixo-que-nao-e-foto"), post) { results.add(it) }
            assertEquals(PhotoPushResult.Done(setOf("s-a")), results.poll(5, TimeUnit.SECONDS))
            // A conversa só entrega; quem decide se serve é decodePhoto, e o mestre ignora o que não passa.
            assertNull(decodePhoto(got.poll(5, TimeUnit.SECONDS)!!.data))
        } finally {
            host.stop()
        }
    }

    @Test fun aGiantPhotoLineMakesTheHostHangUpWithoutDeliveringIt() {
        val got = LinkedBlockingQueue<ClientMsg.PushPhoto>()
        val host = TableHost("4821", post, { _, _ -> }, { }, info.encode(), onPushPhoto = { got.add(it) })
        assertEquals(null, host.start(0))
        try {
            Socket("127.0.0.1", host.boundPort).use { socket ->
                socket.soTimeout = 5000
                socket.getOutputStream().write(("IMG|4821|u1|Ana|s-a|" + "x".repeat(MAX_PHOTO_LINE + 10) + "|\n").toByteArray())
                socket.getOutputStream().flush()
                assertNull(socket.getInputStream().bufferedReader().readLine()) // o mestre fechou a conexão, sem OK
            }
            assertTrue(got.isEmpty())
        } finally {
            host.stop()
        }
    }

    @Test fun anOldMasterThatHangsUpJustMeansNoConfirmation() {
        // Mestre de versão antiga: não conhece "IMG" e fecha a conexão sem responder. Simulado com um servidor que só lê e fecha.
        val server = java.net.ServerSocket(0)
        val t = Thread { runCatching { server.accept().use { it.getInputStream().bufferedReader().readLine() } } }.apply { isDaemon = true; start() }
        try {
            val results = LinkedBlockingQueue<PhotoPushResult>()
            pushPhotos("127.0.0.1", server.localPort, "4821", "u1", "Ana", listOf("s-a" to encodePhoto(jpeg(256, 256))), post) { results.add(it) }
            assertEquals(PhotoPushResult.Done(emptySet()), results.poll(5, TimeUnit.SECONDS))
        } finally {
            t.join(2000)
            server.close()
        }
    }

    @Test fun noPhotosMeansNothingToConfirm() {
        assertFalse(PhotoPushResult.Done(emptySet()).sheetIds.isNotEmpty())
    }
}
