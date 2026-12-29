package net.wi7.chaosglotze.nav

import androidx.compose.runtime.mutableStateListOf
import net.wi7.chaosglotze.data.Conference
import net.wi7.chaosglotze.data.Event
import net.wi7.chaosglotze.data.LiveConference
import net.wi7.chaosglotze.data.LiveRoom
import net.wi7.chaosglotze.data.ReliveTalk

enum class Tab { HOME, LIVE, CONFERENCES, SEARCH, BOOKMARKS, SETTINGS }

/** What the player should play. */
sealed interface PlayRequest {
    /** [startSeconds] null = where it was left. */
    data class Talk(val event: Event, val startSeconds: Long? = null) : PlayRequest
    data class Live(val conference: LiveConference, val room: LiveRoom) : PlayRequest
    data class Relive(val talk: ReliveTalk) : PlayRequest
}

sealed interface Page {
    /** Key for focus memory. */
    val id: String

    data class Top(val tab: Tab) : Page { override val id get() = "tab:$tab" }
    data class OfConference(val conference: Conference) : Page { override val id get() = "conference:${conference.acronym}" }
    data class OfTalk(val event: Event) : Page { override val id get() = "talk:${event.guid}" }
    data class Player(val request: PlayRequest) : Page { override val id get() = "player" }
}

/** A plain back stack: one tab at the bottom, detail pages and the player on top. */
class Navigator {
    private val stack = mutableStateListOf<Page>(Page.Top(Tab.HOME))
    val current get() = stack.last()
    val tab get() = (stack.first() as Page.Top).tab
    val inPlayer get() = current is Page.Player
    val atTop get() = stack.size == 1

    fun open(page: Page) {
        if (page != current) stack.add(page)
    }

    fun switchTo(tab: Tab) {
        stack.clear()
        stack.add(Page.Top(tab))
    }

    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }
}
