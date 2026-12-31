package il.hegyonlibi.prayer

import il.hegyonlibi.Siddur
import il.hegyonlibi.engine.DayFlags
import il.hegyonlibi.engine.Rites
import il.hegyonlibi.util.LocalDate

/**
 * The prayers of שבת on another day, for a section that is not said today ("נשמת כל חי", "לכה דודי").
 * Their ids are "shabbat:" and the id of the prayer; they are those of the next שבת that is no festival.
 */
object OnShabbat {
    const val PREFIX = "shabbat:"
    private const val EVE = "kabbalat_shabbat"

    /** Where to look: in [prayer] alone, or in all of them in their order. קבלת שבת is a part of ערבית, where the rite has it. */
    fun ids(prayer: String?, nusach: String): List<String> {
        val eve = if (Rites.has(nusach, EVE)) listOf("x:$EVE") else emptyList()
        return when (prayer) {
            null -> eve + listOf(Siddur.MAARIV, Siddur.SHACHARIT, Siddur.MINCHA)
            Siddur.MAARIV -> eve + Siddur.MAARIV
            Siddur.SHACHARIT, Siddur.MINCHA -> listOf(prayer)
            else -> emptyList()
        }.map { PREFIX + it }
    }

    /** The day of the next שבת from [from] on, by [flags]. */
    fun next(from: LocalDate, flags: (LocalDate) -> DayFlags?): DayFlags? =
        (0L until 50L).firstNotNullOfOrNull { i ->
            flags(from.plusDays(i))?.takeIf { f -> f.has("shabbat") && (f.isCholHamoed() || FESTIVALS.none { f.has(it) }) }
        }

    private fun DayFlags.isCholHamoed() = has("chol_hamoed_pesach") || has("chol_hamoed_sukkot")
    private val FESTIVALS = listOf("pesach", "shavuot", "sukkot", "shemini_atzeret", "simchat_torah", "rosh_hashanah", "yom_kippur")
}
