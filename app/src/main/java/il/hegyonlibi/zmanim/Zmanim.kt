package il.hegyonlibi.zmanim

import com.kosherjava.zmanim.ComplexZmanimCalendar
import com.kosherjava.zmanim.hebrewcalendar.HebrewDateFormatter
import com.kosherjava.zmanim.hebrewcalendar.JewishCalendar
import il.hegyonlibi.data.Prefs
import il.hegyonlibi.util.LocalDate
import java.util.Date
import java.util.TimeZone

/** Where the user is: the city chosen in the settings. */
data class Place(val city: City) {
    val name get() = city.name
    val israel get() = city.israel
    val timeZone: TimeZone by lazy { TimeZone.getTimeZone(city.zone) }

    companion object {
        fun from(prefs: Prefs) = Place(Cities.find(prefs.cityId))
    }
}

class Zman(val key: ZmanKey, val time: Date)

/** The day's times and its Hebrew date. All the computing is KosherJava's; here is only what is asked of it. */
object ZmanimCalc {
    /** The times of one day in their order, without those that a place does not have (a northern summer has no nightfall). */
    fun zmanim(date: LocalDate, place: Place): List<Zman> {
        val sun = ComplexZmanimCalendar(place.city.geo())
        sun.calendar = date.calendarAtNoon(place.timeZone)
        // the calendars printed in ארץ ישראל see the sun from the height of the city, those abroad from the plain
        sun.isUseElevation = place.israel
        sun.candleLightingOffset = place.city.candles.toDouble()
        val day = jewishCalendar(date, place.israel)
        val eve = day.hasCandleLighting() && !day.isAssurBemelacha
        return ZmanKey.entries.filter { it != ZmanKey.CANDLES || eve }.mapNotNull { key -> key.of(sun)?.let { Zman(key, it) } }
    }

    fun jewishCalendar(date: LocalDate, israel: Boolean): JewishCalendar {
        val day = JewishCalendar(date.calendarAtNoon(TimeZone.getDefault()))
        day.inIsrael = israel
        return day
    }

    /** Whether [at] is on שבת or a festival: from sunset until the stars come out. */
    fun isHoly(at: Long, place: Place): Boolean {
        val date = LocalDate.at(at, place.timeZone)
        fun holy(d: LocalDate) = jewishCalendar(d, place.israel).isAssurBemelacha
        val (today, tomorrow) = holy(date) to holy(date.plusDays(1))
        if (!today && !tomorrow) return false
        val z = zmanim(date, place).associate { it.key to it.time.time }
        // a place and season without these times: the whole day
        return if (today) tomorrow || at < (z[ZmanKey.TZEIT] ?: Long.MAX_VALUE) else at >= (z[ZmanKey.SUNSET] ?: Long.MIN_VALUE)
    }

    private val words = HebrewDateFormatter().also { it.isHebrewFormat = true; it.isUseGershGershayim = true }

    /** As in "ט״ז כסלו תשפ״ז". */
    fun hebrewDate(date: LocalDate, israel: Boolean): String = words.format(jewishCalendar(date, israel))

    /** The festival or fast, ראש חודש and the count of the Omer; empty on a plain day. */
    fun dayInfo(date: LocalDate, israel: Boolean): String {
        val day = jewishCalendar(date, israel)
        return listOf(
            words.formatYomTov(day),
            if (day.isRoshChodesh) words.formatRoshChodesh(day) else "",
            if (day.dayOfOmer > 0) words.formatOmer(day) else "",
        ).filter { it.isNotBlank() }.distinct().joinToString(" · ")
    }
}

/** The date in [place] at [moment], now unless another is asked for. */
fun todayAt(place: Place, moment: Date = Date()): LocalDate = LocalDate.at(moment.time, place.timeZone)
