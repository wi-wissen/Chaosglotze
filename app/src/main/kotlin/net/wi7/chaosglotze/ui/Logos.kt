package net.wi7.chaosglotze.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.toBitmap
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import net.wi7.chaosglotze.data.Conference
import net.wi7.chaosglotze.data.LogoAnalysis
import net.wi7.chaosglotze.data.LogoStyle

data class Logo(val image: ImageBitmap, val background: Color, val scale: Float)

private val ready = ConcurrentHashMap<Pair<String, LogoStyle?>, Logo>()

/** Finished logos survive a restart; SVGs in particular take a TV a noticeable moment. */
private const val KEEP_MS = 30L * 24 * 60 * 60 * 1000

/** Only for the calculation; downloads may run side by side. */
private val twoAtATime = Semaphore(2)

@Composable
fun rememberLogo(conference: Conference): Logo? {
    val style = LocalAppConfig.current.logos[conference.acronym]
    val url = style?.url ?: conference.logoUrl ?: return null
    val context = LocalContext.current
    val logo by produceState(ready[url to style], url, style) {
        if (value == null) value = withContext(Dispatchers.Default) { load(context, url, style) }?.also { ready[url to style] = it }
    }
    return logo
}

private suspend fun load(context: Context, url: String, style: LogoStyle?): Logo? {
    val file = File(context.cacheDir, "logos/${(url to style).toString().toByteArray().let(UUID::nameUUIDFromBytes)}")
    read(file)?.let { return it }
    val request = ImageRequest.Builder(context).data(url).size(480, 270).precision(Precision.INEXACT).allowHardware(false).build()
    val image = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image ?: return null
    return twoAtATime.withPermit { logoOf(image.toBitmap(), style) }?.also { runCatching { write(file, it) } }
}

/** First line: background and scale, then the picture as PNG. */
private fun write(file: File, logo: Logo) {
    file.parentFile?.mkdirs()
    val tmp = File(file.path + ".tmp")
    tmp.outputStream().buffered().use {
        it.write("${logo.background.toArgb()} ${logo.scale}\n".toByteArray())
        logo.image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
    }
    tmp.renameTo(file)
}

private fun read(file: File): Logo? = runCatching {
    if (!file.exists() || System.currentTimeMillis() - file.lastModified() > KEEP_MS) return null
    val bytes = file.readBytes()
    val end = bytes.indexOf('\n'.code.toByte())
    val (background, scale) = String(bytes, 0, end).split(' ')
    Logo(BitmapFactory.decodeByteArray(bytes, end + 1, bytes.size - end - 1).asImageBitmap(), Color(background.toInt()), scale.toFloat())
}.getOrNull()

/** Crops empty margins and combines the configured look with the one worked out from the pixels. */
fun logoOf(source: Bitmap, style: LogoStyle?): Logo? {
    val pixels = IntArray(source.width * source.height)
    source.getPixels(pixels, 0, source.width, 0, 0, source.width, source.height)
    val look = LogoAnalysis.analyse(pixels, source.width, source.height) ?: return null
    val cropped = Bitmap.createBitmap(source, look.left, look.top, look.right - look.left, look.bottom - look.top)
    val background = style?.background?.let { runCatching { android.graphics.Color.parseColor(it) }.getOrNull() } ?: look.background
    return Logo(cropped.asImageBitmap(), Color(background), (style?.scale ?: look.scale).coerceIn(0.2f, 1f))
}
