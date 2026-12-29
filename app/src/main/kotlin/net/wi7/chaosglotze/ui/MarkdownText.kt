package net.wi7.chaosglotze.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import net.wi7.chaosglotze.data.Markdown

private val TextColor = Color(0xFFC9D1D8)

private fun AnnotatedString.Builder.append(line: Markdown.Line) = line.spans.forEach { s ->
    val style = SpanStyle(
        color = if (s.link) QColors.Accent else if (s.bold || line.heading) QColors.Foreground else Color.Unspecified,
        fontWeight = if (s.bold || line.heading) FontWeight.Bold else null,
        fontStyle = if (s.italic) FontStyle.Italic else null,
        textDecoration = if (s.strike) TextDecoration.LineThrough else null,
        fontFamily = if (s.code) FontFamily.Monospace else null,
    )
    withStyle(style) { append(s.text) }
}

/** Everything in one flow, for the short version on a page. */
fun flowing(lines: List<Markdown.Line>): AnnotatedString = buildAnnotatedString {
    lines.forEachIndexed { i, line ->
        if (i > 0) append(" ")
        line.marker?.let { append("$it ") }
        append(line)
    }
}

/** The full text with paragraphs, headings and lists. Links cannot be opened on a TV, they are only highlighted. */
@Composable
fun MarkdownText(lines: List<Markdown.Line>, modifier: Modifier = Modifier) {
    Column(modifier) {
        lines.forEachIndexed { i, line ->
            val text = remember(line) { buildAnnotatedString { append(line) } }
            val top = if (i == 0) 0.dp else if (line.heading) 14.dp else if (line.gap) 10.dp else 2.dp
            Row(Modifier.padding(top = top, start = (line.level * 14).dp)) {
                line.marker?.let { Text(it, style = QType.body, color = QColors.Muted, modifier = Modifier.widthIn(min = 14.dp).padding(end = 6.dp)) }
                Text(text, style = if (line.heading) QType.body.copy(fontSize = 15.sp) else QType.body, color = TextColor)
            }
        }
    }
}
