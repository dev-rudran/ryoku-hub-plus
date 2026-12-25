package dev.ryoku.hub.ui

import kotlin.math.*

enum class PowerAction(val key: String, val label: String, val doing: String) {
    Sleep("sleep", "Sleep", "is going to sleep"),
    Restart("restart", "Restart", "is restarting"),
    Shutdown("shutdown", "Shut down", "is shutting down")
}

data class PowerState(
    /** Seconds until the computer turns off, or null without a timer. */
    val left: Int? = null, val ready: Boolean = false, val busy: Boolean = false,
    val message: String? = null, val error: String? = null
)

interface PowerControl {
    val state: PowerState
    fun run(action: PowerAction)
    fun startTimer(minutes: Int)
    fun cancelTimer()
    /** The time of day this many seconds from now. */
    fun clockIn(seconds: Int): String
}

const val LONGEST_TIMER = 720

/** A knob without end stops on its face: one full turn is an hour. */
internal class TimerDial(minutes: Int = 30) {
    private var degrees = minutes * 6f

    /** Every minute in the first hour, every five after that. */
    val minutes: Int get() {
        val raw = (degrees / 6f).roundToInt()
        return (if (raw > 60) (raw / 5f).roundToInt() * 5 else raw).coerceIn(1, LONGEST_TIMER)
    }

    fun turn(by: Float) { degrees = (degrees + by).coerceIn(6f, LONGEST_TIMER * 6f) }
    fun set(minutes: Int) { degrees = minutes.coerceIn(1, LONGEST_TIMER) * 6f }
}

/** Degrees the finger moved around the centre, by the shorter way. Offsets are from that centre. */
internal fun turned(fromX: Float, fromY: Float, toX: Float, toY: Float): Float {
    val angle = (atan2(toY, toX) - atan2(fromY, fromX)) * 180f / PI.toFloat()
    return when { angle > 180f -> angle - 360f; angle < -180f -> angle + 360f; else -> angle }
}

internal fun duration(minutes: Int) = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else -> "${minutes / 60} h ${minutes % 60} min"
}

internal fun countdown(seconds: Int): String {
    fun two(value: Int) = value.toString().padStart(2, '0')
    return if (seconds >= 3600) "${seconds / 3600}:${two(seconds / 60 % 60)}:${two(seconds % 60)}"
    else "${seconds / 60}:${two(seconds % 60)}"
}
