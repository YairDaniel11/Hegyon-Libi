package il.hegyonlibi.engine

/**
 * The daily prayers (שחרית, מנחה, ערבית, also of שבת and יום טוב, and סליחות), as the Siduron
 * plugin for Otzaria shows them: a port of its js/services.js. Each segment of the corpus carries
 * condition tags; the day's flags decide which are said. Without a minyan what needs ten is left
 * out with a short note, and אבינו מלכנו is shown once, in the version of the day.
 */
class Services(private val lib: Library) {
    /** Which verses are shown with te'amim ([Teamim]). */
    @Volatile var teamim: String = Teamim.SOURCE

    /** Names for the prayer for the sick in רפאנו ([Sick]); with none it is left out, as in the plugin. */
    @Volatile var sick: List<String> = emptyList()

    /** The day of the Omer in ערבית ([Omer]); without it the text keeps the corpus's marks, as in the plugin. */
    @Volatile var countOmer: Boolean = true

    /** Which corpus a service of the day comes from: yomtov, shabbat or weekday. */
    fun route(service: String, f: DayFlags): String {
        val fullYomTov = (f.has("pesach") || f.has("shavuot") || f.has("sukkot") || f.has("shemini_atzeret") ||
            f.has("simchat_torah")) && !f.has("chol_hamoed_pesach") && !f.has("chol_hamoed_sukkot")
        return when {
            fullYomTov -> "yomtov"
            f.has("shabbat") -> "shabbat"
            else -> "weekday"
        }
    }

    /** [service]: shacharit, mincha or maariv. Null if the corpus has no such text. */
    fun render(nusach: String, service: String, f: DayFlags): Rendered? {
        val r = route(service, f)
        if (nusach in Rites.PARTIAL) return renderPartial(nusach, service, r, f)
        if (r == "yomtov") lib.segs("yomtov/$nusach/$service")?.takeIf { it.isNotEmpty() }?.let { return renderSegs(it, f, null) }
        if (r != "weekday" && f.has("shabbat")) lib.segs("shabbat/$nusach/$service")?.takeIf { it.isNotEmpty() }?.let { return renderSegs(withOmer(nusach, it, f), f, null) }
        val tfilon = if (service == "maariv") "arvit" else service
        var segs = lib.segs("weekday/$nusach/$tfilon")?.takeIf { it.isNotEmpty() } ?: return null
        if (tfilon == "shacharit") segs = withBahab(nusach, segs, f)
        if (tfilon == "arvit" && nusach == Rites.HAGRA) return renderSegs(withOmer(nusach, segs, f), f, tfilon)
        val out = renderSegs(segs, f, tfilon)
        if (!countOmer || tfilon != "arvit" || f.omerDay <= 0 || !f.has("omer_period")) return out
        val page = lib.segs("omer/$nusach/${f.omerDay}") ?: return out
        return Rendered(out.items.map { i -> Omer.fill(i.lines, page).let { if (it === i.lines) i else i.with(it) } }, out.nav)
    }

    /** A rite that lacks some prayers: those of a weekday are not said on שבת and יום טוב in their place. */
    private fun renderPartial(nusach: String, service: String, route: String, f: DayFlags): Rendered {
        val high = f.has("rosh_hashanah") || f.has("yom_kippur")
        val kind = if (high) "yomtov" else route
        val name = if (kind == "weekday" && service == "maariv") "arvit" else service
        var segs = lib.segs("$kind/$nusach/$name")?.takeIf { it.isNotEmpty() } ?: return Rites.missing(nusach)
        if (name == "arvit") segs = withOmer(nusach, segs, f)
        return renderSegs(segs, f, if (kind == "weekday") name else null)
    }

    /** The page of ספירת העומר of the night, in the place that the prayer keeps for it: a rite that has none is left as it is. */
    private fun withOmer(nusach: String, segs: List<Seg>, f: DayFlags): List<Seg> {
        if (!countOmer || f.omerDay <= 0 || !f.has("omer_period")) return segs
        val at = segs.indexOfFirst { it.kind == 'i' && if (nusach == Rites.HAGRA) "omerPage" in it.cond else nusach == Rites.BALADI && "omer" in it.cond }
        if (at < 0) return segs
        var page = lib.segs("omer/$nusach/${f.omerDay}") ?: return segs
        // in נוסח הגר"א it stands under a title that is already there
        if (nusach == Rites.HAGRA) page = page.filterNot { it.kind == 'h' }
        return segs.subList(0, at) + page + segs.subList(at + 1, segs.size)
    }

    // ---------- סליחות (נוסח אשכנז, and הגר"א that is based on it) ----------

    fun slichotKey(nusach: String, f: DayFlags): String? {
        if (nusach != "ashkenaz" && nusach != Rites.HAGRA) return null
        if (f.has("slichot_erev_rh")) return "erev_rosh_hashana"
        if (f.has("slichot_gedalia")) return "tzom_gedalia"
        if (f.has("slichot_erev_yk")) return "erev_yom_kippur"
        for (x in f.flags) {
            SLICHOT_ELUL.matchEntire(x)?.let { return "day" + it.groupValues[1] }
            SLICHOT_AYT.matchEntire(x)?.let { return "ayt_" + it.groupValues[1] }
        }
        return null
    }

    fun renderSlichot(nusach: String, f: DayFlags): Rendered? {
        val id = slichotKey(nusach, f) ?: return null
        val segs = lib.segs("slichot/$nusach/$id") ?: return null
        return renderSegs(segs, f, null)
    }

    // ---------- בה"ב ----------

    private fun withBahab(nusach: String, segs: List<Seg>, f: DayFlags): List<Seg> {
        if (!(f.has("bahab_sheni_kama") || f.has("bahab_chamishi") || f.has("bahab_sheni_batra"))) return segs
        val add = lib.segs("bahab/$nusach") ?: return segs
        if (add.isEmpty()) return segs
        val at = segs.indexOfFirst { it.cond.contains("17tammuz") }
        if (at < 0) return segs
        return segs.subList(0, at) + add + segs.subList(at, segs.size)
    }

    // ---------- rendering ----------

    internal fun renderSegs(segs: List<Seg>, f: DayFlags, service: String?): Rendered {
        val hasF: (String) -> Boolean =
            if (service == "arvit") { x -> if (x == "fast_day") false else f.has(x) } else { x -> f.has(x) }
        val am = planAvinu(segs, hasF, service)
        val mark = if (!hasF("with_minyan")) markMinyanOnly(segs) else null
        val out = ItemList(segs.size)
        val mode = teamim
        val sick = sick
        val pending = ArrayList<String>()
        fun flush() {
            if (pending.isEmpty()) return
            val many = pending.size > 1
            val names = if (many) pending.subList(0, pending.size - 1).joinToString(", ") + " ו" + pending.last() else pending[0]
            out.note(names + if (many) " — נאמרים במניין בלבד" else " — נאמר במניין בלבד")
            pending.clear()
        }
        for (i in segs.indices) {
            val s = segs[i]
            if (am.skip[i]) continue
            if (s.kind != 'h' && PLACEHOLDER.matches(s.text) && PLACEHOLDER_CHAR.containsMatchIn(s.text)) continue
            if (mark != null && mark.drop[i]) {
                val note = mark.note[i]
                if (note != null && condPasses(s.cond, hasF) && note !in pending) pending.add(note)
                continue
            }
            if (sick.isNotEmpty() && Sick.TAG in s.cond) {
                val others = s.cond.filter { it != Sick.TAG }.toTypedArray()
                if (condPasses(others, hasF)) { flush(); out.add(Item.SPECIAL, Sick.fill(s.text, sick)) }
                continue
            }
            flush()
            if (!am.force[i] && !condPasses(s.cond, hasF)) continue
            when (s.kind) {
                'h' -> out.header(s.text)
                'i' -> out.add(Item.INSTRUCTION, s.text)
                's', 'w', 'u' -> out.add(Item.SPECIAL, lib.text(s, mode))
                else -> out.add(Item.PRAYER, lib.text(s, mode))
            }
        }
        flush()
        return out.rendered()
    }

    // ---------- תפילה ללא מניין ----------

    private class MinyanPlan(val drop: BooleanArray, val note: Array<String?>)

    private fun minyanType(s: Seg, txt: String): Int =
        (if (s.kind == 'i' && txt.length <= 60 && txt.contains("קדיש")) KADDISH_LABEL else 0) or
            (if (KADDISH_OPEN_RE.containsMatchIn(txt)) KADDISH_OPEN else 0) or
            (if (KADDISH_CONT_RE.containsMatchIn(txt)) KADDISH_CONT else 0) or
            (if (txt.length <= 60 && BARCHU_RE.containsMatchIn(txt)) BARCHU else 0) or
            (if (CHAZAN_LINE_RE.containsMatchIn(txt)) CHAZAN else 0)

    private val plans = java.util.WeakHashMap<List<Seg>, MinyanPlan>()

    @Synchronized
    private fun markMinyanOnly(segs: List<Seg>): MinyanPlan {
        plans[segs]?.let { return it }
        val n = segs.size
        val drop = BooleanArray(n)
        val note = arrayOfNulls<String>(n)
        val types = IntArray(n) { minyanType(segs[it], Text.plain(segs[it].text)) }
        var sectionSkip: String? = null
        var inKaddish = false
        for (i in 0 until n) {
            val s = segs[i]
            if (s.kind == 'h') {
                val lbl = MINYAN_ONLY_SECTIONS[Text.plain(s.text)]
                inKaddish = false
                if (lbl != null) {
                    if (sectionSkip == null || sectionSkip != lbl) note[i] = lbl
                    sectionSkip = lbl
                    drop[i] = true
                    continue
                }
                sectionSkip = null
            }
            if (sectionSkip != null) { drop[i] = true; continue }
            val ten = s.cond.firstOrNull { it.startsWith("m_") }?.let { MINYAN_TAGS[it] }
            if (ten != null) { drop[i] = true; note[i] = ten; inKaddish = false; continue }
            val type = types[i]
            if (type and KADDISH_LABEL != 0) { drop[i] = true; inKaddish = true; note[i] = "קדיש"; continue }
            if (type and KADDISH_OPEN != 0) { drop[i] = true; if (!inKaddish) note[i] = "קדיש"; inKaddish = true; continue }
            if (inKaddish && (type and KADDISH_CONT != 0)) { drop[i] = true; continue }
            inKaddish = false
            if (type and BARCHU != 0) { drop[i] = true; note[i] = "ברכו"; continue }
            if (s.kind != 'h' && s.kind != 'i' && (type and CHAZAN != 0)) { drop[i] = true; continue }
        }
        for (i in n - 2 downTo 0) {
            if (drop[i] || segs[i].kind != 'i') continue
            if (drop[i + 1] && (types[i] and CHAZAN != 0)) drop[i] = true
        }
        // what the חזן and the congregation say is left out with no note: its title does not stay alone
        var i = 0
        while (i < n) {
            if (segs[i].kind != 'h') { i++; continue }
            var end = i + 1
            while (end < n && segs[end].kind != 'h') end++
            if (!drop[i] && end > i + 1 && (i + 1 until end).all { drop[it] && note[it] == null }) drop[i] = true
            i = end
        }
        return MinyanPlan(drop, note).also { plans[segs] = it }
    }

    // ---------- אבינו מלכנו ----------

    private class AvinuPlan(val skip: BooleanArray, val force: BooleanArray)

    private fun planAvinu(segs: List<Seg>, hasF: (String) -> Boolean, service: String?): AvinuPlan {
        class Block(val start: Int, val end: Int, val kipur: Boolean)
        val blocks = ArrayList<Block>()
        var i = 0
        while (i < segs.size) {
            if (segs[i].kind == 'h' && Text.plain(segs[i].text) == AM_HEADER) {
                // only the prayer itself: the source has נפילת אפיים, שומר ישראל and a קדיש right after it, with no heading
                var j = i + 1
                while (j < segs.size && segs[j].kind != 'h' && AM_LINE_RE.containsMatchIn(Text.plain(segs[j].text))) j++
                blocks.add(Block(i, j, segs[i].cond.contains("avinu_malkenu_kipur")))
                i = j
            } else i++
        }
        val skip = BooleanArray(segs.size)
        val force = BooleanArray(segs.size)
        if (blocks.isEmpty()) return AvinuPlan(skip, force)
        val inAyt = hasF("aseret_yemei_teshuva")
        var allowed = service != "arvit" && (hasF("avinu_malkeinu_ayt") || hasF("avinu_malkeinu_fast"))
        if (service == "mincha" && (hasF("day_friday") || hasF("yom_kippur"))) allowed = false
        var chosen = false
        for (b in blocks) {
            val ok = ((b.kipur && service != "mincha") || allowed) && !chosen &&
                condPasses(noTach(segs[b.start].cond), hasF)
            for (k in b.start until b.end) {
                if (!ok) { skip[k] = true; continue }
                val t = Text.plain(segs[k].text)
                force[k] = true
                when {
                    AM_ONLY_AYT_RE.containsMatchIn(t) -> if (!inAyt) skip[k] = true
                    AM_ONLY_FAST_RE.containsMatchIn(t) -> if (inAyt) skip[k] = true
                    !condPasses(noTach(segs[k].cond), hasF) -> skip[k] = true
                }
            }
            if (ok) chosen = true
        }
        return AvinuPlan(skip, force)
    }

    private fun noTach(cond: Array<String>): Array<String> =
        if (cond.none { TACH.containsMatchIn(it) }) cond else cond.filterNot { TACH.containsMatchIn(it) }.toTypedArray()

    companion object {
        private const val KADDISH_LABEL = 1
        private const val KADDISH_OPEN = 2
        private const val KADDISH_CONT = 4
        private const val BARCHU = 8
        private const val CHAZAN = 16

        private val MINYAN_ONLY_SECTIONS = mapOf(
            "חזרת השץ" to "חזרת הש״ץ",
            "קדושה" to "קדושה",
            "מודים דרבנן" to "מודים דרבנן",
            "ברכת כהנים" to "ברכת כהנים",
            "הוצאת ספר תורה" to "קריאת התורה",
            "קריאת התורה" to "קריאת התורה",
            "סדר קריאת התורה בשבת" to "קריאת התורה",
            "סדר קריאת התורה" to "קריאת התורה",
            "הפטרה" to "הפטרה",
            "ברכות ההפטרה" to "הפטרה",
            "הכנסת ספר תורה" to "הכנסת ספר תורה",
            "ברכת הגומל" to "ברכת הגומל",
            "הכרזת ראש חדש" to "הכרזת ראש חודש",
            "הכרזת תענית" to "הכרזת תענית",
            "מי שברך לקהל" to "מי שברך לקהל",
            "סדר זבד הבת" to "זבד הבת",
            "לשבת חתן" to "שבת חתן",
        )
        /** Passages in the middle of a prayer, with no heading of their own, that are said only with ten. */
        private val MINYAN_TAGS = mapOf(
            "m_kaddish" to "קדיש", "m_barchu" to "ברכו", "m_kedusha" to "קדושה", "m_modim" to "מודים דרבנן",
            "m_kohanim" to "ברכת כהנים", "m_chazara" to "עננו של חזרת הש״ץ",
        )
        private val KADDISH_OPEN_RE = Regex("^.{0,30}?יתגדל ויתקדש")
        private val KADDISH_CONT_RE = Regex("^(?:לעלא|על ישראל ועל רבנן|יהא שלמא רבא|עושה שלום במרומיו|תתקבל|יהא שמה רבא|יתברך וישתבח|ואמרו אמן|יהי שם יהוה מברך)")
        private val CHAZAN_LINE_RE = Regex("^(?:ואומרים|ואומר|ויאמר|וחוזר|ועונים|אומרים|אומר|וקורא|מכריז)?$WS*(?:ה?חזן|ה?קהל|ה?ציבור|ה?שץ|שליח הציבור|הכהנים)(?=$WS|$)")
        private val BARCHU_RE = Regex("ברכו את (?:יהוה|השם|ה|הי) המברך|ברוך (?:יהוה|השם|ה|הי) המברך לעולם ועד")
        private const val AM_HEADER = "אבינו מלכנו"
        /** The lines of אבינו מלכנו, with its instructions; the first other line ends it. */
        private val AM_LINE_RE = Regex("^(?:אבינו מלכנו|מכאן אומרים|עד כאן)")
        private val AM_ONLY_AYT_RE = Regex("^אבינו מלכנו (?:חדש עלינו|כתבנו)")
        private val AM_ONLY_FAST_RE = Regex("^אבינו מלכנו (?:ברך עלינו|זכרנו)")
        private val TACH = Regex("(?i)tachanun")
        private val PLACEHOLDER = Regex("^[=\\-~\\s\\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF]+$")
        private val PLACEHOLDER_CHAR = Regex("[=\\-~]")
        private val YOM_TOV = listOf("pesach", "shavuot", "sukkot", "shemini_atzeret", "simchat_torah")
        private val SLICHOT_ELUL = Regex("slichot_elul_day_(\\d)")
        private val SLICHOT_AYT = Regex("slichot_ayt_(\\d)")
        private val DOW_TAG = Regex("dow[1-7]+")
        private val DOW_FLAGS = arrayOf("", "day_sunday", "day_monday", "day_tuesday", "day_wednesday", "day_thursday", "day_friday", "day_shabbat")

        fun condPasses(cond: Array<String>, has: (String) -> Boolean): Boolean {
            for (t in cond) if (!evalTag(t, has)) return false
            // On פורים the source has another ואתה קדוש, after the מגילה: here only ויהי נעם ("sun") is left.
            if (("kadosh" in cond || "em_kadosh" in cond) && "sun" !in cond && has("purim")) return false
            return true
        }

        /** One condition tag of the corpus against the day's flags; an unknown tag shows the text. */
        fun evalTag(tag: String, has: (String) -> Boolean): Boolean = when (tag) {
            "winterTal" -> has("mashiv_haruach")
            "summerTal" -> !has("mashiv_haruach")
            "winterBracha" -> has("tal_umatar")
            "summerBracha" -> !has("tal_umatar")
            "ayt" -> has("aseret_yemei_teshuva")
            "noayt", "noAyt" -> !has("aseret_yemei_teshuva")
            "shabbat" -> has("shabbat")
            "noShabbat" -> !has("shabbat")
            "musaf" -> has("musaf_day")
            "noMusaf" -> !has("musaf_day")
            "rh" -> has("rosh_chodesh")
            "noRh" -> !has("rosh_chodesh")
            "tishaaBeav" -> has("tisha_beav")
            // תשעה באב of מוצאי שבת has it once, before איכה; on another night there is none
            "tishaaBeavFire" -> false
            "fire" -> !has("tisha_beav")
            // ולכפרת פשע: אשכנז and ספרד from חשוון to ניסן, עדות המזרח the whole of a leap year
            "kaparatPasha", "leap_keferat_pashay" -> has("leap_keferat_pashay")
            "leap" -> has("leap_year")
            "noTishaaBeav" -> !has("tisha_beav")
            "taanit", "vaanenu" -> has("fast_day")
            "noTaanit" -> !has("fast_day")
            "17tammuz" -> has("fast_17_tammuz")
            "10tevet" -> has("fast_10_tevet")
            "gedalya" -> has("fast_gedalia")
            "noGedalya" -> !has("fast_gedalia")
            "ester" -> has("fast_esther")
            "11tishrei" -> has("day_after_yom_kippur")
            "chanuka" -> has("chanukah")
            "noChanuka" -> !has("chanukah")
            "chanuka1" -> has("chanukah_day_1")
            "purim", "megilatEster" -> has("purim")
            "noPurim" -> !has("purim")
            "pesach" -> has("pesach") || has("chol_hamoed_pesach")
            "sucot" -> has("sukkot") || has("chol_hamoed_sukkot")
            "hoshanaRaba", "hoshanaraba", "HoshanaRaba" -> has("hoshana_raba")
            "noHoshanaRaba", "noHoshanaraba" -> !has("hoshana_raba")
            "sukkotDay1", "sukkotDay2", "sukkotDay3", "sukkotDay4", "sukkotDay5", "sukkotDay6", "sukkotDay7" ->
                has("sukkot_day_" + tag[9])
            "lulav_shehecheyanu" -> has("lulav_day")
            "omer" -> has("omer_period")
            "fullHallel" -> has("full_hallel")
            "hallel" -> has("full_hallel") || has("half_hallel")
            "halfHallel" -> has("half_hallel") && !has("full_hallel")
            "tora" -> has("kriat_hatorah")
            "noTora" -> !has("kriat_hatorah")
            "monThu" -> has("monday_thursday")
            "noMonThu" -> !has("monday_thursday")
            "monThuTachanun", "lErechApayim" -> has("monday_thursday") && !has("skip_tachanun")
            "shacharitTachanun" -> !has("skip_tachanun")
            "noShacharitTachanun" -> has("skip_tachanun")
            "minchaTachanun" -> !has("skip_tachanun_mincha")
            "noMinchaTachanun" -> has("skip_tachanun_mincha")
            "lamnatzeach" -> !has("skip_tachanun")
            "noSlichot" -> true
            "bahabSheniKama" -> has("bahab_sheni_kama")
            "bahabChamishi" -> has("bahab_chamishi")
            "bahabSheniBatra" -> has("bahab_sheni_batra")
            "toda" -> !has("skip_mizmor_letodah")
            "shirShelYomAtEnd" -> !has("musaf_day")
            "shirOpenD" -> has("musaf_day")
            "ShirOpenND" -> !has("musaf_day")
            "sun" -> has("day_sunday")
            "mon" -> has("day_monday")
            "tue" -> has("day_tuesday")
            "wed" -> has("day_wednesday")
            "thu" -> has("day_thursday")
            "fri" -> has("day_friday")
            "noFri" -> !has("day_friday")
            "chul" -> has("not_in_israel")
            "israel" -> has("in_israel")
            "ledavid" -> has("ladavid_season")
            "tfilin" -> !has("skip_tefillin")
            "cholHamoed" -> has("chol_hamoed_pesach") || has("chol_hamoed_sukkot")
            // of נוסח הגר"א: a festival itself, and ברכי נפשי in מנחה of שבת
            "yomTov" -> YOM_TOV.any(has) && !has("chol_hamoed_pesach") && !has("chol_hamoed_sukkot")
            "barchiNafshi" -> !has(DayFlags.WINTER_SHABBAT)
            "noCholHamoed" -> !has("chol_hamoed_pesach") && !has("chol_hamoed_sukkot")
            "kipur", "avinu_malkenu_kipur" -> has("yom_kippur")
            "chonantanu", "havdala" -> has("motzaei_shabbat")
            // סדר מוצאי שבת of the בלדי: not before a יום טוב in the same week
            "motzashSeder" -> has("motzaei_shabbat") && !has(DayFlags.YOM_TOV_THIS_WEEK)
            "noChonantanu" -> !has("motzaei_shabbat")
            // אל מלך נאמן before שמע
            "yachid" -> !has("with_minyan")
            // ויהי נעם and ואתה קדוש of מוצאי שבת; the ואתה קדוש of תשעה באב is apart in the source, after the קינות
            "kadosh", "em_kadosh" -> has("motzaei_shabbat") && !has("tisha_beav")
            "doctor" -> false
            "atzmaut", "zikaron", "yerushalayim", "purim_meshulash_tachanun_message" -> false
            else -> if (tag.startsWith("or_")) tag.substring(3).split('_').any { evalTag(it, has) }
            else if (DOW_TAG.matches(tag)) {
                var any = false
                for (k in 3 until tag.length) if (has(DOW_FLAGS[tag[k] - '0'])) { any = true; break }
                any
            } else true
        }
    }
}
