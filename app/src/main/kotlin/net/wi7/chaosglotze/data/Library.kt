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
    /** Last chosen audio and subtitle language (null = original / off); applies to every following video. */
    val audioLanguage: String? = null,
    val subtitleLanguage: String? = null,
) {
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

    fun setAudioLanguage(language: String?) = change { it.copy(audioLanguage = language) }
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
    }
}
