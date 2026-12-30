package il.hegyonlibi.ui

import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import il.hegyonlibi.Catalog
import il.hegyonlibi.Day
import il.hegyonlibi.MainActivity
import il.hegyonlibi.Siddur
import il.hegyonlibi.Today
import il.hegyonlibi.prayer.HomeOrder
import il.hegyonlibi.prayer.Tehillim
import il.hegyonlibi.zmanim.ZmanimCalc

/**
 * The first page: the Hebrew date, the prayer of this hour in a large card, and everything
 * else below it. Keys 1–9 open what the settings assign to them, 0 the prayer of this hour.
 */
class HomePage(act: MainActivity, private val look: Ui? = null) : Page(act) {
    /** With [look]: only a picture of this page in another theme (ThemePicture). */
    override val ui: Ui get() = look ?: super.ui
    private class Entry(val id: String, val title: String, val sub: String? = null)
    private var builtFor: String = ""
    private var nextAt = 0L
    private fun stamp(d: Day) = d.current + d.day + d.untilLabel

    /** The next time has passed while the page is seen: it shows the one after it. */
    private val main = Handler(Looper.getMainLooper())
    private val turn = Runnable { onResume() }
    private fun waitForNext() {
        main.removeCallbacks(turn)
        main.postDelayed(turn, (nextAt - System.currentTimeMillis() + 500).coerceIn(1000L, 3600_000L))
    }

    private fun entries(day: Day): List<Entry> {
        val out = ArrayList<Entry>()
        for (svc in listOf(Siddur.SHACHARIT, Siddur.MINCHA, Siddur.MAARIV)) {
            if (svc == Siddur.MAARIV && Catalog.isKabbalatShabbat(p.nusach, day)) out += Entry(Catalog.KABBALAT_SHABBAT, "קבלת שבת")
            if (svc == day.current) continue
            val sub = if (svc == Siddur.MAARIV) Catalog.nightLabel(day.nightFlags).ifEmpty { null } else null
            out += Entry(svc, Siddur.SERVICE_NAMES[svc]!!, sub)
        }
        Catalog.omerDay(day).takeIf { it > 0 }?.let { out += Entry("omer", "ספירת העומר", "היום ${Tehillim.hebNum(it)} לעומר") }
        if (Catalog.slichotKey(p, day) != null) out += Entry("slichot", "סליחות")
        out += Entry("page:tehillim", "תהילים", runCatching { "היום: " + Tehillim.today(day, p).first }.getOrNull())
        out += Entry("x:birkat_hamazon", "ברכת המזון")
        out += Entry("sec:עלינו לשבח", "עלינו לשבח")
        out += Entry("x:asher_yatzar", "אשר יצר")
        out += Entry("x:tefilat_haderech", "תפילת הדרך")
        out += Entry("page:more", "עוד תפילות וברכות")
        out += Entry("page:zmanim", "זמני היום", day.place.name)
        out += Entry("page:calendar", "לוח שנה")
        out += Entry("page:settings", "הגדרות")
        val order = HomeOrder.of(p.homeOrder)
        val hidden = HomeOrder.hidden(p.homeHidden)
        return out.filter { it.id !in hidden }.sortedBy { order.indexOf(it.id) }
    }

    private fun digitOf(id: String): Int? = (1..9).firstOrNull { p.homeKey(it) == id }

    override fun build(): View {
        val t = ui.t
        val day = act.day()
        builtFor = stamp(day)
        nextAt = day.nextAt
        val frame = ui.vertical().apply { setBackgroundColor(t.bg) }

        // the date
        val head = ui.horizontal().apply {
            setBackgroundColor(t.surface)
            setPadding(ui.dp(ui.padH), ui.dp(8), ui.dp(ui.padH), ui.dp(8))
        }
        head.addView(ui.text(ZmanimCalc.hebrewDate(day.civil, day.place.israel), ui.titleSp + 1, t.text, bold = true, lines = 2),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val info = ZmanimCalc.dayInfo(day.day, day.place.israel).ifEmpty { WEEKDAYS[day.civil.dayOfWeek.value % 7] }
        head.addView(ui.text(info, ui.subSp + 0.5f, t.sub, lines = 3).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL; maxWidth = (act.resources.displayMetrics.widthPixels * 0.42f).toInt() })
        // a touch screen has no menu key: the settings are one press away, in every theme (a long press: the menu)
        if (Device.touch(act)) head.addView(ui.iconButton("הגדרות", "הגדרות", "head:settings") { act.go("page:settings") }.apply {
            setOnLongClickListener { menu(); true }
            // the keys go on as they were: on a keypad the tile and the menu key lead there
            isFocusable = false; setTextSize(TypedValue.COMPLEX_UNIT_SP, ui.subSp + 1); setPadding(ui.dp(10), ui.dp(4), ui.dp(10), ui.dp(4))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = ui.dp(8) })
        frame.addView(head)
        frame.addView(View(act).apply { setBackgroundColor(t.line) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(1)))

        val col = ui.vertical().apply { setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(16)) }
        val scroll = ScrollView(act).apply { tag = "scroll"; isFillViewport = true; addView(col) }
        frame.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // the prayer of this hour
        col.addView(hero(day), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = ui.dp(8) })

        val list = entries(day)
        if (t.tiles) {
            var row: LinearLayout? = null
            list.forEachIndexed { i, e ->
                if (i % 2 == 0) { row = ui.horizontal().apply { gravity = Gravity.TOP }; col.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = ui.dp(6) }) }
                row!!.addView(tile(e), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                    if (i % 2 == 0) marginEnd = ui.dp(6)
                })
            }
            // MATCH_PARENT, like the tile beside it: a child of another height makes the row as low as that child, and the last tile (הגדרות) as low as the row
            if (list.size % 2 == 1) row!!.addView(View(act), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        } else list.forEach { e -> col.addView(listRow(e), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = ui.dp(3) }) }

        if (ui.showKeys && look == null) frame.addView(ui.softkeys("תפריט", "פתיחה", "יציאה"))
        return frame
    }

    private fun hero(day: Day): View {
        val t = ui.t
        val fill = if (t.heroSolid) t.accent else Ui.blend(t.surface, t.accent, if (t.dark) 0.22f else 0.14f)
        // a card in the accent color keeps its color and text, and gets a ring
        fun paint(v: android.widget.TextView, normal: Int) =
            (if (t.heroSolid) v.apply { isDuplicateParentStateEnabled = true; setTextColor(ui.solidText(t.onAccent)) } else ui.inRow(v, normal)).apply { gravity = Gravity.CENTER }
        val card = ui.vertical().apply {
            background = if (t.heroSolid) ui.buttonBg(fill) else ui.selectable(fill)
            setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(12))
        }
        val name = Siddur.SERVICE_NAMES[day.current]!! +
            (if (day.current == Siddur.MAARIV) Catalog.nightLabel(day.nightFlags).let { if (it.isEmpty()) "" else " · $it" } else "")
        card.addView(paint(ui.text("התפילה עכשיו", ui.subSp + 0.5f, t.sub, bold = true, lines = 1), t.sub))
        card.addView(paint(ui.text(name, if (ui.small) 26f else 30f, t.text, bold = true, lines = 3), t.text))
        val sub = listOf(day.untilLabel, if (p.specialLine) Today.special(day.current, day.flagsFor(day.current)) else "")
            .filter { it.isNotEmpty() }.joinToString("\n")
        if (sub.isNotEmpty()) card.addView(paint(ui.text(sub, ui.subSp + 1.5f, t.sub, lines = 6), t.sub))
        ui.focusable(card, "home:now") { act.go("now") }
        return card
    }

    private fun badge(d: Int): View = ui.text(d.toString(), ui.subSp + 1, ui.accentText(), bold = true, lines = 1).apply {
        gravity = Gravity.CENTER
        // its own background stays under it when the row has the focus, so the color stays too
        background = ui.rounded(Ui.blend(ui.t.surface, ui.t.accent, 0.14f), 14)
        minWidth = ui.dp(28); minHeight = ui.dp(28)
    }

    private fun listRow(e: Entry): View {
        val r = ui.horizontal().apply {
            background = ui.selectable(ui.t.surface)
            setPadding(ui.dp(ui.padH), ui.dp(if (ui.small) 7 else 9), ui.dp(ui.padH), ui.dp(if (ui.small) 7 else 9))
            minimumHeight = ui.dp(48)
        }
        val d = digitOf(e.id)
        if (p.showNumbers && d != null) r.addView(badge(d), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = ui.dp(10) })
        val c = ui.vertical().apply { isDuplicateParentStateEnabled = true }
        c.addView(ui.inRow(ui.text(e.title, ui.bodySp + 2, ui.t.text, bold = true, lines = 3), ui.t.text))
        if (!e.sub.isNullOrEmpty()) c.addView(ui.inRow(ui.text(e.sub, ui.subSp, ui.t.sub, lines = 4), ui.t.sub))
        r.addView(c, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        ui.focusable(r, "home:${e.id}") { act.go(e.id) }
        return r
    }

    private fun tile(e: Entry): View {
        val c = ui.vertical().apply {
            background = ui.selectable(ui.t.surface)
            setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8))
            minimumHeight = ui.dp(60)
            gravity = Gravity.CENTER_VERTICAL
        }
        val d = digitOf(e.id)
        val title = if (p.showNumbers && d != null) "$d  ${e.title}" else e.title
        c.addView(ui.inRow(ui.text(title, ui.bodySp + 2, ui.t.text, bold = true, lines = 4), ui.t.text))
        if (!e.sub.isNullOrEmpty()) c.addView(ui.inRow(ui.text(e.sub, ui.subSp, ui.t.sub, lines = 4), ui.t.sub))
        ui.focusable(c, "home:${e.id}") { act.go(e.id) }
        return c
    }

    override fun onKey(e: KeyEvent): Boolean {
        val k = e.keyCode
        if (k in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9) {
            if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) {
                val id = p.homeKey(k - KeyEvent.KEYCODE_0)
                if (id != null) act.go(id)
            }
            return true
        }
        if (k == KeyEvent.KEYCODE_MENU) {
            if (e.action == KeyEvent.ACTION_UP) menu()
            return true
        }
        return false
    }

    private fun menu() {
        val items = listOf("הגדרות" to "page:settings", "סידור המסך הראשי" to "rows", "מקשי קיצור" to "keys", "אודות" to "about")
        ui.choose("תפריט", items.map { it.first }) { i ->
            when (val id = items[i].second) {
                "rows" -> act.push(HomeRowsPage(act))
                "keys" -> act.push(KeysPage(act))
                "about" -> act.push(AboutPage(act))
                else -> act.go(id)
            }
        }
    }

    /** After sunset or dawn the page shows another prayer. */
    override fun onResume() {
        if (act.top() !== this) return
        val d = act.day()
        if (stamp(d) != builtFor) act.rebuild(this)
        nextAt = d.nextAt; waitForNext()
    }
    override fun onShown() { onResume() }
    override fun onHidden() { main.removeCallbacks(turn) }
    override fun onPause() { main.removeCallbacks(turn) }

    companion object {
        val WEEKDAYS = listOf("יום ראשון", "יום שני", "יום שלישי", "יום רביעי", "יום חמישי", "יום שישי", "שבת קודש")
    }
}
