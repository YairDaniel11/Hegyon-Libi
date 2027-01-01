package il.hegyonlibi.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/** Pages by whole lines: whatever the font, the size and the spacing, every line is seen whole, and the last one of a page again on the next. */
class TurnTest {
    /** A text of lines, seen through a screen of [h] pixels; [low] is how far the marks of a line reach under its place. */
    private class Text(r: Random, val h: Int, line: Int, low: Int) {
        val tops = IntArray(400); val bottoms = IntArray(400)
        /** Where the top of the list is in the text. */
        var y = 0
        init {
            var at = 0
            for (i in tops.indices) {
                // a heading, an instruction or a space between passages now and then
                val x = when (r.nextInt(8)) { 0 -> line * 3 / 4; 1 -> line + line / 3; else -> line }
                if (r.nextInt(6) == 0) at += line * 6 / 10
                tops[i] = at; bottoms[i] = at + x + low; at += x
            }
        }
        val end get() = tops.last() + 1
        /** The lines that a list has laid out: those of which something is on the screen. */
        fun out() = tops.indices.filter { bottoms[it] > y && tops[it] < y + h }
        fun lines(): Pair<IntArray, IntArray> = out().let { o -> IntArray(o.size) { tops[o[it]] - y } to IntArray(o.size) { bottoms[o[it]] - y } }
        fun whole(edge: Int) = tops.indices.filter { tops[it] - y >= edge - Turn.SLACK && bottoms[it] - y <= h }
    }

    @Test fun nothingIsSkipped() {
        val r = Random(7)
        for (h in listOf(200, 262, 320, 640, 1100)) for (line in listOf(14, 23, 31, 47, 70, 95)) for (low in listOf(0, 3, 9)) for (bar in listOf(0, 22, 40)) for (hides in listOf(true, false)) {
            if (line * 2 + low + bar > h) continue
            /** Lines go on by less when only one or two fit: then a line need not come again. */
            val few = line * 9 / 2 + low * 2 + bar > h
            val t = Text(r, h, line, low)
            var edge = bar
            t.y = -bar
            val where = "screen $h line $line marks $low bar $bar hides $hides"
            var last = t.whole(edge).last()
            // down to the end
            var turns = 0
            while (true) {
                val then = if (hides) 0 else bar
                val (a, b) = t.lines()
                val px = Turn.down(a, b, edge, then, h, (t.out().last() + 1).takeIf { it < t.tops.size }?.let { t.tops[it] - t.y })
                if (px == 0) break
                val text = t.bottoms.last() - t.y
                val turn = Turn.room(a, b, px, then, h, text, 2 * line)
                t.y += turn; edge = then
                val w = t.whole(edge)
                if (turn == px) assertTrue("$where: the next page begins with the line that was the last, or the one after it", w.first() == last || (few && w.first() == last + 1))
                else if (turn > px) assertEquals(where, last + 1, w.first())
                else { assertTrue("$where: some lines again", w.first() in last - 5..last); assertTrue("$where: the last one is not whole yet", w.last() < t.tops.size - 1) }
                // the end has room under it
                if (w.last() == t.tops.size - 1 && !few) assertTrue("$where: ${t.bottoms.last() - t.y} px $px turn $turn text $text ${a.toList()} ${b.toList()}", t.bottoms.last() - t.y + 2 * line <= h)
                assertTrue("$where: no line is cut at the top", w.first() == 0 || t.tops[w.first()] - t.y <= edge + Turn.SLACK)
                last = w.last()
                assertTrue(where, ++turns < 400)
            }
            assertEquals("$where: to the last line", t.tops.size - 1, last)
            // and up again
            var first = t.whole(edge).first()
            while (first > 0) {
                val then = bar
                val (a, b) = t.lines()
                val was = t.y
                for (again in listOf(true, false)) {
                    val px = Turn.up(a, b, edge, then, h, t.tops[t.out().first()] - was, again)
                    t.y = maxOf(-bar, was - px)
                    val gone = was - t.y
                    val back = if (gone < px) 0 else Turn.trim(t.lines().first, then)
                    t.y = was - (gone - back)
                    if (gone - back > then - edge + Turn.SLACK || t.y == -bar) break
                    if (again) t.y = was
                }
                edge = then
                val w = t.whole(edge)
                assertTrue("$where: the page before ends with the line that was the first: ${w.last()} and $first", w.last() >= (if (few) first - 1 else first))
                assertTrue("$where: it goes up", w.first() < first)
                first = w.first()
            }
        }
    }

    @Test fun aLineHigherThanTheScreen() {
        assertTrue(Turn.down(intArrayOf(0), intArrayOf(900), 0, 0, 300, null) in 200..300)
        assertTrue(Turn.up(intArrayOf(-300), intArrayOf(900), 0, 0, 300, -300) in 200..300)
        assertEquals("all is seen", 0, Turn.down(intArrayOf(10, 40), intArrayOf(40, 70), 0, 0, 300, null))
    }
}

class TheEndTest {
    @org.junit.Test fun anEmptyLineAfterTheLast() {
        // the last line on the edge of a screen of 300: a whole line more
        org.junit.Assert.assertEquals(30, Turn.after(300, 30, 300))
        org.junit.Assert.assertEquals(10, Turn.after(280, 30, 300))
        org.junit.Assert.assertEquals("the end is higher up", 0, Turn.after(200, 30, 300))
    }
}
