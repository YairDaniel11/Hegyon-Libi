package il.hegyonlibi.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GematriaTest {
    @Test fun everyChapterByItsLettersAndItsNumber() {
        for (n in 1..150) {
            assertEquals(n, Gematria.parse(Gematria.format(n)))
            assertEquals(n, Gematria.parse(n.toString()))
        }
    }

    /** The numbers that are easy to get wrong, and those of years. */
    @Test fun written() = assertEquals(listOf("א", "י", "טו", "טז", "יז", "כ", "צט", "קטו", "קיט", "רטז", "תצט", "תשפז", "תתקצט", "0"),
        listOf(1, 10, 15, 16, 17, 20, 99, 115, 119, 216, 499, 787, 999, 0).map { Gematria.format(it) })

    @Test fun asPeopleTypeIt() {
        for (s in listOf("קיג", "קי״ג", "קי\"ג", " קיג ", "פרק קיג", "ק י ג", "113", "פרק 113")) assertEquals(s, 113, Gematria.parse(s))
        assertEquals(15, Gematria.parse("יה"))
        assertEquals(120, Gematria.parse("קך"))
    }

    @Test fun notNumbers() {
        for (s in listOf("", "שלום", "גיק", "אא", "א1", "abc", "פרק")) assertNull(s, Gematria.parse(s))
    }
}
