package il.hegyonlibi.engine

import il.hegyonlibi.util.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileInputStream

/** The count of the Omer inside ערבית: every night of 5787, in every nusach, as in the page of that day. */
class OmerTest {
    private val lib = Library({ p -> File("build/siddur/data/$p").takeIf { it.exists() }?.let { FileInputStream(it) } })
    private val table = FlagTable(FileInputStream(File("build/siddur/data/flags.bin")))
    private fun bare(s: String) = s.replace(Regex("\\p{Mn}|<[^>]*>"), "").trim()

    private fun arvit(n: String, d: LocalDate, count: Boolean = true) =
        Services(lib).apply { countOmer = count }.render(n, "maariv", table.flagsFor(d, Profile(n, false, true, true, "fourteenth"))!!)!!

    @Test fun everyWeekdayNight() {
        for (n in listOf("ashkenaz", "sfard", "edot_mizrach")) {
            var nights = 0
            val days = ArrayList<Int>()
            for (k in 0..70) {
                val date = LocalDate.of(2027, 4, 10).plusDays(k)
                val f = table.flagsFor(date, Profile(n, false, true, true, "fourteenth"))!!
                val items = arvit(n, date).items
                val text = items.flatMap { it.lines }.map { bare(it) }
                assertTrue("$n $date: no marks left", text.none { ":::" in it })
                val counts = text.filter { it.startsWith("היום ") && "עמר" in it }
                if (f.omerDay <= 0 || Services(lib).route("maariv", f) != "weekday") continue
                nights++; days += f.omerDay
                val page = lib.segs("omer/$n/${f.omerDay}")!!.map { bare(it.text) }
                assertEquals("$n day ${f.omerDay}", page.filter { it.startsWith("היום ") }, counts)
                val i = text.indexOf(counts[0])
                assertTrue("$n: after the blessing", "וצונו על ספירת העמר" in text[i - 1])
                assertTrue("$n: before הרחמן", text[i + 1].startsWith("הרחמן"))
                if (n != "edot_mizrach") {
                    fun word(l: List<String>) = l.firstNotNullOf { Regex("שפגמתי בספירה (.+?) ואטהר").find(it) }.groupValues[1]
                    assertEquals("$n day ${f.omerDay}", word(page), word(text))
                }
                // nothing else changes
                val before = arvit(n, date, false).items.flatMap { it.lines }.joinToString(" ") { bare(it) }.replace(Regex(" :{3,}(?= )"), " #").split(" #")
                val now = text.joinToString(" ")
                assertTrue("$n day ${f.omerDay}", now.startsWith(before.first()) && now.endsWith(before.last()))
            }
            println("$n: $nights nights, days $days")
            assertTrue(1 in days || 2 in days); assertTrue(49 in days || 48 in days)
        }
    }

    /** The words of a reminder: each of the 49 days, in one short line without vowels. */
    @Test fun theWordsOfTheReminder() {
        for (n in listOf("ashkenaz", Rites.HAGRA, "sfard", "edot_mizrach", Rites.BALADI)) {
            val all = (1..49).map { d -> Omer.plainCount(lib.segs("omer/$n/$d")!!) ?: throw AssertionError("$n $d") }
            assertEquals(n, 49, all.toSet().size)
            for ((i, s) in all.withIndex()) {
                assertTrue("$n: $s", s.startsWith(if (n == Rites.BALADI) "האידנא " else "היום ") && ("עמר" in s || "עומר" in s) && s.length < 90)
                assertTrue("$n: $s", s.none { it in '\u0591'..'\u05BD' || it == '<' })
                if (i >= 6) assertTrue("$n: $s", "שבוע" in s)
            }
            println("$n: ${all[0]} / ${all[32]}")
        }
    }
}
