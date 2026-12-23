package il.hegyonlibi.zmanim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NextTimeTest {
    private val none = emptyMap<ZmanKey, Long>()
    private val today = mapOf(ZmanKey.ALOS to 5L, ZmanKey.SUNRISE to 6L, ZmanKey.SOF_SHMA_MGA to 8L, ZmanKey.SOF_SHMA_GRA to 9L,
        ZmanKey.SOF_TFILA_MGA to 10L, ZmanKey.SOF_TFILA_GRA to 11L, ZmanKey.CHATZOS to 12L, ZmanKey.MINCHA_GEDOLA to 13L,
        ZmanKey.MINCHA_KETANA to 15L, ZmanKey.PLAG to 16L, ZmanKey.SUNSET to 17L, ZmanKey.TZEIT to 18L, ZmanKey.CHATZOS_LAYLA to 24L)
    private fun seq(service: String, times: Iterable<Long>, dawn: Boolean = false, y: Map<ZmanKey, Long> = none, t: Map<ZmanKey, Long> = none) =
        times.map { NextTime.of(service, it, dawn, y, today, t)?.first }.distinct()

    @Test fun shacharit() = assertEquals(listOf("סוף זמן ק״ש מג״א", "סוף זמן ק״ש הגר״א", "סוף זמן תפילה מג״א", "סוף זמן תפילה הגר״א", "חצות היום"),
        seq("shacharit", 5L..11L))

    @Test fun mincha() = assertEquals(listOf("זמן מנחה גדולה", "פלג המנחה", "שקיעת החמה"), seq("mincha", 12L..16L))

    @Test fun nightBeforeMidnight() = assertEquals(listOf("צאת הכוכבים", "חצות הלילה", "עלות השחר"),
        seq("maariv", 17L..26L, t = mapOf(ZmanKey.ALOS to 29L)))

    /** After midnight: the halachic midnight may still be ahead (in summer), then dawn of today. */
    @Test fun nightAfterMidnight() = assertEquals(listOf("חצות הלילה", "עלות השחר"),
        seq("maariv", 0L..4L, dawn = true, y = mapOf(ZmanKey.TZEIT to -6L, ZmanKey.CHATZOS_LAYLA to 1L)))

    @Test fun nothingLeft() = assertNull(NextTime.of("mincha", 17L, false, none, today, none))

    @Test fun omer() {
        val m = 60_000L; val day = 0L; val next = 24 * 60 * m; val tzeit = 19 * 60 * m
        assertEquals(tzeit + 45 * m, OmerTime.at(-1, 45, day, next, tzeit))
        assertEquals(21 * 60 * m, OmerTime.at(21 * 60, 45, day, next, tzeit))
        assertEquals("not before tzeit", tzeit, OmerTime.at(18 * 60, 0, day, next, tzeit))
        assertEquals("after midnight", next + 30 * m, OmerTime.at(30, 0, day, next, tzeit))
    }
}
