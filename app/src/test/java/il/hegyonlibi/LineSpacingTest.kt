package il.hegyonlibi

import il.hegyonlibi.data.Prefs
import org.junit.Assert.assertEquals
import org.junit.Test

class LineSpacingTest {
    @Test fun steps() {
        assertEquals(listOf(7, 8, 9, 10, 11), Prefs.LINE_STEPS.take(5))
        assertEquals(25, Prefs.LINE_STEPS.last())
        assertEquals(null, Prefs.nextStep(7, -1))
        assertEquals(9, Prefs.nextStep(10, -1))
        assertEquals("kept by an older version", 7, Prefs.nextStep(5, 1))
    }
}
