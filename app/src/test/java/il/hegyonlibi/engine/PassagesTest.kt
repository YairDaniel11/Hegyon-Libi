package il.hegyonlibi.engine

import il.hegyonlibi.util.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** The spaces between passages are the same in every prayer, and no word is lost on the way. */
class PassagesTest {
    private val data = File("build/siddur/data")
    private val src = DataSource { p -> File(data, p).takeIf { it.exists() }?.inputStream() }
    private val lib = Library(src, keep = 40)
    private val services = Services(lib).apply { teamim = Teamim.USUAL }
    private val extras = Extras(src, lib)
    private val table by lazy { FlagTable(File(data, "flags.bin").inputStream()) }
    private val nusachim = listOf("ashkenaz", Rites.HAGRA, "sfard", "edot_mizrach", Rites.BALADI)

    /** Weekdays, שבת, fasts, ראש חודש, חנוכה, פורים, the festivals and the ten days. */
    private val days = listOf("2026-12-23", "2026-12-19", "2026-12-26", "2026-12-10", "2027-01-09", "2027-03-23", "2027-04-18", "2027-04-22", "2027-04-25",
        "2027-06-11", "2027-07-22", "2027-08-12", "2027-10-02", "2027-10-04", "2027-10-07", "2027-10-11", "2027-10-16", "2027-10-19")
        .map { s -> s.split('-').map { it.toInt() }.let { LocalDate.of(it[0], it[1], it[2]) } }

    private fun every(see: (String, Rendered, Rendered, Boolean) -> Unit) {
        assumeTrue(data.exists())
        for (n in nusachim) {
            for (d in days) for (minyan in listOf(true, false)) {
                val f = table.flagsFor(d, Profile(n, false, true, minyan, "fourteenth"))!!
                for (s in listOf("shacharit", "mincha", "maariv")) {
                    val r = services.render(n, s, f) ?: continue
                    val weekday = services.route(s, f) == "weekday"
                    see("$n $s ${f.date}", r, Passages.arrange(r, weekday), weekday)
                }
                services.renderSlichot(n, f)?.let { see("$n slichot ${f.date}", it, Passages.arrange(it, false), false) }
            }
            val f = table.flagsFor(days[0], Profile(n, false, true, true, "fourteenth"))!!
            for (x in extras.items) extras.render(x.id, n, f)?.let { see("$n ${x.id}", it, Passages.arrange(it, false), false) }
        }
    }

    @Test fun everyWordStays() = every { where, r, a, _ ->
        fun words(x: Rendered) = x.items.flatMap { it.lines }.joinToString(" ").split(' ').filter { it.isNotEmpty() }
        assertEquals(where, words(r), words(a))
        assertEquals("$where: the sections", r.sections, a.sections)
        assertEquals("$where: each begins at an item of its own", a.nav.distinct(), a.nav)
    }

    /** What a user saw: a space after each part of "אתה חונן", and none in the blessing after it. */
    @Test fun everyBlessingOfAWeekdayIsOne() {
        var seen = 0
        every { where, _, a, weekday ->
            if (!weekday || a.items.size < 3) return@every  // a rite may lack the prayer of a day
            val from = a.items.indexOfFirst { i -> i.lines.any { Text.plain(it).contains("שפתי תפתח ופי יגיד") } }
            val to = (from until a.items.size).first { i -> a.items[i].lines.any { l -> Text.plain(l).let { "המברך את עמו ישראל בשלום" in it || "עושה השלום" in it } } }
            var names = 0
            for (i in from + 1..to) {
                val x = a.items[i]
                val before = a.items[i - 1]
                if (x.type != Item.PRAYER || before.type != Item.PRAYER) continue
                assertEquals("$where: ${x.text.take(40)}", Item.PARAGRAPH, x.gap)
                names++
            }
            assertTrue("$where: $names", names in 10..19)
            val chonen = a.items.first { Text.plain(it.text).startsWith("אתה חונן") }
            if (a.items.none { Text.plain(it.text).let { t -> t.startsWith("אתה חוננתנו") || t.startsWith("ואתה הבדלת") } }) {
                assertEquals(where, 1, chonen.lines.size)
                assertTrue(where, Text.plain(chonen.text).endsWith("חונן הדעת"))
            }
            seen++
        }
        assertTrue("$seen", seen > 100)
    }

    /** The source has it in three pieces. */
    @Test fun ashreiIsOne() = every { where, _, a, weekday ->
        if (weekday) for (x in a.items) if (Text.plain(x.text).startsWith("אשרי יושבי ביתך")) assertTrue("$where: ${x.lines.size}", Text.plain(x.text).replace(" ", "").contains("פותחאתידך"))
    }

    /** No passage of a few words with a space on both sides of each, one after the other. */
    @Test fun versesFollowEachOther() = every { where, _, a, _ ->
        var row = 0
        for (x in a.items) {
            val n = x.lines.sumOf { l -> l.count { it in 'א'..'ת' } }
            row = if (x.type == Item.PRAYER && x.gap == Item.PARAGRAPH && !x.cont && n < 30) row + 1 else 0
            assertTrue("$where: ${x.text}", row < 4)
        }
    }
}
