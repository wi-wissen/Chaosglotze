package net.wi7.chaosglotze.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme
import net.wi7.chaosglotze.R

/** Colours from the mockup. Single dark look, as usual for TV apps. */
object QColors {
    val Background = Color(0xFF0D0F14)
    val Surface = Color(0xFF171A21)
    val Surface2 = Color(0xFF222732)
    val Line = Color(0xFF323846)
    val Foreground = Color(0xFFEEF2F4)
    val Muted = Color(0xFF9AA5B1)
    val Accent = Color(0xFF4DE8A5)
    val AccentInk = Color(0xFF06251A)
    val Focus = Color(0xFFFFFFFF)
    val Live = Color(0xFFFF4D5E)
}

@OptIn(ExperimentalTextApi::class)
private fun variable(res: Int, weight: Int) =
    Font(res, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

/** Display face: Space Grotesk (OFL), body face: Figtree (OFL). Both bundled in res/font. */
val Display = FontFamily(variable(R.font.space_grotesk, 600), variable(R.font.space_grotesk, 700))
val Body = FontFamily(
    variable(R.font.figtree, 400), variable(R.font.figtree, 500),
    variable(R.font.figtree, 600), variable(R.font.figtree, 700),
)

private val typography = Typography(
    displayMedium = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 42.sp),
    headlineMedium = TextStyle(fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 22.sp),
    titleMedium = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    bodyMedium = TextStyle(fontFamily = Body, fontWeight = FontWeight.Normal, fontSize = 14.sp),
    labelMedium = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
)

@Composable
fun GlotzeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = QColors.Foreground,
            onPrimary = QColors.Background,
            secondary = QColors.Accent,
            background = QColors.Background,
            surface = QColors.Surface,
            onSurface = QColors.Foreground,
            surfaceVariant = QColors.Surface2,
            onSurfaceVariant = QColors.Muted,
            border = QColors.Focus,
        ),
        typography = typography,
        content = content,
    )
}
