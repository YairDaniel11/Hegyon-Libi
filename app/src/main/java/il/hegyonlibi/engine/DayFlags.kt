package il.hegyonlibi.engine

import il.hegyonlibi.util.LocalDate
import java.io.DataInputStream
import java.io.InputStream

/** Who is praying and where: what the day's flags depend on besides the date. */
data class Profile(
    val nusach: String = "sfard",          // edot_mizrach | sfard | ashkenaz
    val female: Boolean = false,
    val israel: Boolean = true,
    val withMinyan: Boolean = true,
    val purimDate: String = "fourteenth",  // fourteenth | fifteenth | both
)

/** The halachic flags of one day (rosh_chodesh, skip_tachanun, …), as the Siduron calendar gives them. */
class DayFlags(val date: LocalDate, val flags: Set<String>, val omerDay: Int, private val yomTovThisWeek: Boolean = false,
               private val winterShabbat: Boolean = false) {
    fun has(f: String) = f in flags || f == YOM_TOV_THIS_WEEK && yomTovThisWeek || f == WINTER_SHABBAT && winterShabbat

    companion object {
        /** On מוצאי שבת: a יום טוב, ראש השנה or יום כיפור begins on this night or later, up to Friday. Not a flag of the calendar. */
        const val YOM_TOV_THIS_WEEK = "yom_tov_this_week"
        /** A שבת from שבת בראשית to שבת הגדול. Not a flag of the calendar. */
        const val WINTER_SHABBAT = "winter_shabbat"
    }
}

/**
 * The day flags of every date in range, worked out at build time by the Siduron calendar itself
 * (tools/data/build.js) and stored in flags.bin: a list of flag names, the distinct sets of them,
 * a set for each day in Israel and abroad, the day of the Omer, and the few days where the date
 * of Purim or the nusach change the set.
 */
class FlagTable(input: InputStream) {
    val first: LocalDate
    val days: Int
    private val names: Array<String>
    private val sets: Array<Array<String>>
    private val base: Array<ShortArray>
    private val omer: ByteArray
    /** variant → (il * days + day) → set */
    private val exceptions = HashMap<Int, Int>()

    init {
        DataInputStream(input.buffered()).use { d ->
            require(d.readInt() == 0x464C4731) { "flags.bin: bad header" }
            val y = d.readInt(); val m = d.readUnsignedByte(); val dd = d.readUnsignedByte()
            first = LocalDate.of(y, m, dd)
            days = d.readInt()
            names = Array(d.readUnsignedShort()) { d.readUTF() }
            sets = Array(d.readUnsignedShort()) { Array(d.readUnsignedShort()) { names[d.readUnsignedShort()] } }
            base = Array(2) { ShortArray(days) { d.readUnsignedShort().toShort() } }
            omer = ByteArray(days).also { d.readFully(it) }
            repeat(d.readInt()) {
                val v = d.readUnsignedByte(); val il = d.readUnsignedByte(); val i = d.readInt(); val s = d.readUnsignedShort()
                exceptions[key(v, il, i)] = s
            }
        }
    }

    private fun key(variant: Int, il: Int, day: Int) = (variant * 2 + il) * 100_000 + day

    fun covers(date: LocalDate): Boolean = (date.toEpochDay() - first.toEpochDay()) in 0 until days

    /** The flags of [date] for [p]; null outside the table's range. */
    fun flagsFor(date: LocalDate, p: Profile): DayFlags? {
        val i = (date.toEpochDay() - first.toEpochDay()).toInt()
        if (i < 0 || i >= days) return null
        val il = if (p.israel) 1 else 0
        // the order of VARIANTS in tools/data/build.js
        val purim = when (p.purimDate) { "fifteenth" -> 1; "both" -> 2; else -> 0 }
        val variant = if (p.nusach == "edot_mizrach") 3 + purim else purim
        var set = base[il][i].toInt() and 0xFFFF
        if (variant != 0) exceptions[key(variant, il, i)]?.let { set = it }
        val f = HashSet<String>(sets[set].size + 4)
        f.addAll(sets[set])
        f.add(if (p.female) "gender_female" else "gender_male")
        f.add(if (p.israel) "in_israel" else "not_in_israel")
        if (p.withMinyan) f.add("with_minyan")
        // the night of מוצאי שבת is of the Sunday: that day and the five after it
        val yomTov = "motzaei_shabbat" in f && (i..minOf(i + 5, days - 1)).any { isYomTov(sets[base[il][it].toInt() and 0xFFFF]) }
        return DayFlags(date, f, omer[i].toInt(), yomTov, "shabbat" in f && winter(i, il))
    }

    /** After שמיני עצרת and before פסח: the festival that comes next is פסח, or at the end of the table the last one was not. */
    private fun winter(day: Int, il: Int): Boolean {
        fun set(i: Int) = sets[base[il][i].toInt() and 0xFFFF]
        fun any(i: Int, x: String) = x in set(i) || x == "pesach" && "chol_hamoed_pesach" in set(i)
        if (any(day, "pesach")) return false
        for (i in day until days) {
            if (any(i, "shemini_atzeret")) return false
            if (any(i, "pesach")) return true
        }
        return (day downTo 0).firstOrNull { any(it, "pesach") || any(it, "shemini_atzeret") }?.let { any(it, "shemini_atzeret") } ?: false
    }

    private fun isYomTov(day: Array<String>) = day.any { it in YOM_TOV } && day.none { it.startsWith("chol_hamoed") }

    private companion object {
        val YOM_TOV = setOf("pesach", "shavuot", "sukkot", "shemini_atzeret", "simchat_torah", "rosh_hashanah", "yom_kippur")
    }
}
