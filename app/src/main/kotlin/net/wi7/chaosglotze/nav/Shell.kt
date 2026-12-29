package net.wi7.chaosglotze.nav

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import net.wi7.chaosglotze.LocalContainer
import net.wi7.chaosglotze.R
import net.wi7.chaosglotze.player.PlayerScreen
import net.wi7.chaosglotze.screens.BookmarksScreen
import net.wi7.chaosglotze.screens.ConferenceScreen
import net.wi7.chaosglotze.screens.ConferencesScreen
import net.wi7.chaosglotze.screens.HomeScreen
import net.wi7.chaosglotze.screens.LiveScreen
import net.wi7.chaosglotze.screens.SearchScreen
import net.wi7.chaosglotze.screens.SettingsScreen
import net.wi7.chaosglotze.screens.TalkScreen
import net.wi7.chaosglotze.ui.FocusBox
import net.wi7.chaosglotze.ui.FocusMemory
import net.wi7.chaosglotze.ui.HeaderState
import net.wi7.chaosglotze.ui.Item
import net.wi7.chaosglotze.ui.ItemActions
import net.wi7.chaosglotze.ui.LocalAppConfig
import net.wi7.chaosglotze.ui.LocalContentEntry
import net.wi7.chaosglotze.ui.LocalFocusMemory
import net.wi7.chaosglotze.ui.LocalHeaderState
import net.wi7.chaosglotze.ui.LocalItemActions
import net.wi7.chaosglotze.ui.LocalLibrary
import net.wi7.chaosglotze.ui.QColors
import net.wi7.chaosglotze.ui.QIcon
import net.wi7.chaosglotze.ui.QType
import net.wi7.chaosglotze.ui.TalkMenu
import net.wi7.chaosglotze.ui.rememberNow
import net.wi7.chaosglotze.ui.clock

val RailWidth = 60.dp

/** App frame: rail and clock around the current page; the player gets the whole screen. */
@Composable
fun Shell(onLeave: () -> Unit) {
    val container = LocalContainer.current
    val nav = container.navigator
    val library by container.library.data.collectAsStateWithLifecycle()
    val config by container.config.config.collectAsStateWithLifecycle()
    val focusMemory = remember { FocusMemory() }
    val contentEntry = remember { FocusRequester() }
    val rail = remember { Tab.entries.associateWith { FocusRequester() } }
    val header = remember { HeaderState() }
    var railFocused by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<Item.Talk?>(null) }

    val actions = remember(nav) {
        fun open(page: Page) {
            focusMemory.forget(page.id)
            nav.open(page)
        }
        fun play(item: Item, start: Long? = null) {
            when (item) {
                is Item.Talk -> open(Page.Player(PlayRequest.Talk(item.event, start)))
                is Item.Live -> if (item.playable) open(Page.Player(PlayRequest.Live(item.conference, item.room)))
                is Item.Relive -> open(Page.Player(PlayRequest.Relive(item.talk)))
                is Item.Conf -> open(Page.OfConference(item.conference))
            }
        }
        ItemActions(
            open = { if (it is Item.Talk) open(Page.OfTalk(it.event)) else play(it) },
            play = ::play,
            menu = { if (it is Item.Talk) menuFor = it },
        )
    }

    CompositionLocalProvider(
        LocalFocusMemory provides focusMemory, LocalContentEntry provides contentEntry, LocalHeaderState provides header,
        LocalItemActions provides actions, LocalLibrary provides library, LocalAppConfig provides config,
    ) {
        val page = nav.current
        // Back: detail page -> previous page, tab -> rail, rail -> home, home rail -> leave.
        BackHandler(enabled = page !is Page.Player) {
            when {
                !nav.atTop -> nav.back()
                !railFocused -> runCatching { rail.getValue(nav.tab).requestFocus() }
                nav.tab != Tab.HOME -> { nav.switchTo(Tab.HOME) }
                else -> onLeave()
            }
        }
        Box(Modifier.fillMaxSize().background(QColors.Background)) {
            if (page is Page.Player) {
                PlayerScreen(page.request, onExit = nav::back)
            } else {
                Box(Modifier.fillMaxSize().padding(start = RailWidth)) {
                    key(page.id) { PageContent(page) }
                }
                Clock(header.visible, Modifier.align(Alignment.TopEnd))
                Rail(
                    active = nav.tab, requesters = rail, contentEntry = contentEntry,
                    onSelect = { tab ->
                        if (tab == nav.tab && nav.atTop) runCatching { contentEntry.requestFocus() } else nav.switchTo(tab)
                    },
                    onFocusChange = { railFocused = it },
                )
            }
            menuFor?.let { TalkMenu(it, onDismiss = { menuFor = null }, onConference = { c -> actions.open(Item.Conf(c)) }) }
        }
    }
}

@Composable
private fun PageContent(page: Page) = when (page) {
    is Page.Top -> when (page.tab) {
        Tab.HOME -> HomeScreen()
        Tab.LIVE -> LiveScreen()
        Tab.CONFERENCES -> ConferencesScreen()
        Tab.SEARCH -> SearchScreen()
        Tab.BOOKMARKS -> BookmarksScreen()
        Tab.SETTINGS -> SettingsScreen()
    }
    is Page.OfConference -> ConferenceScreen(page.conference)
    is Page.OfTalk -> TalkScreen(page.event)
    is Page.Player -> Unit
}

@Composable
fun Clock(visible: Boolean, modifier: Modifier = Modifier) {
    val now = rememberNow()
    AnimatedVisibility(visible, modifier, enter = fadeIn(tween(160)), exit = fadeOut(tween(160))) {
        Text(clock(now), style = QType.rowTitle.copy(fontSize = 14.sp), color = QColors.Muted, modifier = Modifier.padding(top = 20.dp, end = 30.dp))
    }
}

private class RailItem(val tab: Tab, @StringRes val label: Int, @DrawableRes val icon: Int)

private val railItems = listOf(
    RailItem(Tab.HOME, R.string.nav_home, R.drawable.ic_home),
    RailItem(Tab.LIVE, R.string.nav_live, R.drawable.ic_live_tv),
    RailItem(Tab.CONFERENCES, R.string.nav_conferences, R.drawable.ic_grid_view),
    RailItem(Tab.SEARCH, R.string.nav_search, R.drawable.ic_search),
    RailItem(Tab.BOOKMARKS, R.string.nav_bookmarks, R.drawable.ic_bookmark_fill),
    RailItem(Tab.SETTINGS, R.string.nav_settings, R.drawable.ic_settings),
)

/** Icons only; opens with labels while one of its entries has focus. */
@Composable
fun Rail(
    active: Tab,
    requesters: Map<Tab, FocusRequester>,
    contentEntry: FocusRequester,
    onSelect: (Tab) -> Unit,
    onFocusChange: (Boolean) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val width by animateDpAsState(if (open) 205.dp else RailWidth, tween(180), label = "rail")
    Box(
        Modifier.fillMaxHeight().width(width)
            .drawBehind {
                if (open) {
                    drawRect(QColors.Background)
                    drawRect(Color.White.copy(alpha = 0.09f), Offset(size.width - 1.dp.toPx(), 0f), Size(1.dp.toPx(), size.height))
                }
            }
            .onFocusChanged { open = it.hasFocus; onFocusChange(it.hasFocus) },
    ) {
        Row(Modifier.padding(start = 16.dp, top = 17.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(painterResource(R.drawable.ic_logo), null, tint = Color.Unspecified, modifier = Modifier.size(30.dp))
            Text(stringResource(R.string.app_name), style = QType.menuTitle.copy(fontSize = 18.sp), color = QColors.Foreground, maxLines = 1, softWrap = false, modifier = Modifier.alpha(if (open) 1f else 0f))
        }
        Column(Modifier.fillMaxHeight().padding(start = 11.dp, top = 76.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            railItems.forEach {
                if (it.tab == Tab.SETTINGS) Spacer(Modifier.weight(1f))
                RailEntry(it, open, it.tab == active, requesters.getValue(it.tab), contentEntry) { onSelect(it.tab) }
            }
        }
    }
}

@Composable
private fun RailEntry(item: RailItem, open: Boolean, active: Boolean, requester: FocusRequester, contentEntry: FocusRequester, onClick: () -> Unit) {
    FocusBox(Modifier.focusRequester(requester).focusProperties { right = contentEntry }, onClick = onClick) { focused ->
        val fg = if (focused) QColors.Background else if (active) QColors.Accent else QColors.Muted
        Row(
            Modifier.width(if (open) 183.dp else 38.dp).height(36.dp).clip(CircleShape).background(if (focused) QColors.Focus else Color.Transparent).padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            QIcon(item.icon, fg, size = 18.dp)
            Text(stringResource(item.label), style = QType.railLabel, color = fg, maxLines = 1, softWrap = false, modifier = Modifier.alpha(if (open) 1f else 0f))
        }
    }
}
