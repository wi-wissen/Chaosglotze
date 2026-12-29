package net.wi7.chaosglotze.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import java.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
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
    /** Prepared in the background: sorting while the user navigates would make the page sluggish. */
    val newest: List<Event> = emptyList(),
    val popular: List<Event> = emptyList(),
    val congresses: List<Conference> = emptyList(),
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
        recent.await().getOrDefault(emptyList()),
        Catalog.sorted(congress?.events.orEmpty(), Catalog.Sort.NEWEST).take(ROW_SIZE),
        Catalog.sorted(congress?.events.orEmpty(), Catalog.Sort.POPULAR).take(ROW_SIZE),
        Catalog.series(conferences.await().getOrDefault(emptyList())).firstOrNull { it.key == Catalog.CONGRESS }?.conferences.orEmpty(),
    )
}

data class HomeRow(val id: String, val title: String, val small: String?, val items: List<Item>)

@Composable
fun HomeScreen() {
    val api = LocalContainer.current.api
    val data = rememberLoad("home", refreshMs = 60_000) { loadHome(api) }
    Loaded(data) { HomeContent(it) }
}

private const val ROW_SIZE = 15

@Composable
private fun rememberRows(d: HomeData, library: LibraryData): List<HomeRow> {
    val name = d.congress?.acronym?.uppercase().orEmpty()
    // The rows only depend on the day, not on every tick of the clock.
    val hour = rememberNow().epochSecond / 3600
    val titles = listOf(
        stringResource(R.string.row_live), stringResource(R.string.row_relive), stringResource(R.string.row_continue), stringResource(R.string.row_new_from, name),
        stringResource(R.string.row_recent), stringResource(R.string.row_popular_from, name), stringResource(R.string.series_congress),
    )
    val reliveSmall = stringResource(R.string.row_relive_small)
    val count = stringResource(R.string.talks_count, d.congress?.events.orEmpty().size)
    val started = remember(library) { library.continueWatching.take(ROW_SIZE) }
    return remember(d, started, hour, titles) {
        // While a congress is fresh its talks come first; later in the year the news from everywhere are more useful.
        val fresh = hour - Catalog.instant(d.congress?.lastReleasedAt).epochSecond / 3600 < 45 * 24
        // Some recordings never get a final release; "just finished" must not show them for months.
        val relive = d.relive.filter { !it.isLive && hour - it.startSeconds / 3600 < 7 * 24 }.take(ROW_SIZE)
        val live = d.live.flatMap { c -> c.groups.flatMap { it.rooms }.filter { it.current != null }.map { Item.Live(c, it) } }
        listOf(
            HomeRow("live", titles[0], d.live.firstOrNull()?.conference, live),
            HomeRow("relive", titles[1], reliveSmall, relive.map { Item.Relive(it) }),
            HomeRow("continue", titles[2], null, started.map { Item.Talk(it) }),
            HomeRow("new", titles[3], count, if (fresh) d.newest.map { Item.Talk(it) } else emptyList()),
            HomeRow("recent", titles[4], null, d.recent.filter { !fresh || it.conferenceAcronym != d.congress?.acronym }.take(ROW_SIZE).map { Item.Talk(it) }),
            HomeRow("popular", titles[5], null, d.popular.map { Item.Talk(it) }),
            HomeRow("congress", titles[6], null, d.congresses.map { Item.Conf(it) }),
        ).filter { it.items.isNotEmpty() }
    }
}

/** Fixed hero that follows the focus, rows of tiles below. */
@Composable
fun HomeContent(data: HomeData) {
    val rows = rememberRows(data, LocalLibrary.current)
    val list = rememberLazyListState()
    val sf = rememberScreenFocus("tab:HOME", remember(rows) { rows.map { r -> r.items.map { "${r.id}/${it.key}" } } })
    // Read only inside FocusedItem, so moving the focus does not touch the rows.
    val focused = remember { mutableStateOf(rows.firstNotNullOfOrNull { r -> r.items.firstOrNull { "${r.id}/${it.key}" == sf.current } }) }
    Box(Modifier.fillMaxSize()) {
        FocusedItem(focused)
        Box(Modifier.padding(top = 222.dp)) {
            ScreenColumn(list, topPadding = 4.dp, snapMargin = 4.dp, reportHeader = false) {
                rows.forEachIndexed { i, row ->
                    item(key = row.id) {
                        ContentRow(i, sf, list, row.title, row.items, { "${row.id}/${it.key}" }, small = row.small) { item, m ->
                            Tile(item, m.onFocusChanged { if (it.isFocused) focused.value = item })
                        }
                    }
                }
            }
        }
    }
    InitialFocusEffect(sf, list)
}

/** Title and picture of the focused tile. Both wait until the focus rests, so flying through a row stays smooth. */
@Composable
private fun BoxScope.FocusedItem(focused: State<Item?>) {
    var text by remember { mutableStateOf(focused.value) }
    var picture by remember { mutableStateOf(focused.value) }
    LaunchedEffect(focused.value) {
        delay(120)
        text = focused.value
        delay(230)
        picture = focused.value
    }
    picture?.let { Backdrop(it, Modifier.align(Alignment.TopEnd)) }
    text?.let { Hero(it, Modifier.padding(start = 24.dp, top = 52.dp).width(500.dp).height(160.dp)) }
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
    val context = LocalContext.current
    AsyncImage(
        // It lies in the dark behind the text; half the resolution is enough and four times faster.
        remember(url) { ImageRequest.Builder(context).data(url).size(640, 360).build() }, contentDescription = null, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter,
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
