package net.wi7.chaosglotze.ui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import net.wi7.chaosglotze.LocalContainer
import net.wi7.chaosglotze.R

/** Last values per page, so going back shows the page at once instead of loading again. */
class LoadCache {
    private val values = mutableMapOf<String, Any>()
    operator fun get(key: String): Any? = values[key]
    operator fun set(key: String, value: Any) { values[key] = value }
}

@Stable
class LoadState<T : Any>(initial: T?) {
    var value by mutableStateOf(initial)
        internal set
    var failed by mutableStateOf(false)
        internal set
    internal var attempt by mutableIntStateOf(0)

    fun retry() {
        failed = false
        attempt++
    }
}

/** Loads (and prepares) a value for a page in the background and, with [refreshMs], keeps it fresh. A failed refresh keeps the old value. */
@Suppress("UNCHECKED_CAST")
@Composable
fun <T : Any> rememberLoad(key: String, refreshMs: Long? = null, load: suspend () -> T): LoadState<T> {
    val cache = LocalContainer.current.loads
    val state = remember(key) { LoadState(cache[key] as T?) }
    LaunchedEffect(key, state.attempt) {
        while (true) {
            try {
                val v = withContext(Dispatchers.Default) { load() }
                cache[key] = v
                state.value = v
                state.failed = false
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                state.failed = true
            }
            delay(refreshMs ?: break)
        }
    }
    return state
}

@Composable
fun <T : Any> Loaded(state: LoadState<T>, content: @Composable (T) -> Unit) {
    val v = state.value
    when {
        v != null -> content(v)
        state.failed -> Notice(stringResource(R.string.load_failed), stringResource(R.string.retry), state::retry)
        else -> LoadingHint()
    }
}

/** Holds the focus while nothing else is there, otherwise the rail would fly open. Fast pages never show the text. */
@Composable
private fun LoadingHint() {
    val entry = LocalContentEntry.current
    var show by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().focusRequester(entry).focusable(), contentAlignment = Alignment.Center) {
        if (show) Text(stringResource(R.string.loading), style = QType.body, color = QColors.Muted)
    }
    LaunchedEffect(Unit) {
        runCatching { entry.requestFocus() }
        delay(300)
        show = true
    }
}

/** A message in place of content, optionally with one button. Always focusable, so the rail has somewhere to go. */
@Composable
fun Notice(text: String, action: String? = null, onAction: () -> Unit = {}) {
    val entry = LocalContentEntry.current
    Column(
        Modifier.fillMaxSize().padding(start = 24.dp, top = 110.dp).then(if (action == null) Modifier.focusRequester(entry).focusable() else Modifier),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(text, style = QType.body.copy(fontSize = 15.sp, lineHeight = 22.sp), color = QColors.Muted, modifier = Modifier.widthIn(max = 480.dp))
        if (action != null) QButton(action, onAction, Modifier.focusRequester(entry), icon = R.drawable.ic_refresh)
    }
    LaunchedEffect(Unit) { runCatching { entry.requestFocus() } }
}
