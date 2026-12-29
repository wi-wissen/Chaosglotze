package net.wi7.chaosglotze.screens

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import java.text.NumberFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.wi7.chaosglotze.LocalContainer
import net.wi7.chaosglotze.R
import net.wi7.chaosglotze.data.Catalog
import net.wi7.chaosglotze.data.Event
import net.wi7.chaosglotze.data.LibraryData
import net.wi7.chaosglotze.data.Markdown
import net.wi7.chaosglotze.data.Playables
import net.wi7.chaosglotze.ui.ContentRow
import net.wi7.chaosglotze.ui.InitialFocusEffect
import net.wi7.chaosglotze.ui.Item
import net.wi7.chaosglotze.ui.LocalAppConfig
import net.wi7.chaosglotze.ui.LocalItemActions
import net.wi7.chaosglotze.ui.LocalLibrary
import net.wi7.chaosglotze.ui.MarkdownText
import net.wi7.chaosglotze.ui.QButton
import net.wi7.chaosglotze.ui.QColors
import net.wi7.chaosglotze.ui.QDialog
import net.wi7.chaosglotze.ui.QType
import net.wi7.chaosglotze.ui.ScreenColumn
import net.wi7.chaosglotze.ui.Tile
import net.wi7.chaosglotze.ui.TopicLabel
import net.wi7.chaosglotze.ui.duration
import net.wi7.chaosglotze.ui.flowing
import net.wi7.chaosglotze.ui.languageName
import net.wi7.chaosglotze.ui.minutes
import net.wi7.chaosglotze.ui.rememberLoad
import net.wi7.chaosglotze.ui.rememberScreenFocus
import net.wi7.chaosglotze.ui.snapRowOnFocus
import net.wi7.chaosglotze.ui.tagsOf
import net.wi7.chaosglotze.ui.tracked

/** Shows what is known from the list at once; files, full text and related talks follow. */
@Composable
fun TalkScreen(preview: Event) {
    val api = LocalContainer.current.api
    val full = rememberLoad("event:${preview.guid}") { api.event(preview.guid) }.value ?: preview
    val related = preview.conferenceAcronym?.let { acronym ->
        rememberLoad("conference:$acronym") { api.conference(acronym) }.value?.events
    }.orEmpty()
    TalkContent(full, related)
}

@Composable
fun TalkContent(event: Event, siblings: List<Event>) {
    val library = LocalLibrary.current
    val store = LocalContainer.current.library
    val actions = LocalItemActions.current
    val config = LocalAppConfig.current
    val related = remember(event.guid, siblings, config) {
        Catalog.related(event, siblings, { Catalog.tags(it, event.conferenceAcronym, config::isRoom).topics }).map { Item.Talk(it) }
    }
    var showText by remember { mutableStateOf(false) }
    val started = library.progress[event.guid]?.takeIf { !it.watched && it.seconds >= LibraryData.MIN_SECONDS }?.seconds
    // Descriptions are untrusted text of any length, so they never block the page.
    val text by produceState(emptyList<Markdown.Line>(), event) { value = withContext(Dispatchers.Default) { Markdown.parse(talkText(event)) } }
    val short = remember(text) { flowing(text) }
    val item = Item.Talk(event)
    val buttons = listOfNotNull("play", if (started != null) "restart" else null, "bookmark", if (text.isNotEmpty()) "text" else null)
    val sf = rememberScreenFocus("talk:${event.guid}", listOf(buttons, related.map { it.key }))
    val list = rememberLazyListState()

    Box(Modifier.fillMaxSize()) {
        Backdrop(item, Modifier.align(Alignment.TopEnd), strength = 0.45f, clearFrom = 1f)
        ScreenColumn(list, topPadding = 54.dp) {
            item(key = "talk") {
                Column(
                    Modifier.snapRowOnFocus(list, 0).height(330.dp).padding(start = 24.dp, end = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TalkFacts(event)
                    if (text.isNotEmpty()) {
                        Text(short, style = QType.body, color = Color(0xFFC9D1D8), overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 570.dp).weight(1f, fill = false))
                    }
                    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        QButton(
                            if (started != null) stringResource(R.string.talk_resume, duration(started)) else stringResource(R.string.talk_play),
                            { actions.play(item, null) }, Modifier.tracked(sf, "play"), R.drawable.ic_play_arrow_fill, primary = true,
                        )
                        if (started != null) QButton(stringResource(R.string.talk_restart), { actions.play(item, 0) }, Modifier.tracked(sf, "restart"), R.drawable.ic_restart_alt)
                        val bookmarked = library.isBookmarked(event.guid)
                        QButton(
                            stringResource(if (bookmarked) R.string.talk_bookmarked else R.string.talk_bookmark), { store.toggleBookmark(event) },
                            Modifier.tracked(sf, "bookmark"), if (bookmarked) R.drawable.ic_bookmark_fill else R.drawable.ic_bookmark,
                        )
                        if (text.isNotEmpty()) QButton(stringResource(R.string.talk_description), { showText = true }, Modifier.tracked(sf, "text"), R.drawable.ic_description)
                    }
                }
            }
            if (related.isNotEmpty()) item(key = "related") {
                ContentRow(1, sf, list, stringResource(R.string.talk_related), related, { it.key }) { t, m -> Tile(t, m) }
            }
        }
    }
    InitialFocusEffect(sf, list)
    if (showText) TextDialog(event.title, text) { showText = false }
}

@Composable
private fun TalkFacts(event: Event) {
    val tags = tagsOf(event)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        tags.topics.firstOrNull()?.let { TopicLabel(it, QType.facts.copy(fontWeight = FontWeight.SemiBold)) }
        Facts("", listOfNotNull(event.conferenceTitle ?: event.conferenceAcronym, tags.day?.let { stringResource(R.string.filter_day, it) }, tags.room))
    }
    Text(event.title, style = QType.heroTitle.copy(fontSize = 31.sp, lineHeight = 34.sp), color = QColors.Foreground, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 640.dp))
    Facts(event.speakers, listOf(minutes(event.seconds), stringResource(R.string.views, NumberFormat.getIntegerInstance().format(event.viewCount))))
    val languages = remember(event) {
        val original = Playables.originalLanguage(event)
        val all = (listOfNotNull(original) + Playables.versions(event).flatMap { it.label.split('-') }).filter { it.isNotBlank() }.distinct()
        all.map { it to (it == original && all.size > 1) }
    }
    val ov = stringResource(R.string.original_version)
    if (languages.isNotEmpty()) Facts("", listOf(stringResource(R.string.languages, languages.joinToString(", ") { (code, original) -> languageName(code) + if (original) " $ov" else "" })))
}

/** Subtitle and description without the licence footer every talk carries. */
internal fun talkText(event: Event): String =
    listOfNotNull(event.subtitle, event.description?.substringBefore("Licensed to the public under"))
        .map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString("\n\n")

/** Long text; up and down scroll it. */
@Composable
private fun TextDialog(title: String, text: List<Markdown.Line>, onDismiss: () -> Unit) {
    val focus = remember { FocusRequester() }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    QDialog(title, null, onDismiss, width = 640.dp, initialFocus = focus) {
        Box(
            Modifier.fillMaxWidth().heightIn(max = 360.dp)
                .onPreviewKeyEvent { e ->
                    val step = when (e.key) { Key.DirectionDown -> 220f; Key.DirectionUp -> -220f; else -> 0f }
                    if (step != 0f && e.type == KeyEventType.KeyDown) scope.launch { scroll.animateScrollBy(step) }
                    if ((e.key == Key.DirectionCenter || e.key == Key.Enter) && e.type == KeyEventType.KeyUp) onDismiss()
                    step != 0f
                }
                .focusRequester(focus).focusable().verticalScroll(scroll),
        ) { MarkdownText(text) }
    }
}
