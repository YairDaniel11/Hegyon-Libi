package il.hegyonlibi.zmanim

import il.hegyonlibi.util.LocalDate
import il.hegyonlibi.util.minutesOfDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class ZmanimTest {
    private fun place(id: String) = Place(Cities.find(id))
    private val year = (0 until 365).map { LocalDate.of(2026, 9, 12).plusDays(it) }

    @Test fun theCities() {
        assertEquals("ירושלים", Cities.all.first().name)
        assertEquals(35, Cities.all.map { it.id }.distinct().size)
        assertEquals("a name that is not known", "jerusalem", Cities.find("gps").id)
        for (c in Cities.all) {
            assertTrue(c.zone, c.zone in TimeZone.getAvailableIDs())
            assertTrue(c.name, !c.israel || (c.latitude in 29.4..33.4 && c.longitude in 34.2..35.95))
        }
        assertEquals(listOf(40, 30, 18), listOf("jerusalem", "bnei_brak", "london").map { Cities.find(it).candles })
    }

    /** From dawn to midnight, each after the one before it, on every day of the year in every city of ארץ ישראל. */
    @Test fun inTheirOrder() {
        // רבנו תם is after nightfall in this land all year; the candles are lit before sunset and after פלג or before it
        val order = ZmanKey.entries - ZmanKey.CANDLES
        for (c in Cities.all.filter { it.israel }) for (d in year) {
            val z = ZmanimCalc.zmanim(d, Place(c)).filter { it.key != ZmanKey.CANDLES }
            assertEquals("${c.name} $d", order, z.map { it.key })
            z.zipWithNext { a, b -> assertTrue("${c.name} $d ${a.key} ${b.key}", a.time < b.time) }
        }
    }

    /**
     * In ירושלים forty minutes before the sunset of the plain, as KosherJava counts them, so a few more before the
     * sunset that is seen from its height; and only on an eve, not on יום טוב that is itself the eve of שבת.
     */
    @Test fun candles() {
        val p = place("jerusalem")
        for (d in year) {
            val z = ZmanimCalc.zmanim(d, p).associate { it.key to it.time.time }
            val lit = z[ZmanKey.CANDLES]
            if (lit != null) assertTrue("$d", (z.getValue(ZmanKey.SUNSET) - lit) / 60_000 in 40..46)
            if (d.dayOfWeek.value == 5 && lit == null) assertTrue("$d", ZmanimCalc.jewishCalendar(d, true).isAssurBemelacha)
        }
        assertFalse(ZmanimCalc.zmanim(LocalDate.of(2026, 12, 23), p).any { it.key == ZmanKey.CANDLES })
    }

    /** The day's hours are of the place, also where the tests run in another zone. */
    @Test fun noonIsAtNoon() {
        for (c in Cities.all) for (d in year step 30) {
            val noon = ZmanimCalc.zmanim(d, Place(c)).first { it.key == ZmanKey.CHATZOS }.time.time
            assertEquals("${c.name} $d", d.toString(), LocalDate.at(noon, TimeZone.getTimeZone(c.zone)).toString())
            assertTrue(c.name, minutesOfDay(noon, TimeZone.getTimeZone(c.zone)) in 11 * 60..14 * 60)
        }
    }

    private infix fun List<LocalDate>.step(n: Int) = filterIndexed { i, _ -> i % n == 0 }

    @Test fun theDaysNames() {
        val d = LocalDate.of(2026, 12, 5)
        assertEquals("כ״ה כסלו תשפ״ז", ZmanimCalc.hebrewDate(d, true))
        assertEquals("", ZmanimCalc.dayInfo(LocalDate.of(2026, 12, 23), true))
        assertTrue(ZmanimCalc.dayInfo(d, true).contains("חנוכה"))
    }
}
