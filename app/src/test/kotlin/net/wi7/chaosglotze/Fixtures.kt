package net.wi7.chaosglotze

import java.io.File
import java.security.MessageDigest
import net.wi7.chaosglotze.data.AppConfig
import net.wi7.chaosglotze.data.AppJson
import net.wi7.chaosglotze.data.Conference
import net.wi7.chaosglotze.data.ConferenceList
import net.wi7.chaosglotze.data.Event
import net.wi7.chaosglotze.data.LiveConference
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

/** Recorded answers of the public APIs (40C3, December 2026), reduced to the fields the app reads. */
object Fixtures {
    /** A normal day without any event: nothing is live and new talks come from everywhere. */
    @Volatile var quiet = false

    private val root = File("src/test/resources/fixtures")
    fun text(name: String) = File(root, name).readText()

    val conferences by lazy { AppJson.decodeFromString<ConferenceList>(text("conferences.json")).conferences }
    val congress by lazy { AppJson.decodeFromString<Conference>(text("conference_40c3.json")) }
    val live by lazy { AppJson.decodeFromString<List<LiveConference>>(text("live.json")) }
    val config by lazy { AppConfig.parse(File("../site/config/conferences.json").readText())!! }
    fun event(guid: String) = AppJson.decodeFromString<Event>(text("event_$guid.json"))

    const val FAKE_SCIENCE = "0cc6d2e2-4782-5ad3-8062-2b77660091fd"
    const val HEARTBREAK = "958d3055-3929-56b8-b71c-25b3a64f1902"

    const val CAR_REPAIR = "8554cfc9-36ff-5659-a40c-dc3f1afb27e0"
    const val WITH_LISTS = "105b2ec6-8d54-5ae4-9946-0566146d189f"

    fun imageFile(address: String): File {
        val url = address.substringBefore('?')
        val hash = MessageDigest.getInstance("SHA-1").digest(url.toByteArray()).take(8).joinToString("") { "%02x".format(it) }
        return File(root, "images/$hash")
    }

    private fun answer(url: String): ByteArray? {
        if (quiet && "streams/v2.json" in url) return "[]".toByteArray()
        if (quiet && "/events/recent" in url) return text("recent_quiet.json").toByteArray()
        val path = url.substringAfter("://").substringAfter('/')
        val file = when {
            url.endsWith("/public/conferences") -> "conferences.json"
            url.endsWith("/conferences/40c3") -> "conference_40c3.json"
            "/events/recent" in url -> "recent.json"
            "/events/search" in url -> "search.json"
            "streams/v2.json" in url -> "live.json"
            path == "relive/40c3/index.json" -> "relive_40c3.json"
            "/public/events/" in url -> "event_${url.substringAfterLast('/')}.json"
            else -> null
        }
        if (file == null) return imageFile(url).takeIf { it.exists() }?.readBytes() .also { if (it == null && ("static.media" in url || "relive" in url || "thumb" in url)) missing(url) }
        if (File(root, file).exists()) return File(root, file).readBytes()
        // Any other talk of the congress: what the list knows about it.
        return AppJson.encodeToString(Event.serializer(), congress.events.firstOrNull { file == "event_${it.guid}.json" } ?: return null).toByteArray()
    }

    /** `tools/fetch_test_images.py` downloads what is listed here. */
    private fun missing(url: String) = synchronized(this) { File("build/missing-images.txt").apply { parentFile.mkdirs() }.appendText("${url.substringBefore('?')} ${imageFile(url).name}\n") }

    /** Answers from the recordings only; everything else is a 404. */
    val http: OkHttpClient by lazy {
        OkHttpClient.Builder().addInterceptor { chain ->
            val body = answer(chain.request().url.toString())
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(if (body == null) 404 else 200).message("fixture")
                .body((body ?: ByteArray(0)).toResponseBody()).build()
        }.build()
    }
}
