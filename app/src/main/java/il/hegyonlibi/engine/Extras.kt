package il.hegyonlibi.engine

import java.io.BufferedReader
import java.io.InputStreamReader

/** The extra prayers and brachot (ברכת המזון, תפילת הדרך …): a port of the plugin's js/extras.js. */
class Extras(private val src: DataSource, private val lib: Library) {
    /** Which verses are shown with te'amim ([Teamim]). */
    @Volatile var teamim: String = Teamim.SOURCE

    /** Names for תפילה לחולה ([Sick]); null: the text as the corpus has it. */
    @Volatile var sick: List<String>? = null

    /** [parted]: the nusachim in which it has more than one section. */
    class Entry(val id: String, val title: String, val category: String, val nusachim: List<String>, val parted: List<String> = emptyList())

    val items: List<Entry> by lazy {
        val s = src.open("extras.txt") ?: return@lazy emptyList()
        BufferedReader(InputStreamReader(s, Charsets.UTF_8)).use { r ->
            r.readLines().filter { it.isNotBlank() }.map { l ->
                val p = l.split('\t')
                Entry(p[0], p[1], p[2], p[3].split(','), p.getOrElse(4) { "" }.split(',').filter { it.isNotEmpty() })
            }
        }
    }

    fun item(id: String) = items.firstOrNull { it.id == id }

    /** The nusach the item is shown in: the user's, else אשכנז, else the first it has. */
    fun nusachFor(item: Entry, nusach: String) = when {
        nusach in item.nusachim -> nusach
        "ashkenaz" in item.nusachim -> "ashkenaz"
        else -> item.nusachim.first()
    }

    fun render(id: String, nusach: String, f: DayFlags): Rendered? {
        val item = item(id) ?: return null
        val segs = lib.segs("extras/$id/${nusachFor(item, nusach)}") ?: return null
        val has: (String) -> Boolean = { f.has(it) }
        val out = ItemList()
        val mode = teamim
        for (s in segs) {
            if (s.kind == 'w' && !has("mashiv_haruach")) continue
            if (s.kind == 'u' && has("mashiv_haruach")) continue
            if (!condPasses(s.cond, has)) continue
            when (s.kind) {
                'h' -> out.header(s.text)
                'i' -> out.add(Item.INSTRUCTION, s.text)
                's', 'w', 'u' -> out.add(Item.SPECIAL, lib.text(s, mode).let { t -> sick?.let { Sick.fill(t, it) } ?: t })
                else -> out.add(Item.PRAYER, lib.text(s, mode))
            }
        }
        return out.rendered()
    }

    companion object {
        fun condPasses(cond: Array<String>, has: (String) -> Boolean): Boolean {
            for (t in cond) if (!evalTag(t, has)) return false
            return true
        }

        fun evalTag(tag: String, has: (String) -> Boolean): Boolean = when (tag) {
            "rh" -> has("rosh_chodesh")
            "chanuka" -> has("chanukah")
            "chanuka1" -> has("chanukah_day_1")
            "purim" -> has("purim")
            "pesach" -> has("pesach") || has("chol_hamoed_pesach")
            "sucot" -> has("sukkot")
            "shacharitTachanun" -> !has("skip_tachanun")
            "noShacharitTachanun" -> has("skip_tachanun")
            "magdil" -> !(has("rosh_chodesh") || has("musaf_day"))
            "migdol" -> has("rosh_chodesh") || has("musaf_day")
            "ayt" -> has("aseret_yemei_teshuva")
            "noayt", "noAyt" -> !has("aseret_yemei_teshuva")
            "gedalya" -> has("fast_gedalia")
            "noGedalya" -> !has("fast_gedalia")
            "israel" -> has("in_israel")
            "sun" -> has("day_sunday")
            "mon" -> has("day_monday")
            "tue" -> has("day_tuesday")
            "wed" -> has("day_wednesday")
            "thu" -> has("day_thursday")
            "fri" -> has("day_friday")
            "noRachel", "threeWeeks" -> false
            else -> true
        }
    }
}
