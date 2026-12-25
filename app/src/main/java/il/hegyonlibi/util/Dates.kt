package il.hegyonlibi.util

import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

/**
 * A calendar date without time, like java.time.LocalDate (which needs Android 8).
 * Only what the app uses. Arithmetic follows java.time's epoch-day algorithm.
 */
class LocalDate private constructor(val year: Int, val monthValue: Int, val dayOfMonth: Int) : Comparable<LocalDate> {

    val dayOfWeek: DayOfWeek
        get() = DayOfWeek.of((((toEpochDay() + 3) % 7 + 7) % 7).toInt() + 1)

    fun toEpochDay(): Long {
        val y = year.toLong()
        val m = monthValue.toLong()
        var total = 365 * y
        total += if (y >= 0) (y + 3) / 4 - (y + 99) / 100 + (y + 399) / 400 else -(y / -4 - y / -100 + y / -400)
        total += (367 * m - 362) / 12
        total += dayOfMonth - 1
        if (m > 2) {
            total--
            if (!isLeap(year)) total--
        }
        return total - DAYS_0000_TO_1970
    }

    fun plusDays(n: Long): LocalDate = if (n == 0L) this else ofEpochDay(toEpochDay() + n)
    fun plusDays(n: Int): LocalDate = plusDays(n.toLong())
    fun minusDays(n: Long): LocalDate = plusDays(-n)
    fun minusDays(n: Int): LocalDate = plusDays(-n.toLong())

    fun isBefore(o: LocalDate) = compareTo(o) < 0
    fun isAfter(o: LocalDate) = compareTo(o) > 0

    override fun compareTo(other: LocalDate): Int =
        if (year != other.year) year - other.year
        else if (monthValue != other.monthValue) monthValue - other.monthValue
        else dayOfMonth - other.dayOfMonth

    override fun equals(other: Any?) = other is LocalDate && compareTo(other) == 0
    override fun hashCode() = (year * 12 + monthValue) * 31 + dayOfMonth
    override fun toString(): String = String.format(java.util.Locale.US, "%04d-%02d-%02d", year, monthValue, dayOfMonth)

    /** Midnight at the start of this date in [tz], as epoch millis. */
    fun startMillis(tz: TimeZone): Long = GregorianCalendar(tz).apply {
        clear(); set(year, monthValue - 1, dayOfMonth, 0, 0, 0)
    }.timeInMillis

    /** This date in [tz] at so many [minutes] of the clock, as epoch millis. */
    fun at(minutes: Int, tz: TimeZone): Long = GregorianCalendar(tz).apply {
        clear(); set(year, monthValue - 1, dayOfMonth, minutes / 60, minutes % 60, 0)
    }.timeInMillis

    /** Noon of this date in [tz] (a safe instant inside the day for any time zone). */
    fun calendarAtNoon(tz: TimeZone): GregorianCalendar = GregorianCalendar(tz).apply {
        clear(); set(year, monthValue - 1, dayOfMonth, 12, 0, 0)
    }

    companion object {
        private const val DAYS_0000_TO_1970 = 146097L * 5L - (30L * 365L + 7L)

        fun isLeap(y: Int) = (y % 4 == 0) && (y % 100 != 0 || y % 400 == 0)

        fun of(year: Int, month: Int, day: Int): LocalDate {
            require(month in 1..12) { "month $month" }
            val max = when (month) { 2 -> if (isLeap(year)) 29 else 28; 4, 6, 9, 11 -> 30; else -> 31 }
            require(day in 1..max) { "day $day" }
            return LocalDate(year, month, day)
        }

        fun ofEpochDay(epochDay: Long): LocalDate {
            var zeroDay = epochDay + DAYS_0000_TO_1970
            zeroDay -= 60
            var adjust = 0L
            if (zeroDay < 0) {
                val adjustCycles = (zeroDay + 1) / 146097 - 1
                adjust = adjustCycles * 400
                zeroDay += -adjustCycles * 146097
            }
            var yearEst = (400 * zeroDay + 591) / 146097
            var doyEst = zeroDay - (365 * yearEst + yearEst / 4 - yearEst / 100 + yearEst / 400)
            if (doyEst < 0) {
                yearEst--
                doyEst = zeroDay - (365 * yearEst + yearEst / 4 - yearEst / 100 + yearEst / 400)
            }
            yearEst += adjust
            val marchDoy0 = doyEst.toInt()
            val marchMonth0 = (marchDoy0 * 5 + 2) / 153
            val month = (marchMonth0 + 2) % 12 + 1
            val dom = marchDoy0 - (marchMonth0 * 306 + 5) / 10 + 1
            yearEst += (marchMonth0 / 10).toLong()
            return LocalDate(yearEst.toInt(), month, dom)
        }

        /** The calendar date of [millis] in [tz]. */
        fun at(millis: Long, tz: TimeZone): LocalDate {
            val c = GregorianCalendar(tz).apply { timeInMillis = millis }
            return LocalDate(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
        }

        fun now(tz: TimeZone = TimeZone.getDefault()): LocalDate = at(System.currentTimeMillis(), tz)

        /** "2026-12-21" */
        fun parse(s: String): LocalDate {
            val p = s.trim().split('-')
            return of(p[0].toInt(), p[1].toInt(), p[2].toInt())
        }
    }
}

/** Monday = 1 … Sunday = 7, as in java.time. */
enum class DayOfWeek {
    MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY, SATURDAY, SUNDAY;

    val value: Int get() = ordinal + 1

    companion object {
        fun of(v: Int): DayOfWeek = values()[v - 1]
    }
}

/** Minutes after midnight of [millis] in [tz]. */
fun minutesOfDay(millis: Long, tz: TimeZone): Int {
    val c = GregorianCalendar(tz).apply { timeInMillis = millis }
    return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
}
