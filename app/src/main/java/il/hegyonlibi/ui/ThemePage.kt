package il.hegyonlibi.ui

import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import il.hegyonlibi.MainActivity

/**
 * The themes: each is a button painted in its own colors. A press shows the home page in that
 * theme on the whole screen ([ThemePicture]), and a press there takes it.
 */
class ThemePage(act: MainActivity) : ListPage(act, "ערכת נושא") {
    override val keys get() = Triple("הצגה", "", "חזרה")
    override val startAt get() = "theme:${Themes.known(p.style)}"

    override fun fill(c: LinearLayout) {
        add(c, ui.choiceRow("בהיר או כהה", Themes.MODES, p.mode) { p.mode = it })
        for ((style, name) in Themes.STYLES) c.addView(card(style, name),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = ui.dp(2) })
    }

    /** The name in the theme's letters on its page, and its colors: the bar, the accent, a row, the row in focus. */
    private fun card(style: String, name: String): View {
        val t = act.themeOf(style)
        val own = Ui(act, t, p.showKeys, p.menuKeyLeft)
        val r = t.radius.coerceAtMost(16)
        val card = own.vertical().apply {
            // the ring of the focus is of the page the card lies on, around the colors of the theme
            background = StateListDrawable().apply {
                val rest = InsetDrawable(own.rounded(t.bg, r, 1, ui.t.sub), ui.dp(5))
                addState(intArrayOf(android.R.attr.state_focused), ui.ringedOn(t.bg, ui.t.text, ui.t.bg, r + 5))
                addState(intArrayOf(android.R.attr.state_pressed), LayerDrawable(arrayOf(InsetDrawable(own.rounded(t.focusFill, r), ui.dp(5)))))
                addState(intArrayOf(), rest)
            }
            // after the background, which brings a padding of its own
            setPadding(own.dp(16), own.dp(11), own.dp(16), own.dp(13))
        }
        val head = own.horizontal()
        head.addView(own.text(name, own.titleSp, t.text, bold = true, lines = 2), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (style == Themes.known(p.style)) head.addView(own.text("נבחרה", own.subSp, t.text, bold = true, lines = 1).apply {
            background = own.rounded(t.chosen, 14)
            setPadding(own.dp(10), own.dp(3), own.dp(10), own.dp(3))
        })
        card.addView(head)
        val strip = own.horizontal().apply { setPadding(0, own.dp(6), 0, 0) }
        for ((i, color) in listOf(t.barBg, t.accent, t.focusFill, t.surface).withIndex())
            strip.addView(View(act).apply { background = own.rounded(color, minOf(r, 7), 1, t.line) },
                LinearLayout.LayoutParams(0, own.dp(16), 1f).apply { if (i > 0) marginStart = own.dp(5) })
        card.addView(strip)
        ui.focusable(card, "theme:$style") { act.push(ThemePicture(act, style)) }
        // what is inside cannot be repainted: a card of other colors is another view
        card.setTag(il.hegyonlibi.R.id.kind, "$t ${style == Themes.known(p.style)}")
        return card
    }
}

/**
 * The home page as it looks in [style], on the whole screen. The middle key, or the button at the
 * bottom, takes the theme; back leaves everything as it was.
 */
class ThemePicture(act: MainActivity, private val style: String) : Page(act) {
    override fun build(): View {
        val t = act.themeOf(style)
        val own = Ui(act, t, p.showKeys, p.menuKeyLeft)
        val home = HomePage(act, own).build() as ViewGroup
        // a picture: nothing in it takes the focus or a touch; one row is marked as a row in focus is
        home.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        rowIn(home)?.isActivated = true
        val stage = FrameLayout(act).apply {
            addView(home, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(View(act).apply { isClickable = true }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            // on a ground of its own, so that the rows under it do not mix with it
            addView(FrameLayout(act).apply {
                background = own.rounded(t.bg, t.radius + 4, 1, t.line)
                setPadding(own.dp(4), own.dp(4), own.dp(4), own.dp(4))
                addView(own.button("בחירה", primary = true, key = "theme:ok") { take() }.apply { minWidth = own.dp(130) })
            }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = own.dp(8) })
        }
        return own.vertical().apply {
            addView(stage, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            if (p.showKeys) addView(own.softkeys("", "", "חזרה"))
        }
    }

    override val startAt get() = "theme:ok"

    private fun rowIn(v: View): View? {
        if ((v.tag as? String).let { it != null && it.startsWith("home:") && it != "home:now" }) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) rowIn(v.getChildAt(i))?.let { return it }
        return null
    }

    private var taken = false
    private fun take() {
        if (taken) return
        taken = true
        android.util.Log.i("hegyon", "[hegyon] theme $style chosen")
        if (p.style != style) p.style = style
        // after the new theme is in place (Prefs tells on the next turn), so that the page before is not seen in the old one
        android.os.Handler(android.os.Looper.getMainLooper()).post { if (act.top() === this) act.pop() }
    }

    /** The middle key takes it, also where a touch took the focus from the button. */
    override fun onKey(e: KeyEvent): Boolean {
        if (!Ui.isOk(e.keyCode) && e.keyCode != KeyEvent.KEYCODE_MENU) return false
        if (e.action == KeyEvent.ACTION_UP && !e.isCanceled && pressed) take()
        // the press that opened the picture ends here with its "up": only a whole press counts
        if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) pressed = true
        return true
    }
    private var pressed = false
}
