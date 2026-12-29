package net.wi7.chaosglotze.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import net.wi7.chaosglotze.data.AppConfig
import net.wi7.chaosglotze.data.Catalog
import net.wi7.chaosglotze.data.Conference
import net.wi7.chaosglotze.data.Event
import net.wi7.chaosglotze.data.LibraryData
import net.wi7.chaosglotze.data.LiveConference
import net.wi7.chaosglotze.data.LiveRoom
import net.wi7.chaosglotze.data.Playables
import net.wi7.chaosglotze.data.ReliveTalk
import net.wi7.chaosglotze.data.TalkTags

/** Anything that can be shown as a tile. */
sealed interface Item {
    val key: String

    data class Talk(val event: Event) : Item { override val key get() = "talk:${event.guid}" }
    data class Live(val conference: LiveConference, val room: LiveRoom) : Item {
        override val key get() = "live:${conference.slug}:${room.slug}"
        val playable get() = Playables.liveVersions(room).isNotEmpty()
    }
    data class Relive(val talk: ReliveTalk) : Item { override val key get() = "relive:${talk.conference}:${talk.id}" }
    data class Conf(val conference: Conference) : Item { override val key get() = "conf:${conference.acronym}" }
}

class ItemActions(
    /** OK: talk -> details, conference -> its talks, streams start at once. */
    val open: (Item) -> Unit = {},
    val play: (Item, Long?) -> Unit = { _, _ -> },
    /** Long OK. */
    val menu: (Item) -> Unit = {},
)

val LocalItemActions = staticCompositionLocalOf { ItemActions() }
val LocalLibrary = staticCompositionLocalOf { LibraryData() }
val LocalAppConfig = staticCompositionLocalOf { AppConfig() }

@Composable
fun tagsOf(event: Event): TalkTags {
    val config = LocalAppConfig.current
    return remember(event, config) { Catalog.tags(event, event.conferenceAcronym, config::isRoom) }
}
