package il.hegyonlibi.zmanim

import il.hegyonlibi.util.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

/** When a reminder comes without a sound: from sunset until the stars come out. */
class HolyTest {
    private val place = Place(Cities.find("jerusalem"))
    private fun time(d: LocalDate, k: ZmanKey) = ZmanimCalc.zmanim(d, place).first { it.key == k }.time.time
    private fun at(d: LocalDate, k: ZmanKey, minutes: Int) = ZmanimCalc.isHoly(time(d, k) + minutes * 60_000L, place)

    @Test fun shabbat() {
        val friday = LocalDate.of(2026, 12, 25)
        val shabbat = friday.plusDays(1)
        assertEquals(listOf(false, true), listOf(-1, 1).map { at(friday, ZmanKey.SUNSET, it) })
        assertEquals(listOf(true, false), listOf(-1, 1).map { at(shabbat, ZmanKey.TZEIT, it) })
        assertEquals("the count of the Omer may ring at once", false, at(shabbat, ZmanKey.TZEIT, 0))
        assertEquals(true, at(shabbat, ZmanKey.CHATZOS, 0))
        for (d in 1..4) assertEquals(false, at(shabbat.plusDays(d), ZmanKey.CHATZOS, 0))
        // a clock reminder at half past eleven of Friday night
        assertEquals(true, ZmanimCalc.isHoly(friday.at(23 * 60 + 30, place.timeZone), place))
        assertEquals(true, ZmanimCalc.isHoly(shabbat.at(30, place.timeZone), place))
    }

    @Test fun festivals() {
        // the first day of פסח: Thursday, 22 April 2027; then Friday, a day of חול המועד
        val first = LocalDate.of(2027, 4, 22)
        assertEquals(true, at(first, ZmanKey.CHATZOS, 0))
        assertEquals(true, at(first.minusDays(1), ZmanKey.TZEIT, 5))
        assertEquals(false, at(first, ZmanKey.TZEIT, 5))
        assertEquals(false, at(first.plusDays(1), ZmanKey.CHATZOS, 0))
        // two holy days one after the other: also in the evening between them. שבועות of 2026 is on Friday
        val shavuot = LocalDate.of(2026, 5, 22)
        assertEquals(true, at(shavuot, ZmanKey.TZEIT, 30))
    }

    @Test fun whatAReminderOpens() {
        val open = ZmanKey.entries.associate { it to it.prayer }
        assertEquals("shacharit", open[ZmanKey.SOF_SHMA_GRA]); assertEquals("mincha", open[ZmanKey.SUNSET])
        assertEquals("maariv", open[ZmanKey.TZEIT]); assertEquals(listOf(ZmanKey.CANDLES), open.filterValues { it == null }.keys.toList())
    }
}
