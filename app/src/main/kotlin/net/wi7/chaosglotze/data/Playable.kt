package net.wi7.chaosglotze.data

/** One file or stream. [height] is null for adaptive streams and when the API does not know it. */
data class Source(val url: String, val mimeType: String, val height: Int?)

/** One version of a video (language, translation, slides), with its files from best to worst. */
data class Version(val kind: Kind, val label: String, val sources: List<Source>) {
    enum class Kind { TALK, SLIDES, ORIGINAL, TRANSLATION, AUDIO }
}

data class Subtitle(val url: String, val mimeType: String, val language: String)

/** Everything the player needs. [event] is set when progress and bookmarks can be stored for it. */
data class Playable(
    val key: String,
    val title: String,
    val context: String,
    val subLine: String,
    val live: Boolean,
    val versions: List<Version>,
    val subtitles: List<Subtitle> = emptyList(),
    val event: Event? = null,
    val startSeconds: Long = 0,
    val durationSeconds: Long = 0,
)

object Playables {
    /** Languages offered in the settings: the ones media.ccc.de has translations or talks in. */
    val LANGUAGES = listOf("deu", "eng", "fra", "spa", "por", "ita")

    fun originalLanguage(event: Event): String? = event.originalLanguage?.substringBefore('-')?.takeIf { it.isNotBlank() }

    /** The original when the user wants no particular language or understands it, otherwise the first wanted one there is. */
    fun audioLanguage(original: String?, available: Collection<String>, wanted: List<String>): String? =
        if (original in wanted) original else wanted.firstOrNull { it in available } ?: original

    /** The language to start [p] in and the file that has it. The original of a stream is unknown, so streams start as they are. */
    fun start(p: Playable, wanted: List<String>): Pair<Version, String?> {
        val first = p.versions.first()
        val event = p.event ?: return first to null
        val talks = p.versions.filter { it.kind == Version.Kind.TALK }
        val language = audioLanguage(originalLanguage(event), talks.flatMap { it.label.split('-') }, wanted)
        return (talks.firstOrNull { language in it.label.split('-') } ?: first) to language
    }

    private const val HLS = "application/x-mpegURL"

    /** Lower is better: MP4 (H.264) plays on every TV, WebM on most, AV1 only on newer ones. */
    private fun formatRank(mime: String) = when {
        mime.startsWith("video/mp4") -> 0
        "av01" in mime -> 2
        mime.startsWith("video/webm") -> 1
        else -> 3
    }

    /**
     * Versions of a released talk. The file with the most languages comes first (it carries all audio tracks);
     * among equals the original language wins. Slides-only recordings come last.
     */
    fun versions(event: Event): List<Version> = event.recordings
        .filter { it.mimeType.startsWith("video/") && !it.url.isNullOrBlank() }
        .groupBy { isSlides(it) to it.language.orEmpty() }
        .map { (key, files) ->
            val best = files.groupBy { height(it) }.map { (h, sameHeight) ->
                val r = sameHeight.minBy { formatRank(it.mimeType) }
                Source(r.url!!, r.mimeType.substringBefore(';'), h)
            }.sortedByDescending { it.height }
            Version(if (key.first) Version.Kind.SLIDES else Version.Kind.TALK, key.second, best)
        }
        .sortedWith(
            compareBy<Version> { it.kind }
                .thenByDescending { it.label.split('-').size }
                .thenByDescending { it.label == event.originalLanguage },
        )
        .let(::withoutContained)

    /** A "deu-eng" file already carries both audio tracks, so the single-language files add nothing. */
    private fun withoutContained(versions: List<Version>): List<Version> {
        val first = versions.firstOrNull() ?: return versions
        val languages = first.label.split('-')
        return versions.filter { it === first || it.kind != first.kind || !languages.containsAll(it.label.split('-')) }
    }

    private fun isSlides(r: Recording) = r.folder.orEmpty().startsWith("slides", ignoreCase = true)

    private fun height(r: Recording) = r.height?.takeIf { it > 0 } ?: if (r.highQuality == true) 1080 else 576

    /** One subtitle file per language, WebVTT preferred. */
    fun subtitles(event: Event): List<Subtitle> = event.recordings
        .filter { (it.mimeType == "text/vtt" || it.mimeType == "application/x-subrip") && !it.url.isNullOrBlank() }
        .groupBy { it.language.orEmpty() }
        .map { (lang, files) -> files.minBy { if (it.mimeType == "text/vtt") 0 else 1 }.let { Subtitle(it.url!!, it.mimeType, lang) } }
        .sortedByDescending { it.language == event.originalLanguage }

    fun ofEvent(event: Event, subLine: String, startSeconds: Long) = Playable(
        key = event.guid, title = event.title, context = event.conferenceTitle.orEmpty(), subLine = subLine, live = false,
        versions = versions(event), subtitles = subtitles(event), event = event,
        startSeconds = startSeconds, durationSeconds = event.seconds,
    )

    /** Streams of a room: original first, then translations, then slides. Audio only when there is no video. */
    fun liveVersions(room: LiveRoom): List<Version> {
        val video = room.streams.mapNotNull { s ->
            // Audio streams carry an "hls" URL, too.
            if (s.type == "audio") return@mapNotNull null
            val url = s.url("hls") ?: return@mapNotNull null
            val kind = when {
                s.type == "slides" -> Version.Kind.SLIDES
                s.isTranslated -> Version.Kind.TRANSLATION
                else -> Version.Kind.ORIGINAL
            }
            Version(kind, translationLabel(s), listOf(Source(url, HLS, null)))
        }.distinctBy { it.sources.first().url }.sortedWith(compareBy { listOf(1, 3, 0, 2, 4)[it.kind.ordinal] })
        if (video.isNotEmpty()) return video
        return room.streams.mapNotNull { s ->
            val (proto, mime) = listOf("hls" to HLS, "mp3" to "audio/mpeg", "opus" to "audio/ogg").firstOrNull { s.url(it.first) != null } ?: return@mapNotNull null
            Version(Version.Kind.AUDIO, translationLabel(s), listOf(Source(s.url(proto)!!, mime, null)))
        }
    }

    /** "Saal 1 FullHD Video (English)" -> "English". */
    private fun translationLabel(s: LiveStream): String =
        if (s.isTranslated) s.display.substringAfterLast('(', "").substringBeforeLast(')').ifBlank { s.slug } else ""

    fun ofRoom(conference: LiveConference, room: LiveRoom) = Playable(
        key = "live:${conference.slug}:${room.slug}", title = room.current?.title ?: room.display,
        context = conference.conference, subLine = listOfNotNull(room.display, room.current?.speaker).distinct().joinToString(" · "),
        live = true, versions = liveVersions(room),
    )

    /** ReLive dumps start 15 minutes before the scheduled talk; playback starts [RELIVE_SKIP_SECONDS] in. */
    const val RELIVE_SKIP_SECONDS = 14 * 60L

    fun ofRelive(talk: ReliveTalk) = Playable(
        key = "relive:${talk.conference}:${talk.id}", title = talk.title, context = "ReLive", subLine = talk.room, live = false,
        versions = listOf(Version(Version.Kind.ORIGINAL, "", listOf(Source(talk.playlist, HLS, null)))),
        startSeconds = RELIVE_SKIP_SECONDS, durationSeconds = talk.durationSeconds,
    )
}
