package net.wi7.chaosglotze.ui

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.coroutines.delay
import net.wi7.chaosglotze.R
import net.wi7.chaosglotze.data.Topic

/** Fixed "now" for screenshot tests. */
val LocalFixedNow = staticCompositionLocalOf<Instant?> { null }

@Composable
fun rememberNow(): Instant {
    LocalFixedNow.current?.let { return it }
    val now by produceState(Instant.now()) {
        while (true) {
            delay(15_000)
            value = Instant.now()
        }
    }
    return now
}

/** Time of day in the TV's own time zone and 12/24 hour setting. */
@Composable
fun clock(at: Instant): String {
    val pattern = if (DateFormat.is24HourFormat(LocalContext.current)) "HH:mm" else "h:mm a"
    return remember(at, pattern) { DateTimeFormatter.ofPattern(pattern, Locale.getDefault()).format(at.atZone(ZoneId.systemDefault())) }
}

/** "23:00 Uhr", with the date in front once it is not from the last hours any more. */
@Composable
fun startTime(at: Instant): String {
    val time = stringResource(R.string.time_at, clock(at))
    return if (rememberNow().epochSecond - at.epochSecond < 20 * 3600) time else remember(at) { date(at) } + ", " + time
}

fun date(at: Instant): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.getDefault()).format(at.atZone(ZoneId.systemDefault()))

/** 75 -> "1:15", 3723 -> "1:02:03". */
fun duration(seconds: Long): String {
    val s = seconds.coerceAtLeast(0)
    val h = s / 3600
    val m = s % 3600 / 60
    return if (h > 0) "%d:%02d:%02d".format(Locale.ROOT, h, m, s % 60) else "%d:%02d".format(Locale.ROOT, m, s % 60)
}

@Composable
fun minutes(seconds: Long): String = stringResource(R.string.minutes, ((seconds + 30) / 60).toInt())

/** "deu" -> "de": not every system knows names for the three-letter codes. */
private val shortCodes by lazy { Locale.getISOLanguages().associateBy { Locale.forLanguageTag(it).isO3Language } }

/** "deu" -> "Deutsch" in the TV's language; "deu-eng" -> "Deutsch, Englisch". */
fun languageName(code: String): String = code.split('-').filter { it.isNotBlank() }.joinToString(", ") { part ->
    Locale.forLanguageTag(shortCodes[part] ?: part).getDisplayLanguage(Locale.getDefault()).ifBlank { part }
        .replaceFirstChar { it.titlecase(Locale.getDefault()) }
}

@Composable
fun topicName(tag: String): String = when (Topic.of(tag)) {
    Topic.SECURITY -> stringResource(R.string.topic_security)
    Topic.SOCIETY -> stringResource(R.string.topic_society)
    Topic.HARDWARE -> stringResource(R.string.topic_hardware)
    Topic.ART -> stringResource(R.string.topic_art)
    Topic.SCIENCE -> stringResource(R.string.topic_science)
    Topic.CLIMATE -> stringResource(R.string.topic_climate)
    Topic.COMMUNITY -> stringResource(R.string.topic_community)
    Topic.ENTERTAINMENT -> stringResource(R.string.topic_entertainment)
    null -> tag
}
