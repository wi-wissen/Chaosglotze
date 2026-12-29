package net.wi7.chaosglotze.data

import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

@Serializable
data class Progress(val event: Event, val seconds: Long, val watched: Boolean, val updatedAt: Long)

@Serializable
data class LibraryData(
    val progress: Map<String, Progress> = emptyMap(),
    val bookmarks: List<Event> = emptyList(),
    /** Where ReLive recordings were left, by player key. They have no released event yet, so they get no tile. */
    val positions: Map<String, Long> = emptyMap(),
    /** Languages the user wants to listen to, most wanted first. Empty: always the original. See [Playables.audioLanguage]. */
    val audioLanguages: List<String> = emptyList(),
    /** Last chosen subtitles (null = off); applies to every following video. */
    val subtitleLanguage: String? = null,
) {
    fun isWatched(guid: String) = progress[guid]?.watched == true

    /** Share already played (0..1) of a started talk, else null. */
    fun fraction(event: Event): Float? = progress[event.guid]?.takeIf { !it.watched && it.seconds >= MIN_SECONDS && event.seconds > 0 }
        ?.let { (it.seconds.toFloat() / event.seconds).coerceIn(0f, 1f) }

    fun isBookmarked(guid: String) = bookmarks.any { it.guid == guid }

    val continueWatching
        get() = progress.values.filter { !it.watched && it.seconds >= MIN_SECONDS }.sortedByDescending { it.updatedAt }.map { it.event }

    companion object {
        /** Shorter than this counts as "just looked in". */
        const val MIN_SECONDS = 30L
    }
}

/** Bookmarks, progress and player preferences, kept in one JSON file on the device. */
@OptIn(ExperimentalCoroutinesApi::class)
class Library(private val file: File, private val clock: () -> Long = System::currentTimeMillis) {
    // One writer at a time and in order, so an older state never overwrites a newer one.
    private val writer = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val _data = MutableStateFlow(load())
    val data: StateFlow<LibraryData> = _data

    /** Playing a watched talk again must not take away its mark. */
    fun savePosition(event: Event, seconds: Long, durationSeconds: Long) {
        val reached = durationSeconds > 0 && seconds * 100 >= durationSeconds * WATCHED_PERCENT
        saveProgress(event, if (reached) 0 else seconds, reached || _data.value.isWatched(event.guid))
    }

    fun savePosition(key: String, seconds: Long) = change {
        it.copy(positions = (it.positions - key + (key to seconds)).entries.toList().takeLast(MAX_POSITIONS).associate { e -> e.toPair() })
    }

    fun saveProgress(event: Event, seconds: Long, watched: Boolean) = change {
        val entry = Progress(event.slim(), seconds, watched, clock())
        val all = it.progress + (event.guid to entry)
        it.copy(progress = if (all.size <= MAX_PROGRESS) all else all.entries.sortedByDescending { e -> e.value.updatedAt }.take(MAX_PROGRESS).associate { e -> e.toPair() })
    }

    fun clearProgress(guid: String) = change { it.copy(progress = it.progress - guid) }

    fun toggleBookmark(event: Event) = change {
        if (it.isBookmarked(event.guid)) it.copy(bookmarks = it.bookmarks.filter { b -> b.guid != event.guid })
        else it.copy(bookmarks = listOf(event.slim()) + it.bookmarks)
    }

    fun setAudioLanguages(languages: List<String>) = change { it.copy(audioLanguages = languages) }
    fun setSubtitleLanguage(language: String?) = change { it.copy(subtitleLanguage = language) }

    private fun change(f: (LibraryData) -> LibraryData) {
        _data.updateAndGet(f)
        writer.launch { runCatching { write(_data.value) } }
    }

    private fun write(data: LibraryData) {
        val tmp = File(file.path + ".tmp")
        tmp.writeText(AppJson.encodeToString(data))
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }

    private fun load(): LibraryData =
        runCatching { AppJson.decodeFromString<LibraryData>(file.readText()) }.getOrDefault(LibraryData())

    /** What a tile needs; files and the long description are always loaded fresh. */
    private fun Event.slim() = copy(recordings = emptyList(), description = null)

    private companion object {
        const val MAX_PROGRESS = 500
        const val MAX_POSITIONS = 100
        const val WATCHED_PERCENT = 95
    }
}
