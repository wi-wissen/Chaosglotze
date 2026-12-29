package net.wi7.chaosglotze.data

import java.time.Instant
import java.time.OffsetDateTime
import java.util.Optional
import java.util.concurrent.ConcurrentHashMap

/** Tags of a talk, sorted by meaning. The API mixes tracks, rooms, days, languages, ids and years in one list. */
data class TalkTags(val topics: List<String>, val room: String?, val day: Int?)

/** Pure catalogue logic: grouping conferences, making sense of tags, sorting and filtering talks. */
object Catalog {
    data class Series(val key: String, val conferences: List<Conference>)

    const val CONGRESS = "congress"
    const val CAMP = "camp"
    const val RECENT = "recent"
    const val OTHER = "other"

    private val congressSlug = Regex("congress/\\d{4}")
    private val dayTag = Regex("Day (\\d+)")
    private val idTag = Regex("[A-Z0-9]{5,8}")

    /**
     * Rows of the conference page: the congress, what was updated last, the camp, then every series with at least
     * [minSize] editions (most recently active first), then everything else.
     */
    fun series(conferences: List<Conference>, minSize: Int = 4, recent: Int = 12): List<Series> {
        // Parsing dates is slow on a TV, so every date is read only once.
        val dates = conferences.filter { it.lastReleasedAt != null }.associateWith { instant(it.lastReleasedAt) }
        val filled = dates.keys.sortedByDescending { dates.getValue(it) }
        val groups = filled.groupBy(::seriesKey)
        fun row(key: String, items: List<Conference>) = if (items.isEmpty()) emptyList() else listOf(Series(key, items))
        val congress = groups[CONGRESS].orEmpty().sortedByDescending { it.slug }
        val (big, small) = groups.filterKeys { it != CONGRESS && it != CAMP && it != OTHER }.entries.partition { it.value.size >= minSize }
        val rest = (small.flatMap { it.value } + groups[OTHER].orEmpty()).sortedByDescending { dates.getValue(it) }
        return row(CONGRESS, congress) + row(RECENT, filled.filter { seriesKey(it) != CONGRESS }.take(recent)) +
            row(CAMP, groups[CAMP].orEmpty()) + big.map { Series(it.key, it.value) } + row(OTHER, rest)
    }

    /** "congress/2023" -> "congress", "conferences/camp/2023" -> "camp"; one-off events have no series of their own. */
    fun seriesKey(c: Conference): String {
        val slug = c.slug.orEmpty().lowercase()
        val parts = slug.split('/').filter { it.isNotBlank() }
        return when {
            congressSlug.matches(slug) -> CONGRESS
            parts.size >= 3 -> parts[1]
            else -> OTHER
        }
    }

    /** "Gulaschprogrammiernacht 24", "Gulaschprogrammiernacht 23" -> "Gulaschprogrammiernacht"; else the key. */
    fun seriesTitle(series: Series): String {
        val names = series.conferences.map { it.name.substringBefore(':').replace(Regex("\\s*#?\\d.*$"), "").trim() }
        val best = names.filter { it.length > 2 }.groupingBy { it }.eachCount().maxByOrNull { it.value }
        return if (best != null && best.value * 2 >= names.size) best.key else series.key.replaceFirstChar { it.uppercase() }
    }

    /** The newest congress, also used to look for ReLive recordings after the live streams have ended. */
    fun newestCongress(conferences: List<Conference>): Conference? =
        conferences.filter { seriesKey(it) == CONGRESS && it.lastReleasedAt != null }.maxByOrNull { it.slug.orEmpty() }

    fun tags(event: Event, acronym: String?, isRoom: (String) -> Boolean): TalkTags {
        val useful = event.tags.filterNotNull().map { it.trim() }.filter { tag ->
            tag.any { it.isLetter() } && !tag.equals(acronym, ignoreCase = true) && !idTag.matches(tag) &&
                !(acronym != null && tag.startsWith("$acronym-", ignoreCase = true))
        }.distinct()
        val (days, others) = useful.partition { dayTag.matches(it) }
        val (rooms, topics) = others.partition(isRoom)
        return TalkTags(topics, rooms.firstOrNull(), days.firstOrNull()?.let { dayTag.find(it)!!.groupValues[1].toInt() })
    }

    /** What a conference can be filtered by. Topics and rooms used only once are not worth a chip. */
    data class Facets(val topics: List<String>, val days: List<Int>, val rooms: List<String>)

    fun facets(tags: Collection<TalkTags>, maxTopics: Int = 24): Facets {
        fun List<String>.common() = groupingBy { it }.eachCount().filter { it.value >= 2 }.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key.lowercase() }).map { it.key }
        val rooms = tags.mapNotNull { it.room }.common().sortedBy { it.lowercase() }
        val days = tags.mapNotNull { it.day }.distinct().sorted()
        return Facets(tags.flatMap { it.topics }.common().take(maxTopics), days.takeIf { it.size > 1 }.orEmpty(), rooms.takeIf { it.size > 1 }.orEmpty())
    }

    data class Filter(val topic: String? = null, val day: Int? = null, val room: String? = null, val sort: Sort = Sort.NEWEST) {
        fun accepts(t: TalkTags) = (topic == null || topic in t.topics) && (day == null || day == t.day) && (room == null || room == t.room)
    }

    enum class Sort { NEWEST, POPULAR, TITLE }

    fun sorted(events: List<Event>, sort: Sort): List<Event> = when (sort) {
        // release_date is often only a day, so the talk's own time breaks ties.
        Sort.NEWEST -> events.map { it to instant(it.date) }
            .sortedWith(compareByDescending<Pair<Event, Instant>> { it.first.releaseDate.orEmpty().take(10) }.thenByDescending { it.second }).map { it.first }
        Sort.POPULAR -> events.sortedByDescending { it.viewCount }
        Sort.TITLE -> events.sortedBy { it.title.lowercase() }
    }

    /**
     * Talks of the same conference that share the most topics with [event], the most watched first. Without any shared
     * topic simply the most watched ones.
     */
    fun related(event: Event, all: List<Event>, topicsOf: (Event) -> List<String>, max: Int = 12): List<Event> {
        val topics = topicsOf(event).toSet()
        val others = all.filter { it.guid != event.guid }.sortedByDescending { it.viewCount }
        val shared = others.map { it to topicsOf(it).count { t -> t in topics } }.filter { it.second > 0 }
        return if (shared.isEmpty()) others.take(max) else shared.sortedByDescending { it.second }.take(max).map { it.first }
    }

    fun instant(text: String?): Instant {
        if (text == null) return Instant.EPOCH
        return runCatching { OffsetDateTime.parse(text).toInstant() }.getOrDefault(Instant.EPOCH)
    }
}

/** Tracks are named slightly differently every year; these are the ones that get a colour and a short name. */
enum class Topic(val color: Long, private vararg val words: String) {
    SECURITY(0xFFFF6B6B, "security"),
    SOCIETY(0xFF6EA8FF, "society", "politics", "ethics", "gesellschaft", "politik"),
    HARDWARE(0xFFFFB547, "hardware"),
    ART(0xFFFF85C8, "art", "kunst"),
    SCIENCE(0xFF45D6D0, "science", "wissenschaft"),
    CLIMATE(0xFF5FCF80, "sustainability", "resilience", "climate"),
    COMMUNITY(0xFF9BE564, "community", "ccc"),
    ENTERTAINMENT(0xFFC79BFF, "entertainment", "unterhaltung"),
    ;

    companion object {
        private val separator = Regex("[^\\p{L}]+")
        private val known = ConcurrentHashMap<String, Optional<Topic>>()

        /** Whole words only, so "Art" does not match "Smart Home". */
        fun of(tag: String): Topic? = known.getOrPut(tag) {
            val words = tag.lowercase().split(separator).toSet()
            Optional.ofNullable(entries.firstOrNull { t -> t.words.any { it in words } })
        }.orElse(null)
    }
}
