package il.hegyonlibi.engine

/**
 * The prayer for the sick inside רפאנו (segments tagged "doctor") and the prayer תפילה לחולה.
 * The words and their place are those of the corpus, in every nusach; it leaves a mark ":=:="
 * where the names are said, and gives the word "לחולה" in its four forms. Here the names the user
 * typed go in the place of the mark, and the form that fits them is kept. Nothing else changes.
 */
object Sick {
    const val TAG = "doctor"
    /** In place of the names when there are none, as the siddurim print it. */
    private const val NOBODY = "(פלוני/פלונית בן/בת פלונית)"

    private val MARK = Regex("^[:=]+$")
    private val FORMS = Regex("(\\S+) \\(לנקבה: ([^,]+), לרבים: ([^,]+), לרבות: ([^)]+)\\):")
    private val SPACES = Regex("\\s+")

    /** The names, one in a line. */
    fun names(typed: String): List<String> = typed.split('\n').map { it.replace(SPACES, " ").trim().trimEnd(',', '.') }.filter { it.isNotEmpty() }

    /** 1 one man, 2 one woman, 3 many, 4 many women, 0 when the names do not tell ("בן" or "בת"). */
    internal fun form(names: List<String>): Int {
        val kinds = names.map { n -> n.split(' ').let { w -> if ("בת" in w) 'f' else if ("בן" in w || "בר" in w) 'm' else '?' } }
        return when {
            names.size == 1 -> when (kinds[0]) { 'm' -> 1; 'f' -> 2; else -> 0 }
            kinds.all { it == 'f' } -> 4
            'm' in kinds -> 3
            else -> 0
        }
    }

    /** [text] with [names] in it. */
    fun fill(text: String, names: List<String>): String {
        val lines = text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        val at = lines.indexOfFirst { MARK.matches(it) }
        if (at < 0) return text
        val said = if (names.isEmpty()) NOBODY else names.joinToString(", ") { esc(it) }
        val f = if (names.isEmpty()) 0 else form(names)
        val before = lines.subList(0, at).joinToString(" ")
        val head = if (f == 0) before else FORMS.replace(before) { it.groupValues[f] }
        return (listOf(head, said) + lines.subList(at + 1, lines.size)).joinToString(" ")
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}
