package il.hegyonlibi.prayer

import il.hegyonlibi.engine.FlagTable
import il.hegyonlibi.engine.Profile
import il.hegyonlibi.util.LocalDate
import il.hegyonlibi.zmanim.ZmanimCalc
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class ForTodayTest {
    private val file = File("build/siddur/data/flags.bin")
    private val table by lazy { FlagTable(file.inputStream()) }

    /** [d]: the date in the morning; for "maariv" it is already the night after it. */
    private fun on(y: Int, m: Int, d: Int, current: String): List<String> {
        assumeTrue("run tools/data/build.js first", file.exists())
        val civil = LocalDate.of(y, m, d)
        val night = civil.plusDays(1)
        fun f(x: LocalDate) = table.flagsFor(x, Profile("ashkenaz", false, true, true, "fourteenth"))
        fun holy(x: LocalDate) = ZmanimCalc.jewishCalendar(x, true).isAssurBemelacha
        return ForToday.ids(f(if (current == "maariv") night else civil), f(night), current, holy(civil) && !holy(night))
    }

    @Test fun aPlainDay() {
        for (c in listOf("shacharit", "mincha", "maariv")) assertEquals(emptyList<String>(), on(2026, 12, 29, c))
    }

    @Test fun chanukah() {
        val candles = listOf("hadlakat_ner_chanukah")
        // כ״ד כסלו תשפ״ח, 24 December 2027: a Friday
        assertEquals(emptyList<String>(), on(2027, 12, 24, "shacharit"))
        assertEquals(candles, on(2027, 12, 24, "mincha"))
        assertEquals(candles, on(2027, 12, 24, "maariv"))
        assertEquals(candles, on(2027, 12, 28, "shacharit"))
        // the eighth day is 1 January
        assertEquals(candles, on(2027, 12, 31, "maariv"))
        assertEquals(emptyList<String>(), on(2028, 1, 1, "shacharit"))
        assertEquals("only of שבת", listOf("havdala", "vayiten_lecha"), on(2028, 1, 1, "maariv"))
    }

    @Test fun purimAndTishaBeav() {
        // תענית אסתר, 22 March 2027, and פורים
        assertEquals(listOf("avinu_malkenu"), on(2027, 3, 22, "shacharit"))
        assertEquals(listOf("megillat_esther"), on(2027, 3, 22, "mincha").filter { it != "avinu_malkenu" })
        assertEquals(listOf("megillat_esther"), on(2027, 3, 22, "maariv"))
        assertEquals(listOf("megillat_esther"), on(2027, 3, 23, "shacharit"))
        assertEquals(emptyList<String>(), on(2027, 3, 23, "maariv"))
        // 11 August 2027 is the eve of תשעה באב
        assertEquals(listOf("megillat_eicha", "kinot_tisha_beav"), on(2027, 8, 11, "maariv"))
        assertEquals(listOf("megillat_eicha"), on(2027, 8, 12, "shacharit"))
        assertEquals(emptyList<String>(), on(2027, 8, 12, "maariv"))
        // מוצאי שבת that is תשעה באב has no הבדלה of its own
        assertEquals(listOf("megillat_eicha", "kinot_tisha_beav"), on(2029, 7, 21, "maariv"))
    }

    @Test fun havdala() {
        assertEquals(emptyList<String>(), on(2026, 12, 26, "shacharit"))
        assertEquals(listOf("havdala", "vayiten_lecha"), on(2026, 12, 26, "mincha"))
        assertEquals(listOf("havdala", "vayiten_lecha"), on(2026, 12, 26, "maariv"))
        assertEquals("not on Friday", emptyList<String>(), on(2026, 12, 25, "maariv"))
        // the last day of פסח, Wednesday 28 April 2027
        assertEquals(listOf("havdala"), on(2027, 4, 28, "maariv"))
    }
}
