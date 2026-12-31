package il.hegyonlibi.prayer

import il.hegyonlibi.Siddur

/**
 * A request from another app (the "עוזר אישי" voice assistant) to open a prayer, or a section
 * of one: "פתח לי את תפילת ערבית", "עלינו לשבח", "שיר של יום", "אשרי של מנחה".
 *
 * The assistant sends il.ozerishi.action.OPEN_ITEM with extra "id" = "prayer=maariv",
 * "section=עלינו לשבח" or "prayer=mincha&section=אשרי", and "text" = what the user said.
 * Names arrive as the user said them (no nikud), so they are matched loosely here.
 */
data class OpenRequest(val prayer: String?, val section: String?) {

    companion object {
        /** Parses the "id" extra; a bare name without "=" is taken as a section or prayer name. */
        fun parse(id: String?, text: String? = null): OpenRequest? {
            var prayer: String? = null
            var section: String? = null
            val s = id?.trim().orEmpty()
            if (s.isNotEmpty()) {
                if ('=' !in s) section = s
                else s.split('&').forEach { part ->
                    val k = part.substringBefore('=').trim().lowercase()
                    val v = part.substringAfter('=', "").trim()
                    if (v.isEmpty()) return@forEach
                    when (k) {
                        "prayer", "service", "p" -> prayer = v
                        "section", "s", "name" -> section = v
                    }
                }
            }
            if (prayer == null && section == null && !text.isNullOrBlank()) section = stripRequest(text)
            if (prayer == null && section.isNullOrBlank()) return null
            return OpenRequest(prayer?.let { serviceId(it) ?: it }, section?.takeIf { it.isNotBlank() })
        }

        /** "maariv", "arvit", "ערבית" → "maariv"; "current" → "current". */
        fun serviceId(p: String): String? {
            val n = norm(p).removePrefix("תפילת ").removePrefix("svc:")
            return when (n) {
                "current", "now", "עכשיו", "הנוכחית" -> "current"
                "shacharit", "shaharit", "שחרית" -> Siddur.SHACHARIT
                "mincha", "minha", "מנחה" -> Siddur.MINCHA
                "maariv", "arvit", "arvith", "ערבית", "מעריב" -> Siddur.MAARIV
                "omer", "ספירת העומר" -> "omer"
                "slichot", "סליחות" -> "slichot"
                else -> null
            }
        }

        /** Drops a leading "פתח לי את" and the like from free text. */
        fun stripRequest(text: String): String = norm(text)
            .replaceFirst(Regex("^(תפתחי|תפתח|פתחי|פתח|תראה לי|הראה לי|תציג|הצג|תן לי|אני רוצה להתפלל|בוא נתפלל)\\s+"), "")
            .replaceFirst(Regex("^(לי\\s+)?(את\\s+)?(הקטע\\s+|קטע\\s+)?"), "")
            .replace(Regex("\\s+(בהגיון ליבי|בהגיון לבי|באמרי פי|בסידור)$"), "")
            .trim()

        // ---------- matching ----------

        private val NIKUD = Regex("[\\u0591-\\u05C7]")
        private val QUOTES = Regex("[\"'׳״`“”„]")

        /** Without nikud, quotes and dashes; single spaces. */
        fun norm(s: String): String = s.replace(NIKUD, "").replace(QUOTES, "").replace(Regex("[-־–—,.:;!?()]"), " ")
            .replace(Regex("\\s+"), " ").trim()

        /** Also final letters as regular ones, for comparing. */
        fun key(s: String): String = norm(s).replace('ך', 'כ').replace('ם', 'מ').replace('ן', 'נ').replace('ף', 'פ').replace('ץ', 'צ')
            .replace("יי", "י").replace("וו", "ו")

        /** Other names people use for a heading or a prayer, by its key. */
        private val ALIASES: Map<String, List<String>> = listOf(
            "עלינו לשבח" to listOf("עלינו"),
            "עמידה" to listOf("שמונה עשרה", "תפילת העמידה", "תפילת שמונה עשרה", "תפילת עמידה", "שמונה עשר", "18"),
            "תחנון" to listOf("נפילת אפיים", "נפילת אפים", "וידוי"),
            "סדר הקרבנות" to listOf("קרבנות", "קורבנות", "סדר הקורבנות"),
            "פרשת העקדה" to listOf("עקדה", "העקדה", "עקידה", "פרשת העקידה"),
            "סדר הקטורת" to listOf("פטום הקטורת", "פיטום הקטורת", "קטורת"),
            "שיר למעלות" to listOf("שיר המעלות"),
            "קריאת שמע" to listOf("שמע", "שמע ישראל", "קריאת שמע וברכותיה"),
            "חזרת השץ" to listOf("חזרת הש״ץ", "חזרה"),
            "ברכה מעין שלוש" to listOf("מעין שלוש", "על המחיה"),
            "קריאת שמע שעל המיטה" to listOf("קריאת שמע על המיטה", "קריאת שמע על המטה", "שמע שעל המיטה"),
            "תהילים יומי" to listOf("תהילים", "תהלים", "תהלים יומי", "פרק תהילים"),
            "ספר תהילים" to listOf("ספר תהלים"),
            "ברכת המזון" to listOf("ברהמז", "בירכת המזון"),
            "שיר של יום" to listOf("השיר של יום", "שיר של היום", "שיר היום"),
            "יג עיקרים" to listOf("שלושה עשר עיקרים", "אני מאמין"),
            "סליחות" to listOf("סדר סליחות"),
            "הדלקת נרות חנוכה" to listOf("הדלקת נרות", "נרות חנוכה", "הדלקת נר חנוכה"),
            "מגילת אסתר" to listOf("מגילה", "המגילה", "קריאת המגילה"),
            "תפילת הדרך" to listOf("תפלת הדרך"),
            "ספירת העומר" to listOf("ספירה", "עומר"),
        ).associate { (k, v) -> key(k) to v.map { key(it) } }

        /** The names to look for: what was said, and what it stands for. */
        fun wants(said: String): List<String> {
            val k = key(said)
            val out = linkedSetOf(k)
            k.removePrefix("תפילת ").let { if (it != k && it.isNotEmpty()) out += it }
            for ((canon, alts) in ALIASES) if (k == canon || k in alts) { out += canon; out += alts }
            // "הקדושה", "העמידה": without the definite article too
            out.toList().forEach { w -> if (w.startsWith("ה") && w.length > 3) out += w.substring(1) }
            return out.filter { it.isNotEmpty() }
        }

        /** Index of the heading that best matches [said] in [labels], or -1. */
        fun matchLabel(said: String, labels: List<String>): Int {
            val ws = wants(said)
            val ls = labels.map { key(it) }
            // exact, then the heading starts with it ("קריאת שמע" → "קריאת שמע וברכותיה"),
            // then the request starts with the heading, then a whole-word part of it
            ws.forEach { w -> ls.indexOf(w).let { if (it >= 0) return it } }
            ws.forEach { w -> ls.indexOfFirst { it.startsWith("$w ") }.let { if (it >= 0) return it } }
            ws.forEach { w -> ls.indexOfFirst { it.length >= 3 && w.startsWith("$it ") }.let { if (it >= 0) return it } }
            ws.forEach { w -> if (w.length >= 4) ls.indexOfFirst { " $it ".contains(" $w ") }.let { if (it >= 0) return it } }
            return -1
        }

        /** The item where [said] begins: under a heading of its name, else the first passage that begins with these words; or -1. */
        fun place(said: String, r: il.hegyonlibi.engine.Rendered): Int {
            val i = matchLabel(said, r.sections)
            if (i >= 0) return r.nav[i]
            val k = key(said)
            if (' ' !in k) return -1
            return r.items.indexOfFirst { it.type != il.hegyonlibi.engine.Item.INSTRUCTION && it.lines.any { l -> begins(l, k) } }
        }
        private val TAG = Regex("<[^>]*>")
        /** The words [k] at the beginning of [line], or after one word (the source has some first words twice). */
        private fun begins(line: String, k: String): Boolean {
            val t = key(line.replace(TAG, "").replace('־', ' ')) + " "
            return t.startsWith("$k ") || t.substringAfter(' ').startsWith("$k ")
        }

        /** Something the app opens as a whole, by its name ("ערבית", "תפילת הדרך", "תהילים יומי"), or null. */
        fun idByName(said: String): String? {
            serviceId(said)?.let { if (it != "current") return it }
            val ws = wants(said)
            val named = Siddur.extras.items.map { "x:" + it.id to it.title } +
                listOf("teh:today" to "תהילים יומי", "teh:all" to "ספר תהילים", "omer" to "ספירת העומר", "slichot" to "סליחות")
            val ks = named.map { key(it.second) }
            ws.forEach { w -> ks.indexOf(w).let { if (it >= 0) return named[it].first } }
            // the extras' titles carry explanations in brackets: "ברכה מעין שלוש (על המחיה)"
            ws.forEach { w -> ks.indexOfFirst { it.startsWith("$w ") }.let { if (it >= 0) return named[it].first } }
            return null
        }

        /**
         * The daily services to search for a heading: the one said now first (by zmanim),
         * then the rest of the day in order.
         */
        fun searchOrder(current: String): List<String> = when (current) {
            Siddur.SHACHARIT -> listOf(Siddur.SHACHARIT, Siddur.MINCHA, Siddur.MAARIV)
            Siddur.MINCHA -> listOf(Siddur.MINCHA, Siddur.MAARIV, Siddur.SHACHARIT)
            else -> listOf(Siddur.MAARIV, Siddur.SHACHARIT, Siddur.MINCHA)
        }
    }
}
