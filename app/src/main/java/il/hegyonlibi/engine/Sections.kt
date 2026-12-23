package il.hegyonlibi.engine

/** The sections of a prayer, and moving between them. [first]: the item at the top of the screen. */
object Sections {
    /** What comes before the first heading (ערבית of a weekday has some), as a section of its own. */
    const val START = "תחילת התפילה"

    fun withStart(r: Rendered): Rendered {
        val head = r.nav.firstOrNull() ?: return r
        if (r.start != null || head == 0 || r.items.subList(0, head).none { it.lines.isNotEmpty() }) return r
        return Rendered(r.items, listOf(0) + r.nav, START)
    }

    /** The place of the section [name] in [labels], the one after [nth] others of that name (or the first of them), or -1. */
    fun find(labels: List<String>, name: String, nth: Int): Int {
        fun key(s: String) = Text.plain(s).replace(" ", "")
        val want = key(name)
        val all = labels.indices.filter { key(labels[it]) == want }
        return all.getOrNull(nth) ?: all.firstOrNull() ?: -1
    }

    /** The section that item [first] is in, or -1. */
    fun current(nav: List<Int>, first: Int): Int = nav.indexOfLast { it <= first }

    /** The item where the next section begins, or null in the last one. */
    fun next(nav: List<Int>, first: Int): Int? = nav.firstOrNull { it > first }

    /** Where to go back: the beginning of this section, or if it is there already ([atTop]) the one before it. */
    fun back(nav: List<Int>, first: Int, atTop: Boolean): Int? {
        val cur = current(nav, first)
        return nav.getOrNull(if (cur >= 0 && nav[cur] == first && atTop) cur - 1 else cur) ?: nav.firstOrNull()
    }
}

/**
 * A number typed on the keys to choose one of [count] rows. A digit that can only mean one row
 * chooses it at once; one that may be the beginning of a longer number waits for the next digit.
 */
class DigitPick(private val count: Int) {
    /** The row typed until now, from 1; 0 = none. */
    var typed = 0
        private set

    /** True: [typed] is chosen. False: it waits (or, with [typed] 0, the digit means nothing). */
    fun press(digit: Int): Boolean {
        val n = typed * 10 + digit
        typed = if (n in 1..count) n else if (digit in 1..count) digit else 0
        return typed > 0 && typed * 10 > count
    }

    fun clear() { typed = 0 }
}
