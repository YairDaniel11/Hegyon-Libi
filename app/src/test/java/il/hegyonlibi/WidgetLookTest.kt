package il.hegyonlibi

import il.hegyonlibi.ui.Themes
import il.hegyonlibi.ui.Ui
import org.junit.Assert.assertTrue
import org.junit.Test

/** The words of a widget are read in every color, over a white wallpaper and over a black one. */
class WidgetLookTest {
    private fun over(c: Int, alpha: Int, under: Int): Int {
        fun ch(s: Int) = (((c shr s) and 255) * alpha + ((under shr s) and 255) * (255 - alpha)) / 255
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    @Test fun readable() {
        val bad = ArrayList<String>()
        for ((id, name) in WidgetLook.CHOICES) for ((style, _) in Themes.STYLES) for (mode in listOf("light", "dark")) {
            val w = WidgetLook.of(id, Themes.resolve(style, mode, night = false, systemDark = false))
            for (wall in listOf(-1, 0xFF shl 24)) {
                val back = over(w.back, w.alpha, wall)
                for (ink in listOf(w.title, w.sub)) {
                    val c = Ui.contrast(over(ink, ink ushr 24, back), back)
                    if (c < 4.5) bad += "$name $style $mode over ${Integer.toHexString(wall)}: %.2f".format(c)
                }
            }
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }
}
