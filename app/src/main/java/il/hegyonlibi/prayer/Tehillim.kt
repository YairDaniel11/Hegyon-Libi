package il.hegyonlibi.prayer

import android.content.Context
import il.hegyonlibi.Day
import il.hegyonlibi.data.Prefs
import il.hegyonlibi.engine.Item
import il.hegyonlibi.engine.Rendered
import il.hegyonlibi.engine.Teamim
import il.hegyonlibi.util.Gematria
import il.hegyonlibi.util.LocalDate
import il.hegyonlibi.zmanim.ZmanimCalc

/**
 * ספר תהילים: whole, by chapter, by its five books, and the portion of the day: by the month, by the week,
 * or by days that are counted, a book or a number of chapters on each.
 * The text is assets/psalms.txt (tools/data/psalms.js makes it).
 *
 * What is opened has an id: teh:today, teh:all, teh:book:1 to 5 and teh:ch:1 to 150.
 */
object Tehillim {
    const val ID_ALL = "teh:all"

    val MODES = listOf("month" to "לפי ימי החודש", "week" to "לפי ימי השבוע", "books" to "ספר בכל יום", "count" to "מספר פרקים ביום")

    /** "count:5:113": five chapters a day, from chapter 113 on the first day to the end, and then from the beginning. */
    fun ofCount(chapters: Int, first: Int = 1) = "count:$chapters:$first"
    fun countOf(mode: String): Int? = if (mode.startsWith("count:")) mode.split(':')[1].toIntOrNull()?.takeIf { it in 1..150 } else null
    private fun firstOf(mode: String) = mode.split(':').getOrNull(2)?.toIntOrNull()?.takeIf { it in 1..150 } ?: 1

    /** Verses of one chapter that are said together; the whole of it unless [verses] says otherwise. */
    data class Part(val ch: Int, val verses: IntRange = 1..Int.MAX_VALUE)

    /** "1-9 10-17 119:1-96": portions with a space between them, each of chapters, or of verses of one chapter. */
    internal fun portions(s: String): List<List<Part>> = s.split(' ').map { portion ->
        val range = portion.substringAfter(':').split('-').map { it.toInt() }.let { it.first()..it.last() }
        if (':' in portion) listOf(Part(portion.substringBefore(':').toInt(), range)) else range.map { Part(it) }
    }

    /** The division printed in every ספר תהילים for the thirty days of the month; קיט is said in two. */
    internal val BY_MONTH = portions("1-9 10-17 18-22 23-28 29-34 35-38 39-43 44-48 49-54 55-59 " +
        "60-65 66-68 69-71 72-76 77-78 79-82 83-87 88-89 90-96 97-103 " +
        "104-105 106-107 108-112 113-118 119:1-96 119:97-176 120-134 135-139 140-144 145-150")

    /** And for the week, from Sunday. */
    internal val BY_WEEK = portions("1-29 30-50 51-72 73-89 90-106 107-119 120-150")

    /** Each book ends in a blessing: מא, עב, פט, קו, and the last with the whole. */
    internal val BY_BOOK = portions("1-41 42-72 73-89 90-106 107-150")

    private val ORDINALS = "ראשון שני שלישי רביעי חמישי שישי שבת".split(' ')

    /** The letter that each eight verses of קיט begin with. */
    private const val ALEF_BET = "אבגדהוזחטיכלמנסעפצקרשת"

    fun hebNum(n: Int): String = Gematria.format(n)

    /** The portions of a division that counts days, one after the other; null for those of the month and the week. */
    fun counted(mode: String): List<List<Part>>? =
        if (mode == "books") BY_BOOK else countOf(mode)?.let { n -> (1..150).chunked(n) { c -> c.map { Part(it) } } }

    /** Which of [size] portions is said on [day], when the first of them was said on [from] (days since 1970). After the last comes the first again. */
    internal fun turn(day: Long, from: Int, size: Int): Int = (((day - from) % size + size) % size).toInt()

    /** The name of the day and its portion. */
    fun today(day: Day, p: Prefs): Pair<String, List<Part>> = on(day.civil, day.place.israel, p.tehillimMode, p.tehillimFrom)

    fun on(date: LocalDate, israel: Boolean, mode: String, from: Int): Pair<String, List<Part>> {
        counted(mode)?.let { all ->
            countOf(mode)?.let { n ->
                // the first time through, from the chapter that was chosen; only then does the whole book turn
                val rest = (firstOf(mode)..150).chunked(n) { c -> c.map { Part(it) } }
                val day = date.toEpochDay() - from
                val parts = if (day in rest.indices) rest[day.toInt()] else all[turn(day, if (day < 0) 0 else rest.size, all.size)]
                return chapters(parts) to parts
            }
            val i = turn(date.toEpochDay(), from, all.size)
            return "ספר ${ORDINALS[i]}" to all[i]
        }
        return if (mode == "week") (date.dayOfWeek.value % 7).let { "יום ${ORDINALS[it]}" to BY_WEEK[it] }
        else ZmanimCalc.jewishCalendar(date, israel).let {
            "יום ${hebNum(it.jewishDayOfMonth)} לחודש" to ofMonth(it.jewishDayOfMonth, it.daysInJewishMonth)
        }
    }

    /** "פרק ה", "פרקים א–ה". */
    fun chapters(parts: List<Part>): String =
        if (parts.first().ch == parts.last().ch) "פרק ${hebNum(parts.first().ch)}" else "פרקים ${hebNum(parts.first().ch)}–${hebNum(parts.last().ch)}"

    /** A month of 29 days ends with the portions of both days. */
    internal fun ofMonth(day: Int, length: Int): List<Part> =
        if (day == length) BY_MONTH.drop(day - 1).flatten() else BY_MONTH[day - 1]

    /** The title and the text of [id], or null when there is no such thing. */
    fun open(ctx: Context, p: Prefs, day: Day, id: String): Pair<String, Rendered>? {
        val what = id.removePrefix("teh:").substringBefore(':')
        val n = id.substringAfterLast(':').toIntOrNull() ?: 0
        val (title, parts) = when {
            what == "today" -> today(day, p).let { "תהילים · ${it.first}" to it.second }
            what == "all" -> "ספר תהילים" to BY_BOOK.flatten()
            what == "book" && n in 1..5 -> "תהילים · ספר ${ORDINALS[n - 1]}" to BY_BOOK[n - 1]
            what == "ch" && n in 1..150 -> "תהילים · פרק ${hebNum(n)}" to listOf(Part(n))
            else -> return null
        }
        return title to lay(chapters(ctx), parts, p.teamim != Teamim.NONE)
    }

    /** A line for a verse, under a heading for each chapter and, in קיט, for each letter; the list of sections has them all. */
    internal fun lay(book: List<List<String>>, parts: List<Part>, teamim: Boolean): Rendered {
        val lines = ArrayList<Item>()
        val sections = ArrayList<Int>()
        fun heading(kind: Char, words: String) { sections += lines.size; lines += Item(kind, listOf(words)) }
        for (part in parts) {
            heading(Item.HEADER, "פרק ${hebNum(part.ch)}")
            book[part.ch - 1].forEachIndexed { i, verse ->
                if (i + 1 !in part.verses) return@forEachIndexed
                if (part.ch == 119 && i % 8 == 0) heading(Item.INSTRUCTION, "אות ${ALEF_BET[i / 8]}")
                lines += Item(Item.PRAYER, listOf("(${hebNum(i + 1)}) ${if (teamim) verse else Teamim.strip(verse)}"))
            }
        }
        return Rendered(lines, sections)
    }

    private var book: List<List<String>>? = null

    /** Read once, at the first opening. */
    @Synchronized private fun chapters(ctx: Context): List<List<String>> = book ?: read(
        ctx.assets.open("psalms.txt").bufferedReader().use { it.readText() }).also { book = it }

    internal fun read(text: String): List<List<String>> = text.trim().split("\n\n").map { it.split('\n') }
}
