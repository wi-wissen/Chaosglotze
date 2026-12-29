package net.wi7.chaosglotze.data

import kotlin.math.pow

/** Works out how to show a logo nobody has configured: crop away empty margins, then pick a background it stands out on. */
data class LogoLook(val left: Int, val top: Int, val right: Int, val bottom: Int, val background: Int, val scale: Float)

object LogoAnalysis {
    const val DARK = 0xFF171A21.toInt()
    const val LIGHT = 0xFFEEF2F4.toInt()
    const val DEFAULT_SCALE = 0.68f

    /** [pixels] are ARGB, row by row. Null for an empty picture. */
    fun analyse(pixels: IntArray, width: Int, height: Int): LogoLook? {
        var l = width; var t = height; var r = -1; var b = -1
        for (y in 0 until height) for (x in 0 until width) {
            if (alpha(pixels[y * width + x]) <= 16) continue
            if (x < l) l = x
            if (x > r) r = x
            if (y < t) t = y
            if (y > b) b = y
        }
        if (r < 0) return null
        val edge = buildList {
            for (x in l..r) { add(pixels[t * width + x]); add(pixels[b * width + x]) }
            for (y in t..b) { add(pixels[y * width + l]); add(pixels[y * width + r]) }
        }
        val solid = edge.filter { alpha(it) > 240 }
        // A logo that brings its own background is continued to the edges of the tile.
        if (solid.size > edge.size * 0.95) {
            val color = solid.groupingBy { it and 0xF8F8F8 }.eachCount().maxBy { it.value }.key
            return LogoLook(l, t, r + 1, b + 1, solid.first { it and 0xF8F8F8 == color } or (0xFF shl 24), 1f)
        }
        var visible = 0; var dark = 0; var light = 0
        for (p in pixels) {
            if (alpha(p) <= 128) continue
            visible++
            val lum = luminance(p)
            if (lum < 0.05) dark++ else if (lum > 0.55) light++
        }
        val onLight = visible > 0 && dark > visible * 0.25 && dark > light
        return LogoLook(l, t, r + 1, b + 1, if (onLight) LIGHT else DARK, DEFAULT_SCALE)
    }

    private fun alpha(p: Int) = p ushr 24

    private fun luminance(p: Int): Double {
        fun c(shift: Int) = ((p shr shift and 0xFF) / 255.0).pow(2.2)
        return 0.2126 * c(16) + 0.7152 * c(8) + 0.0722 * c(0)
    }
}
