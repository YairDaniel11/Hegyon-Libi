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
                // with its letters as narrow as they may be
                val sum = (a until e).sumOf { w[it].toDouble() } * Lines.NARROWEST + 6.0 * 0.85 * (e - a - 1)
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
                // (two words at the two sides of the screen are worse than a short line)
                if (e < w.size) { lines++; if (full < width - 0.1f || f.gap > 6f * 3f) holes++ }
                assertTrue("${f.gap}", f.gap in 6f * 0.84f..6f * 5.01f)
                assertTrue("${f.scale}", f.scale in Lines.NARROWEST - 0.001f..1.1601f)
                a = e
            }
        }
        assertTrue("$holes of $lines", holes < lines * 0.065)
    }

    /** What a user saw: letters cut at the right side, lines that begin further in, and words with no space between them. Letters are whole pixels wide, and a word at 1.06 is not 1.06 times as wide. */
    @Test fun wordsAreWhereTheyWereMeasured() {
        for (width in listOf(216f, 220f)) repeat(2000) {
            val n = 2 + rnd.nextInt(6)
            val letters = List(n) { FloatArray(1 + rnd.nextInt(8)) { 4f + rnd.nextFloat() * 8f } }
            fun drawn(s: Float) = letters.map { l -> l.sumOf { Math.round(it * s) }.toFloat() }
            val sum = drawn(1f).sum()
            if (sum * Lines.NARROWEST + 5f * 0.85f * (n - 1) > width) return@repeat
            val want = Lines.fill(sum, n, 5f, width, false)
            val full = Math.abs(sum * want.scale + want.gap * (n - 1) - width) < 1f
            val f = Lines.exact(want, n, 5f, width, full) { drawn(it).sum() }
            val real = drawn(f.scale).sum() + f.gap * (n - 1)
            assertTrue("$real of $width", real <= width + 0.01f)
            if (full) assertEquals(width, real, 0.01f)
            assertTrue("${f.gap}", f.gap >= 3.4f)
        }
    }

    @Test fun theEndOfAPassageStaysShort() {
        assertEquals(1f, Lines.fill(80f, 3, 6f, 220f, true).scale, 0f)
        assertEquals(6f, Lines.fill(80f, 3, 6f, 220f, true).gap, 0f)
        // but one that is nearly a line is filled
        assertTrue(Lines.fill(200f, 3, 6f, 220f, true).gap > 6f)
    }
}
