package il.hegyonlibi.engine

/**
 * One element of a prayer as shown: a section header, an instruction, a special insert,
 * prayer text, or the note on what is said only with a minyan.
 * [lines]: the text's lines, trimmed, empty ones left out; may hold <b>…</b>.
 * [gap]: the space before it, [NO_GAP] or [PARAGRAPH]: only what the source parts, until [Passages] sets it.
 * [cont]: it goes on the segment of the item before it (an empty line in the source parts them).
 */
class Item(
    @JvmField val type: Char,
    @JvmField val lines: List<String>,
    @JvmField val gap: Int = NO_GAP,
    @JvmField val cont: Boolean = false,
) {
    val text: String get() = lines.joinToString("\n")

    fun with(lines: List<String>) = Item(type, lines, gap, cont)

    companion object {
        const val HEADER = 'H'
        const val INSTRUCTION = 'I'
        const val SPECIAL = 'S'
        const val PRAYER = 'P'
        const val NOTE = 'N'

        /** The text goes on. */
        const val NO_GAP = 0
        /** Another passage: the same space everywhere. */
        const val PARAGRAPH = 1
    }
}

/** Collects the items of a prayer, and parts the passages that the source parts. */
internal class ItemList(size: Int = 64) {
    val items = ArrayList<Item>(size)
    val nav = ArrayList<Int>()

    /** A second line, if there is one, is what is small under the name ([Rendered.subs]). */
    fun header(text: String) { nav.add(items.size); items.add(Item(Item.HEADER, text.trim().split('\n').map { it.trim() })) }
    fun note(text: String) { items.add(Item(Item.NOTE, listOf(text))) }

    /** A segment of [type]: an item for each of its paragraphs. */
    fun add(type: Char, text: String) {
        val ps = Text.paragraphs(text)
        if (ps.isEmpty()) { items.add(Item(type, emptyList())); return }
        for ((i, p) in ps.withIndex()) items.add(Item(type, p, if (i > 0) Item.PARAGRAPH else Item.NO_GAP, i > 0))
    }

    fun rendered() = Rendered(items, nav)
}

/**
 * A prayer ready to show: its items, and for each section its first index in [items]: that of its
 * header, or for the beginning that has none ([Sections.withStart]) 0, and its name is [start].
 */
class Rendered(val items: List<Item>, val nav: List<Int>, val start: String? = null) {
    val sections: List<String> get() = nav.mapIndexed { k, i -> if (k == 0 && start != null) start else items[i].lines.firstOrNull() ?: "" }
    /** What is small under the name of each section: the chapter of a psalm that is called by its beginning. */
    val subs: List<String?> get() = nav.map { i -> items[i].takeIf { it.type == Item.HEADER }?.lines?.getOrNull(1) }
}

/** What JavaScript's \s matches (Android 4.4's regex has no (?U), and Java's \s is ASCII only). */
internal const val WS = "[\\s\\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF]"

internal object Text {
    /** A text's lines, trimmed, without the empty ones (renderTextBlock in the plugin). */
    fun lines(text: String): List<String> {
        if (text.indexOf('\n') < 0) { val t = text.trim(); return if (t.isEmpty()) emptyList() else listOf(t) }
        return text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
    }

    /**
     * The passages of a text: the corpus writes several in one segment (ברוך שאמר and הודו,
     * the psalms of שבת …) with an empty line between them.
     */
    fun paragraphs(text: String): List<List<String>> {
        if (text.indexOf('\n') < 0) return lines(text).let { if (it.isEmpty()) emptyList() else listOf(it) }
        val out = ArrayList<List<String>>()
        var p = ArrayList<String>()
        for (raw in text.split('\n')) {
            val l = raw.trim()
            if (l.isNotEmpty()) p.add(l) else if (p.isNotEmpty()) { out.add(p); p = ArrayList() }
        }
        if (p.isNotEmpty()) out.add(p)
        return out
    }

    private val TAG = Regex("<[^>]*>")
    private val MARKS = Regex("\\p{Mn}")
    private val PUNCT = Regex("[׳״'\"״,:.־׀׃׳״()\\[\\]]")
    private val SPACES = Regex(WS + "+")

    /** HTML tags, nikud, te'amim and Hebrew punctuation taken out: a key to compare texts by. */
    fun plain(s: String): String =
        s.replace(TAG, " ").replace(MARKS, "").replace(PUNCT, "").replace(SPACES, " ").trim()
}
