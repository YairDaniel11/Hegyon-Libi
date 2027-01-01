package il.hegyonlibi.engine

/**
 * The rites (נוסחים) of the app. [PARTIAL]: a rite whose source does not have every prayer. What it
 * lacks is said to be missing, and never shown in the words of another rite as if they were its own.
 *
 * [HAGRA] is אשכנז with changes (tools/data/hagra.js): what does not change in it is shown as in אשכנז,
 * with no note, and what is not said in it at all ([has]) is not offered.
 */
object Rites {
    const val BALADI = "teiman_baladi"
    const val HAGRA = "hagra"

    val NAMES = listOf("sfard" to "ספרד", "ashkenaz" to "אשכנז", HAGRA to "הגר\"א", "edot_mizrach" to "עדות המזרח", BALADI to "תימן (בלדי)")
    val PARTIAL = setOf(BALADI)

    /** A line of the menu of the rites: a rite, or several that are chosen in a menu of their own. No id: there is no text of it yet. */
    class Group(val label: String, val rites: List<Pair<String?, String>>)

    val GROUPS = listOf(
        Group("אשכנז", listOf("ashkenaz" to "אשכנז", HAGRA to "נוסח הגר\"א")),
        Group("ספרד", listOf("sfard" to "ספרד")),
        Group("עדות המזרח", listOf("edot_mizrach" to "עדות המזרח")),
        Group("נוסח תימן", listOf(BALADI to "בלדי", null to "שאמי")))

    /** Whether the extra prayer [extra] belongs in [nusach]. */
    fun has(nusach: String, extra: String) = !(nusach == HAGRA && extra == "kabbalat_shabbat")

    fun name(nusach: String) = NAMES.firstOrNull { it.first == nusach }?.second ?: nusach

    /** A page for a prayer the rite does not have. */
    fun missing(nusach: String): Rendered = ItemList().apply {
        add(Item.INSTRUCTION, "התפילה הזאת עוד לא נמצאת בסידור בנוסח ${name(nusach)}.")
        add(Item.INSTRUCTION, "המקור שממנו נלקח הנוסח לא כולל אותה. בהגדרות, תחת \"נוסח\", אפשר לעבור לנוסח אחר.")
    }.rendered()

    /** [r] is in the words of [shown], for one who prays in [nusach]: said in its first line. */
    fun inOther(r: Rendered, nusach: String, shown: String): Rendered {
        val line = Item(Item.INSTRUCTION, listOf("נוסח ${name(nusach)} לא נמצא במקור. מוצג כאן נוסח ${name(shown)}."))
        return Rendered(listOf(line) + r.items, r.nav.map { it + 1 }, r.start)
    }
}
