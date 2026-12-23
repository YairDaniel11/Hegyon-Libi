package il.hegyonlibi.engine

import il.hegyonlibi.util.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/**
 * The engine against the Siduron plugin itself: tools/data/build.js ran the plugin on sample
 * days and wrote what it shows (build/golden); here the app's engine must show the same, item
 * by item, and give the same day flags.
 */
class GoldenTest {
    private val data = File("build/siddur/data")
    private val golden = File("build/golden")
    private val src = DataSource { p -> File(data, p).takeIf { it.exists() }?.inputStream() }
    private val lib = Library(src, keep = 64)
    // the plugin shows a line of colons where the Omer is counted (see OmerTest)
    private val services = Services(lib).apply { countOmer = false }
    private val extras = Extras(src, lib)
    private val table by lazy { FlagTable(File(data, "flags.bin").inputStream()) }

    private fun date(s: String): LocalDate { val p = s.split('-').map { it.toInt() }; return LocalDate.of(p[0], p[1], p[2]) }

    @Test fun flagsMatchThePlugin() {
        assumeTrue("run tools/data/build.js first", golden.exists())
        var n = 0
        val bad = ArrayList<String>()
        File(golden, "flags.txt").forEachLine { l ->
            if (l.isBlank()) return@forEachLine
            val p = l.split('\t')
            val prof = Profile(p[1], p[4] == "female", p[3] == "1", p[5] == "1", p[2])
            val f = table.flagsFor(date(p[0]), prof)!!
            val want = if (p.size > 7 && p[7].isNotEmpty()) p[7].split(',').toSet() else emptySet()
            n++
            if (f.flags != want || f.omerDay != p[6].toInt()) {
                if (bad.size < 10) bad.add("${p[0]} $prof: extra ${f.flags - want}, missing ${want - f.flags}, omer ${f.omerDay}/${p[6]}")
            }
        }
        assertTrue("no flags checked", n > 1000)
        assertTrue("flags differ:\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    /** One line for each segment, as the plugin has it: the paragraphs of one segment together. */
    private fun canon(r: Rendered?): List<String> {
        val out = ArrayList<String>()
        for (it in r?.items ?: emptyList()) {
            val l = it.lines.joinToString("\u2028")
            if (it.cont) out[out.size - 1] = out.last() + "\u2028" + l else out.add(it.type + " " + l)
        }
        return out
    }

    private fun sha1(lines: List<String>): String =
        MessageDigest.getInstance("SHA-1").digest(lines.joinToString("\n").toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private fun short(l: String) = l.substring(0, 2) + l.length + " " + l.substring(2, minOf(l.length, 26))

    @Test fun prayersMatchThePlugin() {
        assumeTrue("run tools/data/build.js first", golden.exists())
        var n = 0
        val bad = ArrayList<String>()
        File(golden, "index.txt").forEachLine { l ->
            if (l.isBlank()) return@forEachLine
            val p = l.split('\t')
            val (file, iso, nusach, il, minyan, svc, route, hash) = p
            val flagList = p.getOrElse(8) { "" }
            val prof = Profile(nusach, false, il == "1", minyan == "1")
            val f = table.flagsFor(date(iso), prof)!!
            assertEquals("flags $iso $prof", flagList.split(',').filter { it.isNotEmpty() }.toSet(), f.flags)
            val r = if (svc.startsWith("extra:")) extras.render(svc.removePrefix("extra:"), nusach, f)
            else {
                assertEquals("route $iso $svc", route, services.route(svc, f).let { if (it == "yomtov" && lib.segs("yomtov/$nusach/$svc") == null) "weekday" else it })
                services.render(nusach, svc, f)
            }
            val c = canon(r)
            n++
            if (sha1(c) != hash) {
                val want = File(golden, file).readLines().filter { it.isNotEmpty() }
                val got = c.map(::short)
                val at = (0 until maxOf(want.size, got.size)).firstOrNull { want.getOrNull(it) != got.getOrNull(it) }
                if (bad.size < 12) bad.add("$file $iso $nusach il=$il minyan=$minyan $svc ($route): ${got.size} items, plugin ${want.size}; " +
                    if (at == null) "same short forms (text differs)" else "first difference at $at: app [${got.getOrNull(at)}] plugin [${want.getOrNull(at)}]")
                else if (bad.size == 12) bad.add("…")
            }
        }
        assertTrue("no views checked", n > 100)
        assertTrue("${bad.size} of $n views differ:\n" + bad.joinToString("\n"), bad.isEmpty())
    }
}

private operator fun <T> List<T>.component6() = this[5]
private operator fun <T> List<T>.component7() = this[6]
private operator fun <T> List<T>.component8() = this[7]
