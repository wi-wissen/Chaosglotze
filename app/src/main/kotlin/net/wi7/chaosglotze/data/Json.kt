package net.wi7.chaosglotze.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

val AppJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    isLenient = true
}

internal fun JsonObject.string(key: String): String? =
    (get(key) as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content

internal fun JsonObject.long(key: String): Long? = string(key)?.toDoubleOrNull()?.toLong()

/** The streaming servers hand out protocol-relative URLs ("//cdn.c3voc.de/..."). */
internal fun String.withScheme(): String = if (startsWith("//")) "https:$this" else this

/** Entries the app can play and that have no final release yet, newest first. Broken entries are skipped. */
fun parseRelive(json: JsonElement, conference: String): List<ReliveTalk> {
    val items: Collection<JsonElement> = when (json) {
        is JsonArray -> json
        is JsonObject -> json.values
        else -> emptyList()
    }
    return items.mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        val status = o.string("status") ?: return@mapNotNull null
        if (status != "live" && status != "recorded") return@mapNotNull null
        ReliveTalk(
            id = o.string("id") ?: o.string("guid") ?: return@mapNotNull null,
            guid = o.string("guid"),
            title = o.string("title") ?: return@mapNotNull null,
            room = o.string("room").orEmpty(),
            startSeconds = o.long("start") ?: 0,
            durationSeconds = o.long("duration") ?: 0,
            status = status,
            playlist = (o.string("playlist") ?: return@mapNotNull null).withScheme(),
            thumbnail = o.string("thumbnail")?.withScheme(),
            conference = conference,
        )
    }.sortedByDescending { it.startSeconds }
}
