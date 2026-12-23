package il.hegyonlibi.zmanim

import il.hegyonlibi.util.LocalDate

/** On which days of the week a reminder comes: 1 = Sunday to 7 = שבת. Written "SOF_SHMA_GRA:6,SUNSET:12345"; what is not written comes every day. */
object ReminderDays {
    val ALL: Set<Int> = (1..7).toSet()
    val NAMES = listOf("יום ראשון", "יום שני", "יום שלישי", "יום רביעי", "יום חמישי", "יום שישי", "שבת")
    private val SHORT = listOf("א׳", "ב׳", "ג׳", "ד׳", "ה׳", "ו׳", "שבת")

    fun of(date: LocalDate): Int = date.dayOfWeek.value % 7 + 1

    fun get(all: String, key: String): Set<Int> =
        all.split(',').firstOrNull { it.startsWith("$key:") }?.substringAfter(':')?.mapNotNull { c -> (c - '0').takeIf { it in 1..7 } }?.toSet()
            ?.takeIf { it.isNotEmpty() } ?: ALL

    /** [all] with other days for [key]. */
    fun with(all: String, key: String, days: Set<Int>): String {
        val rest = all.split(',').filter { it.contains(':') && !it.startsWith("$key:") }
        val own = if (days.isEmpty() || days == ALL) emptyList() else listOf("$key:" + days.sorted().joinToString(""))
        return (rest + own).joinToString(",")
    }

    /** "כל יום", "יום שישי", "א׳ עד ה׳", "ב׳, ה׳". */
    fun label(days: Set<Int>): String {
        val d = days.sorted()
        return when {
            days == ALL || d.isEmpty() -> "כל יום"
            d.size == 1 -> NAMES[d[0] - 1]
            d.size > 2 && d.last() - d.first() == d.size - 1 -> "${SHORT[d.first() - 1]} עד ${SHORT[d.last() - 1]}"
            else -> d.joinToString(", ") { SHORT[it - 1] }
        }
    }
}
