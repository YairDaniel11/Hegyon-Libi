package il.hegyonlibi.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class DivineNameTest {
    @Test fun knownCases() {
        assertEquals("בָּרוּךְ אַתָּה יְיָ", DivineName.apply("בָּרוּךְ אַתָּה יְהֹוָה", DivineName.YY))
        assertEquals("בָּרוּךְ אַתָּה יְדֹוָד", DivineName.apply("בָּרוּךְ אַתָּה יְהֹוָה", DivineName.YEDOVID))
        assertEquals("ברוך אתה ה׳", DivineName.apply("ברוך אתה יהוה", DivineName.HASHEM))
        assertEquals("פרק ה'", DivineName.apply("פרק ה'", DivineName.YY))
        assertEquals("וַיַּגְבִּיהוּהוּ", DivineName.apply("וַיַּגְבִּיהוּהוּ", DivineName.YY))
    }

    /** Against the plugin's own code, on every text of the corpus that has the Name. */
    @Test fun matchesThePlugin() {
        val f = File("build/golden/divine.txt")
        assumeTrue(f.exists())
        var n = 0
        val bad = ArrayList<String>()
        f.forEachLine { l ->
            if (l.isEmpty()) return@forEachLine
            val p = l.split('\t')
            val src = p[1].replace('\u2028', '\n'); val want = p[2].replace('\u2028', '\n')
            val got = DivineName.apply(src, p[0])
            n++
            if (got != want && bad.size < 8) {
                val at = got.indices.firstOrNull { it >= want.length || got[it] != want[it] } ?: got.length
                bad.add("${p[0]}: …${want.substring(maxOf(0, at - 20), minOf(want.length, at + 20))}… got …${got.substring(maxOf(0, at - 20), minOf(got.length, at + 20))}…")
            }
        }
        assertTrue(n > 1000)
        assertTrue("${bad.size} differ:\n" + bad.joinToString("\n"), bad.isEmpty())
    }
}
