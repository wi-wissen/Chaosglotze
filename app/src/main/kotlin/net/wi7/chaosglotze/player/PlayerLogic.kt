package net.wi7.chaosglotze.player

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import net.wi7.chaosglotze.data.Source
import net.wi7.chaosglotze.data.Version
import net.wi7.chaosglotze.ui.duration

/** Rules of the player without any player dependency. */
object PlayerLogic {
    val SPEEDS = listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
    const val HIDE_AFTER_MS = 4_000L
    const val SAVE_INTERVAL_MS = 10_000L
    /** Closer than this to the live edge counts as live. */
    const val LIVE_TOLERANCE_SECONDS = 12L
    const val MAX_RETRIES = 4

    fun shouldHideOsd(playing: Boolean, lastInteractionMs: Long, nowMs: Long) = playing && nowMs - lastInteractionMs >= HIDE_AFTER_MS

    /** "+10:20 · 2 min"; [step] only while the key is held. */
    fun seekHint(deltaSeconds: Long, step: String?): String =
        (if (deltaSeconds < 0) "−" else "+") + duration(kotlin.math.abs(deltaSeconds)) + (step?.let { " · $it" } ?: "")

    fun formatSpeed(speed: Float, locale: Locale = Locale.getDefault()): String =
        DecimalFormat("0.##", DecimalFormatSymbols(locale)).format(speed) + "×"

    /** File for the wanted height: exact, else the best one below it, else the lowest. Null = automatic = the best. */
    fun pickSource(version: Version, height: Int?): Source {
        val sorted = version.sources.sortedByDescending { it.height ?: Int.MAX_VALUE }
        if (height == null) return sorted.first()
        return sorted.firstOrNull { (it.height ?: Int.MAX_VALUE) <= height } ?: sorted.last()
    }

    /** Position to start at: an explicit one, else where it was left, but never right at the end. */
    fun startSeconds(wanted: Long?, saved: Long?, durationSeconds: Long): Long {
        val s = wanted ?: saved ?: 0
        return if (durationSeconds > 0 && s >= durationSeconds - 5) 0 else s.coerceAtLeast(0)
    }

    fun retryDelayMs(attempt: Int) = 800L shl attempt.coerceIn(0, 4)
}
