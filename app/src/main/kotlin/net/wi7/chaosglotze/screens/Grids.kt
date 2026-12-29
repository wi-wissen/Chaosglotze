package net.wi7.chaosglotze.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import net.wi7.chaosglotze.LocalContainer
import net.wi7.chaosglotze.R
import net.wi7.chaosglotze.data.AppConfig
import net.wi7.chaosglotze.data.Catalog
import net.wi7.chaosglotze.data.Conference
import net.wi7.chaosglotze.data.LiveConference
import net.wi7.chaosglotze.data.ReliveTalk
import net.wi7.chaosglotze.data.TalkTags
import net.wi7.chaosglotze.data.Topic
import net.wi7.chaosglotze.ui.ContentRow
import net.wi7.chaosglotze.ui.HorizontalItems
import net.wi7.chaosglotze.ui.InitialFocusEffect
import net.wi7.chaosglotze.ui.Item
import net.wi7.chaosglotze.ui.Loaded
import net.wi7.chaosglotze.ui.LocalAppConfig
import net.wi7.chaosglotze.ui.LocalLibrary
import net.wi7.chaosglotze.ui.Notice
import net.wi7.chaosglotze.ui.QChip
import net.wi7.chaosglotze.ui.QColors
import net.wi7.chaosglotze.ui.QType
import net.wi7.chaosglotze.ui.RoomTileWidth
import net.wi7.chaosglotze.ui.RowHeader
import net.wi7.chaosglotze.ui.ScreenColumn
import net.wi7.chaosglotze.ui.ScreenFocus
import net.wi7.chaosglotze.ui.Tile
import net.wi7.chaosglotze.ui.TileWidth
import net.wi7.chaosglotze.ui.rememberLoad
import net.wi7.chaosglotze.ui.rememberScreenFocus
import net.wi7.chaosglotze.ui.topicName
import net.wi7.chaosglotze.ui.tracked
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

private const val COLUMNS = 4
private const val ROOM_COLUMNS = 3
private val ChipPadding = PaddingValues(start = 24.dp, end = 40.dp, top = 4.dp, bottom = 5.dp)

@Composable
private fun PageTitle(text: String, small: String? = null) =
    RowHeader(text, small, Modifier.padding(bottom = 6.dp), QType.rowTitle.copy(fontSize = 25.sp))

/** Tiles in rows of [columns]; every row is one lazy item. */
private fun LazyListScope.tileGrid(items: List<Item>, columns: Int, width: Dp, sf: ScreenFocus) {
    items.chunked(columns).forEach { row ->
        item(key = "row:" + row.first().key) {
            Row(Modifier.padding(start = 21.5.dp, top = 8.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                row.forEach { Tile(it, Modifier.tracked(sf, it.key), width) }
            }
        }
    }
}

// ---- Live

data class LiveData(val live: List<LiveConference>, val relive: List<ReliveTalk>)

@Composable
fun LiveScreen() {
    val api = LocalContainer.current.api
    val data = rememberLoad("live", refreshMs = 45_000) {
        coroutineScope {
            val relive = async { runCatching { api.relive() }.getOrDefault(emptyList()) }
            LiveData(api.live(), relive.await())
        }
    }
    Loaded(data) { LiveContent(it) }
}

@Composable
fun LiveContent(data: LiveData) {
    var room by rememberSaveable { mutableStateOf<String?>(null) }
    // Rooms that are on air first, otherwise in the order of the event.
    val live = data.live.map { c -> c to c.groups.flatMap { it.rooms }.map { Item.Live(c, it) }.filter { it.playable }.sortedByDescending { it.room.current != null } }
        .filter { it.second.isNotEmpty() }
    val rooms = remember(data) { data.relive.map { it.room }.filter { it.isNotBlank() }.distinct().sortedBy { it.lowercase() } }
    val relive = data.relive.filter { room == null || it.room == room }.map { Item.Relive(it) }
    if (live.isEmpty() && relive.isEmpty() && room == null) {
        Notice(stringResource(R.string.live_none))
        return
    }
    val chips = listOf<String?>(null) + rooms
    val rows = live.flatMap { (_, items) -> listOf(emptyList<String>()) + items.chunked(ROOM_COLUMNS).map { r -> r.map { it.key } } } +
        (if (live.isEmpty()) listOf(emptyList()) else emptyList()) +
        listOf(chips.map { "room:$it" }) + relive.chunked(COLUMNS).map { r -> r.map { it.key } }
    val sf = rememberScreenFocus("tab:LIVE", rows)
    val list = rememberLazyListState()
    ScreenColumn(list, topPadding = 44.dp, snapRows = false) {
        live.forEach { (c, items) ->
            item(key = "title:${c.slug}") { PageTitle(stringResource(R.string.live_title, c.conference)) }
            tileGrid(items, ROOM_COLUMNS, RoomTileWidth, sf)
        }
        if (live.isEmpty()) item(key = "none") {
            Text(stringResource(R.string.live_none), style = QType.body, color = QColors.Muted, modifier = Modifier.padding(start = 24.dp, bottom = 18.dp))
        }
        if (data.relive.isNotEmpty()) {
            item(key = "relive") {
                RowHeader(stringResource(R.string.relive_title), stringResource(R.string.relive_small), Modifier.padding(top = 4.dp, bottom = 4.dp))
                HorizontalItems(rowIndex = rows.indexOfFirst { it.firstOrNull() == "room:null" }, sf = sf, items = chips, keyOf = { "room:$it" }, contentPadding = ChipPadding, spacing = 7.dp) { r, m ->
                    QChip(r ?: stringResource(R.string.filter_all_rooms), r == room, { room = r }, m)
                }
            }
            tileGrid(relive, COLUMNS, TileWidth, sf)
        }
    }
    InitialFocusEffect(sf, list)
}

// ---- Conferences

@Composable
fun ConferencesScreen() {
    val api = LocalContainer.current.api
    Loaded(rememberLoad("conferences") { Catalog.series(api.conferences()) }) { ConferencesContent(it) }
}

@Composable
fun ConferencesContent(series: List<Catalog.Series>) {
    val sf = rememberScreenFocus("tab:CONFERENCES", remember(series) { series.map { s -> s.conferences.map { "${s.key}/${it.acronym}" } } })
    val list = rememberLazyListState()
    ScreenColumn(list, topPadding = 48.dp) {
        series.forEachIndexed { i, s ->
            item(key = s.key) {
                val title = when (s.key) {
                    Catalog.CONGRESS -> stringResource(R.string.series_congress)
                    Catalog.CAMP -> stringResource(R.string.series_camp)
                    Catalog.RECENT -> stringResource(R.string.series_recent)
                    Catalog.OTHER -> stringResource(R.string.series_other)
                    else -> remember(s) { Catalog.seriesTitle(s) }
                }
                val count = if (s.key == Catalog.RECENT) null else stringResource(R.string.events_count, s.conferences.size)
                ContentRow(i, sf, list, title, s.conferences, { "${s.key}/${it.acronym}" }, small = count) { c, m -> Tile(Item.Conf(c), m) }
            }
        }
    }
    InitialFocusEffect(sf, list)
}

// ---- One conference

@Composable
fun ConferenceScreen(conference: Conference) {
    val api = LocalContainer.current.api
    val config = LocalAppConfig.current
    Loaded(rememberLoad("talks:${conference.acronym}") { ConferenceData.of(api.conference(conference.acronym), config) }) { ConferenceContent(it) }
}

/** A conference with everything the filters need, worked out in the background. */
class ConferenceData(val conference: Conference, val tags: Map<String, TalkTags>, val facets: Catalog.Facets, private val sorted: Map<Catalog.Sort, List<Item.Talk>>) {
    fun talks(filter: Catalog.Filter) = sorted.getValue(filter.sort).filter { filter.accepts(tags.getValue(it.event.guid)) }

    companion object {
        fun of(c: Conference, config: AppConfig): ConferenceData {
            val tags = c.events.associate { it.guid to Catalog.tags(it, c.acronym, config::isRoom) }
            val items = c.events.associate { it.guid to Item.Talk(it) }
            return ConferenceData(c, tags, Catalog.facets(tags.values), Catalog.Sort.entries.associateWith { s -> Catalog.sorted(c.events, s).map { items.getValue(it.guid) } })
        }
    }
}

private class Chip(val key: String, val label: String, val selected: Boolean, val color: Color? = null, val onClick: () -> Unit)

@Composable
fun ConferenceContent(data: ConferenceData) {
    val container = LocalContainer.current
    val conference = data.conference
    val facets = data.facets
    val filterKey = "filter:${conference.acronym}"
    var filter by remember { mutableStateOf(container.loads[filterKey] as? Catalog.Filter ?: Catalog.Filter()) }
    fun set(f: Catalog.Filter) { filter = f; container.loads[filterKey] = f }

    val items = remember(data, filter) { data.talks(filter) }

    val topics = if (facets.topics.isEmpty()) emptyList() else
        listOf(Chip("topic:", stringResource(R.string.filter_all_topics), filter.topic == null) { set(filter.copy(topic = null)) }) +
            facets.topics.map { t -> Chip("topic:$t", topicName(t), filter.topic == t, Topic.of(t)?.let { Color(it.color) }) { set(filter.copy(topic = if (filter.topic == t) null else t)) } }
    val sortLabel = stringResource(
        when (filter.sort) {
            Catalog.Sort.NEWEST -> R.string.sort_newest
            Catalog.Sort.POPULAR -> R.string.sort_popular
            Catalog.Sort.TITLE -> R.string.sort_title
        },
    )
    val more = listOf(Chip("sort", sortLabel, false) { set(filter.copy(sort = Catalog.Sort.entries[(filter.sort.ordinal + 1) % Catalog.Sort.entries.size])) }) +
        facets.days.map { d -> Chip("day:$d", stringResource(R.string.filter_day, d), filter.day == d) { set(filter.copy(day = if (filter.day == d) null else d)) } } +
        facets.rooms.map { r -> Chip("room:$r", r, filter.room == r) { set(filter.copy(room = if (filter.room == r) null else r)) } }

    val chipRows = listOf(topics, more).filter { it.isNotEmpty() }
    val gridRows = items.chunked(COLUMNS).map { r -> r.map { it.key } }
    val rows = listOf(emptyList<String>()) + chipRows.map { r -> r.map { it.key } } + gridRows
    // A new page starts on the first talk; the chips are one step up.
    val firstTalkRow = if (gridRows.isEmpty()) rows else listOf(emptyList<String>()) + chipRows.map { emptyList<String>() } + gridRows
    val sf = rememberScreenFocus("conference:${conference.acronym}", rows, preferred = firstTalkRow)
    val list = rememberLazyListState()
    ScreenColumn(list, topPadding = 36.dp, snapRows = false) {
        item(key = "title") { PageTitle(conference.name, stringResource(R.string.talks_count, items.size)) }
        chipRows.forEachIndexed { i, chips ->
            item(key = "chips:$i") {
                HorizontalItems(rowIndex = i + 1, sf = sf, items = chips, keyOf = { it.key }, contentPadding = ChipPadding, spacing = 7.dp) { c, m ->
                    QChip(c.label, c.selected, c.onClick, m, c.color)
                }
            }
        }
        if (items.isEmpty()) item(key = "empty") {
            Text(stringResource(R.string.filter_empty), style = QType.body, color = QColors.Muted, modifier = Modifier.padding(24.dp))
        }
        tileGrid(items, COLUMNS, TileWidth, sf)
    }
    InitialFocusEffect(sf, list)
}

// ---- Bookmarks

@Composable
fun BookmarksScreen() {
    val items = LocalLibrary.current.bookmarks.map { Item.Talk(it) }
    if (items.isEmpty()) {
        Notice(stringResource(R.string.bookmarks_empty))
        return
    }
    val sf = rememberScreenFocus("tab:BOOKMARKS", listOf(emptyList<String>()) + items.chunked(COLUMNS).map { r -> r.map { it.key } })
    val list = rememberLazyListState()
    ScreenColumn(list, topPadding = 36.dp, snapRows = false) {
        item(key = "title") { PageTitle(stringResource(R.string.nav_bookmarks)) }
        tileGrid(items, COLUMNS, TileWidth, sf)
    }
    InitialFocusEffect(sf, list)
}
