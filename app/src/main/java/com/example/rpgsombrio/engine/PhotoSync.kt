package com.example.rpgsombrio.engine

import java.security.MessageDigest
import java.util.Base64

// ---------------------------------------------------------------------------------------------
// Foto da ficha chega ao mestre (0.10.17). Kotlin puro, sem Android: tudo aqui roda nos testes.
// Só a redução da imagem (Bitmap) fica na tela (`ui/components/Portraits.kt`) e se confirma no celular.
//
// Como viaja: numa mensagem própria `IMG|código|usuário|nome|ficha|dados|senha` (ver ClientMsg.PushPhoto), enviada numa
// conexão à parte, DEPOIS de a ficha ter sido entregue. Assim uma foto grande nunca atrasa nem derruba o envio da ficha, e
// um mestre de versão antiga (que fecha a conexão ao ler uma linha que não conhece) só deixa de mostrar a foto.
// Os dados são o JPEG em base64 "seguro para URL" (sem + nem /), que não incha ao ser codificado na linha.
//
// A foto não precisa de aprovação e não entra no relatório de mudanças. Texto vindo da rede nunca é confiável: tamanho,
// formato e medidas são conferidos aqui antes de qualquer arquivo ser gravado.
// ---------------------------------------------------------------------------------------------

/** Maior lado da foto que o jogador envia, em pixels. */
const val PHOTO_MAX_PX = 256

/** Qualidade do JPEG que o jogador envia (fica na casa de 10 a 25 KB). */
const val PHOTO_JPEG_QUALITY = 70

/** Tamanho máximo da foto já reduzida, em bytes. Acima disso o mestre ignora (e o jogador nem envia). */
const val PHOTO_MAX_BYTES = 64 * 1024

/** O mestre aceita fotos de até este lado, em pixels (folga sobre [PHOTO_MAX_PX]). */
const val PHOTO_ACCEPT_PX = 512

/** Tamanho máximo dos dados em base64 de uma foto de [PHOTO_MAX_BYTES]. */
const val MAX_PHOTO_B64 = (PHOTO_MAX_BYTES + 2) / 3 * 4

/** Tamanho máximo de uma linha `IMG|...` na rede (folga para código, nomes e ids). */
const val MAX_PHOTO_LINE = MAX_PHOTO_B64 + 2_000

/** Intervalo mínimo entre duas tentativas de enviar a mesma foto quando a anterior não foi confirmada (10 min). */
const val PHOTO_RETRY_MS = 10 * 60 * 1000L

/** Um id de ficha ou de usuário que serve de parte de nome de arquivo: letras, números, "-" e "_", de 1 a 64 caracteres. */
fun safeId(id: String): String? =
    id.takeIf { s -> s.length in 1..64 && s.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '-' || it == '_' } }

private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it.toInt() and 0xFF) }

/** Código (hash) da foto: o mesmo conteúdo dá sempre o mesmo código, e conteúdo diferente dá código diferente. */
fun photoHash(bytes: ByteArray): String = hex(MessageDigest.getInstance("SHA-256").digest(bytes)).take(16)

/**
 * Código de uma foto pelo texto que a identifica (o endereço do arquivo no aparelho do jogador). Como cada retrato escolhido
 * vira um arquivo novo, trocar a foto troca o endereço; assim dá para saber "mudou?" sem reler nem reduzir a imagem a cada 20 s.
 */
fun photoFingerprint(source: String): String = photoHash(source.toByteArray(Charsets.UTF_8))

/** Os bytes do JPEG como vão na linha: base64 seguro para URL, sem preenchimento. */
fun encodePhoto(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

/**
 * Lê os dados de uma foto recebida. Devolve os bytes do JPEG, ou null se não for uma imagem pequena de verdade: base64
 * inválido, grande demais, não começa e termina como JPEG, ou com medidas fora de 1 a [PHOTO_ACCEPT_PX] pixels.
 */
fun decodePhoto(data: String): ByteArray? {
    if (data.isEmpty() || data.length > MAX_PHOTO_B64) return null
    val bytes = try { Base64.getUrlDecoder().decode(data) } catch (_: IllegalArgumentException) { return null }
    if (bytes.size < 4 || bytes.size > PHOTO_MAX_BYTES) return null
    if (bytes[bytes.size - 2] != 0xFF.toByte() || bytes[bytes.size - 1] != 0xD9.toByte()) return null
    val (w, h) = jpegSize(bytes) ?: return null
    if (w !in 1..PHOTO_ACCEPT_PX || h !in 1..PHOTO_ACCEPT_PX) return null
    return bytes
}

/**
 * Largura e altura de um JPEG, lidas do cabeçalho (sem decodificar a imagem). Null se não começar como JPEG ou se o
 * cabeçalho estiver cortado ou mal formado.
 */
fun jpegSize(b: ByteArray): Pair<Int, Int>? {
    fun u(i: Int) = b[i].toInt() and 0xFF
    if (b.size < 4 || u(0) != 0xFF || u(1) != 0xD8) return null
    var i = 2
    while (i + 3 < b.size) {
        if (u(i) != 0xFF) return null
        val marker = u(i + 1)
        if (marker == 0xFF) { i++; continue }                                  // enchimento
        if (marker == 0xD8 || marker == 0x01 || marker in 0xD0..0xD7) { i += 2; continue } // marcadores sem corpo
        if (marker == 0xD9 || marker == 0xDA) return null                      // fim ou dados da imagem sem achar as medidas
        val length = (u(i + 2) shl 8) or u(i + 3)
        if (length < 2) return null
        if (marker in 0xC0..0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC) {
            if (i + 8 >= b.size) return null
            val height = (u(i + 5) shl 8) or u(i + 6)
            val width = (u(i + 7) shl 8) or u(i + 8)
            return width to height
        }
        i += 2 + length
    }
    return null
}

/**
 * Nome do arquivo da foto recebida pelo mestre: o dono, a ficha e o código da foto. O código no nome faz o endereço mudar a
 * cada foto nova (a tela só recarrega a imagem quando o endereço muda). Null se o dono ou a ficha tiverem caracteres estranhos.
 */
fun receivedPhotoFileName(userId: String, sheetId: String, hash: String): String? {
    val u = safeId(userId) ?: return null
    val s = safeId(sheetId) ?: return null
    val h = safeId(hash) ?: return null
    return "recv-$u-$s-$h.jpg"
}

/** Começo do nome dos arquivos de foto recebida de uma ficha (para apagar os antigos quando chega uma nova). */
fun receivedPhotoPrefix(userId: String, sheetId: String): String? {
    val u = safeId(userId) ?: return null
    val s = safeId(sheetId) ?: return null
    return "recv-$u-$s-"
}
