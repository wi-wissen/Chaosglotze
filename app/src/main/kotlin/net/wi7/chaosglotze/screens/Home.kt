package net.wi7.chaosglotze.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import net.wi7.chaosglotze.LocalContainer
import net.wi7.chaosglotze.R
import net.wi7.chaosglotze.data.Catalog
import net.wi7.chaosglotze.data.Conference
import net.wi7.chaosglotze.data.Event
import net.wi7.chaosglotze.data.LibraryData
import net.wi7.chaosglotze.data.LiveConference
import net.wi7.chaosglotze.data.MediaApi
import net.wi7.chaosglotze.data.ReliveTalk
import net.wi7.chaosglotze.data.Topic
import net.wi7.chaosglotze.ui.ContentRow
import net.wi7.chaosglotze.ui.InitialFocusEffect
import net.wi7.chaosglotze.ui.Item
import net.wi7.chaosglotze.ui.LocalLibrary
import net.wi7.chaosglotze.ui.Loaded
import net.wi7.chaosglotze.ui.QColors
import net.wi7.chaosglotze.ui.QType
import net.wi7.chaosglotze.ui.ScreenColumn
import net.wi7.chaosglotze.ui.Tile
import net.wi7.chaosglotze.ui.TopicLabel
import net.wi7.chaosglotze.ui.clock
import net.wi7.chaosglotze.ui.minutes
import net.wi7.chaosglotze.ui.rememberLoad
import net.wi7.chaosglotze.ui.rememberNow
import net.wi7.chaosglotze.ui.rememberScreenFocus
import net.wi7.chaosglotze.ui.startTime
import net.wi7.chaosglotze.ui.tagsOf

data class HomeData(
    val live: List<LiveConference> = emptyList(),
    val relive: List<ReliveTalk> = emptyList(),
    /** Newest congress with all its talks. */
    val congress: Conference? = null,
    val recent: List<Event> = emptyList(),
    val conferences: List<Conference> = emptyList(),
)

/** Loads everything side by side; single failures only cost their row, but without any answer the page fails. */
suspend fun loadHome(api: MediaApi): HomeData = coroutineScope {
    val live = async { runCatching { api.live() } }
    val relive = async { runCatching { api.relive() } }
    val conferences = async { runCatching { api.conferences() } }
    val recent = async { runCatching { api.recent() } }
    val congress = conferences.await().getOrNull()?.let(Catalog::newestCongress)?.let { c -> runCatching { api.conference(c.acronym) }.getOrDefault(c) }
    if (live.await().isFailure && recent.await().isFailure) conferences.await().getOrThrow()
    HomeData(
        live.await().getOrDefault(emptyList()), relive.await().getOrDefault(emptyList()), congress,
        recent.await().getOrDefault(emptyList()), conferences.await().getOrDefault(emptyList()),
    )
}

data class HomeRow(val id: String, val title: String, val small: String?, val items: List<Item>)

@Composable
fun HomeScreen() {
    val api = LocalContainer.current.api
    val data = rememberLoad("home", refreshMs = 60_000) { loadHome(api) }
    Loaded(data) { HomeContent(it) }
}

@Composable
private fun rows(d: HomeData, library: LibraryData): List<HomeRow> {
    val name = d.congress?.acronym?.uppercase().orEmpty()
    val talks = d.congress?.events.orEmpty()
    // While a congress is fresh its talks come first; later in the year the news from everywhere are more useful.
    val now = rememberNow()
    val fresh = Duration.between(Catalog.instant(d.congress?.lastReleasedAt), now).toDays() < 45
    // Some recordings never get a final release; "just finished" must not show them for months.
    val relive = d.relive.filter { !it.isLive && now.epochSecond - it.startSeconds < 7 * 86_400 }
    val live = d.live.flatMap { c -> c.groups.flatMap { it.rooms }.filter { it.current != null }.map { Item.Live(c, it) } }
    val recent = HomeRow("recent", stringResource(R.string.row_recent), null, d.recent.filter { !fresh || it.conferenceAcronym != d.congress?.acronym }.take(15).map { Item.Talk(it) })
    val newest = HomeRow(
        "new", stringResource(R.string.row_new_from, name), stringResource(R.string.talks_count, talks.size),
        if (fresh) Catalog.sorted(talks, Catalog.Sort.NEWEST).take(15).map { Item.Talk(it) } else emptyList(),
    )
    return listOf(
        HomeRow("live", stringResource(R.string.row_live), d.live.firstOrNull()?.conference, live),
        HomeRow("relive", stringResource(R.string.row_relive), stringResource(R.string.row_relive_small), relive.take(15).map { Item.Relive(it) }),
        HomeRow("continue", stringResource(R.string.row_continue), null, library.continueWatching.take(15).map { Item.Talk(it) }),
        newest, recent,
        HomeRow("popular", stringResource(R.string.row_popular_from, name), null, Catalog.sorted(talks, Catalog.Sort.POPULAR).take(15).map { Item.Talk(it) }),
        HomeRow("congress", stringResource(R.string.series_congress), null, Catalog.series(d.conferences).firstOrNull { it.key == Catalog.CONGRESS }?.conferences.orEmpty().map { Item.Conf(it) }),
    ).filter { it.items.isNotEmpty() }
}

/** Fixed hero that follows the focus, rows of tiles below. */
@Composable
fun HomeContent(data: HomeData) {
    val rows = rows(data, LocalLibrary.current)
    val list = rememberLazyListState()
    val sf = rememberScreenFocus("tab:HOME", rows.map { r -> r.items.map { "${r.id}/${it.key}" } })
    var focused by remember { mutableStateOf<Item?>(null) }
    val hero = focused ?: rows.firstNotNullOfOrNull { r -> r.items.firstOrNull { "${r.id}/${it.key}" == sf.current } }
    Box(Modifier.fillMaxSize()) {
        if (hero != null) {
            Backdrop(hero, Modifier.align(Alignment.TopEnd))
            Hero(hero, Modifier.padding(start = 24.dp, top = 52.dp).width(500.dp).height(160.dp))
        }
        Box(Modifier.padding(top = 222.dp)) {
            ScreenColumn(list, topPadding = 4.dp, snapMargin = 4.dp, reportHeader = false) {
                rows.forEachIndexed { i, row ->
                    item(key = row.id) {
                        ContentRow(i, sf, list, row.title, row.items, { "${row.id}/${it.key}" }, small = row.small) { item, m ->
                            Tile(item, m.onFocusChanged { if (it.isFocused) focused = item })
                        }
                    }
                }
            }
        }
    }
    InitialFocusEffect(sf, list)
}

private fun picture(item: Item, minute: Long): String? = when (item) {
    is Item.Talk -> item.event.posterUrl ?: item.event.thumbUrl
    is Item.Live -> item.room.picture(minute)
    is Item.Relive -> item.talk.thumbnail
    is Item.Conf -> null
}

/** Picture in the top right corner that fades into the background to the left and below. */
@Composable
fun Backdrop(item: Item, modifier: Modifier = Modifier, strength: Float = 0.62f, clearFrom: Float = 0.7f) {
    val url = picture(item, rememberNow().epochSecond / 60) ?: return
    val bg = QColors.Background
    AsyncImage(
        url, contentDescription = null, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter,
        modifier = modifier.width(620.dp).height(349.dp).drawWithContent {
            drawContent()
            drawRect(bg.copy(alpha = 1f - strength))
            drawRect(Brush.horizontalGradient(0f to bg, clearFrom to Color.Transparent))
            drawRect(Brush.verticalGradient(0.4f to Color.Transparent, 1f to bg))
        },
    )
}

@Composable
private fun Hero(item: Item, modifier: Modifier) {
    val library = LocalLibrary.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Bottom)) {
        val topic = when (item) {
            is Item.Talk -> tagsOf(item.event).topics.firstOrNull { Topic.of(it) != null }
            is Item.Live -> item.room.current?.track
            else -> null
        }
        if (topic != null) TopicLabel(topic, QType.facts.copy(fontWeight = FontWeight.SemiBold))
        val (title, bold, facts) = when (item) {
            is Item.Talk -> Triple(
                item.event.title, item.event.speakers,
                listOf(library.fraction(item.event)?.let { stringResource(R.string.minutes_left, (item.event.seconds * (1 - it) / 60).toInt().coerceAtLeast(1)) } ?: minutes(item.event.seconds)),
            )
            is Item.Live -> Triple(
                item.room.current?.title ?: item.room.display, item.room.current?.speaker.orEmpty(),
                listOfNotNull(item.room.display, item.room.current?.let { stringResource(R.string.time_range, clock(Instant.ofEpochSecond(it.startSeconds)), clock(Instant.ofEpochSecond(it.endSeconds))) }),
            )
            is Item.Relive -> Triple(item.talk.title, "", listOf(item.talk.room, startTime(Instant.ofEpochSecond(item.talk.startSeconds)), minutes(item.talk.durationSeconds)))
            is Item.Conf -> Triple(item.conference.name, "", emptyList())
        }
        Text(title, style = QType.heroTitle.copy(fontSize = 28.sp, lineHeight = 31.sp), color = QColors.Foreground, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Facts(bold, facts)
    }
}

/** One line: the people in white, then plain facts. */
@Composable
fun Facts(bold: String, facts: List<String>) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (bold.isNotBlank()) Text(bold, style = QType.facts.copy(fontWeight = FontWeight.SemiBold), color = QColors.Foreground, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        facts.filter { it.isNotBlank() }.forEach { Text(it, style = QType.facts, color = QColors.Muted, maxLines = 1, softWrap = false) }
    }
}
