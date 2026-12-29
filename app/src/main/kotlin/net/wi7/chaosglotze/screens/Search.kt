package net.wi7.chaosglotze.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import net.wi7.chaosglotze.LocalContainer
import net.wi7.chaosglotze.R
import net.wi7.chaosglotze.data.Event
import net.wi7.chaosglotze.ui.FocusBox
import net.wi7.chaosglotze.ui.InitialFocusEffect
import net.wi7.chaosglotze.ui.Item
import net.wi7.chaosglotze.ui.QColors
import net.wi7.chaosglotze.ui.QIcon
import net.wi7.chaosglotze.ui.QType
import net.wi7.chaosglotze.ui.Tile
import net.wi7.chaosglotze.ui.rememberScreenFocus
import net.wi7.chaosglotze.ui.tracked

/** [results] belong to [query] once [searching] is false. */
data class SearchState(val query: String = "", val searching: Boolean = false, val results: List<Event> = emptyList(), val failed: Boolean = false)

@Composable
fun SearchScreen() {
    val container = LocalContainer.current
    // The state outlives the page, so coming back from a talk shows the same results.
    var state by remember { mutableStateOf(container.loads["search"] as? SearchState ?: SearchState()) }
    fun set(s: SearchState) { state = s; container.loads["search"] = s }
    LaunchedEffect(state.query) {
        val q = state.query.trim()
        if (!state.searching) return@LaunchedEffect
        delay(350)
        try {
            set(SearchState(state.query, false, container.api.search(q)))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            set(SearchState(state.query, failed = true))
        }
    }
    SearchContent(state) { q -> set(state.copy(query = q.take(60), searching = q.isNotBlank(), results = if (q.isBlank()) emptyList() else state.results, failed = false)) }
}

private const val SPACE = "space"
private const val DELETE = "delete"
/** Seven units per row: delete takes two, the space bar a whole row. */
private val keys = ("abcdefghijklmnopqrstuvwxyzäöüß0123456789".map { it.toString() } + DELETE).chunked(7) + listOf(listOf(SPACE))
private val KeySize = 34.dp
private val KeyGap = 5.dp

@Composable
fun SearchContent(state: SearchState, onQuery: (String) -> Unit) {
    val results = state.results.map { Item.Talk(it) }
    val sf = rememberScreenFocus("tab:SEARCH", listOf(keys.flatten().map { "key:$it" }, results.map { it.key }))
    InitialFocusEffect(sf, null)
    Row(Modifier.fillMaxSize().padding(start = 24.dp, top = 56.dp), horizontalArrangement = Arrangement.spacedBy(26.dp)) {
        Column(Modifier.width(KeySize * 7 + KeyGap * 6), verticalArrangement = Arrangement.spacedBy(KeyGap)) {
            QueryBox(state.query)
            keys.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(KeyGap)) {
                    row.forEach { k ->
                        val wide = k == SPACE || k == DELETE
                        val label = when (k) { SPACE -> stringResource(R.string.key_space); DELETE -> stringResource(R.string.key_delete); else -> k }
                        FocusBox(
                            Modifier.width(when (k) { SPACE -> KeySize * 7 + KeyGap * 6; DELETE -> KeySize * 2 + KeyGap; else -> KeySize }).height(KeySize).tracked(sf, "key:$k"),
                            onClick = { onQuery(when (k) { SPACE -> state.query + " "; DELETE -> state.query.dropLast(1); else -> state.query + k }) },
                            onLongClick = if (k == DELETE) ({ onQuery("") }) else null,
                        ) { focused ->
                            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)).background(if (focused) QColors.Focus else QColors.Surface2), contentAlignment = Alignment.Center) {
                                Text(label, style = if (wide) QType.key.copy(fontSize = 11.sp) else QType.key, color = if (focused) QColors.Background else QColors.Foreground, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }
        Column(Modifier.weight(1f)) {
            val title = when {
                state.query.isBlank() -> stringResource(R.string.search_prompt)
                state.searching && results.isEmpty() -> stringResource(R.string.search_searching)
                state.failed -> stringResource(R.string.load_failed)
                results.isEmpty() -> stringResource(R.string.search_empty)
                else -> stringResource(R.string.search_results, state.query.trim())
            }
            Text(title, style = QType.rowTitle, color = QColors.Foreground, maxLines = 2, modifier = Modifier.padding(top = 8.dp, bottom = 10.dp, end = 70.dp))
            LazyVerticalGrid(
                GridCells.Fixed(3), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 4.dp, end = 24.dp, top = 6.dp, bottom = 120.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(18.dp),
            ) { items(results, key = { it.key }) { Tile(it, Modifier.tracked(sf, it.key), 181.dp) } }
        }
    }
}

@Composable
private fun QueryBox(query: String) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 4.dp).height(42.dp).clip(RoundedCornerShape(8.dp)).background(QColors.Surface).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        QIcon(R.drawable.ic_search, QColors.Muted, size = 17.dp)
        // The end of a long query is what is being typed.
        Text(query.takeLast(22), style = QType.menuTitle, color = QColors.Foreground, maxLines = 1, softWrap = false)
        Box(Modifier.width(1.5.dp).height(20.dp).background(QColors.Accent))
    }
}
