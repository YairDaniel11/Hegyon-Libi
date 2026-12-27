package il.hegyonlibi.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileInputStream

/** The prayer for the sick: in רפאנו of every weekday prayer in every nusach, with the corpus's own words. */
class SickTest {
    private val lib = Library({ p -> File("build/siddur/data/$p").takeIf { it.exists() }?.let { FileInputStream(it) } })
    private fun bare(s: String) = s.replace(Regex("\\p{Mn}"), "")
    private val day = File("build/siddur/data/flags.bin")

    private fun shown(nusach: String, service: String, names: List<String>): List<Item> {
        val s = Services(lib).apply { sick = names }
        val f = FlagTable(FileInputStream(day)).flagsFor(il.hegyonlibi.util.LocalDate.of(2026, 12, 23), Profile(nusach, false, true, true, "fourteenth"))!!
        return s.render(nusach, service, f)!!.items
    }

    @Test fun inEveryPrayerAndOnlyThere() {
        for (n in listOf("ashkenaz", Rites.HAGRA, "sfard", "edot_mizrach")) for (svc in listOf("shacharit", "mincha", "maariv")) {
            val without = shown(n, svc, emptyList()).map { it.text }
            val with = shown(n, svc, listOf("אברהם בן שרה")).map { it.text }
            val added = with.filter { "אברהם בן שרה" in it }
            assertEquals("$n $svc", 1, added.size)
            assertEquals("$n $svc: nothing else changes", without, with - added.toSet())
            val at = with.indexOf(added[0])
            assertTrue("$n $svc: after רפאנו", bare(with[at - 1]).startsWith("רפאנו"))
            assertTrue("$n $svc: before the end of the blessing", "רופא חולי עמו ישראל" in bare(with[at + 1]))
            assertEquals("יהי רצון מלפניך יהוה אלהי ואלהי אבותי, שתשלח מהרה רפואה שלמה מן השמים, רפואת הנפש ורפואת הגוף " +
                "לחולה אברהם בן שרה בתוך שאר חולי ישראל.", bare(added[0]))
        }
    }

    @Test fun theFormThatFits() {
        val text = lib.segs("weekday/ashkenaz/mincha")!!.first { Sick.TAG in it.cond }.text
        fun form(vararg n: String) = Sick.fill(text, n.toList()).substringAfter("הַגּוּף ").substringBefore(" " + n[0])
        assertEquals("לַחוֹלֶה", form("אברהם בן שרה"))
        assertEquals("לַחוֹלָה", form("רבקה בת שרה"))
        assertEquals("לַחוֹלִים", form("רבקה בת שרה", "אברהם בן שרה"))
        assertEquals("לַחוֹלוֹת", form("רבקה בת שרה", "לאה בת רחל"))
        assertTrue("all the forms when the name does not tell", "לנקבה" in Sick.fill(text, listOf("אברהם")))
        assertFalse(Sick.fill(text, emptyList()).contains(":="))
    }

    @Test fun namesAsTyped() {
        assertEquals(listOf("אברהם בן שרה", "רבקה בת שרה"), Sick.names("  אברהם  בן שרה,\n\nרבקה בת שרה\n"))
        assertEquals("a &lt;b&gt;", Sick.fill(":=:=", listOf("a <b>")).trim())
    }
}
