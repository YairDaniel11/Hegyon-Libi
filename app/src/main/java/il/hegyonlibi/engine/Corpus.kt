package il.hegyonlibi.engine

import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader

/**
 * One piece of a prayer as the Siduron corpus has it: its kind, the condition tags that
 * decide whether it is said today, and its text (lines separated by '\n').
 * kind: h header, i instruction, s special, w winter, u summer, t prayer text.
 * verses: where it has verses of the Tanakh (see [Teamim]), or null.
 */
class Seg(@JvmField val kind: Char, @JvmField val cond: Array<String>, @JvmField val text: String, @JvmField val verses: String? = null)

/** Where the data files are: the app's assets, or a folder in the unit tests. */
fun interface DataSource {
    /** The file at [path] (such as "texts/weekday/sfard/arvit.txt"), or null if there is none. */
    fun open(path: String): InputStream?
}

/**
 * Reads the texts written by tools/data/build.js: one segment a line,
 * `<kind><tag>,<tag>…\t<text>[\t<verses>]`, with U+2028 for the line breaks inside a text.
 */
object Corpus {
    private val NO_TAGS = arrayOf<String>()

    fun parse(input: InputStream): List<Seg> {
        val out = ArrayList<Seg>(512)
        BufferedReader(InputStreamReader(input, Charsets.UTF_8), 1 shl 16).use { r ->
            while (true) {
                val line = r.readLine() ?: break
                if (line.isEmpty()) continue
                val tab = line.indexOf('\t')
                val head = if (tab < 0) line else line.substring(0, tab)
                val tab2 = if (tab < 0) -1 else line.indexOf('\t', tab + 1)
                val text = if (tab < 0) "" else line.substring(tab + 1, if (tab2 < 0) line.length else tab2).replace('\u2028', '\n')
                val tags = if (head.length > 1) head.substring(1).split(',').toTypedArray() else NO_TAGS
                out.add(Seg(head[0], tags, text, if (tab2 < 0) null else line.substring(tab2 + 1)))
            }
        }
        return out
    }
}

/** Loads corpus files once and keeps the last few in memory (the device has little of it). */
class Library(private val src: DataSource, private val keep: Int = 4) {
    private val cache = object : LinkedHashMap<String, List<Seg>>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Seg>>?) = size > keep
    }

    /** The segments of [key] (such as "weekday/sfard/arvit"), or null if there is no such text. */
    @Synchronized
    fun segs(key: String): List<Seg>? {
        cache[key]?.let { return it }
        val s = src.open("texts/$key.txt") ?: return null
        return Corpus.parse(s).also { cache[key] = it }
    }

    /** The verses with te'amim, by the numbers in [Seg.verses]. */
    val verses: List<String> by lazy {
        val s = src.open("verses.txt") ?: return@lazy emptyList()
        BufferedReader(InputStreamReader(s, Charsets.UTF_8), 1 shl 16).use { it.readLines() }
    }

    /** The text of [s] with te'amim as [mode] asks. */
    fun text(s: Seg, mode: String): String = Teamim.show(s, mode, this)

    fun has(key: String): Boolean = synchronized(this) { cache.containsKey(key) } || src.open("texts/$key.txt")?.also { it.close() } != null
}
