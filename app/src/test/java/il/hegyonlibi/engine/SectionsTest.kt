package il.hegyonlibi.engine

import il.hegyonlibi.util.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileInputStream

/** The beginning of every prayer is its first section, and the keys reach each section, forth and back. */
class SectionsTest {
    private val src = DataSource { p -> File("build/siddur/data/$p").takeIf { it.exists() }?.let { FileInputStream(it) } }
    private val lib = Library(src)
    private val table = FlagTable(FileInputStream(File("build/siddur/data/flags.bin")))
    private fun bare(s: String) = s.replace(Regex("\\p{Mn}|<[^>]*>"), "").trim()

    private fun check(where: String, r0: Rendered?): Rendered? {
        val r = Sections.withStart(r0 ?: return null)
        if (r.nav.isEmpty()) return r
        assertTrue("$where: nothing before the first section", r.items.subList(0, r.nav[0]).none { it.lines.isNotEmpty() })
        assertEquals(where, r.nav.size, r.sections.size)
        assertEquals("$where: in order", r.nav.sorted().distinct(), r.nav)
        // forth from the beginning, then back again
        val seen = arrayListOf(r.nav[0])
        while (true) seen += Sections.next(r.nav, seen.last()) ?: break
        assertEquals("$where: forth", r.nav, seen)
        val back = arrayListOf(r.items.size - 1)
        back[0] = Sections.back(r.nav, r.items.size - 1, false)!!
        while (back.last() != r.nav[0]) back += Sections.back(r.nav, back.last(), true)!!
        assertEquals("$where: back", r.nav, back.reversed())
        assertEquals("$where: stays at the beginning", r.nav[0], Sections.back(r.nav, r.nav[0], true))
        return r
    }

    @Test fun everyPrayer() {
        val services = Services(lib)
        val extras = Extras(src, lib).apply { sick = emptyList() }
        val ids = File("build/siddur/data/extras.txt").readLines().map { it.substringBefore('\t') }.filter { it.isNotEmpty() }
        val added = java.util.TreeMap<String, Int>()
        fun one(where: String, r: Rendered?) { if (check(where, r)?.start != null) added.merge(where, 1, Int::plus) }
        for (n in listOf("ashkenaz", Rites.HAGRA, "sfard", "edot_mizrach", Rites.BALADI)) {
            var d = LocalDate.of(2026, 12, 20)
            for (k in 0 until 385) {
                val f = table.flagsFor(d, Profile(n, false, true, k % 5 != 0, "fourteenth"))!!
                for (s in listOf("shacharit", "mincha", "maariv")) one("$n $s ${services.route(s, f)}", services.render(n, s, f))
                one("$n slichot", services.renderSlichot(n, f))
                if (k % 7 == 0) for (x in ids) one("$n $x", extras.render(x, n, f))
                d = d.plusDays(1)
            }
        }
        added.forEach { (w, c) -> println("a section for the beginning: $w ($c)") }
    }

    @Test fun arvitOfAWeekday() {
        for (n in listOf("ashkenaz", Rites.HAGRA, "sfard", "edot_mizrach")) {
            val f = table.flagsFor(LocalDate.of(2026, 12, 23), Profile(n, false, true, true, "fourteenth"))!!
            val r = Sections.withStart(Services(lib).render(n, "maariv", f)!!)
            assertEquals(Sections.START, r.sections[0])
            assertEquals(0, r.nav[0])
            assertEquals("קריאת שמע", bare(r.sections[1]).take(9))
            assertEquals("from קריאת שמע back to the beginning", 0, Sections.back(r.nav, r.nav[1], true))
        }
    }

    /** A prayer that opens at a section: ברכת המזון without the זימון, in the three nusachim, on every kind of day. */
    @Test fun opensAtASection() {
        val extras = Extras(src, lib)
        for (n in listOf("ashkenaz", Rites.HAGRA, "sfard", "edot_mizrach")) for (day in listOf(LocalDate.of(2026, 12, 23), LocalDate.of(2026, 12, 26), LocalDate.of(2027, 1, 9))) {
            val f = table.flagsFor(day, Profile(n, false, true, true, "fourteenth"))!!
            val r = Sections.withStart(Passages.arrange(extras.render("birkat_hamazon", n, f)!!, false))
            val i = Sections.find(r.sections, "ברכת הזן", 0)
            assertTrue("$n: ${r.sections}", i > 0)
            assertTrue(n, Text.plain(r.items[r.nav[i] + 1].text).let { it.startsWith("ברוך אתה יהוה אלהינו מלך העולם") && it.contains("הזן את העולם") || it.contains("הזן אותנו") })
        }
        assertEquals("the second of that name", 3, Sections.find(listOf("א", "קַדִּישׁ", "ב", "קדיש"), "קדיש", 1))
        assertEquals("only one of them today", 1, Sections.find(listOf("א", "קדיש"), "קדיש", 1))
        assertEquals("not said today", -1, Sections.find(listOf("א", "ב"), "הלל", 0))
    }

    @Test fun movingAround() {
        val nav = listOf(0, 4, 5, 9)
        assertEquals(0, Sections.current(nav, 3)); assertEquals(2, Sections.current(nav, 8))
        assertEquals("inside a section: to its beginning", 5, Sections.back(nav, 7, true))
        assertEquals("a little below its heading: to it", 5, Sections.back(nav, 5, false))
        assertEquals(4, Sections.back(nav, 5, true))
        assertNull(Sections.next(nav, 9)); assertEquals(-1, Sections.current(emptyList(), 3)); assertNull(Sections.back(emptyList(), 3, true))
    }

    @Test fun typedNumbers() {
        fun pick(count: Int, vararg d: Int): Pair<Boolean, Int> { val p = DigitPick(count); var done = false; for (x in d) done = p.press(x); return done to p.typed }
        assertEquals("3 opens the third at once", true to 3, pick(9, 3))
        assertEquals(true to 4, pick(25, 4))
        assertEquals("1 may begin 12", false to 1, pick(25, 1)); assertEquals(true to 12, pick(25, 1, 2)); assertEquals(true to 20, pick(25, 2, 0))
        assertEquals("28 is not there: the 8th", true to 8, pick(25, 2, 8))
        assertEquals(false to 0, pick(9, 0)); assertEquals(true to 150, pick(150, 1, 5, 0)); assertEquals(false to 15, pick(150, 1, 5))
        assertFalse(pick(2, 7).first); assertTrue(pick(1, 1).first)
    }
}
