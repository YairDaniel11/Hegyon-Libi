package il.hegyonlibi.engine

import il.hegyonlibi.util.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/**
 * Two mistakes that came from the source, in every rite: hiding אבינו מלכנו also hid what follows it
 * (נפילת אפיים, שומר ישראל, קדיש תתקבל), and ואתה קדוש of מוצאי שבת showed on every night.
 */
class WholePrayerTest {
    private val data = File("build/siddur/data")
    private val src = DataSource { p -> File(data, p).takeIf { it.exists() }?.inputStream() }
    private val lib = Library(src, keep = 40)
    private val services = Services(lib)
    private val table by lazy { FlagTable(File(data, "flags.bin").inputStream()) }
    private val rites = listOf("ashkenaz", Rites.HAGRA, "sfard", "edot_mizrach", Rites.BALADI)

    @Before fun texts() = assumeTrue("run tools/data/build.js first", data.exists())

    private fun flags(n: String, d: LocalDate) = table.flagsFor(d, Profile(n, false, true, true, "fourteenth"))!!

    /** The lines on the screen, without vowels. */
    private fun shown(n: String, service: String, d: LocalDate): List<String> =
        services.render(n, service, flags(n, d))!!.items.map { Text.plain(it.lines.joinToString(" ")) }

    private fun List<String>.count(start: String) = count { it.startsWith(Text.plain(start)) }

    private fun check(n: String, service: String, d: LocalDate, yes: List<String>, no: List<String> = emptyList()) {
        val s = shown(n, service, d)
        for (x in yes) assertTrue("$n $service $d: missing $x", s.count(x) > 0)
        for (x in no) assertFalse("$n $service $d: not today $x", s.count(x) > 0)
    }

    private val avinu = "אבינו מלכנו, חטאנו"
    private fun avinu(n: String) = if (n == Rites.BALADI) "אבינו מלכנו חטאנו" else avinu
    private val sunday = LocalDate.of(2027, 1, 10)
    private val monday = LocalDate.of(2026, 12, 28)
    private val tuesday = LocalDate.of(2026, 12, 29)

    /** What the source has after אבינו מלכנו with no heading before it. */
    private val afterMincha = mapOf(
        "ashkenaz" to listOf("נפילת אפיים", "ויאמר דוד אל גד", "שומר ישראל, שמר", "קדיש תתקבל", "תתקבל צלותהון"),
        Rites.HAGRA to listOf("נפילת אפיים", "רחום וחנון חטאתי לפניך", "ואנחנו לא נדע", "קדיש תתקבל", "תתקבל צלותהון"),
        "sfard" to listOf("שומר ישראל, שמר", "קדיש תתקבל", "תתקבל צלותהון"),
        "edot_mizrach" to emptyList(),
        Rites.BALADI to listOf("ואנחנו לא נדע"))
    private val afterShacharit = mapOf(
        "ashkenaz" to listOf("שומר ישראל, שמר"),
        Rites.HAGRA to listOf("רחום וחנון חטאתי לפניך", "ואנחנו לא נדע", "חצי קדיש"),
        "sfard" to listOf("שומר ישראל, שמר", "חצי קדיש"),
        "edot_mizrach" to emptyList(),
        Rites.BALADI to listOf("ואנחנו לא נדע"))

    @Test fun plainDays() {
        for (n in rites) for (d in listOf(sunday, monday, tuesday)) {
            check(n, "mincha", d, afterMincha.getValue(n), listOf(avinu(n)))
            check(n, "shacharit", d, afterShacharit.getValue(n), listOf(avinu(n)))
        }
        check("sfard", "shacharit", monday, listOf("תחנונים לשני וחמישי", "והוא רחום יכפר"))
        assertEquals(0, shown("sfard", "shacharit", tuesday).count("תחנונים לשני וחמישי"))
    }

    @Test fun daysOfAvinuMalkenu() {
        val fast = LocalDate.of(2026, 12, 20)   // עשרה בטבת
        val ten = LocalDate.of(2027, 10, 6)     // in עשרת ימי תשובה
        val gedalia = LocalDate.of(2027, 10, 4)
        for (n in rites) for (d in listOf(fast, ten, gedalia)) for (service in listOf("shacharit", "mincha")) {
            val said = d != fast || n != "edot_mizrach" && n != Rites.BALADI
            val s = shown(n, service, d)
            assertEquals("$n $service $d", if (said) 1 else 0, s.count(avinu(n)))
            check(n, service, d, (if (service == "mincha") afterMincha else afterShacharit).getValue(n))
        }
        check("ashkenaz", "mincha", fast, listOf("אבינו מלכנו, ברך עלינו"), listOf("אבינו מלכנו, חדש עלינו"))
        check("ashkenaz", "mincha", ten, listOf("אבינו מלכנו, חדש עלינו"), listOf("אבינו מלכנו, ברך עלינו"))
    }

    /** A year of days: all that is for the day is shown, but for the lines of אבינו מלכנו. */
    @Test fun nothingElseIsHidden() {
        var days = 0
        for (n in rites) for (service in listOf("shacharit", "mincha")) {
            val segs = lib.segs("weekday/$n/$service")!!
            var d = LocalDate.of(2026, 12, 20)
            repeat(385) {
                val f = flags(n, d)
                if (!f.has("yom_kippur") && services.route(service, f) == "weekday") {
                    val got = services.renderSegs(segs, f, service).items.groupingBy { Text.plain(it.lines.joinToString(" ")) }.eachCount()
                    val want = segs.filter { Services.condPasses(it.cond) { x -> f.has(x) } && Text.plain(it.text).startsWith("קדיש תתקבל") }
                    for ((t, k) in want.groupingBy { Text.plain(it.text) }.eachCount()) assertEquals("$n $service $d: $t", k, got[t] ?: 0)
                    if (service == "mincha" && !f.has("skip_tachanun_mincha")) for (x in afterMincha.getValue(n))
                        assertTrue("$n $d: $x", got.keys.any { it.startsWith(Text.plain(x)) })
                    days++
                }
                d = d.plusDays(1)
            }
        }
        assertTrue(days > 2000)
    }

    @Test fun arvitOfEveryNight() {
        val holy = "ואתה קדוש יושב"
        for (n in rites) {
            // the night before Monday to Friday
            for (k in 0..4) {
                val s = shown(n, "maariv", monday.plusDays(k.toLong()))
                assertEquals("$n $k", 0, s.count(holy))
                assertEquals("$n $k", 0, s.count("ויהי נעם אדני"))
            }
            // מוצאי שבת
            assertEquals(n, 1, shown(n, "maariv", sunday).count(holy))
        }
        for (n in listOf("ashkenaz", Rites.HAGRA, "sfard")) {
            assertEquals(1, shown(n, "maariv", sunday).count("ויהי נעם אדני"))
            // the ערבית of every night still ends its prayer with a קדיש
            for (d in listOf(sunday, tuesday)) assertTrue(shown(n, "maariv", d).count("קדיש תתקבל") > 0)
        }
    }

    /** פורים and תשעה באב have an ואתה קדוש of their own, after the reading: once, also on מוצאי שבת. */
    @Test fun purimAndTishaBeav() {
        val holy = "ואתה קדוש יושב"
        val purim = LocalDate.of(2027, 3, 23)
        val purimSunday = LocalDate.of(2028, 3, 12)
        val av = LocalDate.of(2027, 8, 12)
        val avSunday = LocalDate.of(2029, 7, 22)
        for (n in listOf("ashkenaz", Rites.HAGRA, "sfard", "edot_mizrach")) {
            for (d in listOf(purim, purimSunday)) {
                assertTrue(flags(n, d).has("purim"))
                assertEquals("$n $d", 1, shown(n, "maariv", d).count(holy))
            }
            for (d in listOf(av, avSunday)) {
                assertTrue("$d", flags(n, d).has("tisha_beav"))
                assertEquals("$n $d", 1, shown(n, "maariv", d).count(holy))
            }
            assertTrue(flags(n, purimSunday).has("motzaei_shabbat") && flags(n, avSunday).has("motzaei_shabbat"))
        }
    }
}
