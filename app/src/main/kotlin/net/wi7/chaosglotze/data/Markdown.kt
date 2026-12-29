package net.wi7.chaosglotze.data

/** The simple Markdown that talk descriptions use, reduced to what is worth showing on a TV. */
object Markdown {
    data class Span(val text: String, val bold: Boolean = false, val italic: Boolean = false, val code: Boolean = false, val link: Boolean = false, val strike: Boolean = false)

    /** One line of text. [marker] is a bullet or number, [gap] says that a blank line comes before it. */
    data class Line(val spans: List<Span>, val heading: Boolean = false, val marker: String? = null, val level: Int = 0, val gap: Boolean = false) {
        val text get() = spans.joinToString("") { it.text }
    }

    private val lineEnds = Regex("\r\n?|[\u000B\u000C\u0085\u2028\u2029]")

    /** Control characters, soft hyphens, byte order marks and private symbols: fonts show them as empty boxes. Emoji joiners stay. */
    private val invisible = Regex("[\\p{Cc}\\p{Co}\u00AD\u200B\u200E\u200F\u202A-\u202E\u2060-\u2064\u2066-\u206F\uFEFF\uFFFC\uFFFD&&[^\n\t]]")
    private val address = Regex("<(https?://[^>\\s]+)>")
    private val htmlBreak = Regex("<br\\s*/?>|</(p|div|li|h\\d)>", RegexOption.IGNORE_CASE)
    private val html = Regex("</?[a-zA-Z][^>\n]*>")
    private val entities = mapOf("&amp;" to "&", "&lt;" to "<", "&gt;" to ">", "&quot;" to "\"", "&#39;" to "'", "&nbsp;" to " ")
    private val entity = Regex("&(amp|lt|gt|quot|#39|nbsp);")

    private val rule = Regex("\\s*(-{3,}|={3,}|\\*{3,}|_{3,})\\s*")
    private val heading = Regex("\\s{0,3}#{1,6}\\s+(.*?)\\s*#*\\s*")
    private val item = Regex("(\\s*)([*+-]|•|\\d{1,2}[.)])\\s+(.+)")

    private const val WORD = "\\p{L}\\p{N}"
    private val inline = Regex(
        listOf(
            "\\\\([!-/:-@\\[-`{-~])", // 1: escaped character
            "`([^`\n]+)`", // 2: code
            "!?\\[([^\\[\\]]+)]\\((?:[^()\\s]|\\([^()\\s]*\\))+(?:\\s+\"[^\"]*\")?\\)", // 3: link
            "\\*\\*(?=\\S)(.+?)(?<=\\S)\\*\\*", // 4: bold
            "(?<![$WORD])__(?=\\S)(.+?)(?<=\\S)__(?![$WORD])", // 5: bold
            "(https?://[^\\s*)>\\]]+)", // 6: a bare address keeps its underscores
            // An asterisk inside a word is the gender star, not emphasis.
            "(?<![$WORD*])\\*(?=[^\\s*])((?:[^*]|\\*\\*[^*]+\\*\\*)+?)(?<=\\S)\\*(?![$WORD*])", // 7: italic, may hold bold
            "(?<![${WORD}_])_(?=[^\\s_])([^_]+?)(?<=\\S)_(?![${WORD}_])", // 8: italic
            "~~(?=\\S)(.+?)(?<=\\S)~~", // 9: struck out
        ).joinToString("|"),
    )

    fun clean(text: String): String = text.replace(lineEnds, "\n").replace(invisible, "")

    fun parse(source: String): List<Line> {
        val text = clean(source).replace(address, "$1").replace(htmlBreak, "\n").replace(html, "").replace(entity) { entities.getValue(it.value) }
        val lines = mutableListOf<Line>()
        var gap = false
        for (raw in text.lines()) {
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
                head != null -> Line(spans(head.groupValues[1]), heading = true, gap = gap)
                entry != null -> entry.destructured.let { (indent, marker, rest) ->
                    Line(spans(rest.trim()), marker = if (marker[0].isDigit()) marker else "•", level = (indent.replace("\t", "  ").length / 2).coerceAtMost(2), gap = gap)
                }
                else -> Line(spans(raw.trim().removePrefix("> ")), gap = gap)
            }
            gap = false
        }
        return lines.filter { it.text.isNotBlank() }
    }

    private fun spans(text: String, style: Span = Span("")): List<Span> {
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
                3 -> out += spans(inner, style.copy(link = true))
                4, 5 -> out += spans(inner, style.copy(bold = true))
                9 -> out += spans(inner, style.copy(strike = true))
                else -> out += spans(inner, style.copy(italic = true))
            }
        }
        plain(text.substring(at))
        return out
    }
}
