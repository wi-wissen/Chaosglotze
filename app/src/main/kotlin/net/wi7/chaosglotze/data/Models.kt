package net.wi7.chaosglotze.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

// Public API of media.ccc.de (https://github.com/voc/voctoweb, app/views/public).

@Serializable
data class ConferenceList(val conferences: List<Conference> = emptyList())

@Serializable
data class Conference(
    val acronym: String,
    val title: String? = null,
    /** Path in the "browse" tree of the website, e.g. "congress/2023". */
    val slug: String? = null,
    val description: String? = null,
    @SerialName("logo_url") val logoUrl: String? = null,
    @SerialName("event_last_released_at") val lastReleasedAt: String? = null,
    val events: List<Event> = emptyList(),
) {
    val name get() = title?.takeIf { it.isNotBlank() } ?: acronym
}

@Serializable
data class EventList(val events: List<Event> = emptyList())

@Serializable
data class Event(
    val guid: String,
    val title: String = "",
    val subtitle: String? = null,
    val description: String? = null,
    @SerialName("original_language") val originalLanguage: String? = null,
    val persons: List<String?> = emptyList(),
    val tags: List<String?> = emptyList(),
    @SerialName("view_count") val viewCount: Int = 0,
    val date: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    val duration: Long? = null,
    @SerialName("thumb_url") val thumbUrl: String? = null,
    @SerialName("poster_url") val posterUrl: String? = null,
    /** Strip of 1000 columns, one per time slice: shows at a glance where the picture (slide) changes. */
    @SerialName("timeline_url") val timelineUrl: String? = null,
    /** WebVTT whose cues point into sprite sheets with preview frames. */
    @SerialName("thumbnails_url") val thumbnailsUrl: String? = null,
    @SerialName("conference_title") val conferenceTitle: String? = null,
    @SerialName("conference_url") val conferenceUrl: String? = null,
    val recordings: List<Recording> = emptyList(),
) {
    val seconds get() = duration ?: 0L
    val speakers get() = persons.filterNotNull().filter { it.isNotBlank() }.joinToString(", ")
    val conferenceAcronym get() = conferenceUrl?.trimEnd('/')?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
}

@Serializable
data class Recording(
    @SerialName("mime_type") val mimeType: String = "",
    val language: String? = null,
    val folder: String? = null,
    @SerialName("high_quality") val highQuality: Boolean? = null,
    val width: Int? = null,
    val height: Int? = null,
    @SerialName("recording_url") val url: String? = null,
)

// Live streams: https://streaming.media.ccc.de/streams/v2.json (https://github.com/voc/streaming-website).

@Serializable
data class LiveConference(
    val conference: String = "",
    val slug: String = "",
    val isCurrentlyStreaming: Boolean = false,
    val groups: List<LiveGroup> = emptyList(),
)

@Serializable
data class LiveGroup(val group: String? = null, val rooms: List<LiveRoom> = emptyList())

@Serializable
data class LiveRoom(
    val slug: String = "",
    val display: String = "",
    val thumb: String? = null,
    val poster: String? = null,
    /** PHP delivers an object, or null/false/[] when there is none, so the members are read leniently. */
    val talks: JsonElement? = null,
    val streams: List<LiveStream> = emptyList(),
) {
    /** Current picture of the stream; the address stays the same, so [minute] keeps image caches from freezing it. */
    fun picture(minute: Long): String? = (poster ?: thumb)?.withScheme()?.let { it + (if ('?' in it) "&" else "?") + "t=" + minute }

    val current by lazy { LiveTalk.parse((talks as? JsonObject)?.get("current")) }
    val next by lazy { LiveTalk.parse((talks as? JsonObject)?.get("next")) }
}

@Serializable
data class LiveStream(
    val slug: String = "",
    val display: String = "",
    val type: String = "",
    val isTranslated: Boolean = false,
    /** Object keyed by protocol ("hls", "webm", "mp3", ...); an empty PHP array when there is none. */
    val urls: JsonElement? = null,
) {
    fun url(proto: String): String? = ((urls as? JsonObject)?.get(proto) as? JsonObject)?.string("url")?.withScheme()
}

data class LiveTalk(
    val title: String,
    val speaker: String?,
    val startSeconds: Long,
    val endSeconds: Long,
    val track: String? = null,
) {
    companion object {
        fun parse(e: JsonElement?): LiveTalk? {
            val o = e as? JsonObject ?: return null
            if (o.string("special") != null) return null
            val title = o.string("title")?.takeIf { it.isNotBlank() } ?: return null
            return LiveTalk(title, o.string("speaker")?.takeIf { it.isNotBlank() }, o.long("start") ?: 0, o.long("end") ?: 0, o.string("track"))
        }
    }
}

/** One entry of a ReLive index (raw stream dump of a talk, available minutes after it, before the real release). */
data class ReliveTalk(
    val id: String,
    val guid: String?,
    val title: String,
    val room: String,
    val startSeconds: Long,
    val durationSeconds: Long,
    val status: String,
    val playlist: String,
    val thumbnail: String?,
    val conference: String,
) {
    val isLive get() = status == "live"
}
