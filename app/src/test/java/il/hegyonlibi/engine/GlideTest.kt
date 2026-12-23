package il.hegyonlibi.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The scrolling under a key: exact for a press, even while held, without a stop in between. */
class GlideTest {
    private fun run(g: Glide, frames: Int, ms: Float = 16.7f) = List(frames) { g.frame(ms) }

    @Test fun aPressMovesItsDistance() {
        for (dir in listOf(1, -1)) {
            val g = Glide()
            g.press(dir, 55, 200)
            val a = run(g, 4); g.release()
            val all = a + run(g, 60)
            assertEquals(55f, dir * all.sum().toFloat(), 1f)
            assertTrue(!g.moving)
            // within a third of a second
            assertTrue(all.indexOfLast { it != 0 } < 26)
        }
    }

    @Test fun threeQuickPressesAddUp() {
        val g = Glide(); var sum = 0
        repeat(3) { g.press(1, 55, 200); sum += run(g, 3).sum(); g.release(); sum += run(g, 2).sum() }
        sum += run(g, 60).sum()
        assertEquals(165f, sum.toFloat(), 2f)
    }

    @Test fun heldIsEvenAndNeverStops() {
        val g = Glide()
        g.press(1, 55, 220)
        val f = run(g, 66)
        // from the third frame on it never stands, also between the press and the holding
        assertTrue(f.toString(), f.drop(2).all { it > 0 })
        val steady = f.drop(25)
        assertTrue(steady.toString(), steady.max() - steady.min() <= 1)
        g.release()
        val out = run(g, 40)
        assertTrue(out.sum() in 1..20 && !g.moving)
    }

    @Test fun theOtherWayAtOnce() {
        val g = Glide()
        g.press(1, 200, 220); run(g, 3); g.release()
        g.press(-1, 55, 220)
        assertTrue(run(g, 4).all { it <= 0 })
    }
}
