package net.wi7.chaosglotze.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import net.wi7.chaosglotze.R
import net.wi7.chaosglotze.data.Frame
import net.wi7.chaosglotze.ui.Body
import net.wi7.chaosglotze.ui.Display
import net.wi7.chaosglotze.ui.QColors
import net.wi7.chaosglotze.ui.duration

private val OsdMuted = Color(0xFFCCD4DA)

/** A preview frame together with its already loaded sprite sheet. */
class Preview(val sheet: ImageBitmap, val frame: Frame)

class OsdButton(val icon: Int, val label: String, val onClick: () -> Unit)

/** Pure display data of the controls, so the composable has no player dependency. */
class OsdModel(
    val context: String,
    val place: String,
    val info: String,
    val title: String,
    val subLine: String,
    val live: Boolean,
    /** For live streams the position inside the part that can be rewound. */
    val positionSeconds: Long,
    val durationSeconds: Long,
    val playing: Boolean,
    val seekHint: String? = null,
    val timelineUrl: String? = null,
    val preview: Preview? = null,
    /** Set while a live stream is watched with a delay. */
    val onBackToLive: (() -> Unit)? = null,
    val buttons: List<OsdButton> = emptyList(),
)

@Composable
fun PlayerShade(modifier: Modifier = Modifier) {
    Box(
        modifier.background(
            Brush.verticalGradient(
                0f to Color.Black.copy(alpha = 0.85f), 0.24f to Color.Transparent, 0.36f to Color.Transparent,
                0.55f to Color.Black.copy(alpha = 0.74f), 0.72f to Color.Black.copy(alpha = 0.9f), 1f to Color.Black,
            ),
        ),
    )
}

@Composable
fun PlayerOsd(model: OsdModel, onPlayPause: () -> Unit, onBarFocus: (Boolean) -> Unit, playPauseFocus: FocusRequester, modifier: Modifier = Modifier, barFocus: FocusRequester = remember { FocusRequester() }) {
    Box(modifier.fillMaxSize()) {
        TopRow(model, Modifier.align(Alignment.TopCenter))
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 40.dp, end = 40.dp, bottom = 30.dp)) {
            // The preview picture lies over the title while seeking.
            Column(Modifier.alpha(if (model.preview != null) 0.12f else 1f)) {
                Text(model.title, style = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 26.sp), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(model.subLine, style = TextStyle(fontFamily = Body, fontSize = 12.sp), color = OsdMuted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp, bottom = 14.dp))
            }
            ProgressBar(model, onPlayPause, onBarFocus, barFocus)
            Times(model)
            Buttons(model, onPlayPause, playPauseFocus)
        }
    }
}

@Composable
private fun TopRow(model: OsdModel, modifier: Modifier) {
    Row(modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 26.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        val style = TextStyle(fontFamily = Body, fontSize = 11.5.sp)
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.Bold)) { append(model.context) }
                if (model.place.isNotBlank()) append(" · " + model.place)
            },
            style = style, color = OsdMuted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
        )
        Text(model.info, style = style, color = OsdMuted, maxLines = 1, modifier = Modifier.padding(start = 24.dp))
    }
}

/** Timeline strip (if the talk has one) and progress bar; the preview or time label floats above both. */
@Composable
private fun ProgressBar(model: OsdModel, onPlayPause: () -> Unit, onBarFocus: (Boolean) -> Unit, focus: FocusRequester) {
    var focused by remember { mutableStateOf(false) }
    val fraction = (model.positionSeconds.toFloat() / model.durationSeconds.coerceAtLeast(1)).coerceIn(0f, 1f)
    Column(
        Modifier.fillMaxWidth()
            .focusRequester(focus)
            .onFocusChanged { focused = it.isFocused; onBarFocus(it.isFocused) }
            // No default focus indication: the white ring and the bigger knob already show the focus.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onPlayPause),
    ) {
        Box(Modifier.fillMaxWidth()) {
            if (model.timelineUrl != null) TimelineStrip(model.timelineUrl, fraction)
            model.seekHint?.let { SeekLabel(it, model.preview, fraction) }
        }
        val knob = if (focused) 17.dp else 13.dp
        BoxWithConstraints(Modifier.fillMaxWidth().height(26.dp), contentAlignment = Alignment.CenterStart) {
            val ring = if (focused) Modifier.border(2.dp, Color.White, RoundedCornerShape(6.dp)) else Modifier
            Box(Modifier.fillMaxWidth().height(if (focused) 9.dp else 5.dp).clip(RoundedCornerShape(5.dp)).background(Color.White.copy(alpha = 0.27f)).then(ring)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(QColors.Accent))
                Box(Modifier.fillMaxSize().then(ring))
            }
            Box(Modifier.offset(x = maxWidth * fraction - knob / 2).size(knob).clip(CircleShape).background(Color.White))
        }
    }
}

private val StripHeight = 46.dp

/** Every column of the picture is one moment of the talk, so changes of slides show up as vertical edges. */
@Composable
private fun TimelineStrip(url: String, fraction: Float) {
    val brighter = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToScale(1.25f, 1.25f, 1.25f, 1f) }) }
    Box(
        Modifier.fillMaxWidth().height(StripHeight).drawWithContent {
            drawContent()
            val x = size.width * fraction
            val overhang = 4.dp.toPx()
            drawRect(Color.White, Offset(x - 1.dp.toPx(), -overhang), Size(2.dp.toPx(), size.height + 2 * overhang))
        },
    ) {
        AsyncImage(
            url, contentDescription = null, contentScale = ContentScale.FillBounds, colorFilter = brighter, filterQuality = FilterQuality.Medium,
            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(5.dp)).background(Color.Black.copy(alpha = 0.5f)).drawWithContent {
                drawContent()
                drawRect(Color.Black.copy(alpha = 0.5f), size = Size(size.width * fraction, size.height))
            },
        )
    }
}

@Composable
private fun SeekLabel(text: String, preview: Preview?, fraction: Float) {
    Column(
        Modifier.above(fraction, 9.dp).clip(RoundedCornerShape(6.dp)).background(Color.White).padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (preview != null) {
            Canvas(Modifier.width(208.dp).height(117.dp).clip(RoundedCornerShape(4.dp))) {
                drawImage(
                    preview.sheet, srcOffset = IntOffset(preview.frame.x, preview.frame.y), srcSize = IntSize(preview.frame.width, preview.frame.height),
                    dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.Medium,
                )
            }
        }
        Text(text, style = TextStyle(fontFamily = Body, fontWeight = FontWeight.Bold, fontSize = 12.sp), color = QColors.Background, maxLines = 1, softWrap = false, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
    }
}

/** Places the element centred at [fraction] above the parent, kept inside its width, without taking up space. */
private fun Modifier.above(fraction: Float, gap: Dp): Modifier = layout { measurable, constraints ->
    val p = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity))
    val x = ((constraints.maxWidth * fraction).toInt() - p.width / 2).coerceIn(0, (constraints.maxWidth - p.width).coerceAtLeast(0))
    layout(constraints.maxWidth, 0) { p.place(x, -p.height - gap.roundToPx()) }
}

@Composable
private fun Times(model: OsdModel) {
    val style = TextStyle(fontFamily = Body, fontSize = 11.5.sp, fontFeatureSettings = "tnum")
    val left = model.durationSeconds - model.positionSeconds
    Row(Modifier.fillMaxWidth().padding(top = 3.dp, bottom = 13.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        if (model.live) {
            Text(
                if (left <= PlayerLogic.LIVE_TOLERANCE_SECONDS) stringResource(R.string.player_at_live) else stringResource(R.string.player_behind_live, "−" + duration(left)),
                style = style, color = OsdMuted,
            )
        } else {
            Text(duration(model.positionSeconds), style = style, color = OsdMuted)
            Text("−" + duration(left), style = style, color = OsdMuted)
        }
    }
}

@Composable
private fun Buttons(model: OsdModel, onPlayPause: () -> Unit, playPauseFocus: FocusRequester) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
        PillButton(if (model.playing) R.drawable.ic_pause_fill else R.drawable.ic_play_arrow_fill, null, onPlayPause, Modifier.focusRequester(playPauseFocus))
        model.onBackToLive?.let { PillButton(R.drawable.ic_live_tv, stringResource(R.string.player_to_live), it) }
        Spacer(Modifier.weight(1f))
        model.buttons.forEach { PillButton(it.icon, it.label, it.onClick) }
    }
}

@Composable
private fun PillButton(icon: Int, label: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    val content = if (focused) QColors.Background else Color.White
    Row(
        modifier.height(38.dp).widthIn(min = 44.dp).clip(RoundedCornerShape(19.dp))
            .background(if (focused) Color.White else Color.White.copy(alpha = 0.14f))
            .onFocusChanged { focused = it.isFocused }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), contentDescription = label, tint = content, modifier = Modifier.size(17.dp))
        if (label != null) Text(label, color = content, maxLines = 1, softWrap = false, style = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 12.sp))
    }
}
