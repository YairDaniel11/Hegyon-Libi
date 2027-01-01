package il.hegyonlibi.ui

import android.content.Context
import android.graphics.Canvas
import android.text.Layout
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextPaint
import android.text.style.AlignmentSpan
import android.text.style.CharacterStyle
import android.text.style.RelativeSizeSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.TextView
import il.hegyonlibi.data.Prefs
import il.hegyonlibi.engine.Item
import il.hegyonlibi.engine.Lines
import il.hegyonlibi.engine.Passages

/**
 * A passage of a prayer. With [justify], both its sides are straight: the words are shared among the
 * lines and the room that is left is shared inside each of them by [Lines], the same on every
 * Android. The lines are written into the text itself, so the TextView has the very same ones
 * (the pages are turned by them), and the words are drawn here one by one, each as wide as it was measured.
 */
class PrayerText(ctx: Context) : TextView(ctx) {
    var justify = false
        set(v) { if (field != v) { field = v; made = null; requestLayout(); invalidate() } }

    /** A line's words: where each piece of them starts and ends in the text, its left side, and how wide its letters are. */
    private class Line(val from: IntArray, val to: IntArray, val x: FloatArray, val scale: Float, val styled: BooleanArray)
    private var made: Layout? = null
    private var lines: Array<Line?> = emptyArray()
    /** The text of [made] without its spans: what is drawn. */
    private var bare = ""
    /** The words as they were given, and what their lines were made for. */
    private var raw: CharSequence? = null
    private var madeFor: List<Any?>? = null
    private var writing = false
    /** Its lines are those of [Lines]: false for a text with words from left to right, that have an order of their own. */
    private var ours = false
    /** Where the passages of the text end: a line that ends there may be short. The other ends of lines are [Lines]'. */
    private var closes: Set<Int> = emptySet()
    private val pen = TextPaint()

    override fun setText(text: CharSequence?, type: BufferType?) {
        // an accessibility service that asks for the text makes the TextView write its own text again, with the ends of the lines in it: these are not new words, and nothing has to be measured
        if (!writing && text != null && layout != null && text === getText()) { writing = true; try { super.setText(text, type) } finally { writing = false }; return }
        if (!writing) { raw = text; madeFor = null; ours = false; if (paint != null && paint.textScaleX != 1f) textScaleX = 1f }
        super.setText(text, type)
        // a view that a list uses again: when the new text happens to be as high as the one before, the TextView does not ask to be measured, and the lines are made in onMeasure
        if (!writing) requestLayout()
    }

    override fun requestLayout() { if (!writing) super.requestLayout() }

    override fun onMeasure(w: Int, h: Int) {
        val room = MeasureSpec.getSize(w) - compoundPaddingLeft - compoundPaddingRight
        if (justify && room > 0) share(room) else if (ours || paint.textScaleX != 1f) { ours = false; write(raw ?: "") }
        super.onMeasure(w, h)
        val l = layout ?: return
        // lines closer than the letters need: room for the marks under the last one, which were cut
        val need = l.getLineBaseline(l.lineCount - 1) + paint.fontMetricsInt.descent - l.height
        if (need > 0) setMeasuredDimension(measuredWidth, measuredHeight + need)
    }

    /**
     * [lines]: [s] holds the ends of its lines. The TextView must not break them again, and it knows nothing of
     * letters that are a little narrower here: for its own measure they are narrower still (its lines are as high).
     */
    private fun write(s: CharSequence, lines: Boolean = false) {
        writing = true
        try { textScaleX = if (lines) 0.75f else 1f; text = s } finally { writing = false }
    }

    /** Writes the ends of the lines into the text. */
    private fun share(room: Int) {
        val s = raw ?: return
        val key = listOf(s, room, paint.textSize, paint.typeface, paint.isFakeBoldText)
        if (madeFor?.let { it[0] === s && it == key } == true) return
        madeFor = key
        made = null
        if (s.none { it in 'א'..'ת' } || s.any { it in 'a'..'z' || it in 'A'..'Z' }) { if (ours || paint.textScaleX != 1f) { ours = false; write(s) }; return }
        shared[s]?.let { (k, t, c) -> if (k == key) { ours = true; closes = c; write(t, true); return } }
        bare = s.toString()
        val from = ArrayList<Int>(); val to = ArrayList<Int>()
        val widths = ArrayList<Float>()
        val space = space()
        val out = SpannableStringBuilder(s)
        val ended = HashSet<Int>()
        var start = 0
        while (start < s.length) {
            val end = passageEnd(s, start)
            ended.add(end)
            from.clear(); to.clear(); widths.clear()
            var p = start
            while (p < end) {
                while (p < end && (s[p] == ' ' || s[p] == '\n')) p++
                if (p >= end) break
                val a = p
                while (p < end && s[p] != ' ' && s[p] != '\n') p++
                // a stroke (paseq) alone goes with the word before it: at the beginning of a line it looks like a hole there
                if (p == a + 1 && (s[a] == '׀' || s[a] == '|' || s[a] == '–' || s[a] == '—') && from.isNotEmpty()) { to[to.size - 1] = p; widths[widths.size - 1] += space + width(s, a, p) }
                else { from.add(a); to.add(p); widths.add(width(s, a, p)) }
            }
            // inside the passage every place between words is a space, but for the ends of the lines
            if (from.isNotEmpty()) for (k in from[0] until to.last()) if (s[k] == '\n') out.replace(k, k + 1, " ")
            val ends = Lines.ends(widths.toFloatArray(), space, room.toFloat())
            for (e in ends) if (e < from.size) out.replace(from[e] - 1, from[e], "\n")
            start = end + 1
        }
        ours = true
        closes = ended
        val t: CharSequence = if (s is Spanned) out else out.toString()
        if (shared.size > 80) shared.clear()
        shared[s] = Triple(key, t, ended)
        write(t, true)
    }

    /**
     * The end of the passage that begins at [start]. The source writes each sentence of a long
     * prayer in a line of its own; they go on in one line here, but not verses, the lines of a piyut
     * and what is numbered (י"ג עיקרים).
     */
    private fun passageEnd(s: CharSequence, start: Int): Int {
        fun end(i: Int): Int { var e = i; while (e < s.length && s[e] != '\n') e++; return e }
        fun long(a: Int, b: Int): Boolean = !(a > start && Passages.numbered(s, a)) && (a until b).count { s[it] in 'א'..'ת' } >= PROSE
        var e = end(start)
        if (!long(start, e)) return e
        while (e < s.length) {
            val next = end(e + 1)
            if (!long(e + 1, next)) return e
            e = next
        }
        return e
    }

    /** What the spans ask for at [i] (a word in bold), in [pen]; returns where they change, [to] at most. */
    private fun penAt(s: CharSequence, i: Int, to: Int): Int {
        pen.set(paint)
        pen.textScaleX = 1f
        pen.color = currentTextColor
        if (s !is Spanned) return to
        val e = s.nextSpanTransition(i, to, CharacterStyle::class.java)
        for (x in s.getSpans(i, e, CharacterStyle::class.java)) x.updateDrawState(pen)
        return e
    }

    private fun space(): Float { penAt("", 0, 0); return pen.measureText(" ") }

    private fun width(s: CharSequence, from: Int, to: Int): Float {
        if (s !is Spanned) { penAt(s, 0, 0); return pen.measureText(bare, from, to) }
        var sum = 0f
        var i = from
        while (i < to) { val e = penAt(s, i, to); sum += pen.measureText(bare, i, e); i = e }
        return sum
    }

    override fun onDraw(c: Canvas) {
        val l = layout
        val s = text
        if (!justify || !ours || l == null) { super.onDraw(c); return }
        if (l !== made) { made = l; lines = arrayOfNulls(l.lineCount); bare = s.toString() }
        c.save()
        c.translate(compoundPaddingLeft.toFloat(), extendedPaddingTop.toFloat())
        val clip = c.clipBounds
        // a line more on each side: when they are close, the marks of one reach into the next
        for (i in (l.getLineForVertical(clip.top) - 1).coerceAtLeast(0)..(l.getLineForVertical(clip.bottom) + 1).coerceAtMost(l.lineCount - 1)) {
            val w = lines[i] ?: line(l, s, i).also { lines[i] = it }
            val y = l.getLineBaseline(i).toFloat()
            var fresh = false
            for (k in w.x.indices) {
                if (w.styled[k]) { penAt(s, w.from[k], w.to[k]); pen.textScaleX = w.scale; fresh = false }
                else if (!fresh) { penAt("", 0, 0); pen.textScaleX = w.scale; fresh = true }
                c.drawText(bare, w.from[k], w.to[k], w.x[k], y, pen)
            }
        }
        c.restore()
    }

    private fun line(l: Layout, s: CharSequence, i: Int): Line {
        val end = l.getLineEnd(i)
        val from = ArrayList<Int>()
        val to = ArrayList<Int>()
        /** Which word each piece is of. */
        val of = ArrayList<Int>()
        var words = 0
        var p = l.getLineStart(i)
        while (p < end) {
            while (p < end && s[p].let { it == ' ' || it == '\n' }) p++
            if (p >= end) break
            var e = p
            while (e < end && s[e] != ' ' && s[e] != '\n') e++
            while (p < e) { val q = penAt(s, p, e); from.add(p); to.add(q); of.add(words); p = q }
            words++
        }
        val n = from.size
        val widths = FloatArray(n)
        fun measure(scale: Float): Float {
            for (k in 0 until n) { penAt(s, from[k], to[k]); pen.textScaleX = scale; widths[k] = pen.measureText(bare, from[k], to[k]) }
            return widths.sum()
        }
        val last = i == l.lineCount - 1 || end - 1 in closes
        val room = l.width.toFloat()
        val sum = measure(1f)
        val space = space()
        val want = Lines.fill(sum, words, space, room, last)
        val f = Lines.exact(want, words, space, room, kotlin.math.abs(sum * want.scale + want.gap * (words - 1) - room) < 1f) { measure(it) }
        val x = FloatArray(n)
        var right = room
        for (k in 0 until n) {
            if (k > 0 && of[k] != of[k - 1]) right -= f.gap
            right -= widths[k]
            // whole pixels, as the letters are: the gaps of a line are then the same to the eye
            x[k] = Math.round(right).toFloat()
        }
        return Line(from.toIntArray(), to.toIntArray(), x, f.scale,
            BooleanArray(n) { s is Spanned && s.getSpans(from[it], to[it], CharacterStyle::class.java).isNotEmpty() })
    }

    companion object {
        /** The passages seen last, with their lines: scrolling back does not measure them again. Of the main thread only. */
        private val shared = java.util.IdentityHashMap<CharSequence, Triple<List<Any?>, CharSequence, Set<Int>>>()

        /** Letters of a sentence that is not a verse or a line of a piyut. */
        private const val PROSE = 60

        /** Room at the sides of every text, in dp: what is around it has less by that much. */
        const val AIR = 4

        /** How [type] is written, by the settings of [p]: the same in a prayer and in the settings' sample. */
        fun style(tv: PrayerText, ui: Ui, p: Prefs, type: Char, teamim: Boolean, size: Int = p.fontSize) {
            val t = ui.t
            val f = if (teamim) Fonts.teamim(tv.context, p.font) else Fonts.get(tv.context, p.font)
            val base = size.toFloat()
            val said = type != Item.HEADER && type != Item.INSTRUCTION && type != Item.NOTE
            tv.setLineSpacing(0f, if (type == Item.INSTRUCTION || type == Item.NOTE) 1.15f else (p.lineSpacing / 10f).let { if (type == Item.HEADER) it.coerceAtLeast(1f) else it })
            tv.background = null
            tv.gravity = if (type == Item.HEADER) Gravity.CENTER else Gravity.START
            tv.justify = said && p.justify
            // the font itself has no bold: the letters are thickened, also on Android 4.4
            tv.paint.isFakeBoldText = type == Item.HEADER
            fun look(scale: Float, color: Int, face: android.graphics.Typeface, side: Int, top: Int, bottom: Int) {
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, base * scale)
                tv.setTextColor(color)
                tv.typeface = face
                // the marks and the edge of a letter may reach a little over its place, and what is out of the view is cut
                tv.setPadding(ui.dp(side + AIR), ui.dp(top), ui.dp(side + AIR), ui.dp(bottom))
            }
            when (type) {
                // one size larger than the prayer
                Item.HEADER -> look((base + 1) / base, Colors.of(p.colorInstr, t.readerBg) ?: t.readerAccent, f, 0, 14, 4)
                Item.INSTRUCTION -> look(0.72f, Colors.of(p.colorInstr, t.readerBg) ?: t.readerInstr, Fonts.ui(tv.context, t.uiFont), 0, 4, 4)
                Item.NOTE -> look(0.68f, Ui.blend(t.readerText, t.readerBg, 0.35f), Fonts.ui(tv.context, t.uiFont), 0, 2, 2)
                Item.SPECIAL -> {
                    val bg = Colors.specialBg(t)
                    tv.background = ui.rounded(bg, 8)
                    look(1f, Colors.of(p.colorSpecial, bg) ?: t.readerText, f, 8, 4, 4)
                }
                else -> look(1f, t.readerText, f, 0, 2, 2)
            }
        }

        /** A heading whose second line is small, at the right side, under the name. */
        fun withSub(s: CharSequence): CharSequence {
            val at = s.indexOf('\n')
            if (at < 0) return s
            return SpannableString(s).apply {
                setSpan(RelativeSizeSpan(0.7f), at + 1, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(AlignmentSpan.Standard(Layout.Alignment.ALIGN_NORMAL), at + 1, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }

        fun make(ctx: Context) = PrayerText(ctx).apply {
            textDirection = View.TEXT_DIRECTION_RTL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
    }
}

/** The colors to choose for instructions and for additions. Each is brought to a shade that can be read on the page. */
object Colors {
    private class C(val id: String, val label: String, val rgb: Int)
    private val ALL = listOf(
        C("blue", "כחול", 0xFF1D4ED8.toInt()), C("red", "אדום", 0xFFC8102E.toInt()), C("green", "ירוק", 0xFF0A7D33.toInt()),
        C("teal", "טורקיז", 0xFF007C7C.toInt()), C("purple", "סגול", 0xFF7B2CBF.toInt()), C("orange", "כתום", 0xFFD9480F.toInt()),
        C("brown", "חום", 0xFF7A4A12.toInt()), C("gray", "אפור", 0xFF5A5F66.toInt()))

    val CHOICES: List<Pair<String, String>> = listOf("" to "לפי ערכת הנושא") + ALL.map { it.id to it.label }

    /** Contrast that every chosen color has against what is behind it. */
    const val MIN = 6.0

    /** What is behind an addition: the page with a tint of the accent. */
    fun specialBg(t: Theme): Int = Ui.blend(t.readerBg, t.readerAccent, if (t.dark) 0.14f else 0.08f)

    /** The color [id] on [bg], darker or lighter as needed; null for the theme's own. */
    fun of(id: String, bg: Int): Int? {
        val c = ALL.firstOrNull { it.id == id }?.rgb ?: return null
        val to = if (Ui.luminance(bg) > 0.4) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        var f = 0f
        while (f < 1f) {
            val x = Ui.blend(c, to, f)
            if (Ui.contrast(x, bg) >= MIN) return x
            f += 0.04f
        }
        return to
    }
}
