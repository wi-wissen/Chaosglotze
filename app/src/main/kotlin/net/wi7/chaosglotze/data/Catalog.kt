package net.wi7.chaosglotze.data

import java.time.Instant
import java.time.OffsetDateTime

/** Pure catalogue logic: grouping conferences, picking useful tags, sorting talks. */
object Catalog {
    data class Series(val key: String, val conferences: List<Conference>)

    const val CONGRESS = "congress"
    const val OTHER = "other"

    /**
     * Groups conferences into rows by their website path: the congress first, then every series with at least
     * [minSize] editions (most recently active first), then everything else in one row.
     */
    fun series(conferences: List<Conference>, minSize: Int = 4): List<Series> {
        val bySeries = conferences.sortedByDescending { instant(it.lastReleasedAt) }.groupBy(::seriesKey)
        val congress = bySeries[CONGRESS]?.let { listOf(Series(CONGRESS, it.sortedByDescending { c -> c.slug })) }.orEmpty()
        val (big, small) = bySeries.filterKeys { it != CONGRESS }.entries.partition { it.value.size >= minSize }
        val rest = small.flatMap { it.value }.sortedByDescending { instant(it.lastReleasedAt) }
        return congress + big.map { Series(it.key, it.value) } + (if (rest.isEmpty()) emptyList() else listOf(Series(OTHER, rest)))
    }

    /** "congress/2023" -> "congress", "conferences/camp-NN/camp2023" -> "camp-nn", "events/foo" -> "events". */
    fun seriesKey(c: Conference): String {
        val parts = c.slug.orEmpty().lowercase().split('/').filter { it.isNotBlank() }
        return when {
            parts.isEmpty() -> OTHER
            parts.size >= 3 -> parts[1]
            else -> parts[0]
        }
    }

    /** The newest congress, e.g. to look for ReLive recordings after the live streams have ended. */
    fun newestCongress(conferences: List<Conference>): Conference? =
        conferences.filter { seriesKey(it) == CONGRESS }.maxByOrNull { it.slug.orEmpty() }

    /**
     * Tags worth showing as filters. Besides tracks the API also puts the acronym, the year, talk ids and the like
     * into the tags; those are dropped, as are tags used only once.
     */
    fun filterTags(events: List<Event>, acronym: String?, max: Int = 24): List<String> =
        events.flatMap { usefulTags(it, acronym).distinct() }.groupingBy { it }.eachCount()
            .filter { it.value >= 2 && it.value < events.size }
            .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key.lowercase() })
            .take(max).map { it.key }

    fun usefulTags(event: Event, acronym: String?): List<String> = event.tags.filterNotNull().map { it.trim() }.filter { tag ->
        tag.isNotEmpty() && tag.none { it == '\n' } && tag.any { it.isLetter() } &&
            !tag.equals(acronym, ignoreCase = true) && !(acronym != null && tag.startsWith("$acronym-", ignoreCase = true))
    }

    enum class Sort { NEWEST, POPULAR, TITLE }

    fun sorted(events: List<Event>, sort: Sort): List<Event> = when (sort) {
        // release_date is often only a day, so the talk's own time breaks ties.
        Sort.NEWEST -> events.sortedWith(compareByDescending<Event> { it.releaseDate.orEmpty().take(10) }.thenByDescending { instant(it.date) })
        Sort.POPULAR -> events.sortedByDescending { it.viewCount }
        Sort.TITLE -> events.sortedBy { it.title.lowercase() }
    }

    /** Talks of the same conference that share the most tags with [event]. */
    fun related(event: Event, all: List<Event>, acronym: String?, max: Int = 12): List<Event> {
        val tags = usefulTags(event, acronym).toSet()
        return all.asSequence().filter { it.guid != event.guid }
            .map { it to usefulTags(it, acronym).count { t -> t in tags } }
            .filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<Event, Int>> { it.second }.thenByDescending { it.first.viewCount })
            .take(max).map { it.first }.toList()
    }

    fun instant(text: String?): Instant {
        if (text == null) return Instant.EPOCH
        return runCatching { OffsetDateTime.parse(text).toInstant() }.getOrDefault(Instant.EPOCH)
    }
}
