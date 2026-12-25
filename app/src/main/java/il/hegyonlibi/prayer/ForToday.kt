package il.hegyonlibi.prayer

import il.hegyonlibi.Siddur
import il.hegyonlibi.engine.DayFlags

/** The prayers and readings of "עוד תפילות וברכות" that belong to this very day: they stand first on that page. */
object ForToday {
    /**
     * [day] the flags of the day whose שחרית and מנחה are said, [night] those of the night that is on
     * or that comes next, [current] the prayer of this hour. What belongs to a night is there already from
     * מנחה before it. [havdala]: שבת or a festival ends with that night.
     */
    fun ids(day: DayFlags?, night: DayFlags?, current: String, havdala: Boolean): List<String> {
        val soon = current != Siddur.SHACHARIT
        fun day(f: String) = day != null && day.has(f)
        fun night(f: String) = soon && night != null && night.has(f)
        val out = ArrayList<String>()
        // a candle is lit tonight: in the morning of the last day there is none any more
        if (night != null && night.has("chanukah") && (day("chanukah") || soon)) out += "hadlakat_ner_chanukah"
        if (day("purim") || night("purim")) out += "megillat_esther"
        if (day("tisha_beav") || night("tisha_beav")) out += "megillat_eicha"
        if (night("tisha_beav")) out += "kinot_tisha_beav"
        if (day("avinu_malkeinu") && !day("shabbat") && (current == Siddur.SHACHARIT || current == Siddur.MINCHA && !day("day_friday"))) out += "avinu_malkenu"
        if (soon && havdala && !night("tisha_beav")) {
            out += "havdala"
            if (night("motzaei_shabbat")) out += "vayiten_lecha"
        }
        return out
    }
}
