package il.hegyonlibi.prayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeOrderTest {
    private val all = HomeOrder.ROWS

    @Test fun asItAlwaysWas() {
        assertEquals(all, HomeOrder.of(""))
        assertEquals(all, HomeOrder.of("nothing,known"))
        assertEquals(emptySet<String>(), HomeOrder.hidden(""))
    }

    @Test fun moved() {
        val o = HomeOrder.move(all, "page:zmanim", 0)
        assertEquals("page:zmanim", o.first())
        assertEquals(o, HomeOrder.of(o.joinToString(",")))
        assertEquals("page:zmanim", HomeOrder.move(all, "page:zmanim", 99).last())
        for (to in all.indices) assertEquals(all.toSet(), HomeOrder.move(all, "omer", to).toSet())
        assertEquals("back to its place", all, HomeOrder.move(o, "page:zmanim", all.indexOf("page:zmanim")))
    }

    /** An order kept by an older version, which did not have some of the rows. */
    @Test fun newRows() {
        val old = HomeOrder.of("page:settings,maariv,shacharit,page:more")
        assertEquals(all.size, old.size)
        assertEquals(all.toSet(), old.toSet())
        assertEquals(old.indexOf("page:more") + 1, old.indexOf("page:zmanim"))
        assertEquals("twice is once", all.size, HomeOrder.of("omer,omer").size)
    }

    @Test fun theSettingsStay() {
        assertEquals(setOf("omer"), HomeOrder.hidden("omer,page:settings,x"))
        assertTrue(HomeOrder.ALWAYS in all)
    }
}
