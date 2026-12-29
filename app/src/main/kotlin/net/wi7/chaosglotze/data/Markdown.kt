package net.wi7.chaosglotze.data

/**
 * The simple Markdown that talk descriptions use, reduced to what is worth showing on a TV.
 *
 * Descriptions come from strangers. The result is only ever drawn as text (no HTML, no links that open, no pictures).
 * Limits and patterns without backtracking keep the work small, and [parse] never throws.
 */
object Markdown {
    data class Span(val text: String, val bold: Boolean = false, val italic: Boolean = false, val code: Boolean = false, val link: Boolean = false, val strike: Boolean = false)

    /** One line of text. [marker] is a bullet or number, [gap] says that a blank line comes before it. */
    data class Line(val spans: List<Span>, val heading: Boolean = false, val marker: String? = null, val level: Int = 0, val gap: Boolean = false) {
        val text get() = spans.joinToString("") { it.text }
    }

    private val lineEnds = Regex("\r\n?|[\u000B\u000C\u0085\u2028\u2029]")

    /** Control characters, soft hyphens, byte order marks and private symbols: fonts show them as empty boxes. Emoji joiners stay. */
    private val invisible = Regex("[\\p{Cc}\\p{Co}\u00AD\u200B\u200E\u200F\u202A-\u202E\u2060-\u2064\u2066-\u206F\uFEFF\uFFFC\uFFFD&&[^\n\t]]")
    private val address = Regex("<(https?://[^<>\\s]+)>")
    private val htmlBreak = Regex("<br\\s*/?>|</(p|div|li|h\\d)>", RegexOption.IGNORE_CASE)
    private val html = Regex("</?[a-zA-Z][^<>\n]*>")
    private val entities = mapOf("&amp;" to "&", "&lt;" to "<", "&gt;" to ">", "&quot;" to "\"", "&#39;" to "'", "&nbsp;" to " ")
    private val entity = Regex("&(amp|lt|gt|quot|#39|nbsp);")

    private val rule = Regex("\\s*(-{3,}|={3,}|\\*{3,}|_{3,})\\s*")
    private val heading = Regex("\\s{0,3}#{1,6}\\s+(.*)")
    private val item = Regex("(\\s*)([*+-]|•|\\d{1,2}[.)])\\s+(.+)")

    private const val WORD = "\\p{L}\\p{N}"
    private val inline = Regex(
        listOf(
            "\\\\([!-/:-@\\[-`{-~])", // 1: escaped character
            "`([^`\n]+)`", // 2: code
            "!?\\[([^\\[\\]]+)]\\((?:[^()\\s]++|\\([^()\\s]*+\\))++(?:\\s+\"[^\"]*\")?\\)", // 3: link
            "\\*\\*(?=\\S)(.+?)(?<=\\S)\\*\\*", // 4: bold
            "(?<![$WORD])__(?=\\S)(.+?)(?<=\\S)__(?![$WORD])", // 5: bold
            "(https?://[^\\s*)>\\]]+)", // 6: a bare address keeps its underscores
            // An asterisk inside a word is the gender star, not emphasis.
            "(?<![$WORD*])\\*(?=[^\\s*])((?:[^*]++|\\*\\*[^*]++\\*\\*)+?)(?<=\\S)\\*(?![$WORD*])", // 7: italic, may hold bold
            "(?<![${WORD}_])_(?=[^\\s_])([^_]+?)(?<=\\S)_(?![${WORD}_])", // 8: italic
            "~~(?=\\S)(.+?)(?<=\\S)~~", // 9: struck out
        ).joinToString("|"),
    )

    /** The longest real description of 40C3 has 9,000 characters, its longest line 1,900. */
    const val MAX_LENGTH = 20_000
    const val MAX_LINES = 600
    private const val MAX_FORMATTED_LINE = 4_000
    private const val MAX_DEPTH = 5

    /** Towers of accents that would paint over the rest of the page. */
    private val stacked = Regex("(\\p{M}{4})\\p{M}+")

    fun clean(text: String): String = text.replace(lineEnds, "\n").replace(invisible, "").replace(stacked, "$1")

    fun parse(source: String): List<Line> = try {
        format(source)
    } catch (_: Throwable) {
        // Unformatted is better than a crash, whatever somebody wrote.
        listOf(Line(listOf(Span(source.take(MAX_LENGTH).filter { !it.isISOControl() }))))
    }

    internal fun format(source: String): List<Line> {
        val short = if (source.length > MAX_LENGTH) source.take(MAX_LENGTH) + "…" else source
        val text = clean(short).replace(address, "$1").replace(htmlBreak, "\n").replace(html, "").replace(entity) { entities.getValue(it.value) }
        val lines = mutableListOf<Line>()
        var gap = false
        for (raw in text.lineSequence().take(MAX_LINES)) {
            if (raw.isBlank()) { gap = true; continue }
            if (rule.matches(raw)) {
                // Underlined text is a heading, a line on its own only separates.
                val last = lines.lastOrNull()
                if (!gap && last != null && last.marker == null && last.text.length <= 80) lines[lines.lastIndex] = last.copy(heading = true)
                gap = true
                continue
            }
            val head = heading.matchEntire(raw)
            val entry = item.matchEntire(raw)
            lines += when {
                head != null -> Line(spans(withoutClosing(head.groupValues[1].trim())), heading = true, gap = gap)
                entry != null -> entry.destructured.let { (indent, marker, rest) ->
                    Line(spans(rest.trim()), marker = if (marker[0].isDigit()) marker else "•", level = (indent.replace("\t", "  ").length / 2).coerceAtMost(2), gap = gap)
                }
                else -> Line(spans(raw.trim().removePrefix("> ")), gap = gap)
            }
            gap = false
        }
        return lines.filter { it.text.isNotBlank() }
    }

    /** "Title ##" is "Title", but "C#" stays. */
    private fun withoutClosing(title: String) = title.trimEnd('#').let { if (it.isEmpty() || it.last().isWhitespace()) it.trim() else title }

    private fun spans(text: String, style: Span = Span(""), depth: Int = 0): List<Span> {
        if (depth > MAX_DEPTH || text.length > MAX_FORMATTED_LINE) return listOf(style.copy(text = text))
        val out = mutableListOf<Span>()
        fun plain(s: String) {
            val last = out.lastOrNull()
            if (s.isEmpty()) return
            if (last != null && last.copy(text = "") == style) out[out.lastIndex] = last.copy(text = last.text + s) else out += style.copy(text = s)
        }
        var at = 0
        for (m in inline.findAll(text)) {
            plain(text.substring(at, m.range.first))
            at = m.range.last + 1
            val (n, inner) = m.groups.withIndex().drop(1).first { it.value != null }.let { it.index to it.value!!.value }
            when (n) {
                1, 6 -> plain(inner)
                2 -> out += style.copy(text = inner, code = true)
                3 -> out += spans(inner, style.copy(link = true), depth + 1)
                4, 5 -> out += spans(inner, style.copy(bold = true), depth + 1)
                9 -> out += spans(inner, style.copy(strike = true), depth + 1)
                else -> out += spans(inner, style.copy(italic = true), depth + 1)
            }
        }
        plain(text.substring(at))
        return out
    }
}
