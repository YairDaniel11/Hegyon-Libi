package il.hegyonlibi.prayer

import il.hegyonlibi.engine.DataSource
import il.hegyonlibi.engine.DayFlags
import il.hegyonlibi.engine.FlagTable
import il.hegyonlibi.engine.Library
import il.hegyonlibi.engine.Passages
import il.hegyonlibi.engine.Profile
import il.hegyonlibi.engine.Rendered
import il.hegyonlibi.engine.Rites
import il.hegyonlibi.engine.Sections
import il.hegyonlibi.engine.Services
import il.hegyonlibi.util.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** A section that is not said today is looked for in the prayers of שבת. */
class OnShabbatTest {
    private val data = File("build/siddur/data")
    private val lib = Library(DataSource { p -> File(data, p).takeIf { it.exists() }?.inputStream() }, keep = 30)
    private val services = Services(lib)
    private val table = FlagTable(File(data, "flags.bin").inputStream())
    private val thursday = LocalDate.of(2026, 12, 31)
    private val eve = "x:kabbalat_shabbat"

    private fun flags(n: String, d: LocalDate) = table.flagsFor(d, Profile(n, false, true, true, "fourteenth"))
    private fun shown(r: Rendered) = Sections.withStart(Passages.arrange(r, false))
    private fun page(n: String, id: String, f: DayFlags) =
        if (id == eve) shown(services.renderSegs(lib.segs("extras/kabbalat_shabbat/$n")!!, f, null)) else shown(services.render(n, id, f)!!)

    /** Where [said] opens on the Thursday: the prayer, and the words there. */
    private fun find(n: String, said: String, prayer: String? = null): Pair<String, String>? {
        for (s in OpenRequest.searchOrder("shacharit")) if (prayer == null || prayer == s)
            if (OpenRequest.matchLabel(said, page(n, s, flags(n, thursday)!!).sections) >= 0) return "today:$s" to said
        val f = OnShabbat.next(thursday) { flags(n, it) }!!
        for (id in OnShabbat.ids(prayer, n)) {
            val r = page(n, id.removePrefix(OnShabbat.PREFIX), f)
            val i = OpenRequest.place(said, r)
            if (i >= 0) return id to r.items.drop(i).take(4).joinToString(" ") { OpenRequest.norm(it.lines.joinToString(" ").replace(Regex("<[^>]*>"), "").replace('־', ' ')) }
        }
        return null
    }

    @Test fun theTwoThatWereNotFound() {
        for (n in listOf("ashkenaz", Rites.HAGRA, "sfard", "edot_mizrach")) {
            val (id, words) = find(n, "נשמת כל חי") ?: throw AssertionError(n)
            assertEquals(n, "shabbat:shacharit", id); assertTrue("$n: $words", "נשמת כל חי תברך" in words)
        }
        for (n in listOf("ashkenaz", "sfard", "edot_mizrach", Rites.BALADI)) {
            val (id, words) = find(n, "לכה דודי") ?: throw AssertionError(n)
            assertEquals(n, "shabbat:$eve", id); assertTrue("$n: $words", "לקראת כלה" in words)
        }
        // what the rite does not have is not found, and not taken from another one
        assertEquals(null, find(Rites.HAGRA, "לכה דודי")); assertEquals(null, find(Rites.BALADI, "נשמת כל חי"))
        assertEquals(null, find("ashkenaz", "אין קטע כזה"))
    }

    @Test fun todayComesFirst() {
        for (n in Rites.NAMES.map { it.first }) assertTrue(n, find(n, "עלינו לשבח")?.first?.startsWith("today:") ?: (n == Rites.BALADI))
        assertEquals("today:shacharit", find("ashkenaz", "אשרי")!!.first)
    }

    @Test fun onlyInThePrayerThatWasNamed() {
        assertEquals("shabbat:shacharit", find("sfard", "נשמת כל חי", "shacharit")!!.first)
        assertEquals(null, find("sfard", "נשמת כל חי", "mincha"))
        assertEquals("shabbat:$eve", find("ashkenaz", "לכה דודי", "maariv")!!.first)
        assertEquals(emptyList<String>(), OnShabbat.ids("omer", "sfard"))
    }

    @Test fun theNextShabbatThatIsNoFestival() {
        fun next(d: LocalDate) = OnShabbat.next(d) { flags("sfard", it) }!!.date
        assertEquals(LocalDate.of(2027, 1, 2), next(thursday))
        assertEquals("שבת itself", LocalDate.of(2027, 1, 2), next(LocalDate.of(2027, 1, 2)))
        assertEquals("חול המועד", LocalDate.of(2027, 4, 24), next(LocalDate.of(2027, 4, 22)))
        // ראש השנה and סוכות of 5788 begin on שבת, and יום כיפור is on a Monday
        assertEquals(LocalDate.of(2027, 10, 9), next(LocalDate.of(2027, 9, 28)))
        assertEquals(LocalDate.of(2027, 10, 30), next(LocalDate.of(2027, 10, 10)))
        var d = thursday
        repeat(2000) { val f = OnShabbat.next(d) { x -> flags("sfard", x) }!!; assertEquals("$d", "shabbat", services.route("shacharit", f)); assertTrue(!f.has("rosh_hashanah") && !f.has("yom_kippur")); d = d.plusDays(1) }
    }
}
