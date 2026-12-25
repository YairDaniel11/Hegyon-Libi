package il.hegyonlibi.ui

import org.junit.Assert.assertTrue
import org.junit.Test

/** Every theme, light and dark, can be read: text, buttons, the focused row, the nearest time. */
class ThemeTest {
    @Test fun contrast() {
        val bad = ArrayList<String>()
        for ((id, name) in Themes.STYLES) for (mode in listOf("light", "dark")) {
            val t = Themes.resolve(id, mode, night = false, systemDark = false)
            assertTrue("$name $mode", t.style == id && t.dark == (mode == "dark"))
            fun need(what: String, a: Int, b: Int, min: Double) {
                val c = Ui.contrast(a, b)
                if (c < min) bad += "$name $mode: $what %.2f < $min".format(c)
            }
            need("text on a row", t.text, t.surface, 10.0); need("text on the page", t.text, t.bg, 10.0)
            need("small text", t.sub, t.surface, 6.0)
            // confirm buttons: their text on their own color, which stays when they have the focus
            need("confirm button", t.onAccent, t.accent, 6.0)
            need("confirm button on the dialog", t.accent, t.bg, 4.0)
            need("the ring of a focused button", t.text, t.bg, 10.0)
            need("other buttons", t.text, Ui.blend(t.surface, t.text, if (t.dark) 0.14f else 0.09f), 7.0)
            need("focused row", t.focusText, t.focusFill, 6.0)
            if (t.focusRing) need("focus ring", t.accent, t.surface, 4.5)
            // the row that is chosen, alone and in focus: read, seen among the others, and its ring seen on it
            need("chosen row", t.text, t.chosen, 6.0); need("chosen row among the others", t.chosen, t.surface, 1.3); need("chosen row on the page", t.chosen, t.bg, 1.5)
            need("ring of a chosen row", t.chosenRing, t.chosen, 3.0)
            if (!t.focusRing) need("chosen is not focus", t.chosen, t.focusFill, 1.15)
            need("nearest time", t.soon, t.surface, 4.5)
            need("keys bar", t.barText, t.barBg, 6.0)
            need("headings in a prayer", t.readerAccent, t.readerBg, 4.5)
            need("prayer", t.readerText, t.readerBg, 13.0); need("instructions", t.readerInstr, t.readerBg, 5.5)
            if (t.dark && t.rows == "card") need("rows seen on the page", t.surface, t.bg, 1.3)
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }
}

/** Every color to choose can be read in every theme, on the page and on the tint of an addition. */
class ColorsTest {
    @Test fun readable() {
        val bad = ArrayList<String>()
        for ((id, name) in Themes.STYLES) for (mode in listOf("light", "dark")) {
            val t = Themes.resolve(id, mode, night = false, systemDark = false)
            for (bg in listOf(t.readerBg, Colors.specialBg(t))) {
                val seen = HashSet<Int>()
                for ((c, label) in Colors.CHOICES) {
                    val x = Colors.of(c, bg) ?: continue
                    if (Ui.contrast(x, bg) < Colors.MIN) bad += "$name $mode $label"
                    if (!seen.add(x)) bad += "$name $mode $label: the same as another"
                }
            }
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }
}
