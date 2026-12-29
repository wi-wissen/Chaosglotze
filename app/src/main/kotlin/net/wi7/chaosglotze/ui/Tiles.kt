package net.wi7.chaosglotze.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import java.time.Instant
import net.wi7.chaosglotze.R
import net.wi7.chaosglotze.data.Catalog
import net.wi7.chaosglotze.data.Conference
import net.wi7.chaosglotze.data.Topic

val TileWidth = 201.dp
val RoomTileWidth = 273.3.dp
private val TileShape = RoundedCornerShape(7.dp)

@Composable
fun Tile(item: Item, modifier: Modifier = Modifier, width: Dp = TileWidth) {
    val actions = LocalItemActions.current
    FocusBox(
        modifier.width(width), onClick = { actions.open(item) }, onLongClick = { actions.menu(item) },
        onPlayPause = { actions.play(item, null) },
    ) { focused ->
        val scale by animateFloatAsState(if (focused) 1.05f else 1f, tween(130), label = "tile")
        Column(Modifier.graphicsLayer { scaleX = scale; scaleY = scale }) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                    .border(2.5.dp, if (focused) QColors.Focus else Color.Transparent, RoundedCornerShape(9.dp))
                    .padding(2.5.dp).clip(TileShape).background(QColors.Surface2),
            ) {
                when (item) {
                    is Item.Talk -> TalkPicture(item)
                    is Item.Live -> LivePicture(item)
                    is Item.Relive -> RelivePicture(item)
                    is Item.Conf -> ConferenceLogo(item.conference)
                }
            }
            Caption(item, focused)
        }
    }
}

@Composable
private fun BoxScope.TalkPicture(item: Item.Talk) {
    val library = LocalLibrary.current
    Picture(item.event.thumbUrl)
    if (library.isWatched(item.event.guid)) Badge(stringResource(R.string.badge_watched), Modifier.align(Alignment.TopStart))
    DurationBadge(item.event.seconds)
    library.fraction(item.event)?.let { TileProgress(it) }
}

@Composable
private fun BoxScope.RelivePicture(item: Item.Relive) {
    Picture(item.talk.thumbnail)
    if (item.talk.isLive) LiveBadge() else Badge(stringResource(R.string.badge_relive), Modifier.align(Alignment.TopStart), QColors.Accent, QColors.AccentInk)
    if (!item.talk.isLive) DurationBadge(item.talk.durationSeconds)
}

@Composable
private fun BoxScope.LivePicture(item: Item.Live) {
    Picture(item.room.picture(rememberNow().epochSecond / 60))
    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(58.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f)))))
    Text(
        item.room.display, style = TextStyle(fontFamily = Display, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontSize = 16.sp),
        color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.BottomStart).padding(start = 10.dp, end = 10.dp, bottom = 9.dp),
    )
    item.room.current?.let { talk ->
        LiveBadge()
        val now = rememberNow().epochSecond
        if (talk.endSeconds > talk.startSeconds) TileProgress(((now - talk.startSeconds).toFloat() / (talk.endSeconds - talk.startSeconds)).coerceIn(0f, 1f))
    }
}

@Composable
private fun BoxScope.Picture(url: String?) {
    // Placeholder until the picture is there (and when there is none).
    Image(painterResource(R.drawable.ic_logo), null, Modifier.align(Alignment.Center).size(42.dp).alpha(0.16f))
    if (url != null) AsyncImage(url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
}

/** The conference's own logo on a background it stands out on (see `site/config/conferences.json`). */
@Composable
fun BoxScope.ConferenceLogo(conference: Conference) {
    val logo = rememberLogo(conference)
    if (logo == null) {
        Text(
            conference.acronym, style = QType.menuTitle.copy(fontSize = 22.sp), color = QColors.Muted, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.Center).padding(horizontal = 12.dp),
        )
    } else {
        Box(Modifier.fillMaxSize().background(logo.background), contentAlignment = Alignment.Center) {
            Image(logo.image, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize(logo.scale))
        }
    }
}

@Composable
fun BoxScope.Badge(text: String, modifier: Modifier, background: Color = Color.Black.copy(alpha = 0.8f), color: Color = Color.White) {
    Text(
        text, style = QType.badge, color = color, maxLines = 1,
        modifier = modifier.padding(5.dp).clip(RoundedCornerShape(4.dp)).background(background).padding(horizontal = 5.dp, vertical = 2.dp),
    )
}

@Composable
private fun BoxScope.LiveBadge() = Badge(stringResource(R.string.badge_live), Modifier.align(Alignment.TopStart), QColors.Live)

@Composable
private fun BoxScope.DurationBadge(seconds: Long) {
    if (seconds > 0) Badge(duration(seconds), Modifier.align(Alignment.BottomEnd).padding(bottom = 2.dp))
}

@Composable
private fun BoxScope.TileProgress(fraction: Float) {
    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.5.dp).background(Color.White.copy(alpha = 0.27f))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(QColors.Accent))
    }
}

@Composable
private fun Caption(item: Item, focused: Boolean) {
    val color = if (focused) QColors.Foreground else Color(0xFFD9DFE5)
    val title = when (item) {
        is Item.Talk -> item.event.title
        is Item.Live -> item.room.current?.title ?: stringResource(R.string.live_break)
        is Item.Relive -> item.talk.title
        is Item.Conf -> item.conference.name
    }
    val style = if (item is Item.Live) QType.tileTitle.copy(fontFamily = Display, fontSize = 14.sp, lineHeight = 17.5.sp) else QType.tileTitle.copy(fontSize = 12.5.sp)
    Text(title, style = style, color = color, minLines = if (item is Item.Live) 2 else 1, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 7.dp, start = 2.dp, end = 2.dp))
    Box(Modifier.padding(top = 3.dp, start = 2.dp)) {
        when (item) {
            is Item.Talk -> {
                val topic = tagsOf(item.event).topics.firstOrNull { Topic.of(it) != null }
                if (topic != null) TopicLabel(topic) else Meta(item.event.speakers)
            }
            is Item.Live -> Meta(
                item.room.next?.let { stringResource(R.string.live_next, clock(Instant.ofEpochSecond(it.startSeconds)), it.title) }
                    ?: item.room.current?.let { stringResource(R.string.live_until, clock(Instant.ofEpochSecond(it.endSeconds))) }
                    ?: stringResource(R.string.live_no_schedule),
            )
            is Item.Relive -> Meta(
                listOf(
                    item.talk.room,
                    if (item.talk.isLive) stringResource(R.string.relive_from_start) else startTime(Instant.ofEpochSecond(item.talk.startSeconds)),
                ).filter { it.isNotBlank() }.joinToString(" · "),
            )
            is Item.Conf -> Meta(stringResource(R.string.conference_updated, remember(item.conference) { date(Catalog.instant(item.conference.lastReleasedAt)) }))
        }
    }
}

@Composable
private fun Meta(text: String) = Text(text, style = QType.tileMeta, color = QColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)

/** Coloured square and name of a track. Tracks without a known colour get only the name. */
@Composable
fun TopicLabel(tag: String, style: TextStyle = QType.tileMeta.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)) {
    val color = Topic.of(tag)?.let { Color(it.color) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        if (color != null) Box(Modifier.size(7.dp).background(color))
        Text(topicName(tag), style = style, color = color ?: QColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
