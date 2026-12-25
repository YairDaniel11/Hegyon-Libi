package il.hegyonlibi.engine

/**
 * ספירת העומר inside ערבית: the corpus leaves a line of colons where the count of the day is said,
 * and another in רבונו של עולם for the day's ספירה. Both are taken, word for word, from the page of
 * ספירת העומר of that day in the same nusach.
 */
object Omer {
    private val MARK = Regex(":{3,}")
    private fun pointed(s: String) = s.map { "$it\\p{Mn}*" }.joinToString("")
    private val COUNT = Regex("^" + pointed("היום") + "\\s")
    private val SEFIRA = Regex(pointed("שפגמתי") + "\\s+" + pointed("בספירה") + "[\\s:]+([^:.,]+?)[\\s:.,]+" + pointed("ואטהר"))
    private val TAG = Regex("<[^>]*>")

    /** "היום … בעומר", as in the page of the day. */
    fun count(page: List<Seg>): String? = page.map { TAG.replace(it.text, "").trim() }.firstOrNull { COUNT.containsMatchIn(it) }

    /** The same without vowels, for a reminder. In the בלדי it is in Aramaic. */
    fun plainCount(page: List<Seg>): String? =
        page.map { TAG.replace(it.text, "").replace(VOWELS, "").replace(SPACE, " ").trim() }.firstOrNull { it.startsWith("היום ") || it.startsWith("האידנא ") }
    private val VOWELS = Regex("[\u0591-\u05BD\u05BF-\u05C7]")
    private val SPACE = Regex("\\s+")

    /** The day's ספירה, as in the page of the day. */
    fun sefira(page: List<Seg>): String? =
        page.firstNotNullOfOrNull { SEFIRA.find(TAG.replace(it.text, "")) }?.groupValues?.get(1)?.trim()

    /** The [lines] of a passage of ערבית, with the words of [page] in the place of the marks. */
    fun fill(lines: List<String>, page: List<Seg>): List<String> {
        val at = lines.indexOfFirst { MARK.matches(it) }
        if (at < 0) return lines
        // in the middle of a sentence: one line again, as the page has it
        if (at > 0 && AFTER_SEFIRA.containsMatchIn(lines[at - 1])) {
            val word = sefira(page) ?: return lines
            return lines.subList(0, at - 1) + (listOf(lines[at - 1], word) + lines.subList(at + 1, lines.size).take(1)).joinToString(" ") +
                lines.drop(at + 2)
        }
        val words = count(page) ?: return lines
        return lines.mapIndexed { i, l -> if (i == at) words else l }
    }

    private val AFTER_SEFIRA = Regex(pointed("בספירה") + "$")
}
