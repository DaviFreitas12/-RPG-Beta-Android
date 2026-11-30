package com.example.rpgsombrio.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.example.rpgsombrio.engine.PHOTO_JPEG_QUALITY
import com.example.rpgsombrio.engine.PHOTO_MAX_BYTES
import com.example.rpgsombrio.engine.PHOTO_MAX_PX
import com.example.rpgsombrio.engine.photoHash
import com.example.rpgsombrio.engine.receivedPhotoFileName
import com.example.rpgsombrio.engine.receivedPhotoPrefix
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val PORTRAIT_MAX_PX = 512

/** Decodifica a imagem já reduzida (sem carregar o original inteiro na memória). */
private fun decodeScaled(context: Context, uri: Uri, maxPx: Int): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= maxPx && bounds.outHeight / (sample * 2) >= maxPx) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
}.getOrNull()

/** Copia o retrato escolhido para o armazenamento do app, reduzido; o URI da galeria deixa de ser necessário. */
internal fun importPortrait(context: Context, source: Uri): String? {
    val bitmap = decodeScaled(context, source, PORTRAIT_MAX_PX) ?: return null
    val dir = File(context.filesDir, "portraits").apply { mkdirs() }
    val file = File(dir, "${UUID.randomUUID()}.jpg")
    return runCatching {
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        Uri.fromFile(file).toString()
    }.getOrNull()
}

/**
 * O retrato como vai ao mestre (0.10.17): no máximo [PHOTO_MAX_PX] px no lado maior, em JPEG de qualidade [PHOTO_JPEG_QUALITY]
 * (a casa de 10 a 25 KB). Se mesmo assim passar de [PHOTO_MAX_BYTES], baixa a qualidade até caber. Devolve null se a imagem
 * não puder ser lida (arquivo apagado, permissão da galeria perdida) ou não couber. Só se confirma no aparelho (usa Bitmap).
 */
internal fun portraitBytesForSync(context: Context, uriString: String): ByteArray? = runCatching {
    val source = decodeScaled(context, Uri.parse(uriString), PHOTO_MAX_PX) ?: return@runCatching null
    val longest = maxOf(source.width, source.height)
    val bitmap = if (longest <= PHOTO_MAX_PX) source else {
        val factor = PHOTO_MAX_PX.toFloat() / longest
        Bitmap.createScaledBitmap(
            source, (source.width * factor).toInt().coerceAtLeast(1), (source.height * factor).toInt().coerceAtLeast(1), true
        )
    }
    fun jpeg(quality: Int) = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
    var quality = PHOTO_JPEG_QUALITY
    var bytes = jpeg(quality)
    while (bytes.size > PHOTO_MAX_BYTES && quality > 30) { quality -= 15; bytes = jpeg(quality) }
    bytes.takeIf { it.size <= PHOTO_MAX_BYTES }
}.getOrNull()

/**
 * Mestre: guarda a foto recebida de uma ficha (0.10.17) na pasta de retratos do app e devolve o endereço dela. O nome tem o
 * código da foto, então o endereço muda a cada foto nova (a tela só recarrega a imagem quando o endereço muda); as fotos
 * antigas da mesma ficha são apagadas. Devolve null se o dono ou a ficha tiverem um id estranho ou se não der para gravar.
 * Os bytes já devem ter passado por `decodePhoto`.
 */
internal fun saveReceivedPortrait(context: Context, userId: String, sheetId: String, bytes: ByteArray): String? {
    val name = receivedPhotoFileName(userId, sheetId, photoHash(bytes)) ?: return null
    val prefix = receivedPhotoPrefix(userId, sheetId) ?: return null
    val dir = File(context.filesDir, "portraits").apply { mkdirs() }
    return runCatching {
        val file = File(dir, name)
        file.writeBytes(bytes)
        dir.listFiles()?.filter { it.name.startsWith(prefix) && it.name != name }?.forEach { it.delete() }
        Uri.fromFile(file).toString()
    }.getOrNull()
}

/** Remove o arquivo do retrato somente se ele foi criado pelo app (nunca arquivos da galeria). */
internal fun deletePortraitFile(context: Context, uriString: String) {
    if (uriString.isBlank()) return
    runCatching {
        val path = Uri.parse(uriString).takeIf { it.scheme == "file" }?.path ?: return
        val file = File(path)
        if (file.parentFile == File(context.filesDir, "portraits")) file.delete()
    }
}

@Composable
internal fun Portrait(uriString: String, name: String, size: androidx.compose.ui.unit.Dp = 64.dp) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val bitmap by produceState<Bitmap?>(null, uriString) {
        value = withContext(Dispatchers.IO) { decodeScaled(context, Uri.parse(uriString), 256) }
    }
    bitmap?.let {
        Image(bitmap = it.asImageBitmap(), contentDescription = "Retrato de $name",
            modifier = Modifier.size(size).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
    }
}
