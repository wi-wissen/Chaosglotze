package net.wi7.chaosglotze.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import net.wi7.chaosglotze.LocalContainer
import net.wi7.chaosglotze.R
import net.wi7.chaosglotze.data.Conference

/** Long OK on a talk. */
@Composable
fun TalkMenu(item: Item.Talk, onDismiss: () -> Unit, onConference: (Conference) -> Unit) {
    val event = item.event
    val store = LocalContainer.current.library
    val library = LocalLibrary.current
    val actions = LocalItemActions.current
    val first = remember { FocusRequester() }
    val watched = library.isWatched(event.guid)
    val bookmarked = library.isBookmarked(event.guid)
    fun close(then: () -> Unit) { onDismiss(); then() }
    QDialog(event.title, event.speakers.ifBlank { null }, onDismiss, initialFocus = first) {
        MenuRow(stringResource(R.string.talk_play), { close { actions.play(item, null) } }, Modifier.focusRequester(first), R.drawable.ic_play_arrow_fill)
        MenuRow(stringResource(R.string.menu_details), { close { actions.open(item) } }, icon = R.drawable.ic_info)
        MenuRow(
            stringResource(if (bookmarked) R.string.menu_bookmark_remove else R.string.talk_bookmark), { close { store.toggleBookmark(event) } },
            icon = if (bookmarked) R.drawable.ic_bookmark_fill else R.drawable.ic_bookmark,
        )
        MenuRow(
            stringResource(if (watched) R.string.menu_unwatched else R.string.menu_watched),
            { close { if (watched) store.clearProgress(event.guid) else store.saveProgress(event, 0, true) } },
            icon = R.drawable.ic_visibility,
        )
        event.conferenceAcronym?.let { acronym ->
            MenuRow(stringResource(R.string.menu_conference), { close { onConference(Conference(acronym, event.conferenceTitle)) } }, icon = R.drawable.ic_grid_view)
        }
    }
}
