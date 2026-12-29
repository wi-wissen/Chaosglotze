package net.wi7.chaosglotze.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text

@Composable
fun QIcon(@DrawableRes id: Int, tint: Color, modifier: Modifier = Modifier, size: Dp = 14.dp) {
    Icon(painterResource(id), contentDescription = null, tint = tint, modifier = modifier.size(size))
}

/**
 * Pill button. Primary = accent fill (dark text); secondary = [QColors.Surface2]; white when focused.
 * The label never wraps.
 */
@Composable
fun QButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    primary: Boolean = false,
) {
    FocusBox(modifier = modifier, onClick = onClick) { focused ->
        val scale by animateFloatAsState(if (focused) 1.04f else 1f, tween(120), label = "btnScale")
        val bg = if (focused) QColors.Focus else if (primary) QColors.Accent else QColors.Surface2
        val fg = if (focused) QColors.Background else if (primary) QColors.AccentInk else QColors.Foreground
        Row(
            modifier = Modifier
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(CircleShape)
                .background(bg)
                .padding(horizontal = 15.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (icon != null) QIcon(icon, fg)
            Text(text, style = QType.button, color = fg, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
        }
    }
}

/** Filter chip. [color] marks a track; [selected] is the current filter, focus is a white fill. */
@Composable
fun QChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color? = null) {
    FocusBox(modifier = modifier, onClick = onClick) { focused ->
        val tint = color ?: QColors.Accent
        val shape = RoundedCornerShape(8.dp)
        Row(
            Modifier.clip(shape)
                .background(if (focused) QColors.Focus else if (selected) tint.copy(alpha = 0.3f).compositeOver(QColors.Surface) else QColors.Surface2)
                .border(1.5.dp, if (selected) tint else Color.Transparent, shape)
                .padding(horizontal = 13.dp, vertical = 6.5.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            if (color != null) Box(Modifier.size(9.dp).background(color))
            Text(text, style = QType.chip, color = if (focused) QColors.Background else QColors.Foreground, maxLines = 1, softWrap = false)
        }
    }
}
