package net.wi7.chaosglotze

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import net.wi7.chaosglotze.data.AppConfig
import net.wi7.chaosglotze.data.Catalog
import net.wi7.chaosglotze.data.Event
import net.wi7.chaosglotze.data.Frames
import net.wi7.chaosglotze.data.Library
import net.wi7.chaosglotze.data.LogoAnalysis
import net.wi7.chaosglotze.data.Markdown
import net.wi7.chaosglotze.data.MediaApi
import net.wi7.chaosglotze.data.Playables
import net.wi7.chaosglotze.data.Recording
import net.wi7.chaosglotze.data.Topic
import net.wi7.chaosglotze.data.Version
import net.wi7.chaosglotze.player.PlayerLogic

class CatalogTest {
    private val series = Catalog.series(Fixtures.conferences)

    @Test
    fun congressComesFirstAndNewestFirst() {
        assertEquals(Catalog.CONGRESS, series.first().key)
        assertEquals(listOf("40c3", "39c3", "38c3", "37c3"), series.first().conferences.take(4).map { it.acronym })
        assertEquals("40c3", Catalog.newestCongress(Fixtures.conferences)?.acronym)
    }

    @Test
    fun everyConferenceWithTalksIsReachable() {
        val shown = series.flatMap { it.conferences }.map { it.acronym }.toSet()
        assertEquals(Fixtures.conferences.filter { it.lastReleasedAt != null }.map { it.acronym }.toSet(), shown)
    }

    @Test
    fun tagsAreSortedByMeaning() {
        val tags = Fixtures.congress.events.map { Catalog.tags(it, "40c3", Fixtures.config::isRoom) }
        val facets = Catalog.facets(tags)
        assertTrue("Security and Hacking" in facets.topics, facets.toString())
        assertTrue(facets.topics.none { it.startsWith("Day") || it.contains("40c3", true) || it.length < 4 }, facets.topics.toString())
        val e = Event("x", tags = listOf("38c3", "2024", "Day 2", "Saal GLITCH", "Security", "ABC12", null))
        val t = Catalog.tags(e, "38c3", Fixtures.config::isRoom)
        assertEquals(listOf("Security"), t.topics)
        assertEquals("Saal GLITCH", t.room)
        assertEquals(2, t.day)
    }

    @Test
    fun topicsMatchWholeWordsOnly() {
        assertEquals(Topic.ART, Topic.of("Art & Beauty"))
        assertEquals(Topic.SOCIETY, Topic.of("Ethics, Society and Politics"))
        assertNull(Topic.of("Smart Home"))
    }

    @Test
    fun filterCombinesCriteria() {
        val f = Catalog.Filter(topic = "Science", day = 1)
        val tags = Fixtures.congress.events.map { Catalog.tags(it, "40c3", Fixtures.config::isRoom) }
        assertTrue(tags.filter(f::accepts).all { "Science" in it.topics && it.day == 1 })
    }
}

class PlayablesTest {
    @Test
    fun severalLanguagesInOneFileComeFirst() {
        val versions = Playables.versions(Fixtures.event(Fixtures.HEARTBREAK))
        assertEquals("deu-eng", versions.first().label.split('-').take(2).joinToString("-"))
        assertEquals(1, versions.count { it.kind == Version.Kind.TALK })
        assertEquals(listOf(1080, 576), versions.first().sources.map { it.height })
        assertTrue(versions.first().sources.all { it.mimeType == "video/mp4" && it.url.startsWith("https://") })
    }

    @Test
    fun liveRoomsUseVideoNotAudio() {
        val rooms = Fixtures.live.flatMap { it.groups }.flatMap { it.rooms }
        val versions = Playables.liveVersions(rooms.first())
        assertEquals(1, versions.size)
        assertTrue("hd" in versions.first().sources.first().url, versions.toString())
    }

    @Test
    fun startPosition() {
        assertEquals(120, PlayerLogic.startSeconds(null, 120, 3000))
        assertEquals(0, PlayerLogic.startSeconds(0, 120, 3000))
        assertEquals(0, PlayerLogic.startSeconds(null, 2999, 3000))
    }

    @Test
    fun qualityFallsBackToTheNextLowerFile() {
        val v = Playables.versions(Fixtures.event(Fixtures.HEARTBREAK)).first()
        assertEquals(1080, PlayerLogic.pickSource(v, null).height)
        assertEquals(576, PlayerLogic.pickSource(v, 720).height)
    }
}

class MediaApiTest {
    private val api = MediaApi(Fixtures.http)

    @Test
    fun relivesLeaveOutReleasedTalks() = runBlocking {
        val relive = api.relive()
        val released = Fixtures.congress.events.map { it.guid }.toSet()
        assertTrue(relive.isNotEmpty())
        assertTrue(relive.none { it.guid in released })
        assertTrue(relive.all { it.playlist.startsWith("https://") })
    }

    @Test
    fun searchAndRecent() = runBlocking {
        assertEquals(5, api.search("mitre").size)
        assertEquals(40, api.recent().size)
    }
}

class FramesTest {
    private val vtt = "WEBVTT\n\n00:00.000 --> 00:03.000\na-00.jpg?xywh=0,0,160,90\n\n1:00:03.000 --> 1:00:06.500\na-01.jpg#xywh=160,90,160,90\n"

    @Test
    fun parsesAndFinds() {
        val f = Frames.parse(vtt, "https://x/y/a.vtt")
        assertEquals("https://x/y/a-00.jpg", f[0].sheetUrl)
        assertEquals(3_603_000, f[1].startMs)
        assertEquals(f[0], Frames.at(f, 2_000))
        assertEquals(f[1], Frames.at(f, 9_999_999))
        assertNull(Frames.at(emptyList(), 5))
    }
}

class LibraryTest {
    private val file = File(Files.createTempDirectory("lib").toFile(), "library.json")
    private val talk = Event("a", "A", description = "long", duration = 1000)

    private fun settle(check: () -> Boolean) { repeat(100) { if (check()) return; Thread.sleep(20) }; error("not written") }

    @Test
    fun watchedAt95PercentAndStaysWatched() {
        val lib = Library(file)
        lib.savePosition(talk, 949, 1000)
        assertFalse(lib.data.value.isWatched("a"))
        assertEquals(0.949f, lib.data.value.fraction(talk))
        lib.savePosition(talk, 950, 1000)
        assertTrue(lib.data.value.isWatched("a"))
        assertTrue(lib.data.value.continueWatching.isEmpty())
        lib.savePosition(talk, 100, 1000)
        assertTrue(lib.data.value.isWatched("a"))
    }

    @Test
    fun survivesARestartAndABrokenFile() {
        val lib = Library(file)
        lib.toggleBookmark(talk)
        lib.setAudioLanguages(listOf("eng"))
        settle { file.exists() && "eng" in file.readText() }
        val again = Library(file).data.value
        assertTrue(again.isBookmarked("a"))
        assertNull(again.bookmarks.first().description)
        file.writeText("{broken")
        assertTrue(Library(file).data.value.bookmarks.isEmpty())
    }
}

class ConfigTest {
    @Test
    fun configIsValid() {
        val c = Fixtures.config
        assertTrue(c.version >= 1)
        val known = Fixtures.conferences.map { it.acronym }.toSet()
        c.logos.forEach { (acronym, style) ->
            assertTrue(acronym in known, acronym)
            assertTrue((style.scale ?: 1f) in 0.2f..1f, acronym)
            assertTrue(style.background?.matches(Regex("#[0-9a-f]{6}")) ?: true, acronym)
        }
        assertTrue(c.isRoom("Saal GLITCH"))
        assertFalse(c.isRoom("Security"))
        assertNull(AppConfig.parse("<html>"))
    }
}

class LogoAnalysisTest {
    private val white = -1
    private val black = 0xFF shl 24

    @Test
    fun cropsAndPicksAContrastingBackground() {
        val pixels = IntArray(100)
        for (y in 3..6) for (x in 2..7) if ((x + y) % 2 == 0) pixels[y * 10 + x] = black
        val look = assertNotNull(LogoAnalysis.analyse(pixels, 10, 10))
        assertEquals(listOf(2, 3, 8, 7), listOf(look.left, look.top, look.right, look.bottom))
        assertEquals(LogoAnalysis.LIGHT, look.background)
        val light = pixels.map { if (it == 0) 0 else white }.toIntArray()
        assertEquals(LogoAnalysis.DARK, LogoAnalysis.analyse(light, 10, 10)?.background)
    }

    @Test
    fun ownBackgroundFillsTheTile() {
        val look = assertNotNull(LogoAnalysis.analyse(IntArray(100) { white }, 10, 10))
        assertEquals(1f, look.scale)
        assertEquals(white, look.background)
        assertNull(LogoAnalysis.analyse(IntArray(100), 10, 10))
    }
}

class LanguageTest {
    private fun file(language: String) = Recording(mimeType = "video/mp4", url = "https://x/$language.mp4", language = language, folder = "h264-hd")
    private fun start(original: String, files: List<String>, vararg wanted: String) =
        Playables.start(Playables.ofEvent(Event("a", "A", originalLanguage = original, recordings = files.map(::file)), "", 0), wanted.toList()).let { it.first.label to it.second }

    @Test
    fun originalUnlessTheUserDoesNotUnderstandIt() {
        val all = listOf("deu-eng-fra", "deu", "eng", "fra")
        assertEquals("deu-eng-fra" to "deu", start("deu", all))
        assertEquals("deu-eng-fra" to "deu", start("deu", all, "eng", "deu"))
        assertEquals("deu-eng-fra" to "eng", start("deu", all, "eng"))
        assertEquals("deu-eng-fra" to "fra", start("deu", all, "spa", "fra", "eng"))
        assertEquals("deu-eng-fra" to "deu", start("deu", all, "spa"))
    }

    @Test
    fun separateFilesPerLanguage() {
        assertEquals("deu" to "deu", start("deu", listOf("eng", "deu")))
        assertEquals("eng" to "eng", start("deu", listOf("eng", "deu"), "eng"))
    }
}

class MarkdownTest {
    /** Descriptions are written by strangers: nothing may crash, hang or grow without limit. */
    @Test
    fun hostileText() {
        val parts = listOf("*", "**", "_", "__", "~~", "`", "[", "](", "[a](", "[a](b", "(", "((", "![", "<", "<a", "<https://", "&", "&amp;", "\\", "# ", "#", " ", "\t", "- ", "> ",
            "**a", "*a**", "a*", "[a](b)", "~~a**", "*a**b**", "https://", "\n", "-\n", "\u202E", "\u0301", "\uD83D", "\u0000", "1. ")
        val bad = parts.map { it.repeat(200_000 / it.length) } + parts.map { "x" + it.repeat(3_900 / it.length) + "y\n" + it.repeat(3_900 / it.length) + "\n" } +
            listOf("[a](" + "b".repeat(100_000) + ")", "# " + " ".repeat(100_000) + "x", "**~~*".repeat(3000) + "*~~**".repeat(3000))
        val random = kotlin.random.Random(1)
        val mixed = List(3000) { List(random.nextInt(1, 60)) { if (random.nextInt(3) == 0) "wort " else parts.random(random) }.joinToString("") }
        for (s in bad + mixed) {
            val from = System.nanoTime()
            val lines = Markdown.format(s)
            val ms = (System.nanoTime() - from) / 1_000_000
            assertTrue(ms < 1500, "$ms ms for ${s.take(20)}")
            assertTrue(lines.size <= Markdown.MAX_LINES && lines.sumOf { it.text.length } <= Markdown.MAX_LENGTH + 1, s.take(20))
            assertTrue(lines.none { l -> l.text.any { it == '\u202E' || it == '\u0000' } })
        }
    }

    @Test
    fun nothingOfHtmlIsLeft() {
        assertEquals("{alert(1)}L{klick}", html("<script>alert(1)</script><img src=x onerror=y>[klick](javascript:alert(1))"))
        assertEquals("#{C#}|#{Titel}", html("# C#\n## Titel ##"))
    }

    private fun html(s: String) = Markdown.parse(s).joinToString("|") { l ->
        (if (l.heading) "#" else "") + (l.marker?.plus(" ") ?: "") + l.spans.joinToString("") { "${if (it.bold) "B" else ""}${if (it.italic) "I" else ""}${if (it.code) "C" else ""}${if (it.link) "L" else ""}${if (it.strike) "S" else ""}{${it.text}}" }
    }

    @Test
    fun formatting() {
        assertEquals("{a }B{b}{ c }I{d}{ }C{e_f_g}{ }L{h}", html("a **b** c _d_ `e_f_g` [h](https://x.org/a_(b))"))
        assertEquals("B{a }BL{b}", html("**a [b](http://x)**"))
        assertEquals("I{a }BI{b}I{ c}{ }S{d wir*}", html("*a **b** c* ~~d wir*~~"))
        assertEquals("#{Titel}|{Text}|• {eins}|2. {zwei}", html("## Titel\n\nText\n- eins\n2. zwei"))
        assertEquals("#{Titel}|{Text}", html("Titel\n-----\nText"))
        assertEquals("{a}|{b & c}", html("<p>a</p>b &amp; c"))
    }

    @Test
    fun plainTextStaysAsItIs() {
        for (s in listOf("Hacker*innen und Maker*innen", "für >40.000,-€ und < 3", "2 * 3 * 4", "https://x.org/_a_b_", "snake_case_name", "C# [Kairi]", "✨ 😇 👩‍💻")) assertEquals("{$s}", html(s))
        assertEquals("{Hacker*innen}", html("Hacker\\*innen"))
    }

    @Test
    fun noEmptyBoxes() {
        assertEquals("{geht…}|{Der}", html("geht… \u2028\nDer"))
        assertEquals("{ab}", html("a\u00ADb\uFEFF"))
    }
}
