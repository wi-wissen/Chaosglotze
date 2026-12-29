package net.wi7.chaosglotze.ui

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.toBitmap
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.wi7.chaosglotze.data.Conference
import net.wi7.chaosglotze.data.LogoAnalysis
import net.wi7.chaosglotze.data.LogoStyle

data class Logo(val image: ImageBitmap, val background: Color, val scale: Float)

private val ready = ConcurrentHashMap<Pair<String, LogoStyle?>, Logo>()

@Composable
fun rememberLogo(conference: Conference): Logo? {
    val style = LocalAppConfig.current.logos[conference.acronym]
    val url = style?.url ?: conference.logoUrl ?: return null
    val context = LocalContext.current
    val logo by produceState(ready[url to style], url, style) {
        if (value != null) return@produceState
        val request = ImageRequest.Builder(context).data(url).size(480, 270).precision(Precision.INEXACT).allowHardware(false).build()
        val image = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image ?: return@produceState
        value = withContext(Dispatchers.Default) { logoOf(image.toBitmap(), style) }?.also { ready[url to style] = it }
    }
    return logo
}

/** Crops empty margins and combines the configured look with the one worked out from the pixels. */
fun logoOf(source: Bitmap, style: LogoStyle?): Logo? {
    val pixels = IntArray(source.width * source.height)
    source.getPixels(pixels, 0, source.width, 0, 0, source.width, source.height)
    val look = LogoAnalysis.analyse(pixels, source.width, source.height) ?: return null
    val cropped = Bitmap.createBitmap(source, look.left, look.top, look.right - look.left, look.bottom - look.top)
    val background = style?.background?.let { runCatching { android.graphics.Color.parseColor(it) }.getOrNull() } ?: look.background
    return Logo(cropped.asImageBitmap(), Color(background), (style?.scale ?: look.scale).coerceIn(0.2f, 1f))
}
