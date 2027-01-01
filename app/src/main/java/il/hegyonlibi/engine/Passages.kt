package il.hegyonlibi.engine

/**
 * Where one passage ends and the next begins, by one rule for every prayer. The corpus cuts its
 * texts as each of its sources did: a blessing of the עמידה is one segment or three, and in some
 * prayers of שבת and יום טוב every few words are a segment. Shown as they are, the same thing had
 * a space inside it in one place and none in another. Here
 *  - what goes on is one item: pieces of a sentence, and the parts of one blessing of the עמידה;
 *  - between passages there is always the same space ([Item.PARAGRAPH]), whatever their length;
 *  - verses, lines of a piyut and the short blessings of ברכות השחר follow each other with no space;
 *  - a heading is written once: the source has the same title again as an instruction under it.
 * No word, vowel or mark is changed, and an addition of the day keeps its own box.
 */
object Passages {
    /** [flow]: the parts of a blessing go on in the same line (the prayers of a weekday), and not each in a line of its own. */
    fun arrange(r: Rendered, flow: Boolean): Rendered {
        val sizes = r.items.filter { said(it.type) }.map { letters(it.lines) }.sorted()
        // a text that was cut where the lines of a narrow book ended
        val pieces = sizes.size >= 20 && sizes[sizes.size / 2] < 20
        val blocks = join(once(r.items), pieces)
        val gaps = gaps(blocks)
        val items = ArrayList<Item>(blocks.size)
        /** The item that each item of [r] went into. */
        val at = IntArray(r.items.size)
        var lines = ArrayList<String>()
        var letters = 0
        for ((i, b) in blocks.withIndex()) {
            val prev = blocks.getOrNull(i - 1)
            val goesOn = prev != null && gaps[i].gap == Item.NO_GAP && said(b.type) && prev.type == b.type && b.lines.isNotEmpty() &&
                prev.lines.isNotEmpty() && (pieces || b.accents == prev.accents)
            if (goesOn && letters + b.letters <= LONGEST) {
                if (gaps[i].inside && flow) lines[lines.size - 1] = lines.last() + " " + b.lines[0] else lines.add(b.lines[0])
                lines.addAll(b.lines.subList(1, b.lines.size))
                letters += b.letters
            } else {
                lines = ArrayList(b.lines)
                letters = b.letters
                // [Item.cont]: the same passage goes on, and was cut only because it is long
                items.add(Item(b.type, lines, gaps[i].gap, goesOn))
            }
            for (k in b.from until (blocks.getOrNull(i + 1)?.from ?: r.items.size)) at[k] = items.size - 1
        }
        return Rendered(items, r.nav.map { at[it] }, r.start)
    }

    /** Does the line of [s] that begins at [at] begin with a number in letters ("ח. אני מאמין")? */
    fun numbered(s: CharSequence, at: Int): Boolean {
        var i = at
        while (i < s.length && i < at + 4 && (s[i] in 'א'..'ת' || s[i] == '"' || s[i] == '\'')) i++
        return i in at + 1..at + 3 && i + 1 < s.length && (s[i] == '.' || s[i] == ')') && s[i + 1] == ' '
    }

    private class Block(val type: Char, val lines: MutableList<String>, val from: Int, val apart: Boolean) {
        var letters = 0
        /** Verses with te'amim have a font of their own. */
        var accents = false
        val last: String get() = lines.lastOrNull() ?: ""
    }

    private class Gap(val gap: Int, /** Within a blessing of the עמידה. */ val inside: Boolean = false)

    private fun said(t: Char) = t == Item.PRAYER || t == Item.SPECIAL
    private fun letters(l: List<String>) = l.sumOf { s -> s.count { it in 'א'..'ת' } }

    // ---------- one title, not two ----------

    /** Without the titles that stand again, small, right under the heading (an empty item stays in their place). */
    private fun once(items: List<Item>): List<Item> {
        var out: ArrayList<Item>? = null
        var head: Item? = null
        for ((i, x) in items.withIndex()) {
            if (x.type == Item.HEADER) { head = x; continue }
            val h = head ?: continue
            if (x.lines.isEmpty()) continue
            head = null
            if (x.type == Item.NOTE) continue
            if (x.type != Item.INSTRUCTION && !(said(x.type) && x.lines[0].length < 60)) continue
            val line = key(x.lines[0])
            val same = line == key(h.lines.firstOrNull() ?: "") || (x.type == Item.INSTRUCTION && key(h.lines.firstOrNull() ?: "") to line in SAME)
            // words of the prayer itself ("ברוך הבא") are not a title: only what is in bold, or alone and without its vowels
            if (!same || (said(x.type) && x.lines[0].any { it in '\u05B0'..'\u05BC' } && !titled(x.lines[0]))) continue
            (out ?: ArrayList(items).also { out = it })[i] = x.with(x.lines.drop(1))
            if (x.lines.size == 1) head = h
        }
        return out ?: items
    }

    private fun titled(l: String) = l.startsWith("<b>") && l.endsWith("</b>")

    /** A heading, and the other words by which the source calls the same thing under it. */
    private val SAME: Set<Pair<String, String>> by lazy {
        listOf("עמידה" to "תפילת העמידה", "עמידה" to "תפילת עמידה", "מוסף" to "תפילת העמידה", "איזהו מקומן" to "פרק איזהו מקומן",
            "קדושה" to "קדושה בחזרת הש\"ץ", "קדושה" to "לחזרת הש\"ץ", "ברכת כהנים" to "ברכת כהנים לחזרת הש\"ץ", "הבדלה" to "סדר הבדלה",
            "המפיל" to "ברכת המפיל", "ברכת המזון לברית מילה" to "ברכת המזון לסעודת ברית מילה", "ברכת המזון" to "ברכת המזון לסעודת ברית מילה",
            "זימון לסעודת חתן וכלה בסעודת המשתה" to "זימון לסעודת נישואין בשבעת ימי המשתה",
            "י\"ג עיקרים" to "שלשה עשר עקרים", "סדר הקטורת" to "קטרת הסמים", "רבי ישמעאל אומר" to "ברייתא דרבי ישמעאל",
            "עטיפה בטלית" to "סדר לבישת טלית גדול", "קריאת שמע וברכותיה" to "ברכות קריאת שמע",
            "פתיחת אליהו" to "פתיחת אליהו הנביא זכור לטוב", "וידוי לעיו\"כ" to "סדר וידוי לערב יום הכיפורים").map { (a, b) -> key(a) to key(b) }.toSet()
    }

    // ---------- pieces of one sentence ----------

    private fun join(items: List<Item>, pieces: Boolean): List<Block> {
        val out = ArrayList<Block>(items.size)
        for ((i, x) in items.withIndex()) {
            // a segment with no words would be an empty line
            if (x.lines.isEmpty() && x.type != Item.HEADER) continue
            val p = out.lastOrNull()
            val n = letters(x.lines)
            val te = said(x.type) && x.lines.any { Teamim.has(it) }
            if (p != null && p.type == x.type && !x.cont && x.lines.isNotEmpty() && p.lines.isNotEmpty() && goesOn(p, x, pieces) &&
                (te == p.accents || pieces)) {
                p.lines[p.lines.size - 1] = p.last + " " + x.lines[0]
                p.lines.addAll(x.lines.subList(1, x.lines.size))
                p.letters += n
                p.accents = p.accents || te
            } else out.add(Block(x.type, ArrayList(x.lines), i, x.cont).apply { letters = n; accents = te })
        }
        return out
    }

    private fun goesOn(p: Block, x: Item, pieces: Boolean): Boolean {
        if (x.type == Item.HEADER || x.type == Item.NOTE || (x.type == Item.INSTRUCTION && !pieces)) return false
        val next = x.lines[0]
        if (ends(p.last) || p.last.endsWith(">") || next.startsWith("<")) return false
        if (pieces) return true
        // "… ולשלום ביום" | "ראש החדש הזה", but not the words of another day: "בחוה״מ פסח: …"
        val end = Text.plain(p.last.takeLast(24))
        return (p.last.endsWith(",") || end.endsWith(" ביום") || end.endsWith(" את יום")) && next.take(30).indexOf(':') < 0
    }

    private fun ends(s: String): Boolean {
        for (i in s.length - 1 downTo 0) {
            val c = s[i]
            if (c == '>') { val a = s.lastIndexOf('<', i); return if (a > 0) ends(s.substring(0, a)) else false }
            if (c == ')' || c == ']' || c == '"' || c == '”' || c.isWhitespace()) continue
            return c == '.' || c == ':' || c == '׃' || c == '!' || c == '?'
        }
        return false
    }

    // ---------- the space before each ----------

    private fun gaps(b: List<Block>): Array<Gap> {
        val none = Gap(Item.NO_GAP)
        val apart = Gap(Item.PARAGRAPH)
        val inside = Gap(Item.NO_GAP, true)
        val out = Array(b.size) { none }
        // the עמידה, from "אדני שפתי תפתח" to the end of its last blessing
        val amidah = BooleanArray(b.size)
        var on = false
        for (k in b.indices) {
            if (b[k].type == Item.HEADER) continue
            if (b[k].letters in 20..80 && b[k].lines.any { key(it).contains(BEGINS) }) {
                on = true
                if (k > 0 && said(b[k].type) && said(b[k - 1].type)) out[k] = apart
                continue
            }
            amidah[k] = on
            if (on && b[k].lines.any { l -> key(l).let { t -> LAST.any { t.contains(it) } } }) on = false
        }
        var i = 0
        while (i < b.size) {
            if (!said(b[i].type)) { i++; continue }
            // what is said with no heading or instruction in the middle
            var end = i
            while (end < b.size && said(b[end].type)) end++
            val sizes = (i until end).filter { !amidah[it] }.map { b[it].letters }.sorted()
            val verses = sizes.size >= 3 && sizes[sizes.size / 2] < SHORT
            for (k in i + 1 until end) {
                if (out[k] === apart || b[k].lines.isEmpty()) continue
                val line = b[k].lines[0]
                val first = key(b[k].lines.take(2).joinToString(" ") { it.take(160) })
                out[k] = when {
                    morning(b[k - 1].last) && morning(line) -> none
                    b[k].apart -> apart
                    amidah[k] -> if (OPENINGS.any { first.startsWith(it) }) apart else inside
                    CONTINUES.any { first.startsWith(it) } -> none
                    // where the source marks the first word of every passage
                    line.startsWith("<b>") && line.indexOf("</b>") in 0 until line.length - 6 && !b[k - 1].last.endsWith("</b>") -> apart
                    amidah[k - 1] && ends(b[k - 1].last) -> apart
                    !ends(b[k - 1].last) || verses || shorts(b, i, end, k) -> none
                    else -> apart
                }
            }
            // a name written over its passage ("גבורות") goes with it, and the space is before it
            for (k in i + 1 until end) if (out[k] === apart && title(b[k - 1])) { out[k] = none; if (k - 1 > i) out[k - 1] = apart }
            i = end
        }
        return out
    }

    /** The letters alone: a maqaf is a space in one source and nothing in another. */
    private fun key(s: String): String {
        val b = StringBuilder(s.length)
        var tag = false
        // (no regular expressions here: a phone of 2014 does this for thousands of lines)
        for (c in s) when {
            tag -> tag = c != '>'
            c in 'א'..'ת' -> b.append(c)
            c == '<' -> tag = true
            c.isLetterOrDigit() -> b.append(c)
        }
        return b.toString()
    }

    /** One of the short blessings of ברכות השחר. */
    private fun morning(line: String): Boolean {
        val k = key(line.take(200))
        return k.startsWith(BLESSING) && k.length < 2 * SHORT && MORNING.any { k.contains(it) }
    }

    private fun title(b: Block) = b.letters in 1..24 && b.lines.size == 1 && b.last.startsWith("<b>") && b.last.indexOf("</b>") == b.last.length - 4 && !ends(b.last)

    /** Is [k] between two of three or more short lines in a row ("אנא בכח")? */
    private fun shorts(b: List<Block>, from: Int, to: Int, k: Int): Boolean {
        if (b[k].letters >= SHORT || b[k - 1].letters >= SHORT) return false
        var a = k - 1
        while (a > from && b[a - 1].letters < SHORT) a--
        var z = k
        while (z < to - 1 && b[z + 1].letters < SHORT) z++
        return z - a + 1 >= 3
    }

    /** Letters of a line: a verse, a line of a piyut. */
    private const val SHORT = 60
    /** Letters in one item: a very long one is slow to show on a small phone. */
    private const val LONGEST = 1200

    /** אשרי is one psalm, though the corpus has it in three. */
    private val CONTINUES = listOf("חנון ורחום יהוה ארך אפים וגדל חסד", "פותח את ידך ומשביע לכל חי רצון צדיק",
        // יעלה ויבוא, after the name of the day
        "זכרנו יהוה אלהינו בו לטובה").map { key(it) }

    private val BLESSING = key("ברוך אתה")
    private val MORNING = listOf("לשכוי בינה", "שלא עשני גוי", "שלא עשני עבד", "שלא עשני אשה", "שלא עשני שפחה", "שעשני כרצונו", "פוקח עורים", "פוקח עוורים",
        "מלביש ערמים", "מלביש ערומים", "מתיר אסורים", "זוקף כפופים", "רוקע הארץ על המים", "המכין מצעדי גבר", "שעשה לי כל צרכי",
        "אוזר ישראל בגבורה", "עוטר ישראל בתפארה", "הנותן ליעף כח", "המעביר שנה").map { key(it) }

    /** How the blessings of the עמידה begin, in the three nusachim, on a weekday, שבת and יום טוב. */
    private val OPENINGS = listOf(
        "ברוך אתה יהוה אלהינו ואלהי אבותינו", "ברוך אתה ה אלהינו ואלהי אבותינו", "אתה גבור", "אתה קדוש", "לדור ודור",
        "נקדש", "נקדיש", "נעריצך", "כתר יתנו", "אתה חונן", "השיבנו אבינו", "סלח לנו אבינו", "ראה נא", "ראה בענינו", "רפאנו",
        "ברך עלינו", "ברכנו יהוה אלהינו בכל", "תקע בשופר", "השיבה שופטינו", "ולמלשינים", "למלשינים", "למינים", "ולמינים",
        "על הצדיקים", "ולירושלים", "תשכון בתוך", "תשכן בתוך", "את צמח", "שמע קולנו", "אב הרחמן שמע קולנו", "רצה יהוה אלהינו", "רצה ה אלהינו",
        "מודים אנחנו", "מודים דרבנן", "שים שלום", "שלום רב",
        // the middle blessings of שבת, יום טוב and מוסף have passages of their own
        "אתה קדשת", "אתה אחד", "אתה בחרתנו", "אתה יצרת", "אתה הוא יהוה אלהינו", "ישמח משה", "ושמרו", "ולא נתתו", "ישמחו במלכותך", "תכנת שבת", "למשה צוית",
        "ויכלו", "ותתן לנו", "ותודיענו", "והשיאנו", "ומפני חטאינו", "מפני חטאינו", "מלך רחמן", "אלהינו ואלהי אבותינו רצה", "אלהינו ואלהי אבותינו מלך",
        "אלהינו ואלהי אבותינו חדש", "אלהינו ואלהי אבותינו ברכנו", "אלהינו ואלהי אבותינו מפני", "אלהינו ואלהי אבותינו מלוך", "יהי רצון מלפניך יהוה אלהינו", "יהי רצון מלפניך ה אלהינו",
        "וביום השבת", "ביום השבת", "ובראשי חדשיכם", "ובחדש", "וביום",
        // תימן: the Name is written with two letters, and one blessing begins otherwise
        "ברוך אתה יי אלהינו ואלהי אבותינו", "רצה יי אלהינו", "למשמדים").map { key(it) }
    /** The end of the last blessing. */
    private val LAST = listOf("המברך את עמו ישראל בשלום", "ברוך אתה יהוה עושה השלום", "ברוך אתה יהוה עשה השלום", "ברוך אתה ה עושה השלום").map { key(it) }
    private val BEGINS = key("שפתי תפתח ופי יגיד")
}
