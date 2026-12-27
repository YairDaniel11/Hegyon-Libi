package il.hegyonlibi.engine

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The lines of a text with two straight sides. */
class LinesTest {
    private val rnd = java.util.Random(7)
    private fun words(n: Int, big: Float) = FloatArray(n) { 12f + rnd.nextFloat() * big }

    @Test fun noLineIsTooWideAndNoWordIsLost() {
        repeat(500) {
            val w = words(1 + rnd.nextInt(120), 70f)
            val ends = Lines.ends(w, 6f, 220f)
            assertEquals(w.size, ends.last())
            var a = 0
            for (e in ends) {
                assertTrue(e > a)
                val sum = (a until e).sumOf { w[it].toDouble() } + 6.0 * (e - a - 1)
                assertTrue("$sum", sum <= 220.01)
                a = e
            }
        }
        assertArrayEquals(intArrayOf(), Lines.ends(FloatArray(0), 6f, 200f))
        // a word wider than the line has a line of its own
        assertArrayEquals(intArrayOf(1, 2, 3), Lines.ends(floatArrayOf(50f, 300f, 50f), 6f, 200f))
    }

    /** Every line but the last of a passage reaches both sides, whatever the size of the letters; a line of one word can not. */
    @Test fun everyLineIsFull() {
        var holes = 0; var lines = 0
        for (width in listOf(150f, 220f, 296f)) repeat(300) {
            val w = words(40 + rnd.nextInt(60), 60f)
            val ends = Lines.ends(w, 6f, width)
            var a = 0
            for (e in ends) {
                val n = e - a; val sum = (a until e).sumOf { w[it].toDouble() }.toFloat()
                val f = Lines.fill(sum, n, 6f, width, e == w.size)
                val full = sum * f.scale + f.gap * (n - 1)
                assertTrue("$full of $width", full <= width + 0.1f)
                if (e < w.size) { lines++; if (n > 1) assertEquals(width, full, 0.1f); if (n == 1 || f.gap > 6f * 4.5f) holes++ }
                assertTrue(f.scale in 1f..1.2001f)
                a = e
            }
        }
        assertTrue("$holes of $lines", holes < lines * 0.08)
    }

    @Test fun theEndOfAPassageStaysShort() {
        assertEquals(1f, Lines.fill(80f, 3, 6f, 220f, true).scale, 0f)
        assertEquals(6f, Lines.fill(80f, 3, 6f, 220f, true).gap, 0f)
        // but one that is nearly a line is filled
        assertTrue(Lines.fill(200f, 3, 6f, 220f, true).gap > 6f)
    }
}
