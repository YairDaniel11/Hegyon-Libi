package il.hegyonlibi.prayer

/** The rows of the home page in the order that was chosen for them. */
object HomeOrder {
    /** All of them, as they stand until something is moved. Not each one is there every day. */
    val ROWS = listOf("shacharit", "mincha", "x:kabbalat_shabbat", "maariv", "omer", "slichot", "page:tehillim", "x:birkat_hamazon", "sec:עלינו לשבח",
        "x:asher_yatzar", "x:tefilat_haderech", "page:more", "page:zmanim", "page:calendar", "page:settings")

    /** Without this one there would be no way back on a phone with no menu key. */
    const val ALWAYS = "page:settings"

    /** [ROWS] by the [saved] order ("a,b,c"). A row that it does not know, from a newer version, stands after the one it follows in [ROWS]. */
    fun of(saved: String): List<String> {
        val out = saved.split(',').filter { it in ROWS }.distinct().toMutableList()
        if (out.isEmpty()) return ROWS
        ROWS.forEachIndexed { i, id -> if (id !in out) out.add(if (i == 0) 0 else out.indexOf(ROWS[i - 1]) + 1, id) }
        return out
    }

    fun hidden(saved: String): Set<String> = saved.split(',').filter { it in ROWS && it != ALWAYS }.toSet()

    /** [order] with [id] in place [to] among the others (0 = first). */
    fun move(order: List<String>, id: String, to: Int): List<String> =
        (order - id).toMutableList().apply { add(to.coerceIn(0, size), id) }
}
