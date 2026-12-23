package il.hegyonlibi.ui

import android.content.Context
import android.graphics.Color
import android.graphics.LightingColorFilter
import android.graphics.Paint
import android.widget.FrameLayout

/**
 * Night mode: a filter that takes the blue out of everything the app shows, and a dimmer screen,
 * in the app's own window only (the phone's setting stays as it is).
 */
object Night {
    val WHEN = listOf("off" to "כבוי", "shema" to "רק בקריאת שמע שעל המיטה", "dark" to "מצאת הכוכבים עד עלות השחר", "on" to "פועל תמיד")
    val FILTERS = listOf("none" to "בלי", "warm" to "רגיל", "strong" to "חזק")
    /** Where [WHEN] "shema" is. */
    const val SHEMA = "x:kriat_shema_al_hamita"
    const val LEVELS = 10

    /** What every pixel is multiplied by; white: nothing. */
    var tint = Color.WHITE
        private set

    /** The light of the screen for each level; the phone itself may stop a little higher. */
    private val LIGHT = floatArrayOf(0.01f, 0.01f, 0.02f, 0.05f, 0.09f, 0.15f, 0.25f, 0.4f, 0.65f, 1f)
    /** The lowest levels are darker than the lowest light of the screen: the picture itself is dimmed. */
    private val DIM = floatArrayOf(0.4f, 0.6f, 0.8f)

    fun light(level: Int): Float = LIGHT[level.coerceIn(1, LEVELS) - 1]

    fun color(filter: String, level: Int): Int {
        val (r, g, b) = when (filter) {
            "warm" -> Triple(255, 197, 132)
            "strong" -> Triple(255, 150, 62)
            else -> Triple(255, 255, 255)
        }
        val d = DIM.getOrElse(level.coerceIn(1, LEVELS) - 1) { 1f }
        return Color.rgb((r * d).toInt(), (g * d).toInt(), (b * d).toInt())
    }

    /** Returns whether anything changed. */
    fun set(on: Boolean, filter: String, level: Int): Boolean {
        val c = if (on) color(filter, level) else Color.WHITE
        return (c != tint).also { tint = c }
    }

    /** [c] as it is seen under the filter (for the bars of the phone, which are not the app's to draw on). */
    fun under(c: Int): Int = Color.rgb(Color.red(c) * Color.red(tint) / 255, Color.green(c) * Color.green(tint) / 255, Color.blue(c) * Color.blue(tint) / 255)
}

/**
 * What lies in it is seen through the filter of [Night]. It is drawn as one picture, and the
 * filter is put on that. (A color multiplied over the page does the opposite on Android 4.4:
 * the letters light up.)
 */
class NightFrame(ctx: Context) : FrameLayout(ctx) {
    init { filter() }

    fun filter() {
        if (Night.tint == Color.WHITE) setLayerType(LAYER_TYPE_NONE, null)
        else setLayerType(LAYER_TYPE_HARDWARE, Paint().apply { colorFilter = LightingColorFilter(Night.tint, 0) })
    }
}
