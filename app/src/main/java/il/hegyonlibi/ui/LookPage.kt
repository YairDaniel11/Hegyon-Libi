package il.hegyonlibi.ui

import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import il.hegyonlibi.MainActivity
import il.hegyonlibi.Siddur
import il.hegyonlibi.engine.DivineName
import il.hegyonlibi.engine.Item

/**
 * How a prayer is written, with a sample of one that stays at the top and changes with every choice. On a small screen
 * it has no room for all: on the rows of the size, the lines and the two sides it shows lines of the prayer one under
 * the other, and on those of the colors the heading, the instruction and the addition.
 */
class LookPage(act: MainActivity) : ListPage(act, "גופן וצבעים") {
    override val keys get() = Triple("שינוי", "", "חזרה")

    override fun build(): View {
        val frame = super.build() as LinearLayout
        // under the title bar and its line, above the rows that scroll
        frame.addView(sample(), 2, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            (act.resources.displayMetrics.heightPixels * 0.36f).toInt()))
        frame.addView(View(act).apply { setBackgroundColor(ui.t.line) }, 3, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(1)))
        return frame
    }

    /** A heading, an instruction, the season's addition and prayer text: from the prayers themselves. */
    private fun sample(): View {
        val col = ui.vertical().apply { setBackgroundColor(ui.t.readerBg); setPadding(ui.dp(12 - PrayerText.AIR), 0, ui.dp(12 - PrayerText.AIR), 0) }
        var first: View? = null
        for ((type, text) in passages()) col.addView(PrayerText.make(act).apply {
            PrayerText.style(this, ui, p, type, false)
            if (type == Item.HEADER) setPadding(0, ui.dp(3), 0, 0)
            this.text = Fonts.fit(p.font, DivineName.apply(text, p.divineName))
            if (type == Item.PRAYER) first = this
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return android.widget.FrameLayout(act).apply {
            setBackgroundColor(ui.t.readerBg)
            // another sample for every change of what is seen in it
            setTag(il.hegyonlibi.R.id.kind, listOf(p.font, p.fontSize, p.lineSpacing, p.justify, p.colorInstr, p.colorSpecial, p.divineName, p.nusach).joinToString())
            contentDescription = "תצוגה מקדימה"
            // taller than its place: what is over the edge is cut
            val scroll = android.widget.ScrollView(act).apply { isFocusable = false; isVerticalScrollBarEnabled = false; addView(col) }
            addView(scroll)
            fun show() { scroll.scrollTo(0, if (lines) first?.top ?: 0 else 0) }
            col.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> scroll.post { show() } }
            val focus = android.view.ViewTreeObserver.OnGlobalFocusChangeListener { _, now ->
                (now?.tag as? String)?.let { key -> lines = key.startsWith("st") || key.startsWith("sw"); show() }
            }
            addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) { v.viewTreeObserver.addOnGlobalFocusChangeListener(focus) }
                override fun onViewDetachedFromWindow(v: View) { v.viewTreeObserver.removeOnGlobalFocusChangeListener(focus) }
            })
        }
    }

    /** The sample is at the lines of the prayer. */
    private var lines = false

    private fun passages(): List<Pair<Char, String>> = runCatching {
        Siddur.init(act)
        val segs = Siddur.lib.segs("weekday/${p.nusach}/mincha")!!
        // גבורות: the addition of the winter, with the words before and after it
        val at = segs.indexOfFirst { it.kind == 'w' && "winterTal" in it.cond }
        listOf(Item.HEADER to segs.last { it.kind == 'h' && segs.indexOf(it) < at }.text,
            Item.INSTRUCTION to "כך נראות ההוראות בתוך התפילה:",
            Item.SPECIAL to segs[at].text, Item.PRAYER to segs[at + 1].text)
    }.getOrDefault(emptyList())

    override fun fill(c: LinearLayout) {
        fun add(v: View) = add(c, v)
        val fonts = Fonts.available(act)
        val now = fonts.indexOfFirst { it.id == p.font }
        add(ui.row("גופן התפילה", null, fonts.getOrNull(now)?.label, "ch:גופן התפילה") {
            ui.choose("גופן התפילה", fonts.map { Fonts.sample(act, it) }, now) { i -> p.font = fonts[i].id }
        })
        add(ui.stepperRow("גודל אותיות", p.fontSize.toString(), "גם * ו-# בתוך התפילה, או צביטה", { lines = true; p.fontSize = p.fontSize - 1 }, { lines = true; p.fontSize = p.fontSize + 1 }))
        add(ui.stepperRow("ריווח שורות", "%.1f".format(java.util.Locale.US, p.lineSpacing / 10f),
            if (p.lineSpacing < 10) "צפוף: הניקוד יכול לגעת בשורה שמתחתיו" else null, { lines = true; p.lineStep(-1) }, { lines = true; p.lineStep(1) }))
        add(ui.switchRow("יישור לשני הצדדים", p.justify, "השורות נגמרות באותו קו") { lines = true; p.justify = it })
        add(ui.choiceRow("צבע הוראות וכותרות", Colors.CHOICES, p.colorInstr) { lines = false; p.colorInstr = it })
        add(ui.choiceRow("צבע תוספות", Colors.CHOICES, p.colorSpecial, "כמו \"משיב הרוח\" ו\"יעלה ויבוא\"") { lines = false; p.colorSpecial = it })
    }
}
