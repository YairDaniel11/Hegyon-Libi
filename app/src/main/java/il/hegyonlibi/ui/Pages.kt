package il.hegyonlibi.ui

import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import il.hegyonlibi.Catalog
import il.hegyonlibi.MainActivity
import il.hegyonlibi.R
import il.hegyonlibi.data.Mine
import il.hegyonlibi.prayer.HomeOrder
import il.hegyonlibi.prayer.Tehillim
import il.hegyonlibi.util.Gematria

/** A page of rows under a title bar, with soft keys at the bottom. */
abstract class ListPage(act: MainActivity, private val title: String) : Page(act) {
    open val sub: String? get() = null
    open val keys: Triple<String, String, String> get() = Triple("בחירה", "", "חזרה")
    abstract fun fill(c: LinearLayout)

    override fun build(): View {
        val (frame, content) = ui.page(title, sub, { back() }, keys = keys)
        fill(content)
        return frame
    }

    fun add(c: LinearLayout, v: View) = c.addView(v, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = ui.dp(3) })
}

/**
 * Tehillim: the day's portion, where you stopped, the whole book, one chapter (by number or by
 * letters), and the five books. The letters of קי״ט are the sections of that chapter, and the
 * daily division is in the settings.
 */
class TehillimPage(act: MainActivity) : ListPage(act, "תהילים") {
    override fun fill(c: LinearLayout) {
        val today = runCatching { Tehillim.today(act.day(), p).first }.getOrDefault("")
        add(c, ui.row("תהילים יומי", today, null, "t:today") { act.open("teh:today") })
        add(c, ui.row("המשך מהמקום שעצרת", "פרק ${Tehillim.hebNum(p.tehillimLast)}", null, "t:cont") { act.open("teh:all") })
        add(c, ui.row("ספר התהילים", "מההתחלה", null, "t:all") { act.open("teh:all", "פרק א") })
        add(c, ui.row("פרק מסוים", "לפי מספר או אותיות", null, "t:num") {
            ui.input("איזה פרק?", "", "113 או קיג", okLabel = "פתיחה", digits = true) { s ->
                val n = Gematria.parse(s)
                if (n == null || n !in 1..150) { ui.toast("פרק בין 1 ל-150, או בין א ל-קנ"); false }
                else { act.open("teh:ch:$n"); true }
            }
        })
        c.addView(ui.header("חמשת הספרים"))
        val names = listOf("ראשון", "שני", "שלישי", "רביעי", "חמישי")
        val ranges = listOf("א–מא", "מב–עב", "עג–פט", "צ–קו", "קז–קנ")
        for (b in 1..5) add(c, ui.row("ספר ${names[b - 1]}", "פרקים ${ranges[b - 1]}", null, "t:b$b") { act.open("teh:book:$b") })
    }
}

/** All the other prayers and blessings: what belongs to this day, those of the user, then all by category. */
class MorePage(act: MainActivity) : ListPage(act, "עוד תפילות וברכות") {
    override fun fill(c: LinearLayout) {
        val items = il.hegyonlibi.Siddur.extras.items
        val today = Catalog.forToday(p.nusach, act.day()).mapNotNull { id -> items.firstOrNull { it.id == id } }
        if (today.isNotEmpty()) {
            c.addView(ui.header("שייך להיום"))
            today.forEach { e -> add(c, ui.row(e.title.substringBefore(" ("), null, null, "today:${e.id}") { act.open("x:${e.id}") }) }
            c.addView(ui.header("הכול"))
        }
        add(c, ui.row("התפילות שלי", null, null, "x:mine") { act.go("page:mine") })
        // קבלת שבת is only among what belongs to today
        items.filter { "x:" + it.id != Catalog.KABBALAT_SHABBAT }.groupBy { it.category }.forEach { (cat, list) ->
            c.addView(ui.header(cat))
            list.forEach { e ->
                val title = e.title.substringBefore(" (")
                val sub = e.title.substringAfter(" (", "").removeSuffix(")").ifEmpty { null }
                add(c, ui.row(title, sub, null, "x:${e.id}") { act.open("x:${e.id}") })
            }
        }
    }
}

/** The prayers of the user, to read only. They are added and changed in the settings ([MineEditPage]). */
class MinePage(act: MainActivity) : ListPage(act, "התפילות שלי") {
    override val keys get() = Triple("פתיחה", "", "חזרה")
    override fun fill(c: LinearLayout) {
        val all = Mine.all(act)
        if (all.isEmpty()) c.addView(ui.note("עוד אין כאן תפילות. מוסיפים אותן בהגדרות, תחת \"התפילות שלי\"."))
        all.forEach { e -> add(c, ui.row(e.title, firstLine(e), null, "mine:${e.id}") { act.open("mine:${e.id}") }) }
    }

    companion object {
        fun firstLine(e: Mine.Entry): String? = e.text.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.trimStart('#')?.trim()?.take(60)
    }
}

/** The user's prayers in the settings: add, open, change, move in the list, remove. */
class MineEditPage(act: MainActivity) : ListPage(act, "ניהול התפילות שלי") {
    override fun fill(c: LinearLayout) {
        add(c, ui.row("＋ הוספת תפילה חדשה", null, null, "mine:add") { edit(null) })
        val all = Mine.all(act)
        c.addView(ui.note(if (all.isEmpty()) "עוד לא הוספת תפילות. אפשר להוסיף כל תפילה או קטע שאומרים בקביעות." else "לחיצה על תפילה: צפייה, עריכה, שינוי מקום ומחיקה."))
        all.forEachIndexed { at, e ->
            add(c, ui.row("${at + 1}. ${e.title}", MinePage.firstLine(e), null, "mine:${e.id}") {
                val acts = ArrayList<Pair<String, () -> Unit>>()
                acts += "צפייה" to { act.open("mine:${e.id}") }
                acts += "עריכה" to { edit(e) }
                if (all.size > 1) acts += "שינוי המקום ברשימה" to { move(all, at) }
                acts += "מחיקה" to {
                    ui.confirm("מחיקה", "למחוק את \"${e.title}\"? אי אפשר לבטל.", "מחיקה") { Mine.remove(act, e.id); act.rebuild(this) }
                    Unit
                }
                ui.choose(e.title, acts.map { it.first }) { i -> acts[i].second() }
            })
        }
    }

    /** One pick puts the prayer in its new place, however long the list is. */
    private fun move(all: List<Mine.Entry>, from: Int) {
        val others = all.filterIndexed { i, _ -> i != from }
        val places = listOf("ראשונה ברשימה") + others.map { "אחרי: ${it.title}" }
        ui.choose("איפה תופיע \"${all[from].title}\"?", places, from) { to ->
            Mine.move(act, all[from].id, to)
            act.rebuild(this)
        }
    }

    private fun edit(e: Mine.Entry?) {
        ui.input("שם התפילה", e?.title ?: "", "למשל: תפילה לפרנסה", okLabel = "המשך") { title ->
            if (title.isBlank()) { ui.toast("צריך שם"); false } else {
                ui.input(title.trim(), e?.text ?: "", "הטקסט", multiline = true, help = "שורה שמתחילה ב-# היא כותרת") { text ->
                    if (text.isBlank()) { ui.toast("צריך טקסט"); false } else {
                        Mine.put(act, Mine.Entry(e?.id ?: Mine.newId(), title.trim(), text.trim()))
                        act.rebuild(this); true
                    }
                }
                true
            }
        }
    }
}

/** The section that each prayer opens at. Its sections are those of today. */
class StartPage(act: MainActivity) : ListPage(act, "מאיפה נפתחת כל תפילה") {
    override fun fill(c: LinearLayout) {
        c.addView(ui.note("כל תפילה נפתחת מההתחלה, אלא אם בחרת כאן קטע. ביום שהקטע לא נאמר, היא נפתחת מההתחלה. המקש 1 חוזר תמיד לתחילת התפילה."))
        val extras = il.hegyonlibi.Siddur.extras
        val ids = il.hegyonlibi.Siddur.SERVICE_NAMES.keys + Catalog.extras(p.nusach).filter { extras.nusachFor(it, p.nusach) in it.parted }.map { "x:" + it.id } +
            Mine.all(act).filter { e -> Catalog.mineRendered(e.text).nav.any { it > 0 } }.map { "mine:" + it.id }
        for (id in ids) add(c, ui.row(Catalog.titleOf(act, id), null, p.startOf(id)?.first?.let { bare(it) } ?: "ההתחלה", "start:$id") { pick(id) })
    }

    /** A name as it is in a list: without vowels it is easier to read small. */
    private fun bare(s: String) = Companion.bare(s)

    companion object { fun bare(s: String) = s.replace(Regex("<[^>]*>|[\u0591-\u05C7]"), "").trim() }

    private fun pick(id: String) {
        kotlin.concurrent.thread(name = "sections") {
            val o = runCatching { Catalog.open(act, p, act.day(), id) }.getOrNull()
            act.runOnUiThread {
                if (act.top() !== this || act.isFinishing) return@runOnUiThread
                // the first section is the beginning itself
                val names = o?.rendered?.sections.orEmpty()
                if (names.size < 2) { ui.toast("אין בה קטעים היום"); return@runOnUiThread }
                val now = p.startOf(id)?.let { (n, nth) -> il.hegyonlibi.engine.Sections.find(names, n, nth) }?.coerceAtLeast(0) ?: 0
                ui.choose(Catalog.titleOf(act, id), listOf("ההתחלה") + names.drop(1).map { bare(it) }, now, numbered = true) { i ->
                    if (i == 0) p.setStart(id, null) else p.setStart(id, names[i], names.take(i).count { bare(it) == bare(names[i]) })
                }
            }
        }
    }
}

/** The rows of the home page: another place for each, or not at all. The prayer of this hour stays on top. */
class HomeRowsPage(act: MainActivity) : ListPage(act, "סידור המסך הראשי") {
    override fun fill(c: LinearLayout) {
        val order = HomeOrder.of(p.homeOrder)
        val hidden = HomeOrder.hidden(p.homeHidden)
        c.addView(ui.note("התפילה של עכשיו תמיד ראשונה. לחיצה על שורה מעבירה אותה למקום אחר או מסתירה אותה."))
        for (id in order.filter(::inRite)) add(c, ui.row(Catalog.titleOf(act, id), WHEN[id], if (id in hidden) "מוסתר" else null, "hr:$id") {
            val acts = ArrayList<Pair<String, () -> Unit>>()
            acts += "שינוי המקום" to { move(order, id) }
            if (id != HomeOrder.ALWAYS) acts += (if (id in hidden) "הצגה" else "הסתרה") to { p.homeHidden = (if (id in hidden) hidden - id else hidden + id).joinToString(",") }
            ui.choose(Catalog.titleOf(act, id), acts.map { it.first }) { i -> acts[i].second() }
        })
        add(c, ui.row("חזרה לסדר הרגיל", null, null, "hr:reset") { p.homeOrder = ""; p.homeHidden = "" })
    }

    private fun move(order: List<String>, id: String) {
        // a row that the rite does not have keeps its place, and is not named
        val others = (order - id).filter(::inRite)
        val places = listOf("ראשונה ברשימה") + others.map { "אחרי: ${Catalog.titleOf(act, it)}" }
        ui.choose("איפה תופיע \"${Catalog.titleOf(act, id)}\"?", places, order.filter(::inRite).indexOf(id)) { at ->
            val to = if (at == 0) 0 else (order - id).indexOf(others[at - 1]) + 1
            p.homeOrder = HomeOrder.move(order, id, to).joinToString(",")
        }
    }

    private fun inRite(id: String) = il.hegyonlibi.engine.Rites.has(p.nusach, id.removePrefix("x:"))

    private companion object {
        /** Rows that are not there every day. */
        val WHEN = mapOf("x:kabbalat_shabbat" to "רק ביום שישי ובליל שבת", "omer" to "רק בימי הספירה", "slichot" to "רק בימי הסליחות, בנוסח אשכנז ובנוסח הגר\"א")
    }
}

/** Choose what keys 1–9 open on the home page. */
class KeysPage(act: MainActivity) : ListPage(act, "מקשי קיצור") {
    override val sub get() = "מה כל מקש פותח במסך הראשי. 0 פותח תמיד את התפילה של עכשיו."
    override fun fill(c: LinearLayout) {
        val choices = Catalog.choices(act)
        for (d in 1..9) {
            val cur = p.homeKey(d)
            add(c, ui.row("מקש $d", null, cur?.let { Catalog.titleOf(act, it) } ?: "ללא", "key:$d") {
                val opts = listOf<Pair<String?, String>>(null to "ללא") + choices
                ui.choose("מקש $d", opts.map { it.second }, opts.indexOfFirst { it.first == cur }) { i -> p.setHomeKey(d, opts[i].first) }
            })
        }
        add(c, ui.row("חזרה לברירת המחדל", null, null, "key:reset") { p.homeKeys = il.hegyonlibi.data.Prefs.DEFAULT_KEYS })
    }
}

/** The app in a few words, what the keys do in a prayer, and the credits in a window of their own. */
class AboutPage(act: MainActivity) : ListPage(act, "אודות") {
    override val keys get() = Triple("פתיחה", "", "חזרה")

    override fun fill(c: LinearLayout) {
        val t = ui.t
        val v = runCatching { act.packageManager.getPackageInfo(act.packageName, 0).versionName }.getOrDefault("")
        val wide = LinearLayout.LayoutParams.MATCH_PARENT
        val high = LinearLayout.LayoutParams.WRAP_CONTENT

        val card = ui.vertical().apply {
            gravity = Gravity.CENTER_HORIZONTAL
            background = ui.rounded(Ui.blend(t.surface, t.accent, if (t.dark) 0.16f else 0.08f), t.radius)
            setPadding(ui.dp(12), ui.dp(14), ui.dp(12), ui.dp(14))
        }
        card.addView(ImageView(act).apply { setImageResource(R.mipmap.ic_launcher) }, LinearLayout.LayoutParams(ui.dp(56), ui.dp(56)))
        fun line(s: String, sp: Float, color: Int, bold: Boolean = false) = card.addView(ui.text(s, sp, color, bold = bold).apply {
            gravity = Gravity.CENTER; setPadding(0, ui.dp(5), 0, 0)
        }, LinearLayout.LayoutParams(wide, high))
        line("הגיון ליבי", ui.titleSp + 5, t.text, bold = true)
        line("גרסה $v", ui.subSp + 0.5f, t.sub)
        line("סידור לאנדרואיד, גם לטלפונים עם מקשים. עובד בלי אינטרנט.", ui.bodySp, t.text)
        c.addView(card, LinearLayout.LayoutParams(wide, high).apply { bottomMargin = ui.dp(6) })

        add(c, ui.row("קרדיטים", "מקורות התפילות, הזמנים והגופנים", "›", "about:credits") { credits() })

        c.addView(ui.header("המקשים בתפילה"))
        for ((key, what) in keys(p.arrowsPage)) {
            val r = ui.horizontal().apply { setPadding(ui.dp(ui.padH), ui.dp(3), ui.dp(ui.padH), ui.dp(3)) }
            r.addView(ui.text(key, ui.subSp + 0.5f, t.text, bold = true, lines = 1).apply {
                gravity = Gravity.CENTER
                background = ui.rounded(Ui.blend(t.surface, t.text, if (t.dark) 0.14f else 0.09f), 8)
                setPadding(ui.dp(6), ui.dp(4), ui.dp(6), ui.dp(4))
            }, LinearLayout.LayoutParams(ui.dp(66), high))
            r.addView(ui.text(what, ui.bodySp, t.text).apply { setPadding(ui.dp(10), 0, ui.dp(10), 0) }, LinearLayout.LayoutParams(0, high, 1f))
            c.addView(r, LinearLayout.LayoutParams(wide, high))
        }
    }

    private fun credits() {
        val col = ui.vertical()
        col.addView(ui.note("האפליקציה חינמית, ללא מטרות רווח."))
        col.addView(ui.header("טקסטי התפילות"))
        col.addView(ui.text("אורי הולנדר, אתר תפילון. מכאן שחרית, מנחה וערבית של חול ורוב התוספות והברכות.", ui.bodySp - 1, ui.t.text).apply {
            setPadding(ui.dp(ui.padH), 0, ui.dp(ui.padH), ui.dp(4))
        })
        add(col, ui.row("כניסה לאתר תפילון", null, "tfilon.com", "credit:tfilon") { site("https://tfilon.com") })
        for ((title, text) in CREDITS) {
            col.addView(ui.header(title))
            col.addView(ui.text(text, ui.bodySp - 1, ui.t.text).apply { setPadding(ui.dp(ui.padH), 0, ui.dp(ui.padH), ui.dp(4)) })
        }
        ui.read("קרדיטים", col)
    }

    /** In the phone's browser. A phone without one: the address is on the row, to open elsewhere. */
    private fun site(url: String) {
        android.util.Log.i("hegyon", "[hegyon] site $url")
        runCatching { act.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
            .onFailure { ui.toast("אין במכשיר דפדפן. הכתובת: ${url.substringAfter("//")}") }
    }

    private companion object {
        fun keys(arrowsPage: Boolean) = listOf(
            (if (arrowsPage) "2 / 8" else "▲ ▼") to "גלילה. לחיצה ארוכה ממשיכה לגלול",
            (if (arrowsPage) "▲ ▼" else "2 / 8") to "דף למעלה, דף למטה",
            "◀ או 4" to "הקטע הבא",
            "▶ או 6" to "הקטע הקודם",
            "5" to "רשימת הקטעים, גם במקש התפריט. בתוכה מספר פותח את הקטע שלו",
            "5 ארוך" to "תפריט מהיר: מצב לילה, רטט או שקט, שמירת ערנות, מסך מלא, קטע פתיחה וגופן",
            "# *" to "הגדלה והקטנה של האותיות",
            "0" to "גלילה אוטומטית",
            "1 / 3" to "לתחילת התפילה, לסוף התפילה",
            "7 / 9" to "פחות אור, יותר אור (במצב לילה)",
        )

        /** The same as in README.md, in short. */
        val CREDITS = listOf(
            // an address or a Latin name has a line of its own: beside Hebrew its brackets change places
            "הקוד" to "האפליקציה התחילה כפורק של Imrei-Pi, ומאז נכתבה מחדש.\ngithub.com/tp-yp/Imrei-Pi",
            "איסוף הנוסחים וכללי הימים" to "\"סידורון\", תוסף לאוצריא, ודרכו הגיעו גם הטקסטים של תפילון.\ngithub.com/Y-PLONI/siduron_plugin\nשאר המקורות שלו: ספריית אוצריא וסידור של RefaelGamliel.\nsmart-siddur",
            "נוסח תימן (בלדי)" to "ויקיטקסט, מאת עורכי ויקיטקסט, ברישיון CC BY-SA 4.0.\nhe.wikisource.org\nהמילים והניקוד כמו במקור. מה שחסר בשני המקורות חסר גם כאן.",
            "התכלאל, נוסח תימן (בלדי)" to "התכלאל באדיבות \"אור ההלכה\" 02-6420535\nמכאן ההלל, מוסף, קריאת התורה, ספירת העומר, סדר מוצאי שבת, ההבדלה, תפילת הדרך, בורא נפשות ועל הנסים של פורים בברכת המזון.",
            "תהילים" to "תנ\"ך עם טעמי המקרא, דרך Sefaria, נחלת הכלל.\ntanach.us",
            "טעמי המקרא" to "בפסוקי התפילות: \"מקרא על פי המסורה\", ויקיטקסט, דרך Sefaria, ברישיון CC BY-SA. נבחרו רק הפסוקים שבתפילה.",
            "לוח השנה והזמנים" to "לוח השנה העברי, בזמן הבנייה, ברישיון GPLv2: hebcal.\nזמני היום, ברישיון LGPL 2.1: KosherJava Zmanim.\nמיקומי הערים, ברישיון CC BY 4.0: GeoNames.\ngeonames.org",
            "גופנים ברישיון SIL OFL 1.1" to "David Libre: Ismar David, Meir Sadan and others\nFrank Ruhl Libre: Yanek Iontef\nNoto Serif Hebrew: Monotype\nNoto Rashi Hebrew: Borys Kosmynka\nEzra SIL: SIL International\nMiriam Libre: Michal Sahar\nArimo: Steve Matteson\nAlef: HaGilda, Mushon Zer-Aviv\nHeebo: Oded Ezer\nAssistant: Ben Nathan, Paul Hunt\nRubik: Hubert and Fischer",
            "גופנים ברישיון GPL 2 עם חריגת גופנים" to "הדסים, שופר וכתר. מאת Yoram Gnat, פרויקט Culmus.",
        )
    }
}
