package il.hegyonlibi.prayer

import il.hegyonlibi.engine.Item
import il.hegyonlibi.util.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TehillimTest {
    private val book = Tehillim.read(File("src/main/assets/psalms.txt").readText())

    /** Every verse as chapter:verse, in the order it is said. */
    private fun said(parts: List<Tehillim.Part>) =
        parts.flatMap { p -> book[p.ch - 1].indices.map { it + 1 }.filter { it in p.verses }.map { "${p.ch}:$it" } }
    private val whole = book.flatMapIndexed { c, verses -> verses.indices.map { "${c + 1}:${it + 1}" } }

    @Test fun theBook() {
        assertEquals(150, book.size)
        assertEquals(2527, whole.size)
        assertEquals(listOf(6, 176, 2, 6), listOf(1, 119, 117, 150).map { book[it - 1].size })
    }

    /** Whoever says a portion a day says the whole book, each verse once. */
    @Test fun everyDivisionIsTheWholeBook() {
        assertEquals(listOf(30, 7, 5), listOf(Tehillim.BY_MONTH.size, Tehillim.BY_WEEK.size, Tehillim.BY_BOOK.size))
        for (d in listOf(Tehillim.BY_MONTH, Tehillim.BY_WEEK, Tehillim.BY_BOOK)) assertEquals(whole, said(d.flatten()))
        for (length in 29..30) assertEquals(whole, said((1..length).flatMap { Tehillim.ofMonth(it, length) }))
    }

    /** The divisions that count days: a book on each, or any number of chapters. */
    @Test fun countedDays() {
        for (n in listOf(1, 5, 7, 149, 150)) assertEquals(whole, said(Tehillim.counted(Tehillim.ofCount(n))!!.flatten()))
        assertEquals(listOf(150, 30, 22, 1), listOf(1, 5, 7, 150).map { Tehillim.counted(Tehillim.ofCount(it))!!.size })
        assertEquals(null, Tehillim.counted("month")); assertEquals(null, Tehillim.countOf("count:0")); assertEquals(null, Tehillim.countOf("count:x"))
        // started on 25 December 2026 with the second portion: ו to י
        val day = LocalDate.of(2026, 12, 25)
        val from = day.toEpochDay().toInt() - 1
        fun on(n: Int, mode: String = "count:5") = Tehillim.on(day.plusDays(n), true, mode, from).first
        assertEquals(listOf("פרקים ו–י", "פרקים יא–טו", "פרקים קמו–קנ", "פרקים א–ה", "פרקים ו–י"), listOf(0, 1, 28, 29, 30).map { on(it) })
        assertEquals("a day before the beginning", "פרקים קמו–קנ", on(-2))
        assertEquals(listOf("ספר שני", "ספר חמישי", "ספר ראשון"), listOf(0, 3, 4).map { on(it, "books") })
        assertEquals("פרק ב", on(0, "count:1"))
        assertEquals("יום שישי", on(0, "week"))
        assertEquals("יום טו לחודש", on(0, "month").filter { it != '״' })
    }

    /** The last chapter of each book blesses: אמן ואמן, and in the last two הללו־יה too. */
    @Test fun theFiveBooks() {
        for (b in Tehillim.BY_BOOK) {
            val end = book[b.last().ch - 1].takeLast(3).joinToString(" ") { v -> v.filter { it in 'א'..'ת' } }
            assertTrue("${b.last().ch}", "אמן" in end || "הללויה" in end)
        }
    }

    @Test fun theLettersOfKufYudTet() {
        val r = Tehillim.lay(book, Tehillim.BY_MONTH[24], true)
        assertEquals(listOf("פרק קיט", "אות א", "אות ב"), r.sections.take(3))
        assertEquals("אות ל", r.sections.last())
        assertEquals(96, r.items.count { it.type == Item.PRAYER })
        val second = Tehillim.lay(book, Tehillim.BY_MONTH[25], true)
        assertEquals("אות מ", second.sections[1])
        assertTrue(second.items[2].lines[0].startsWith("(צז) "))
        // each verse begins with the letter it stands under
        for (parts in listOf(r, second)) {
            var letter = ' '
            for (i in parts.items) {
                if (i.type == Item.INSTRUCTION) letter = i.lines[0].last()
                if (i.type == Item.PRAYER) assertEquals(letter, i.lines[0].substringAfter(") ").first { it in 'א'..'ת' })
            }
        }
    }
}
