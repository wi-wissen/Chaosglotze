package net.wi7.chaosglotze

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.platform.app.InstrumentationRegistry
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.compose.AsyncImage
import coil3.imageDecoderEnabled
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.util.TimeZone
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import net.wi7.chaosglotze.data.ConfigStore
import net.wi7.chaosglotze.data.Frames
import net.wi7.chaosglotze.data.Library
import net.wi7.chaosglotze.data.MediaApi
import net.wi7.chaosglotze.nav.Page
import net.wi7.chaosglotze.nav.PlayRequest
import net.wi7.chaosglotze.nav.Shell
import net.wi7.chaosglotze.nav.Tab
import net.wi7.chaosglotze.player.OsdButton
import net.wi7.chaosglotze.player.OsdModel
import net.wi7.chaosglotze.player.PlayerOsd
import net.wi7.chaosglotze.player.PlayerShade
import net.wi7.chaosglotze.player.Preview
import net.wi7.chaosglotze.ui.GlotzeTheme
import net.wi7.chaosglotze.ui.LocalFixedNow
import net.wi7.chaosglotze.update.LocalUpdateController
import net.wi7.chaosglotze.update.UpdateController
import net.wi7.chaosglotze.update.UpdateUiState
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Drives the real app (rail, pages, focus, remote keys) with recorded API answers on a 1920×1080 TV and takes the
 * pictures in `app/src/test/screenshots`. Record: ./gradlew :app:recordRoborazziDebug, compare: verifyRoborazziDebug.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalRoborazziApi::class, DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class AppTest(private val locale: String) {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    /** During the third day of 40C3, when the answers were recorded. */
    private var now = Instant.ofEpochSecond(1798500400)
    private val dir = Files.createTempDirectory("app").toFile()
    private val container = Container(
        MediaApi(Fixtures.http), Library(File(dir, "library.json")) { now.toEpochMilli() },
        ConfigStore(File("../site/config/conferences.json").readText(), File(dir, "c.json"), Fixtures.http),
    )
    private val nav get() = container.navigator
    private var left = false

    @Before
    fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"))
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        SingletonImageLoader.setUnsafe { ImageLoader.Builder(it).components { add(OkHttpNetworkFetcherFactory(callFactory = { Fixtures.http })) }.imageDecoderEnabled(false).build() }
        val talks = Fixtures.congress.events
        container.library.savePosition(talks[3], talks[3].seconds / 3, talks[3].seconds)
        container.library.savePosition(talks[9], talks[9].seconds * 3 / 4, talks[9].seconds)
        container.library.saveProgress(talks[5], 0, true)
        listOf(12, 20, 31, 44, 57).forEach { container.library.toggleBookmark(talks[it]) }
    }

    protected fun start() {
        val updates = object : UpdateController {
            override val state = MutableStateFlow(UpdateUiState(enabled = true, currentVersion = "1.0.0"))
            override fun check(manual: Boolean) = Unit
            override fun install() = Unit
            override fun dismissDialog() = Unit
        }
        rule.setContent {
            GlotzeTheme {
                CompositionLocalProvider(LocalContainer provides container, LocalFixedNow provides now, LocalUpdateController provides updates) {
                    Shell(onLeave = { left = true })
                }
            }
        }
        settle()
    }

    /** Waits for the background work (API answers, pictures) that the test clock does not know about. */
    private fun settle() = repeat(8) {
        rule.waitForIdle()
        Thread.sleep(60)
        rule.mainClock.advanceTimeBy(100)
    }

    private fun press(first: Key, vararg more: Long) = (listOf(first.keyCode) + more.toList()).forEach { k ->
        rule.onAllNodes(isRoot()).onLast().performKeyInput { pressKey(Key(k)) }
        settle()
    }

    private fun back() {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    private fun snap(name: String) = captureScreenRoboImage("src/test/screenshots/${locale}_$name.png")

    private fun open(page: Page) {
        rule.runOnUiThread { if (page is Page.Top) nav.switchTo(page.tab) else nav.open(page) }
        settle()
    }

    /** Text of the focused element, to see where the focus is. */
    private fun focusedText(): String {
        val node = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes().lastOrNull() ?: return "nothing"
        fun all(n: androidx.compose.ui.semantics.SemanticsNode): List<String> =
            n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.children.flatMap(::all)
        return all(node).joinToString("|")
    }

    protected fun pages() {
        start()
        snap("home")
        open(Page.Top(Tab.LIVE)); snap("live")
        open(Page.Top(Tab.CONFERENCES)); snap("conferences")
        press(Key.DirectionRight, *LongArray(6) { Key.DirectionRight.keyCode }); snap("conferences_older")
        open(Page.OfConference(Fixtures.congress)); snap("conference")
        open(Page.OfTalk(Fixtures.event(Fixtures.FAKE_SCIENCE))); snap("talk")
        open(Page.Top(Tab.SEARCH)); press(Key.DirectionRight, Key.DirectionCenter.keyCode, Key.DirectionCenter.keyCode); snap("search")
        assertTrue(rule.onAllNodes(hasText("Security Nightmares", substring = true, ignoreCase = true)).fetchSemanticsNodes().isNotEmpty())
        open(Page.Top(Tab.BOOKMARKS)); snap("bookmarks")
        open(Page.Top(Tab.SETTINGS)); snap("settings")
        press(Key.DirectionUp, Key.DirectionCenter.keyCode, Key.DirectionDown.keyCode, Key.DirectionCenter.keyCode, Key.DirectionDown.keyCode, Key.DirectionCenter.keyCode); snap("settings_audio")
        assertEquals(listOf("deu", "eng"), container.library.data.value.audioLanguages)
    }

    /** Descriptions with Markdown and stray line separators. */
    protected fun descriptions() {
        start()
        for ((name, guid) in listOf("car" to Fixtures.CAR_REPAIR, "lists" to Fixtures.WITH_LISTS)) {
            open(Page.OfTalk(Fixtures.event(guid))); snap("text_${name}_short")
            press(Key.DirectionRight, Key.DirectionRight.keyCode, Key.DirectionCenter.keyCode)
            if (name == "lists") press(Key.DirectionDown, Key.DirectionDown.keyCode, Key.DirectionDown.keyCode)
            snap("text_$name")
            press(Key.DirectionCenter); back()
        }
    }

    /** Months after the congress. */
    protected fun quiet() {
        now = Instant.parse("2027-05-12T18:30:00Z")
        Fixtures.quiet = true
        try {
            start()
            assertTrue(rule.onAllNodes(hasText("LIVE")).fetchSemanticsNodes().isEmpty())
            assertTrue(rule.onAllNodes(hasText("RELIVE")).fetchSemanticsNodes().isEmpty())
            snap("home_quiet")
            press(Key.DirectionDown); snap("home_quiet_scrolled")
            open(Page.Top(Tab.LIVE)); snap("live_quiet")
        } finally {
            Fixtures.quiet = false
        }
    }

    protected fun remote() {
        start()
        // The first tile has the focus; OK on a live room starts the player, so go down to the talks first.
        val first = focusedText()
        assertTrue(first.isNotBlank() && first != "nothing", first)
        press(Key.DirectionRight)
        assertTrue(focusedText() != first)
        press(Key.DirectionDown, Key.DirectionDown.keyCode, Key.DirectionDown.keyCode)
        val talk = focusedText()
        snap("home_scrolled")
        press(Key.DirectionCenter)
        assertIs<Page.OfTalk>(nav.current, talk)
        back()
        // Same tile again, without loading.
        assertEquals(talk, focusedText())
        // Back goes to the rail, then leaves.
        back()
        snap("rail")
        press(Key.DirectionDown, Key.DirectionDown.keyCode, Key.DirectionCenter.keyCode)
        assertEquals(Tab.CONFERENCES, nav.tab)
        back(); back()
        assertEquals(Tab.HOME, nav.tab)
        back(); back()
        assertTrue(left)
    }

    protected fun filter() {
        start()
        open(Page.OfConference(Fixtures.congress))
        val first = focusedText()
        press(Key.DirectionUp, Key.DirectionUp.keyCode, Key.DirectionRight.keyCode, Key.DirectionCenter.keyCode)
        snap("conference_filtered")
        press(Key.DirectionDown, Key.DirectionDown.keyCode)
        assertTrue(focusedText().isNotBlank())
        press(Key.DirectionCenter)
        assertIs<Page.OfTalk>(nav.current, first)
        back()
        assertIs<Page.OfConference>(nav.current)
        assertTrue(focusedText() != "nothing")
    }

    protected fun osd() {
        val event = Fixtures.event(Fixtures.FAKE_SCIENCE)
        fun load(url: String) = Fixtures.http.newCall(okhttp3.Request.Builder().url(url).build()).execute().body!!.bytes()
        val vtt = load(event.thumbnailsUrl!!).decodeToString()
        val frames = Frames.parse(vtt, event.thumbnailsUrl!!)
        val at = 1_460L
        val frame = Frames.at(frames, at * 1000)
        val preview = frame?.let { f ->
            load(f.sheetUrl).let { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size) }?.let { Preview(it.asImageBitmap(), f) }
        }
        var seeking by androidx.compose.runtime.mutableStateOf(false)
        rule.setContent {
            GlotzeTheme {
                Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)) {
                    AsyncImage(event.posterUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    PlayerShade(Modifier.fillMaxSize())
                    val focus = remember { FocusRequester() }
                    PlayerOsd(
                        OsdModel(
                            context = event.conferenceTitle!!, place = "", info = "1080p", title = event.title, subLine = event.speakers, live = false,
                            positionSeconds = if (seeking) at else event.seconds * 2 / 5, durationSeconds = event.seconds, playing = true,
                            seekHint = if (seeking) "+5:00 · 1 min" else null, timelineUrl = event.timelineUrl, preview = if (seeking) preview else null,
                            buttons = listOf(
                                OsdButton(R.drawable.ic_speed, rule.activity.getString(R.string.player_speed, "1×")) {},
                                OsdButton(R.drawable.ic_hd, rule.activity.getString(R.string.player_quality)) {},
                                OsdButton(R.drawable.ic_bookmark, rule.activity.getString(R.string.talk_bookmark)) {},
                            ),
                        ),
                        {}, {}, focus,
                    )
                    androidx.compose.runtime.LaunchedEffect(Unit) { focus.requestFocus() }
                }
            }
        }
        settle(); snap("player")
        rule.runOnUiThread { seeking = true }
        settle(); snap("player_seek")
    }

    protected fun playLive() {
        start()
        press(Key.DirectionCenter)
        val page = assertIs<Page.Player>(nav.current)
        assertIs<PlayRequest.Live>(page.request)
        back(); back()
        assertTrue(nav.atTop)
    }
}

private const val TV = "w960dp-h540dp-land-television-xhdpi"

@Config(sdk = [35], application = Application::class, qualifiers = "de-$TV")
class GermanAppTest : AppTest("de") {
    @Test fun allPages() = pages()
    @Test fun quietDay() = quiet()
    @Test fun talkDescriptions() = descriptions()
    @Test fun remoteControl() = remote()
    @Test fun conferenceFilter() = filter()
    @Test fun playerControls() = osd()
    @Test fun okOnALiveRoomStartsThePlayer() = playLive()
}

@Config(sdk = [35], application = Application::class, qualifiers = "en-$TV")
class EnglishAppTest : AppTest("en") {
    @Test fun allPages() = pages()
}
