package il.hegyonlibi

import il.hegyonlibi.engine.DayFlags

/** What is special in a prayer today, in a few words ("יעלה ויבוא · הלל שלם"). */
object Today {
    fun special(service: String, f: DayFlags?): String {
        if (f == null) return ""
        val out = ArrayList<String>()
        fun add(flag: String, label: String) { if (f.has(flag)) out += label }
        val festival = f.has("pesach") || f.has("shavuot") || f.has("sukkot") || f.has("shemini_atzeret") ||
            f.has("simchat_torah") || f.has("rosh_hashanah") || f.has("yom_kippur")
        if (!festival && !f.has("shabbat")) add("yaaleh_veyavo", "יעלה ויבוא")
        add("al_hanisim", "על הניסים")
        if (f.has("aseret_yemei_teshuva")) out += "המלך הקדוש · זכרנו"
        if (service == Siddur.SHACHARIT) {
            add("full_hallel", "הלל שלם")
            add("half_hallel", "חצי הלל")
            if (!festival && !f.has("shabbat")) add("musaf_day", "מוסף")
            if (!f.has("shabbat")) add("kriat_hatorah", "קריאת התורה")
        }
        if (!f.has("shabbat") && !festival) {
            if (f.has("fast_day") && service != Siddur.MAARIV) out += "עננו"
            if (f.has("avinu_malkeinu") && service != Siddur.MAARIV) out += "אבינו מלכנו"
            val noTachanun = if (service == Siddur.MINCHA) f.has("skip_tachanun_mincha") else f.has("skip_tachanun")
            if (service != Siddur.MAARIV && noTachanun) out += "אין תחנון"
        }
        if (service == Siddur.MAARIV && f.has("omer_period") && f.omerDay > 0) out += "ספירת העומר"
        if (service == Siddur.SHACHARIT && f.has("ladavid_season")) out += "לדוד ה' אורי"
        return out.joinToString(" · ")
    }
}
