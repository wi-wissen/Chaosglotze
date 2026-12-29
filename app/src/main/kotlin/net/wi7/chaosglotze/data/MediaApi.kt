package net.wi7.chaosglotze.data

import java.io.IOException
import java.time.Year
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Client for the public APIs of media.ccc.de and streaming.media.ccc.de, with a small in-memory cache. */
class MediaApi(private val http: OkHttpClient, private val clock: () -> Long = System::currentTimeMillis) {
    private class Cached(val at: Long, val value: Any)

    private val cache = ConcurrentHashMap<String, Cached>()

    suspend fun conferences(): List<Conference> = cached("conferences", LISTS_MS) {
        AppJson.decodeFromString<ConferenceList>(get("$API/conferences")).conferences
    }

    suspend fun conference(acronym: String): Conference = cached("conference:$acronym", LISTS_MS) {
        AppJson.decodeFromString<Conference>(get("$API/conferences".toHttpUrl().newBuilder().addPathSegment(acronym).build().toString()))
    }

    suspend fun event(guid: String): Event = cached("event:$guid", LISTS_MS) {
        AppJson.decodeFromString<Event>(get("$API/events".toHttpUrl().newBuilder().addPathSegment(guid).build().toString()))
    }

    suspend fun recent(): List<Event> = events("recent", "$API/events/recent?per_page=40")

    suspend fun popular(year: Int = Year.now().value): List<Event> = events("popular:$year", "$API/events/popular?year=$year&per_page=30")

    suspend fun search(query: String): List<Event> = events(
        "search:$query",
        "$API/events/search".toHttpUrl().newBuilder().addQueryParameter("q", query).addQueryParameter("per_page", "60").build().toString(),
    )

    suspend fun live(): List<LiveConference> = cached("live", LIVE_MS) {
        AppJson.decodeFromString<List<LiveConference>>(get(STREAMS)).filter { c -> c.groups.any { it.rooms.isNotEmpty() } }
    }

    /**
     * ReLive entries of all running events and of the newest congress (its dumps outlive the live streams), without the
     * talks that already have their final release.
     */
    suspend fun relive(): List<ReliveTalk> = coroutineScope {
        val live = async { runCatching { live() }.getOrDefault(emptyList()).map { it.slug } }
        val congress = async { runCatching { Catalog.newestCongress(conferences())?.acronym }.getOrNull() }
        (live.await() + listOfNotNull(congress.await())).filter { it.isNotBlank() }.map { it.lowercase() }.distinct()
            .map { slug -> async { reliveOf(slug).let { if (it.isEmpty()) it else unreleased(it, slug) } } }.awaitAll().flatten()
    }

    private suspend fun unreleased(talks: List<ReliveTalk>, slug: String): List<ReliveTalk> {
        val released = runCatching { conference(slug).events.mapTo(HashSet()) { it.guid } }.getOrDefault(emptySet())
        return talks.filter { it.guid !in released }
    }

    /** Not every event has ReLive, so a missing index is simply "nothing there". */
    private suspend fun reliveOf(slug: String): List<ReliveTalk> = try {
        cached("relive:$slug", LIVE_MS) { parseRelive(AppJson.decodeFromString<JsonElement>(get("$RELIVE/$slug/index.json")), slug) }
    } catch (_: HttpException) {
        emptyList()
    }

    /** Preview frames of a talk; empty when there are none. */
    suspend fun frames(event: Event): List<Frame> {
        val url = event.thumbnailsUrl ?: return emptyList()
        return withContext(Dispatchers.IO) { Frames.parse(get(url), url) }
    }

    private suspend fun events(key: String, url: String): List<Event> =
        cached(key, LISTS_MS) { AppJson.decodeFromString<EventList>(get(url)).events }

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T : Any> cached(key: String, maxAgeMs: Long, load: suspend () -> T): T {
        cache[key]?.let { if (clock() - it.at < maxAgeMs) return it.value as T }
        val value = withContext(Dispatchers.IO) { load() }
        cache[key] = Cached(clock(), value)
        return value
    }

    private suspend fun get(url: String): String = suspendCancellableCoroutine { cont ->
        val call = http.newCall(Request.Builder().url(url).build())
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { cont.resumeWithException(e) }
            override fun onResponse(call: Call, response: Response) {
                try {
                    val body = response.use {
                        if (!it.isSuccessful) throw HttpException(it.code, url)
                        it.body!!.string()
                    }
                    cont.resume(body)
                } catch (e: IOException) {
                    cont.resumeWithException(e)
                }
            }
        })
    }

    companion object {
        private const val API = "https://api.media.ccc.de/public"
        private const val STREAMS = "https://streaming.media.ccc.de/streams/v2.json"
        private const val RELIVE = "https://cdn.c3voc.de/relive"
        private const val LISTS_MS = 5 * 60_000L
        private const val LIVE_MS = 30_000L
    }
}

class HttpException(val code: Int, url: String) : IOException("HTTP $code for $url")
