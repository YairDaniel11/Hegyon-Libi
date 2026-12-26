package il.hegyonlibi.engine

/**
 * How the Name is written: as in the source (יהוה), as two yods (יְיָ, the default),
 * as ידוד, or as ה׳. A port of the Siduron plugin's applyDivineName: the vowels of the source
 * carry over letter by letter, a match inside a longer word is left alone, and an abbreviated
 * ה׳ / ה' is converted only where it is plainly the Name (not a number, a letter or a date).
 */
object DivineName {
    const val YY = "yy"
    const val YEDOVID = "yedovid"
    const val HASHEM = "hashem"
    const val SOURCE = "source"

    val CHOICES = listOf(YY to "יְיָ", YEDOVID to "יְדֹוָד", HASHEM to "ה׳", SOURCE to "יהוה")

    private val TETRA = Regex("י\\p{Mn}*ה\\p{Mn}*ו\\p{Mn}*ה\\p{Mn}*")
    private val GROUP = Regex("[א-ת]\\p{Mn}*")
    private val ABBR = Regex("(^|[^א-ת֑-ׇ])([ובלכמש]{0,2})ה([׳'])(?![א-ת])")
    private val TAG = Regex("<[^>]*>")
    private val MARKS_RANGE = Regex("[֑-ׇ]")
    private val COUNT_NOUN_AFTER = Regex("^\\s*(?:בדים|בדי|פעמים|ימים|ימי|שנים|שעות|דקות|ספרים|חומשי|מינים|ברכות|פסוקים|קולות|הקפות|תעניות|עינויים|אצבעות|עולמות|דברים|אותיות|תיבות|גבורות|סעיפים|פרקים|מזמורים|הושענות|ערבות)(?![א-ת])")
    private val HEB_MONTH_AFTER = Regex("^\\s*ב(?:ניסן|אייר|איר|סיון|סיוון|תמוז|אב|אלול|תשרי|חשון|חשוון|מרחשון|כסלו|טבת|שבט|אדר)(?![א-ת])")
    private val LETTER_LIST = Regex("[א-ת][׳']\\s*$")
    private val OPEN_PAREN = Regex("\\($")
    private val CLOSE_PAREN = Regex("^\\s*\\)")
    private val CITATION = Regex("([א-ת֑-ׇ]+)\\s+([א-ת֑-ׇ]{1,4})\\s*[,:]\\s*$")
    private val DIGIT_CITATION = Regex("\\d\\s*[,:]\\s*$")
    private val LAST_WORD = Regex("([א-ת֑-ׇ]+)\\s*$")
    private val PREFIX = Regex("^[ובלכמש]")
    private val NOT_NAME_BEFORE = setOf("פרק", "יום", "אות", "סימן", "סעיף", "שער", "חלק", "פסוק", "מזמור", "דף", "עמוד",
        "מספר", "כרך", "הלכה", "אותיות", "ליל", "לילות", "תהלים", "תהילים", "בראשית", "שמות", "ויקרא", "במדבר", "דברים",
        "יהושע", "שופטים", "שמואל", "מלכים", "ישעיה", "ישעיהו", "ירמיה", "ירמיהו", "יחזקאל", "יואל", "עמוס", "עובדיה",
        "יונה", "מיכה", "נחום", "חבקוק", "צפניה", "זכריה", "מלאכי", "משלי", "איוב", "איכה", "קהלת", "אסתר", "דניאל", "נחמיה")
    private val NUMERAL = mapOf('א' to 1, 'ב' to 2, 'ג' to 3, 'ד' to 4, 'ה' to 5, 'ו' to 6, 'ז' to 7, 'ח' to 8, 'ט' to 9,
        'י' to 10, 'כ' to 20, 'ל' to 30, 'מ' to 40, 'נ' to 50, 'ס' to 60, 'ע' to 70, 'פ' to 80, 'צ' to 90, 'ק' to 100,
        'ר' to 200, 'ש' to 300, 'ת' to 400)

    private fun isMark(c: Char) = Character.getType(c) == Character.NON_SPACING_MARK.toInt()
    private fun isLetter(c: Char) = c in 'א'..'ת'

    /** A match buried in a longer word (3 letters or more before it) is not the Name. */
    private fun threeLettersBefore(text: String, start: Int): Boolean {
        var n = 0
        var i = start - 1
        while (i >= 0) {
            val ch = text[i]
            if (isMark(ch)) { i--; continue }
            if (isLetter(ch)) { if (++n >= 3) return true; i--; continue }
            break
        }
        return false
    }

    private fun renderName(m: String, mode: String): String {
        val g = GROUP.findAll(m).map { it.value }.toList()
        if (g.size < 4) return "ה׳"
        return when (mode) {
            YEDOVID -> g[0] + "ד" + g[1].substring(1) + g[2] + "ד" + g[3].substring(1)
            YY -> g[0] + "י" + g[2].substring(1)
            else -> "ה׳"
        }
    }

    private fun abbrName(mode: String, pointed: Boolean) = when (mode) {
        YY -> if (pointed) "יְיָ" else "יי"
        YEDOVID -> if (pointed) "יְדֹוָד" else "ידוד"
        else -> "ה׳"
    }

    private fun isNumeralWord(w: String): Boolean {
        if (w.isEmpty() || w.length > 4) return false
        var prev = Int.MAX_VALUE
        for (c in w) { val v = NUMERAL[c] ?: return false; if (v > prev) return false; prev = v }
        return true
    }

    private fun isNotNameWord(w: String) = w in NOT_NAME_BEFORE || w.replaceFirst(PREFIX, "") in NOT_NAME_BEFORE

    private fun abbrIsNumeral(str: String, offset: Int): Boolean {
        val before = str.substring(maxOf(0, offset - 40), offset).replace(TAG, " ")
        val after = str.substring(minOf(str.length, offset + 2), minOf(str.length, offset + 60)).replace(TAG, " ").replace(MARKS_RANGE, "")
        if (LETTER_LIST.containsMatchIn(before)) return true
        if (OPEN_PAREN.containsMatchIn(before) && CLOSE_PAREN.containsMatchIn(after)) return true
        if (HEB_MONTH_AFTER.containsMatchIn(after)) return true
        if (COUNT_NOUN_AFTER.containsMatchIn(after)) return true
        CITATION.find(before)?.let { cm ->
            val book = cm.groupValues[1].replace(MARKS_RANGE, ""); val num = cm.groupValues[2].replace(MARKS_RANGE, "")
            if (isNotNameWord(book) && isNumeralWord(num)) return true
        }
        if (DIGIT_CITATION.containsMatchIn(before)) return true
        val m = LAST_WORD.find(before) ?: return false
        return isNotNameWord(m.groupValues[1].replace(MARKS_RANGE, ""))
    }

    /** Has [text] the Name itself, not only ה'? */
    fun isWritten(text: String) = TETRA.containsMatchIn(text)

    fun apply(text: String, mode: String): String {
        if (mode == SOURCE || text.isEmpty()) return text
        val s1 = TETRA.replace(text) { m -> if (threeLettersBefore(text, m.range.first)) m.value else renderName(m.value, mode) }
        return ABBR.replace(s1) { m ->
            val pre = m.groupValues[1]; val prefix = m.groupValues[2]
            val at = m.range.first + pre.length
            if (abbrIsNumeral(s1, at + prefix.length)) m.value
            else {
                val ctx = s1.substring(maxOf(0, m.range.first - 14), minOf(s1.length, m.range.last + 1 + 14)).replace(TAG, "")
                pre + prefix + abbrName(mode, ctx.any(::isMark))
            }
        }
    }
}
