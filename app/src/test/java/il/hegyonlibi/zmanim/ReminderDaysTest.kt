package il.hegyonlibi.zmanim

import il.hegyonlibi.util.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class ReminderDaysTest {
    @Test fun friday() {
        val all = ReminderDays.with("", "SOF_SHMA_GRA", setOf(6))
        assertEquals("SOF_SHMA_GRA:6", all)
        assertEquals(setOf(6), ReminderDays.get(all, "SOF_SHMA_GRA"))
        assertEquals("a reminder with no choice comes every day", ReminderDays.ALL, ReminderDays.get(all, "SUNSET"))
        // Friday, 25 December 2026, and the days around it
        assertEquals(listOf(5, 6, 7, 1), (24..27).map { ReminderDays.of(LocalDate.of(2026, 12, it)) })
    }

    @Test fun manyTimes() {
        var s = ReminderDays.with("", "SUNSET", setOf(1, 2, 3))
        s = ReminderDays.with(s, "SOF_SHMA_MGA", setOf(7, 6))
        s = ReminderDays.with(s, "SUNSET", setOf(5))
        assertEquals("SOF_SHMA_MGA:67,SUNSET:5", s)
        assertEquals("SOF_SHMA_MGA:67", ReminderDays.with(s, "SUNSET", ReminderDays.ALL))
        assertEquals("", ReminderDays.with("SUNSET:5", "SUNSET", ReminderDays.ALL))
        assertEquals("what cannot be read means every day", ReminderDays.ALL, ReminderDays.get("SUNSET:xx", "SUNSET"))
    }

    @Test fun words() {
        assertEquals("כל יום", ReminderDays.label(ReminderDays.ALL)); assertEquals("יום שישי", ReminderDays.label(setOf(6))); assertEquals("שבת", ReminderDays.label(setOf(7)))
        assertEquals("א׳ עד ה׳", ReminderDays.label(setOf(1, 2, 3, 4, 5))); assertEquals("ב׳, ה׳", ReminderDays.label(setOf(5, 2)))
    }
}
