package net.wi7.chaosglotze.data

/** One preview picture: a region of a sprite sheet that applies from [startMs] on. */
data class Frame(val startMs: Long, val sheetUrl: String, val x: Int, val y: Int, val width: Int, val height: Int)

/** Reads the WebVTT files of media.ccc.de whose cues look like `talk.thumbnails-00.jpg?xywh=160,0,160,90`. */
object Frames {
    private val target = Regex("""(\S+?)[?#]xywh=(\d+),(\d+),(\d+),(\d+)""")

    fun parse(vtt: String, vttUrl: String): List<Frame> {
        val base = vttUrl.substringBeforeLast('/') + "/"
        var start: Long? = null
        val out = mutableListOf<Frame>()
        for (line in vtt.lineSequence()) {
            if ("-->" in line) {
                start = millis(line.substringBefore("-->").trim())
                continue
            }
            val at = start ?: continue
            val m = target.find(line) ?: continue
            val (file, x, y, w, h) = m.destructured
            out += Frame(at, if (file.startsWith("https://")) file else base + file, x.toInt(), y.toInt(), w.toInt(), h.toInt())
            start = null
        }
        return out
    }

    /** "57:04.572" or "1:02:03.400" -> milliseconds. */
    internal fun millis(text: String): Long? {
        val parts = text.split(':').map { it.toDoubleOrNull() ?: return null }
        return (parts.fold(0.0) { sum, p -> sum * 60 + p } * 1000).toLong()
    }

    fun at(frames: List<Frame>, ms: Long): Frame? {
        if (frames.isEmpty()) return null
        val i = frames.binarySearchBy(ms) { it.startMs }
        return frames[if (i >= 0) i else (-i - 2).coerceAtLeast(0)]
    }
}
