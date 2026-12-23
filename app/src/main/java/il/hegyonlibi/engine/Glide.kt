package il.hegyonlibi.engine

import kotlin.math.abs
import kotlin.math.exp

/**
 * The movement of a text under a key, worked out for every frame. One press moves [press]'s
 * distance; while the key is held the text goes on at an even speed, and it slows to a stop
 * when the key is let go. A new press adds to the movement under way, it never starts it over,
 * so there is no jerk between presses or between the repeats that a held key sends.
 */
class Glide {
    /** What is still to go of the presses, and the speed now (pixels a millisecond). Down is positive. */
    private var left = 0f
    private var v = 0f
    /** The part of a pixel that was not moved yet. */
    private var rest = 0f
    private var held = 0
    private var heldMs = 0f
    private var pace = 0f

    val moving: Boolean get() = held != 0 || left != 0f || v != 0f
    val dir: Int get() = if (held != 0) held else if (left != 0f) sign(left) else sign(v)

    /** A key goes down: [px] at once, and then [pacePerSecond] pixels a second as long as it is held. */
    fun press(dir: Int, px: Int, pacePerSecond: Int) {
        if (left * dir < 0) { left = 0f; v = 0f; rest = 0f }
        left = (left + dir * px).coerceIn(-MAX_PRESSES * px, MAX_PRESSES * px)
        held = dir; heldMs = 0f
        pace = pacePerSecond / 1000f
    }

    /** The way of the press is done, and the text goes on because the key is held. */
    val free: Boolean get() = held != 0 && abs(left) < 1f
    /** What is still to go of the presses, in pixels. */
    val ahead: Int get() = left.toInt()
    /** The way that the text needs to come to rest from its speed now. */
    val out: Int get() = (v * OUT_MS).toInt()

    /** The key is up: what is left of the press, or a short way more ([px], or by the speed). */
    fun release(px: Int = 0) {
        if (held == 0) return
        if (abs(left) < 1f) left = if (px != 0) px.toFloat() else v * OUT_MS
        held = 0
    }

    fun stop() { left = 0f; v = 0f; rest = 0f; held = 0 }

    /** How many pixels to move after [ms] more milliseconds. */
    fun frame(ms: Float): Int {
        if (!moving) return 0
        var want = left / SOFT_MS
        if (held != 0) {
            heldMs += ms
            // a long hold goes faster, up to twice
            val even = held * pace * (1f + ((heldMs - 1200f) / 2000f).coerceIn(0f, 1f))
            if (abs(even) > abs(want)) want = even
        }
        v += (want - v) * (1f - exp(-ms / START_MS))
        var d = v * ms
        if (held == 0 && (abs(left) < 0.5f || abs(d) >= abs(left))) { d = left; left = 0f; v = 0f }
        else if (left != 0f) left = if (abs(d) >= abs(left)) 0f else left - d
        rest += d
        val px = rest.toInt()
        rest -= px
        return px
    }

    private fun sign(f: Float) = if (f > 0f) 1 else if (f < 0f) -1 else 0

    private companion object {
        const val MAX_PRESSES = 3f
        const val SOFT_MS = 70f
        const val START_MS = 22f
        const val OUT_MS = 60f
    }
}
