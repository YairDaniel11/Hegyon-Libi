package il.hegyonlibi.ui

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import il.hegyonlibi.R

/**
 * The app's interface kit, built in code for Android 4.4 and keypad phones:
 * every control is focusable with a thick ring in the accent color, rows are
 * full width, and dialogs put the confirm button on the left and cancel on the right,
 * half the width each.
 */
class Ui(val ctx: Context, val t: Theme, val showKeys: Boolean = true, val menuLeft: Boolean = true) {
    val accent: Int = t.accent
    private val density = ctx.resources.displayMetrics.density
    fun dp(v: Int): Int = (v * density + 0.5f).toInt()
    fun dpf(v: Float): Float = v * density

    /** Narrow screens (2.4"–2.8" keypad phones) get tighter spacing and type. */
    val small: Boolean = ctx.resources.configuration.screenWidthDp in 1..330
    val titleSp = (if (small) 17f else 19f) + t.larger
    val bodySp = (if (small) 15f else 16f) + t.larger
    val subSp = (if (small) 12.5f else 13.5f) + t.larger
    val padH = if (small) 10 else 14

    val onAccent: Int get() = t.onAccent
    /** The menus' typeface (a Hebrew serif in the classic style). */
    val face: Typeface = Fonts.ui(ctx, t.uiFont)
    val faceBold: Typeface = Typeface.create(face, Typeface.BOLD)

    // ---------- drawing ----------

    fun rounded(fill: Int, radiusDp: Int, strokeDp: Int = 0, stroke: Int = 0): GradientDrawable = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dpf(radiusDp.toFloat())
        if (strokeDp > 0) setStroke(dp(strokeDp), stroke)
    }

    private fun focused(radiusDp: Int): Drawable =
        if (t.focusRing) rounded(t.focusFill, radiusDp, 3, accent) else rounded(t.focusFill, radiusDp)

    /** The chosen row in focus: the ring of the focus around the gray of the choice, so both are seen. */
    private fun chosenFocused(radiusDp: Int): Drawable = rounded(t.chosen, radiusDp, 4, t.chosenRing)

    /** Background with a visible focus and a pressed state. "Activated" looks like the focus: the row marked in the picture of a theme. */
    fun selectable(fill: Int, radiusDp: Int = t.radius): Drawable = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_focused, android.R.attr.state_selected), chosenFocused(radiusDp))
        addState(intArrayOf(android.R.attr.state_focused), focused(radiusDp))
        addState(intArrayOf(android.R.attr.state_activated), focused(radiusDp))
        addState(intArrayOf(android.R.attr.state_pressed), rounded(if (t.focusRing) blend(fill, accent, 0.28f) else t.focusFill, radiusDp))
        addState(intArrayOf(android.R.attr.state_selected), rounded(t.chosen, radiusDp))
        addState(intArrayOf(), resting(fill, radiusDp))
    }

    /** A row that has no focus: a card, an outline, or only a line under it. */
    private fun resting(fill: Int, radiusDp: Int): Drawable = when (t.rows) {
        "outline" -> rounded(fill, radiusDp, 1, t.line)
        "line" -> LayerDrawable(arrayOf<Drawable>(ColorDrawable(t.line), ColorDrawable(fill))).apply { setLayerInset(1, 0, 0, 0, dp(1)) }
        else -> rounded(fill, radiusDp)
    }

    /**
     * Focus as a ring around a control that keeps its own color [fill]: the ring in the text
     * color, a gap in the page's color, then the control. Seen in every theme, also when
     * the control has the accent color and the focus of the rows is the accent too.
     */
    private fun ringed(fill: Int, radiusDp: Int = t.radius): Drawable = ringedOn(fill, t.text, t.bg, radiusDp)

    /** The same with the ring and the gap in the colors of the page it lies on. */
    fun ringedOn(fill: Int, ring: Int, gap: Int, radiusDp: Int = t.radius): Drawable = LayerDrawable(arrayOf<Drawable>(
        rounded(ring, radiusDp), rounded(gap, (radiusDp - 3).coerceAtLeast(0)), rounded(fill, (radiusDp - 5).coerceAtLeast(0)))).apply {
        dp(3).let { setLayerInset(1, it, it, it, it) }
        dp(5).let { setLayerInset(2, it, it, it, it) }
    }

    /**
     * Buttons: the text keeps its color in every state, because the fill stays under it. Only in a theme
     * with [Theme.softFocus] the button in focus is as a row in focus, and its text is [solidText].
     */
    fun buttonBg(fill: Int, radiusDp: Int = t.radius): Drawable = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_focused), if (t.softFocus) focused(radiusDp) else ringed(fill, radiusDp))
        addState(intArrayOf(android.R.attr.state_pressed), rounded(blend(fill, t.bg, 0.25f), radiusDp))
        addState(intArrayOf(), rounded(fill, radiusDp))
    }

    /** Text fields and rows with a color of their own: the focus is a thick outline, never a fill. */
    fun outlined(fill: Int, radiusDp: Int = t.radius): Drawable = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_focused), rounded(fill, radiusDp, 3, accentText()))
        addState(intArrayOf(android.R.attr.state_pressed), rounded(fill, radiusDp, 3, accentText()))
        addState(intArrayOf(), rounded(fill, radiusDp, 1, t.line))
    }

    /** The color of a text on a [buttonBg] whose own text color is [on]. */
    fun solidText(on: Int): android.content.res.ColorStateList = if (!t.softFocus) android.content.res.ColorStateList.valueOf(on)
        else android.content.res.ColorStateList(arrayOf(intArrayOf(android.R.attr.state_focused), intArrayOf()), intArrayOf(t.focusText, on))

    // ---------- basic views ----------

    fun text(s: CharSequence, sp: Float = bodySp, color: Int = t.text, bold: Boolean = false, lines: Int = 0): TextView =
        TextView(ctx).apply {
            text = s
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            setTextColor(color)
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            textDirection = View.TEXT_DIRECTION_RTL
            typeface = if (bold) faceBold else face
            if (lines > 0) {
                maxLines = lines
                ellipsize = TextUtils.TruncateAt.END
            }
        }

    /** A text color that changes with the row it sits in: chosen (on gray), or in focus (filled focus styles). */
    fun stateColor(normal: Int): android.content.res.ColorStateList {
        val gray = if (contrast(normal, t.chosen) >= 4.5) normal else t.text
        val focus = if (t.focusRing) normal else t.focusText
        return android.content.res.ColorStateList(
            // in the order of [selectable]
            arrayOf(intArrayOf(android.R.attr.state_focused, android.R.attr.state_selected), intArrayOf(android.R.attr.state_focused),
                intArrayOf(android.R.attr.state_activated), intArrayOf(android.R.attr.state_pressed), intArrayOf(android.R.attr.state_selected), intArrayOf()),
            intArrayOf(gray, focus, focus, focus, gray, normal))
    }

    /** A text inside a focusable row: follows the row's focus. */
    fun inRow(v: TextView, normal: Int): TextView = v.apply { isDuplicateParentStateEnabled = true; setTextColor(stateColor(normal)) }

    fun vertical(): LinearLayout = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
    fun horizontal(): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    fun focusable(v: View, key: String?, onClick: (() -> Unit)?) {
        v.isFocusable = true
        v.isClickable = onClick != null
        if (key != null) v.tag = key
        if (onClick != null) {
            // kept on the view, so that a newer build of the page can give it another one (Morph.kt)
            v.setTag(R.id.act, onClick)
            v.setOnClickListener { @Suppress("UNCHECKED_CAST") (it.getTag(R.id.act) as? () -> Unit)?.invoke() }
        }
    }

    /** A button: plain (tonal) or primary (filled with the accent). */
    fun button(label: String, primary: Boolean = false, key: String? = null, onClick: () -> Unit): TextView =
        text(label, bodySp, bold = true, lines = 3).apply {
            setTextColor(solidText(if (primary) onAccent else t.text))
            gravity = Gravity.CENTER
            background = buttonBg(if (primary) accent else blend(t.surface, t.text, if (t.dark) 0.14f else 0.09f))
            setPadding(dp(12), dp(8), dp(12), dp(8))
            minHeight = dp(42)
            focusable(this, key ?: "btn:$label", onClick)
        }

    /** A small square button for toolbars and steppers ("+", "−", "▲"). */
    fun iconButton(glyph: String, description: String, key: String? = null, onClick: () -> Unit): TextView =
        text(glyph, if (small) 18f else 20f, t.text, bold = true, lines = 1).apply {
            setTextColor(stateColor(t.text))
            gravity = Gravity.CENTER
            // "›" and "‹" are mirrored inside Hebrew text and would point the wrong way
            textDirection = View.TEXT_DIRECTION_LTR
            background = selectable(blend(t.surface, t.text, if (t.dark) 0.14f else 0.09f))
            minWidth = dp(44); minHeight = dp(42)
            setPadding(dp(6), dp(4), dp(6), dp(4))
            contentDescription = description
            focusable(this, key ?: "ib:$description", onClick)
        }

    fun lp(w: Int = ViewGroup.LayoutParams.MATCH_PARENT, h: Int = ViewGroup.LayoutParams.WRAP_CONTENT,
           weight: Float = 0f, marginDp: Int = 0): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(w, h, weight).apply { setMargins(dp(marginDp), dp(marginDp), dp(marginDp), dp(marginDp)) }

    fun LinearLayout.add(v: View, w: Int = ViewGroup.LayoutParams.MATCH_PARENT, h: Int = ViewGroup.LayoutParams.WRAP_CONTENT,
                         weight: Float = 0f, top: Int = 0, bottom: Int = 0, side: Int = 0): View {
        addView(v, LinearLayout.LayoutParams(w, h, weight).apply { setMargins(dp(side), dp(top), dp(side), dp(bottom)) })
        return v
    }

    // ---------- rows ----------

    /**
     * A list row: title, optional second line, optional value at the end. Focusable when it has an action.
     * [tone]: title and value bold in this color, also while the row has the focus.
     */
    fun row(title: CharSequence, sub: String? = null, value: String? = null, key: String? = null, tone: Int? = null,
            subSize: Float = subSp, onClick: (() -> Unit)? = null): LinearLayout {
        fun paint(v: TextView, normal: Int) = if (tone == null) inRow(v, normal) else v
        val r = horizontal().apply {
            background = if (tone == null) selectable(t.surface) else outlined(t.surface)
            setPadding(dp(padH), dp(if (small) 7 else 9), dp(padH), dp(if (small) 7 else 9))
            minimumHeight = dp(48)
            if (tone != null) setTag(R.id.kind, tone)
        }
        val col = vertical()
        col.isDuplicateParentStateEnabled = true
        col.add(paint(text(title, bodySp, tone ?: t.text, bold = tone != null, lines = LINES), t.text))
        if (!sub.isNullOrBlank()) col.add(paint(text(sub, subSize, t.sub, lines = LINES), t.sub))
        r.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (!value.isNullOrBlank()) {
            r.addView(paint(text(value, if (tone == null) subSp + 0.5f else bodySp, tone ?: accentText(), bold = true, lines = LINES), accentText()).apply {
                gravity = Gravity.END or Gravity.CENTER_VERTICAL
                // under half of the row, so that the title keeps room for its words
                maxWidth = minOf(dp(160), (ctx.resources.displayMetrics.widthPixels * 0.42f).toInt())
                setPadding(dp(8), 0, 0, 0)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        if (onClick != null) focusable(r, key ?: "row:$title", onClick)
        return r
    }

    /** On/off row: OK toggles it. */
    fun switchRow(title: String, on: Boolean, sub: String? = null, key: String? = null, onToggle: (Boolean) -> Unit): LinearLayout {
        val r = row(title, sub, null, key ?: "sw:$title") { onToggle(!on) }
        val pill = text(if (on) "פועל" else "כבוי", subSp, if (on) onAccent else t.sub, bold = true, lines = 1).apply {
            gravity = Gravity.CENTER
            // outlined: on some themes the focused row has the accent color too
            background = if (on) rounded(accent, 14, 1, onAccent) else rounded(blend(t.surface, t.text, 0.10f), 14)
            setPadding(dp(10), dp(3), dp(10), dp(3))
            minWidth = dp(52)
            setTag(R.id.kind, if (on) "on" else "off")
        }
        r.addView(pill, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(8)
        })
        return r
    }

    /** One of several values: OK opens a list to pick from. */
    fun <T> choiceRow(title: String, options: List<Pair<T, String>>, current: T, sub: String? = null, subs: List<String?>? = null, onPick: (T) -> Unit): LinearLayout {
        val label = options.firstOrNull { it.first == current }?.second ?: ""
        return row(title, sub, label, "ch:$title") {
            choose(title, options.map { it.second }, options.indexOfFirst { it.first == current }, subs) { i -> onPick(options[i].first) }
        }
    }

    /** A number with − and + buttons (both reachable with the arrows). */
    fun stepperRow(title: String, value: String, sub: String? = null, onMinus: () -> Unit, onPlus: () -> Unit): LinearLayout {
        val r = horizontal().apply {
            background = resting(t.surface, t.radius)
            setPadding(dp(padH), dp(6), dp(padH - 4), dp(6))
            minimumHeight = dp(52)
            tag = "st:$title"
        }
        val col = vertical()
        col.add(text(title, bodySp, t.text, lines = LINES))
        if (!sub.isNullOrBlank()) col.add(text(sub, subSp, t.sub, lines = LINES))
        r.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        // in RTL the first child is on the right: "+" on the right, "−" on the left, value between
        r.addView(iconButton("+", "$title: הגדלה", "st+:$title", onPlus))
        r.addView(text(value, bodySp, accentText(), bold = true, lines = 1).apply {
            gravity = Gravity.CENTER; minWidth = dp(if (small) 40 else 48)
        })
        r.addView(iconButton("−", "$title: הקטנה", "st-:$title", onMinus))
        return r
    }

    fun header(s: String): TextView = text(s, subSp + 0.5f, accentText(), bold = true).apply {
        setPadding(dp(padH), dp(12), dp(padH), dp(4))
    }

    fun note(s: String): TextView = text(s, subSp, t.sub).apply { setPadding(dp(padH), dp(6), dp(padH), dp(6)) }

    /** Accent color that stays readable as text on this theme's surfaces. */
    fun accentText(): Int = if (contrast(accent, t.surface) >= 3.0) accent else t.text

    // ---------- soft keys ----------

    /**
     * The bar at the bottom of keypad phones: what the keys under it do on this screen, each caption
     * above its key. [menu] the menu key (on the left, unless the settings say otherwise),
     * [middle], [back] the back key. Empty strings are left blank.
     */
    fun softkeys(menu: String, middle: String, back: String): LinearLayout = horizontal().apply {
        // the sides are those of the phone, not of the language
        layoutDirection = View.LAYOUT_DIRECTION_LTR
        setBackgroundColor(t.barBg)
        setPadding(dp(10), dp(5), dp(10), dp(5))
        fun k(s: String, g: Int) = OneLine(ctx).apply {
            text = s; gravity = g; typeface = faceBold; textDirection = View.TEXT_DIRECTION_RTL
            setTextColor(t.barText); size(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, subSp, resources.displayMetrics))
        }
        // on a touch screen a caption is its key: a touch on "תפריט" is the menu key, on "חזרה" the back key
        fun press(v: TextView, code: Int) {
            if (v.text.isNullOrEmpty() || !Device.touch(ctx)) return
            val a = ctx as? android.app.Activity ?: return
            v.isClickable = true
            v.setOnClickListener {
                if (code == KeyEvent.KEYCODE_BACK) { @Suppress("DEPRECATION") a.onBackPressed() }
                else { a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code)); a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code)) }
            }
        }
        val left = k(if (menuLeft) menu else back, Gravity.LEFT or Gravity.CENTER_VERTICAL).also { press(it, if (menuLeft) KeyEvent.KEYCODE_MENU else KeyEvent.KEYCODE_BACK) }
        val right = k(if (menuLeft) back else menu, Gravity.RIGHT or Gravity.CENTER_VERTICAL).also { press(it, if (menuLeft) KeyEvent.KEYCODE_BACK else KeyEvent.KEYCODE_MENU) }
        addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(k(middle, Gravity.CENTER), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f))
        addView(right, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    }

    // ---------- page frame ----------

    /**
     * A page: a top bar (back, title, actions) and a scrolling column for the content.
     * Returns the frame and the content column.
     */
    fun page(title: String, sub: String? = null, onBack: (() -> Unit)?, actions: List<View> = emptyList(),
             keys: Triple<String, String, String>? = Triple("בחירה", "", "חזרה")): Pair<LinearLayout, LinearLayout> {
        val frame = vertical().apply { setBackgroundColor(t.bg) }
        val bar = horizontal().apply {
            setBackgroundColor(t.surface)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        if (onBack != null) bar.addView(iconButton("→", "חזרה", "back", onBack))
        val titles = vertical().apply { setPadding(dp(8), 0, dp(8), 0) }
        titles.add(text(title, titleSp, t.text, bold = true, lines = 2))
        if (!sub.isNullOrBlank()) titles.add(text(sub, subSp, t.sub, lines = 2))
        bar.addView(titles, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        actions.forEach { bar.addView(it, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(4) }) }
        frame.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        frame.addView(View(ctx).apply { setBackgroundColor(t.line) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))
        val content = vertical().apply { setPadding(dp(6), dp(6), dp(6), dp(24)) }
        val scroll = ScrollView(ctx).apply {
            isFillViewport = true
            tag = "scroll"
            addView(content)
        }
        frame.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        if (keys != null && showKeys) frame.addView(softkeys(keys.first, keys.second, keys.third))
        return frame to content
    }

    /** Adds rows to a column with a small gap between them. */
    fun LinearLayout.rows(vararg views: View) { views.forEach { add(it, bottom = 3) } }

    // ---------- dialogs ----------

    /**
     * A dialog with a title, a body and a button bar. [ok] null = only a close button.
     * The confirm button is on the left, cancel on the right, half the width each.
     */
    fun dialog(title: String?, body: View, okLabel: String? = null, ok: (() -> Boolean)? = null,
               cancelLabel: String = if (ok == null) "סגירה" else "ביטול", extra: Pair<String, () -> Unit>? = null,
               scroll: Boolean = true, onDismiss: (() -> Unit)? = null): Dialog {
        val d = Dialog(ctx)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val panel = vertical().apply {
            background = rounded(t.bg, 16, 1, t.line)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        if (title != null) panel.add(text(title, titleSp, t.text, bold = true).apply { setPadding(dp(6), 0, dp(6), dp(6)) })
        if (scroll) {
            panel.addView(ScrollView(ctx).apply { tag = "dlg:scroll"; addView(body) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        } else panel.addView(body, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        val bar = horizontal().apply { setPadding(0, dp(8), 0, 0) }
        // RTL: first child on the right
        bar.addView(button(cancelLabel, key = "dlg:cancel") { d.dismiss() }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4) })
        if (extra != null) {
            bar.addView(button(extra.first, key = "dlg:extra") { d.dismiss(); extra.second() },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4) })
        }
        if (ok != null) {
            bar.addView(button(okLabel ?: "אישור", primary = true, key = "dlg:ok") { if (ok()) d.dismiss() }.apply { id = R.id.ok },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        panel.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val holder = NightFrame(ctx)
        holder.addView(panel, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        d.setContentView(holder)
        d.window?.let { w ->
            w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val dm = ctx.resources.displayMetrics
            w.setLayout((dm.widthPixels * if (small) 0.96f else 0.9f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
            // a long body may not push the buttons off screen
            panel.layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            panel.minimumHeight = 0
            w.attributes = w.attributes.apply { height = ViewGroup.LayoutParams.WRAP_CONTENT }
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        // cap the dialog at 85% of the screen height
        holder.viewTreeObserver.addOnGlobalLayoutListener {
            val max = (ctx.resources.displayMetrics.heightPixels * 0.85f).toInt()
            if (panel.height > max) {
                panel.layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, max, Gravity.CENTER)
            }
        }
        if (onDismiss != null) d.setOnDismissListener { onDismiss() }
        d.show()
        if (Audit.on) Audit.page("window ${t.style} $title", panel)
        return d
    }

    /** A window with words only: the arrows scroll it at once. */
    fun read(title: String, body: View): Dialog = dialog(title, body).also { d ->
        d.window?.decorView?.findViewWithTag<View>("dlg:scroll")?.let { s -> s.post { s.requestFocus() } }
    }

    /**
     * Pick one item from a list. The current item has a background of its own ([Theme.chosen]) and the focus. [numbered]: each has
     * its number, and typing it on the keys picks it (a number of two digits: one after the other). [off]: gray, not to be chosen.
     */
    fun choose(title: String?, items: List<CharSequence>, selected: Int = -1, subs: List<String?>? = null,
               numbered: Boolean = false, off: Set<Int> = emptySet(), onPick: (Int) -> Unit): Dialog {
        val list = vertical()
        var d: Dialog? = null
        var focus: View? = null
        items.forEachIndexed { i, item ->
            val label: CharSequence = if (numbered) "${i + 1}. $item" else item
            // an explanation of a choice is read before it is made: half a size larger than elsewhere
            val r = row(label, subs?.getOrNull(i), null, "pick:$i", subSize = subSp + 0.5f) {
                d?.dismiss(); onPick(i)
            }
            if (i == selected) r.isSelected = true
            // seen, and can not be chosen: the arrows pass over it
            if (i in off) { r.alpha = 0.45f; r.isFocusable = false; r.isClickable = false; r.setOnClickListener(null); r.isClickable = false }
            list.add(r, bottom = 3)
            if (i == selected || (selected < 0 && i == 0)) focus = r
        }
        d = dialog(title, list)
        if (numbered) byNumber(d, list, items.size, onPick)
        focus?.post { focus?.requestFocus() }
        return d
    }

    private fun byNumber(d: Dialog, list: LinearLayout, count: Int, onPick: (Int) -> Unit) {
        val pick = il.hegyonlibi.engine.DigitPick(count)
        fun open() { val i = pick.typed - 1; if (i >= 0 && d.isShowing) { d.dismiss(); onPick(i) } }
        val late = Runnable { open() }
        d.setOnKeyListener { _, code, e ->
            val digit = when (code) {
                in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> code - KeyEvent.KEYCODE_0
                in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> code - KeyEvent.KEYCODE_NUMPAD_0
                else -> { list.removeCallbacks(late); pick.clear(); return@setOnKeyListener false }
            }
            if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) {
                list.removeCallbacks(late)
                if (pick.press(digit)) open()
                else if (pick.typed > 0) {
                    list.getChildAt(pick.typed - 1)?.requestFocus()
                    list.postDelayed(late, DIGIT_WAIT)
                }
            }
            true
        }
    }

    /** Several items on or off: those that are on have the background of a choice. [onDone] gets the chosen indexes, and returns false to keep the dialog open. */
    fun chooseMany(title: String, items: List<String>, chosen: Set<Int>, onDone: (Set<Int>) -> Boolean): Dialog {
        val state = chosen.toMutableSet()
        val list = vertical()
        items.forEachIndexed { i, name ->
            lateinit var r: LinearLayout
            fun say() { r.isSelected = i in state; r.contentDescription = name + if (i in state) ", נבחר" else ", לא נבחר" }
            r = row(name, key = "many:$i") {
                if (i in state) state.remove(i) else state.add(i)
                say()
            }
            say()
            if (i == items.lastIndex) r.nextFocusDownId = R.id.ok
            list.add(r, bottom = 3)
        }
        return dialog(title, list, "שמירה", { onDone(state) }).also { list.getChildAt(0)?.let { r -> r.post { r.requestFocus() } } }
    }

    /**
     * A text field dialog. [ok] returns false to keep the dialog open.
     * [digits]: letters or digits may be typed, so a button switches the keypad between them.
     */
    fun input(title: String, initial: String, hint: String = "", multiline: Boolean = false, numeric: Boolean = false,
              help: String? = null, okLabel: String = "שמירה", digits: Boolean = false, ok: (String) -> Boolean): Dialog {
        val col = vertical()
        val e = edit(initial, hint, multiline, numeric)
        col.add(e)
        if (digits) {
            var on = false
            lateinit var b: TextView
            b = button("להקלדת מספרים (123)", key = "dlg:digits") {
                on = !on
                e.inputType = if (on) InputType.TYPE_CLASS_NUMBER else InputType.TYPE_CLASS_TEXT
                e.setSelection(e.text.length)
                b.text = if (on) "להקלדת אותיות (אבג)" else "להקלדת מספרים (123)"
                e.requestFocus()
            }
            col.add(b, top = 6)
            b.nextFocusDownId = R.id.ok
        }
        if (help != null) col.add(note(help))
        val d = dialog(title, col, okLabel, { ok(e.text.toString()) })
        // after something was typed, the next stop is the button that takes it, not the one that cancels
        fun next() { e.nextFocusDownId = if (!digits || e.text.isNotBlank()) R.id.ok else View.NO_ID }
        next()
        if (!multiline) {
            e.addTextChangedListener(object : android.text.TextWatcher {
                override fun afterTextChanged(s: android.text.Editable?) = next()
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
            // the middle key, when the keyboard has no use for it: on to the button, and a second press takes it.
            // And ▼: a list that has to scroll, as over an open keyboard, does not look for the button outside it.
            e.setOnKeyListener { _, code, ev ->
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && e.nextFocusDownId == R.id.ok) {
                    if (ev.action == KeyEvent.ACTION_DOWN) d.findViewById<View>(R.id.ok)?.requestFocus()
                    return@setOnKeyListener true
                }
                if (code != KeyEvent.KEYCODE_DPAD_CENTER || e.text.isBlank()) return@setOnKeyListener false
                if (ev.action == KeyEvent.ACTION_UP) { hideKeyboard(e); d.findViewById<View>(R.id.ok)?.requestFocus() }
                true
            }
        }
        e.requestFocus()
        if (!multiline) e.setOnEditorActionListener { _, a, _ ->
            if (a == EditorInfo.IME_ACTION_DONE) { if (ok(e.text.toString())) d.dismiss(); true } else false
        }
        return d
    }

    fun edit(initial: String, hint: String = "", multiline: Boolean = false, numeric: Boolean = false): EditText = EditText(ctx).apply {
        setText(initial)
        setSelection(text.length)
        this.hint = hint
        setTextColor(t.text)
        setHintTextColor(t.sub)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, bodySp)
        textDirection = View.TEXT_DIRECTION_RTL
        background = outlined(t.surface)
        setPadding(dp(10), dp(8), dp(10), dp(8))
        inputType = when {
            numeric -> InputType.TYPE_CLASS_NUMBER
            multiline -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            else -> InputType.TYPE_CLASS_TEXT
        }
        if (multiline) { minLines = 6; gravity = Gravity.TOP or Gravity.START } else {
            setSingleLine(true); imeOptions = EditorInfo.IME_ACTION_DONE
        }
    }

    /** Hours and minutes typed on the keypad (24 hours). */
    fun timePicker(title: String, minutes: Int, onPick: (Int) -> Unit): Dialog {
        val row = horizontal().apply { layoutDirection = View.LAYOUT_DIRECTION_LTR; gravity = Gravity.CENTER }
        val h = edit("%02d".format(minutes / 60), "שעה", numeric = true).apply { gravity = Gravity.CENTER; filters = arrayOf(android.text.InputFilter.LengthFilter(2)) }
        val m = edit("%02d".format(minutes % 60), "דקות", numeric = true).apply { gravity = Gravity.CENTER; filters = arrayOf(android.text.InputFilter.LengthFilter(2)) }
        row.addView(h, LinearLayout.LayoutParams(dp(72), ViewGroup.LayoutParams.WRAP_CONTENT))
        row.addView(text(" : ", titleSp, t.text, bold = true))
        row.addView(m, LinearLayout.LayoutParams(dp(72), ViewGroup.LayoutParams.WRAP_CONTENT))
        // typing two digits of the hour moves on to the minutes
        h.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable?) { if ((s?.length ?: 0) >= 2 && h.hasFocus()) m.requestFocus() }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        h.setOnFocusChangeListener { _, f -> if (f) h.selectAll() }
        m.setOnFocusChangeListener { _, f -> if (f) m.selectAll() }
        val col = vertical()
        col.add(row)
        col.add(note("שעה (0–23) ודקות (0–59), בספרות"))
        for (e in listOf(h, m)) e.nextFocusDownId = R.id.ok
        val d = dialog(title, col, "אישור", {
            val hh = h.text.toString().toIntOrNull()
            val mm = m.text.toString().toIntOrNull()
            if (hh == null || mm == null || hh !in 0..23 || mm !in 0..59) {
                toast("השעה לא תקינה"); false
            } else { onPick(hh * 60 + mm); true }
        })
        h.requestFocus(); h.selectAll()
        return d
    }

    /** Any number of minutes, up to [max]. */
    fun minutes(title: String, initial: Int, max: Int, help: String? = null, onPick: (Int) -> Unit): Dialog =
        input(title, if (initial > 0) initial.toString() else "", "דקות", numeric = true, help = help, okLabel = "אישור") { s ->
            val n = s.trim().toIntOrNull()
            if (n == null || n !in 0..max) { toast("מספר דקות בין 0 ל-$max"); false } else { onPick(n); true }
        }

    fun confirm(title: String, message: String, okLabel: String, onOk: () -> Unit): Dialog =
        dialog(title, note(message), okLabel, { onOk(); true })

    fun toast(s: String, long: Boolean = false) =
        android.widget.Toast.makeText(ctx, s, if (long) android.widget.Toast.LENGTH_LONG else android.widget.Toast.LENGTH_SHORT).show()

    fun hideKeyboard(v: View) {
        (ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(v.windowToken, 0)
    }

    companion object {
        /** How long a digit waits for another one, in milliseconds. */
        private const val DIGIT_WAIT = 1200L
        /** Rows grow with their words. The limit is only against a text that is not of the menus. */
        private const val LINES = 9

        // plain bit arithmetic (not android.graphics.Color), so the unit tests can run it
        private fun ch(c: Int, shift: Int) = (c ushr shift) and 0xFF

        fun blend(a: Int, b: Int, f: Float): Int {
            fun mix(shift: Int) = (ch(a, shift) + (ch(b, shift) - ch(a, shift)) * f).toInt().coerceIn(0, 255) shl shift
            return mix(24) or mix(16) or mix(8) or mix(0)
        }

        fun luminance(c: Int): Double {
            fun lin(v: Int): Double { val s = v / 255.0; return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4) }
            return 0.2126 * lin(ch(c, 16)) + 0.7152 * lin(ch(c, 8)) + 0.0722 * lin(ch(c, 0))
        }

        fun contrast(a: Int, b: Int): Double {
            val la = luminance(a) + 0.05
            val lb = luminance(b) + 0.05
            return if (la > lb) la / lb else lb / la
        }

        /** Keys that pick or confirm on keypad phones. */
        fun isOk(code: Int) = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER
    }
}

/** A caption of one line: its letters become smaller when there is no room for all its words. */
class OneLine(ctx: Context) : TextView(ctx) {
    private var full = 0f

    init { setSingleLine(true); ellipsize = TextUtils.TruncateAt.END }

    fun size(px: Float) { full = px; setTextSize(TypedValue.COMPLEX_UNIT_PX, px) }

    override fun onMeasure(w: Int, h: Int) {
        val room = MeasureSpec.getSize(w) - compoundPaddingLeft - compoundPaddingRight
        if (full > 0f && MeasureSpec.getMode(w) != MeasureSpec.UNSPECIFIED && room > 0) {
            val need = android.text.TextPaint(paint).apply { textSize = full }.measureText(text.toString()) + 1f
            val px = if (need > room) (full * room / need).coerceAtLeast(full * 0.7f) else full
            if (kotlin.math.abs(px - textSize) > 0.1f) setTextSize(TypedValue.COMPLEX_UNIT_PX, px)
        }
        super.onMeasure(w, h)
    }
}
