package il.hegyonlibi.engine

/**
 * Te'amim in the verses of the prayers. The corpus writes most verses without them; the build
 * (tools/data/teamim) finds every verse that is whole in a prayer and notes where it is, and
 * verses.txt holds the verses themselves, from "מקרא על פי המסורה".
 */
object Teamim {
    /** No te'amim at all, not even where the corpus has them. */
    const val NONE = "none"
    /** The corpus as it is. */
    const val SOURCE = "source"
    /** Where the prayer books have them: קריאת שמע, תיקון חצות, the readings; more in עדות המזרח. */
    const val USUAL = "usual"
    /** In every verse, פסוקי דזמרה too. */
    const val ALL = "all"

    val CHOICES = listOf(USUAL to "במקומות המקובלים", ALL to "בכל הפסוקים, גם בפסוקי דזמרה", NONE to "בלי טעמים")

    /** Is there a ta'am in the text? (Most fonts have none, see Fonts.teamim.) */
    fun has(s: CharSequence): Boolean {
        for (i in 0 until s.length) if (s[i] in '\u0591'..'\u05AE') return true
        return false
    }

    /** The text without te'amim: also without the paseq, which only they need. */
    fun strip(s: String): String {
        if (!has(s) && s.indexOf('\u05C0') < 0) return s
        val b = StringBuilder(s.length)
        for (c in s) {
            if (c in '\u0591'..'\u05AE') continue
            if (c == '\u05C0') { while (b.isNotEmpty() && b[b.length - 1] == ' ') b.setLength(b.length - 1); continue }
            b.append(c)
        }
        return b.toString()
    }

    internal fun show(s: Seg, mode: String, lib: Library): String = when (mode) {
        SOURCE -> s.text
        NONE -> strip(s.text)
        else -> if (s.verses == null) s.text else patch(s.text, s.verses, mode == ALL, lib.verses)
    }

    /**
     * [marks]: "<from>,<to>,<verse>[,<from in the verse>,<to in the verse>]", separated by ";",
     * in order; "*" before those shown in the usual mode too.
     */
    internal fun patch(text: String, marks: String, all: Boolean, verses: List<String>): String {
        val b = StringBuilder(text.length * 5 / 4)
        var at = 0
        for (m in marks.split(';')) {
            val usual = m.startsWith("*")
            if (!usual && !all) continue
            val n = m.substring(if (usual) 1 else 0).split(',')
            val from = n[0].toInt()
            val v = verses.getOrNull(n[2].toInt()) ?: continue
            b.append(text, at, from)
            if (n.size > 4) b.append(v, n[3].toInt(), n[4].toInt()) else b.append(v)
            at = n[1].toInt()
        }
        return b.append(text, at, text.length).toString()
    }
}
