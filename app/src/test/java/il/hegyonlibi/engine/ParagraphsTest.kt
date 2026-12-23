package il.hegyonlibi.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Passages that the source parts with an empty line are parted on the screen too. */
class ParagraphsTest {
    private val data = File("build/siddur/data")
    private val lib = Library({ p -> File(data, p).takeIf { it.exists() }?.inputStream() }, keep = 4)

    @Test fun anEmptyLineParts() {
        val l = ItemList()
        l.add(Item.PRAYER, "א\nב\n \n\nג.")
        l.add(Item.PRAYER, "ד")
        assertEquals(listOf(listOf("א", "ב"), listOf("ג."), listOf("ד")), l.items.map { it.lines })
        assertEquals(listOf(Item.NO_GAP, Item.PARAGRAPH, Item.NO_GAP), l.items.map { it.gap })
        assertEquals(listOf(false, true, false), l.items.map { it.cont })
    }

    /** What the user's tester saw: הודו went straight on from ברוך שאמר. */
    @Test fun hoduIsApartFromBaruchSheamar() {
        assumeTrue(data.exists())
        for (n in listOf("ashkenaz")) {
            val raw = ItemList()
            lib.segs("weekday/$n/shacharit")!!.filter { it.kind == 't' }.forEach { raw.add(Item.PRAYER, it.text) }
            val l = Passages.arrange(raw.rendered(), true)
            val i = l.items.indexOfFirst { Text.plain(it.text).startsWith("הודו ליהוה קראו בשמו") }
            assertTrue(n, i > 0 && l.items[i].gap == Item.PARAGRAPH && Text.plain(l.items[i - 1].text).startsWith("ברוך שאמר"))
            val j = l.items.indexOfFirst { Text.plain(it.text).startsWith("אתה הוא יהוה לבדך אתה עשית") }
            assertTrue("אתה הוא", j > 0 && l.items[j].gap == Item.PARAGRAPH)
        }
    }

    @Test fun everyEmptyLineOfTheCorpusParts() {
        assumeTrue(data.exists())
        var n = 0
        for (f in File(data, "texts").walk().filter { it.extension == "txt" }) for (s in Corpus.parse(f.inputStream())) {
            if (s.kind == 'h') continue
            val want = s.text.trim().split(Regex("\n[ \u00A0]*\n\\s*")).filter { it.isNotBlank() }
            assertEquals(f.name + ": " + s.text.take(40), want.size, Text.paragraphs(s.text).size)
            n += want.size - 1
        }
        assertTrue("$n", n > 1000)
    }
}
