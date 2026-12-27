package il.hegyonlibi.engine

import il.hegyonlibi.util.LocalDate
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileInputStream

/** Nothing on the screen is only brackets or signs, and no sign that the fonts lack is left. */
class MarksTest {
    private val src = DataSource { p -> File("build/siddur/data/$p").takeIf { it.exists() }?.let { FileInputStream(it) } }
    private val lib = Library(src)
    private val table = FlagTable(FileInputStream(File("build/siddur/data/flags.bin")))
    private val letter = Regex("[\\p{L}\\p{N}]")
    private val strange = Regex("\\[\\s*]|\\(\\s*\\)|:{3,}|:[=-]:|={3,}|[\\u2756\\u25CC\\uFFFD\\u25A0-\\u25FF]")

    @Test fun everyPrayerOnEveryKindOfDay() {
        val bad = LinkedHashSet<String>()
        val services = Services(lib)
        val extras = Extras(src, lib).apply { sick = emptyList() }  // as the app has it, with no names typed
        val ids = File("build/siddur/data/extras.txt").readLines().map { it.substringBefore('\t') }.filter { it.isNotEmpty() }
        var n = 0
        fun check(where: String, r: Rendered?) = r?.items?.forEach { i ->
            n++
            for (l in i.lines) if (!letter.containsMatchIn(l) || strange.containsMatchIn(l)) bad += "$where: ${l.take(60)}"
        }
        for (nusach in listOf("ashkenaz", Rites.HAGRA, "sfard", "edot_mizrach", Rites.BALADI)) {
            var date = LocalDate.of(2026, 12, 20)
            for (k in 0 until 385) {
                val f = table.flagsFor(date, Profile(nusach, false, true, k % 5 != 0, "fourteenth"))!!
                for (s in listOf("shacharit", "mincha", "maariv")) check("$nusach $s", services.render(nusach, s, f))
                check("$nusach slichot", services.renderSlichot(nusach, f))
                if (k % 7 == 0) for (x in ids) check("$nusach $x", extras.render(x, nusach, f))
                date = date.plusDays(1)
            }
            if (nusach != Rites.BALADI) for (d in 1..49) check("$nusach omer $d", services.renderSegs(lib.segs("omer/$nusach/$d")!!, table.flagsFor(LocalDate.of(2027, 4, 29), Profile(nusach, false, true, true, "fourteenth"))!!, null))
        }
        println("$n items")
        assertTrue("only signs:\n" + bad.joinToString("\n"), bad.isEmpty())
    }
}
