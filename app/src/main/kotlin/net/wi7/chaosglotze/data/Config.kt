package net.wi7.chaosglotze.data

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.OkHttpClient
import okhttp3.Request

/** How the logo of one conference is shown. Everything is optional; missing values are worked out from the picture. */
@Serializable
data class LogoStyle(
    /** "#rrggbb" behind the logo. */
    val background: String? = null,
    /** Share of the tile the logo may fill, 1 = up to the edge. */
    val scale: Float? = null,
    /** Replaces the logo of the API. */
    val url: String? = null,
)

/** `site/config/conferences.json`: ships with the app and is refreshed from the website, so it can be patched any time. */
@Serializable
data class AppConfig(val version: Int = 0, val logos: Map<String, LogoStyle> = emptyMap(), val rooms: List<String> = emptyList()) {
    private val roomPatterns by lazy { rooms.mapNotNull { runCatching { Regex(it, RegexOption.IGNORE_CASE) }.getOrNull() } }

    fun isRoom(tag: String) = roomPatterns.any { it.matches(tag) }

    companion object {
        fun parse(json: String): AppConfig? = runCatching { AppJson.decodeFromString<AppConfig>(json) }.getOrNull()
    }
}

class ConfigStore(bundled: String, private val cache: File, private val http: OkHttpClient) {
    private val _config = MutableStateFlow(
        listOfNotNull(AppConfig.parse(bundled), runCatching { cache.readText() }.getOrNull()?.let(AppConfig::parse))
            .maxByOrNull { it.version } ?: AppConfig(),
    )
    val config: StateFlow<AppConfig> = _config

    /** Quietly keeps the known configuration when the website cannot be reached or sends nonsense. */
    suspend fun refresh() = withContext(Dispatchers.IO) {
        runCatching {
            val text = http.newCall(Request.Builder().url(URL).build()).execute().use { if (it.isSuccessful) it.body!!.string() else return@runCatching }
            val fresh = AppConfig.parse(text)?.takeIf { it.version >= _config.value.version } ?: return@runCatching
            cache.writeText(text)
            _config.value = fresh
        }
        Unit
    }

    private companion object {
        const val URL = "https://chaosglotze.wi7.net/config/conferences.json"
    }
}
