package il.hegyonlibi.engine

import il.hegyonlibi.prayer.HomeOrder
import il.hegyonlibi.util.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/** What the user found on a Friday: תחנון in מנחה, and קבלת שבת, which has a page of its own now. */
class ShabbatEveTest {
    private val data = File("build/siddur/data")
    private val src = DataSource { p -> File(data, p).takeIf { it.exists() }?.inputStream() }
    private val lib = Library(src, keep = 40)
    private val services = Services(lib)
    private val table by lazy { FlagTable(File(data, "flags.bin").inputStream()) }
    private val rites = listOf("ashkenaz", "sfard", "edot_mizrach", Rites.BALADI)
    private val friday = LocalDate.of(2026, 12, 25)

    @Before fun texts() = assumeTrue("run tools/data/build.js first", data.exists())

    private fun flags(n: String, d: LocalDate, minyan: Boolean = true) = table.flagsFor(d, Profile(n, false, true, minyan, "fourteenth"))!!
    private fun Rendered.words() = items.map { Text.plain(it.lines.joinToString(" ").replace(Regex("<[^>]*>"), "")) }
    private fun shown(n: String, service: String, d: LocalDate, minyan: Boolean = true) = services.render(n, service, flags(n, d, minyan))!!.words()

    @Test fun noTachanunInMinchaOfFriday() {
        val tachanun = Regex("^תחנון|^תחנונים$|נפילת אפי|בבית האבל אין אומרים|^שומר ישראל|ואנחנו לא נדע")
        for (n in rites) for (minyan in listOf(true, false)) {
            val s = shown(n, "mincha", friday, minyan)
            assertEquals(n, emptyList<String>(), s.filter { tachanun.containsMatchIn(it) })
            assertTrue(n, s.any { it.startsWith(if (n == Rites.BALADI) "יהיו לרצון" else "עלינו לשבח") })
            // on the Thursday before it, and in שחרית of Friday itself, there is
            assertTrue(n, shown(n, "mincha", friday.minusDays(1), minyan).any { tachanun.containsMatchIn(it) })
            assertTrue(n, shown(n, "shacharit", friday, minyan).any { tachanun.containsMatchIn(it) })
        }
        for (n in listOf("ashkenaz", "sfard")) assertTrue(n, shown(n, "mincha", friday).any { it.startsWith("תתקבל צלותהון") })
    }

    @Test fun everyFriday() {
        var d = LocalDate.of(2026, 1, 2)
        repeat(1500) { assertTrue("$d", flags("sfard", d).has("skip_tachanun_mincha")); d = d.plusDays(7) }
    }

    @Test fun arvitOfAshkenazBeginsWithBarchu() {
        val night = LocalDate.of(2026, 12, 26)
        val s = shown("ashkenaz", "maariv", night)
        assertEquals("ברכו", s.first())
        assertFalse(s.any { it.startsWith("לכה דודי") || it.startsWith("ידיד נפש") || it.startsWith("תהילים צה") })
        for (x in listOf("המעריב ערבים", "שמע", "ושמרו", "ויכולו", "עלינו לשבח")) assertTrue(x, s.any { it.startsWith(x) })
        // the other rites are as they were
        for (n in rites - "ashkenaz") assertTrue(n, shown(n, "maariv", night).any { "לכה דודי" in it })
    }

    @Test fun thePageOfKabbalatShabbat() {
        val f = flags("ashkenaz", LocalDate.of(2026, 12, 26))
        val stanzas = listOf("שמור וזכור", "לקראת שבת", "מקדש מלך", "התנערי", "התעוררי", "ולא תכלמי", "והיו למשסה", "ימין ושמאל", "אי בשלום")
        for (n in rites) {
            val s = services.renderSegs(lib.segs("extras/kabbalat_shabbat/$n")!!, f, null).words().joinToString(" \n")
            var at = 0
            for (x in stanzas) { at = s.indexOf(x, at); assertTrue("$n: $x", at >= 0) }
            assertTrue(n, "נרננה" in s && (n == Rites.BALADI || "שיר ליום השבת" in s))
        }
        val s = services.renderSegs(lib.segs("extras/kabbalat_shabbat/ashkenaz")!!, f, null).words()
        assertTrue(s.any { it.startsWith("אנא בכח") && it.endsWith("לעולם ועד") })
        // without a minyan there is no קדיש, as in the prayers
        val alone = services.renderSegs(lib.segs("extras/kabbalat_shabbat/ashkenaz")!!, flags("ashkenaz", LocalDate.of(2026, 12, 26), false), null).words()
        assertFalse(alone.any { it.startsWith("יתגדל ויתקדש") })
        assertTrue(alone.any { it.startsWith("במה מדליקין") })
    }

    @Test fun theKinotAreSections() {
        val r = Extras(src, lib).render("kinot_tisha_beav", "ashkenaz", flags("ashkenaz", LocalDate.of(2027, 8, 12)))!!
        assertEquals(listOf("קינות לליל תשעה באב", "קינה א", "קינה ג", "קינה ד", "קינה ה"), r.sections.map { Text.plain(DivineName.apply(it, "yy")) })
        // on a Saturday night there is one more
        val sunday = Extras(src, lib).render("kinot_tisha_beav", "ashkenaz", flags("ashkenaz", LocalDate.of(2029, 7, 22)))!!
        assertEquals(6, sunday.sections.size)
        for (n in listOf("ashkenaz", "sfard")) assertEquals(n, listOf("א", "ג", "ד", "ה"),
            services.render(n, "maariv", flags(n, LocalDate.of(2027, 8, 12)))!!.sections.map { Text.plain(it) }.filter { it.startsWith("קינה ") }.map { it.removePrefix("קינה ") })
    }

    /** On its place between מנחה and ערבית, also for an order that was saved before there was such a row. */
    @Test fun theRow() {
        fun next(o: List<String>) = o.indexOf("x:kabbalat_shabbat").let { listOf(o[it - 1], o[it + 1]) }
        assertEquals(listOf("mincha", "maariv"), next(HomeOrder.of("")))
        assertEquals(listOf("mincha", "maariv"), next(HomeOrder.of("page:tehillim,shacharit,mincha,maariv,omer")))
        assertEquals(setOf("x:kabbalat_shabbat"), HomeOrder.hidden("x:kabbalat_shabbat"))
    }
}
