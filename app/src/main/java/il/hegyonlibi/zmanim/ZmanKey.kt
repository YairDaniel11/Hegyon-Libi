package il.hegyonlibi.zmanim

import com.kosherjava.zmanim.ComplexZmanimCalendar
import java.util.Date

/**
 * What the app shows on the page of the day's times, from dawn to midnight, and can remind of.
 * Each knows its name and how KosherJava computes it; the reminders in the settings are kept by
 * the constant's name, so a name is not changed.
 */
enum class ZmanKey(val label: String, internal val of: (ComplexZmanimCalendar) -> Date?) {
    /** 72 minutes before sunrise. */
    ALOS("עלות השחר", { it.alosHashachar }),
    /** The sun 11.5° under the horizon. */
    MISHEYAKIR("משיכיר (טלית ותפילין)", { it.misheyakir11Point5Degrees }),
    SUNRISE("הנץ החמה", { it.sunrise }),
    // the day of the מג״א is from dawn to 72 minutes after sunset, that of the גר״א from sunrise to sunset
    SOF_SHMA_MGA("סוף זמן ק״ש מג״א", { it.sofZmanShmaMGA }),
    SOF_SHMA_GRA("סוף זמן ק״ש גר״א", { it.sofZmanShmaGRA }),
    SOF_TFILA_MGA("סוף זמן תפילה מג״א", { it.sofZmanTfilaMGA }),
    SOF_TFILA_GRA("סוף זמן תפילה גר״א", { it.sofZmanTfilaGRA }),
    CHATZOS("חצות היום", { it.chatzos }),
    MINCHA_GEDOLA("מנחה גדולה", { it.minchaGedola }),
    MINCHA_KETANA("מנחה קטנה", { it.minchaKetana }),
    PLAG("פלג המנחה", { it.plagHamincha }),
    /** Only on the eve of שבת or יום טוב. */
    CANDLES("הדלקת נרות", { it.candleLighting }),
    SUNSET("שקיעה", { it.sunset }),
    /** The sun 8.5° under the horizon: three small stars. */
    TZEIT("צאת הכוכבים", { it.tzaisGeonim8Point5Degrees }),
    /** 72 minutes after sunset, רבנו תם. */
    TZEIT_RT("צאת הכוכבים ר״ת", { it.tzais72 }),
    CHATZOS_LAYLA("חצות הלילה", { it.solarMidnight });

    /** The prayer that a reminder of this time opens; null: the home page. */
    val prayer: String? get() = when (this) {
        ALOS, MISHEYAKIR, SUNRISE, SOF_SHMA_MGA, SOF_SHMA_GRA, SOF_TFILA_MGA, SOF_TFILA_GRA -> "shacharit"
        CHATZOS, MINCHA_GEDOLA, MINCHA_KETANA, PLAG, SUNSET -> "mincha"
        TZEIT, TZEIT_RT, CHATZOS_LAYLA -> "maariv"
        CANDLES -> null
    }
}

/** The time that comes next for the prayer of this hour, shown under its name on the home page. */
object NextTime {
    /** What is shown after what, and the words for it. */
    private val DAY = mapOf(
        "shacharit" to listOf(
            ZmanKey.SOF_SHMA_MGA to "סוף זמן ק״ש מג״א", ZmanKey.SOF_SHMA_GRA to "סוף זמן ק״ש הגר״א",
            ZmanKey.SOF_TFILA_MGA to "סוף זמן תפילה מג״א", ZmanKey.SOF_TFILA_GRA to "סוף זמן תפילה הגר״א",
            ZmanKey.CHATZOS to "חצות היום"),
        "mincha" to listOf(ZmanKey.MINCHA_GEDOLA to "זמן מנחה גדולה", ZmanKey.PLAG to "פלג המנחה", ZmanKey.SUNSET to "שקיעת החמה"),
    )

    /**
     * [today] the zmanim of the civil day, [yesterday] and [tomorrow] of the days around it, in
     * milliseconds. After midnight the night belongs to yesterday ([beforeDawn]).
     * Null when nothing is left (a place and season with no such time).
     */
    fun of(service: String, now: Long, beforeDawn: Boolean,
           yesterday: Map<ZmanKey, Long>, today: Map<ZmanKey, Long>, tomorrow: Map<ZmanKey, Long>): Pair<String, Long>? {
        val night = if (beforeDawn) yesterday else today
        val morning = if (beforeDawn) today else tomorrow
        val list = DAY[service]?.map { (k, label) -> label to today[k] } ?: listOf(
            "צאת הכוכבים" to night[ZmanKey.TZEIT], "חצות הלילה" to night[ZmanKey.CHATZOS_LAYLA], "עלות השחר" to morning[ZmanKey.ALOS])
        for ((label, t) in list) if (t != null && t > now) return label to t
        return null
    }
}

object OmerTime {
    /**
     * When to remind of the Omer on the evening whose tzeit is [tzeit]: [after] minutes after it,
     * or at the hour [hour] (minutes of the day, -1 = none). An hour before noon is that of the
     * next morning ([nextDay] its start), and one before tzeit waits for tzeit.
     */
    fun at(hour: Int, after: Int, day: Long, nextDay: Long, tzeit: Long): Long =
        if (hour < 0) tzeit + after * 60_000L
        else maxOf(tzeit, (if (hour < 12 * 60) nextDay else day) + hour * 60_000L)
}
