package il.hegyonlibi.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** The verses with te'amim: the same words as the prayer, and only te'amim that the source has. */
class TeamimTest {
    private val data = File("build/siddur/data")
    private val lib = Library({ p -> File(data, p).takeIf { it.exists() }?.inputStream() }, keep = 4)
    private val texts get() = File(data, "texts").walk().filter { it.extension == "txt" }

    /**
     * Letters only; ו and י inside a word may be there or not, הללו יה may be one word, and the
     * Name may be written יי in the prayer (it is shown as the user chose in both).
     */
    private fun skeleton(s: String): String = s.replace(Regex("<[^>]*>"), "").replace('\u05BE', ' ')
        .replace(Regex("[^א-ת\\s-]"), "").replace('-', ' ').replace(Regex("הללו יה(?![א-ת])"), "הלליה")
        .split(Regex("\\s+")).filter { it.isNotEmpty() }
        .map { if (it == "יי") "יהוה" else it }
        .joinToString(" ") { w -> if (w.length < 3) w else w[0] + w.substring(1, w.length - 1).replace("ו", "").replace("י", "") + w.last() }

    @Test fun theWordsStayTheSame() {
        assumeTrue("run tools/prepare.sh first", data.exists())
        var n = 0
        val bad = ArrayList<String>()
        for (f in texts) for (s in Corpus.parse(f.inputStream())) {
            if (s.verses == null) continue
            n++
            for (mode in listOf(Teamim.ALL, Teamim.USUAL)) {
                val t = Teamim.show(s, mode, lib)
                if (skeleton(t) != skeleton(s.text)) bad.add("${f.name} $mode: ${s.text.take(60)} -> ${t.take(60)}")
                if (Text.paragraphs(t).map { it.size } != Text.paragraphs(s.text).map { it.size }) bad.add("${f.name} $mode, lines: ${s.text.take(60)}")
            }
            assertEquals(s.text, Teamim.show(s, Teamim.SOURCE, lib))
        }
        assertTrue("no verses checked", n > 2000)
        assertTrue("${bad.size} texts differ:\n" + bad.take(15).joinToString("\n"), bad.isEmpty())
    }

    @Test fun theWritersPassagesHaveTeamim() {
        assumeTrue(data.exists())
        val s = lib.segs("weekday/ashkenaz/shacharit")!!
        fun seg(start: String) = s.first { it.kind == 't' && Text.plain(it.text).startsWith(start) }
        // the passages of the Siduron plugin's own map (js/teamim-map.js): every line of verses
        for (start in listOf("מזמור שיר חנכת הבית", "ברוך שאמר", "מזמור לתודה", "יהי כבוד", "אשרי יושבי", "חנון ורחום", "פותח את ידך",
            "הללויה הללי נפשי", "הללויה כי טוב זמרה", "הללויה הללו את יהוה מן השמים", "הללויה שירו ליהוה", "הללויה הללו אל בקדשו",
            "ברוך יהוה לעולם אמן ואמן", "ויברך דוד", "אז ישיר משה")) {
            val g = seg(start)
            assertFalse("$start, as in the source", Teamim.has(g.text))
            assertTrue("$start, in every verse", Teamim.has(Teamim.show(g, Teamim.ALL, lib)))
            assertFalse("$start, usual places", Teamim.has(Teamim.show(g, Teamim.USUAL, lib)))
        }
        assertTrue("קריאת שמע", Teamim.has(Teamim.show(seg("והיה אם שמע"), Teamim.USUAL, lib)))
        for (n in listOf("ashkenaz", Rites.HAGRA, "sfard", "edot_mizrach"))
            assertTrue("תיקון חצות $n", lib.segs("extras/tikkun_chatzot/$n")!!.count { Teamim.has(Teamim.show(it, Teamim.USUAL, lib)) } >= 10)
        val edot = lib.segs("weekday/edot_mizrach/shacharit")!!
        assertTrue(edot.any { it.kind == 't' && Text.plain(it.text).startsWith("הללויה הללי נפשי") && Teamim.has(Teamim.show(it, Teamim.USUAL, lib)) })
    }

    @Test fun noneTakesThemOut() {
        assumeTrue(data.exists())
        val s = lib.segs("shabbat/edot_mizrach/shacharit")!!
        assertTrue(s.any { Teamim.has(it.text) })
        assertTrue(s.none { Teamim.has(Teamim.show(it, Teamim.NONE, lib)) })
        assertEquals("הַֽלְלוּ־יָהּ הַלְלוּ", Teamim.strip("הַֽלְלוּ־יָ֨הּ ׀ הַלְל֣וּ"))
    }
}
