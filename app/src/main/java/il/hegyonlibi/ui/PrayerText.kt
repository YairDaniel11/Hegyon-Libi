package il.hegyonlibi.ui

import android.content.Context
import android.graphics.Canvas
import android.os.Build
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.style.AlignmentSpan
import android.text.style.RelativeSizeSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.TextView
import il.hegyonlibi.data.Prefs
import il.hegyonlibi.engine.Item

/**
 * A passage of a prayer. With [justify], its lines reach both sides. Android has that since 8.0;
 * before it the words are drawn here one by one, with the room left in the line shared between
 * them. The lines themselves are those the TextView broke, so nothing is measured twice, and the
 * places of the words are worked out once for each line that is seen.
 */
class PrayerText(ctx: Context) : TextView(ctx) {
    var justify = false
        set(v) { if (field != v) { field = v; invalidate() } }

    /** A line's words: where each starts and ends in the text, and its left side. */
    private class Line(val from: IntArray, val to: IntArray, val x: FloatArray)
    private var made: Layout? = null
    private var lines: Array<Line?> = emptyArray()
    private var plain = true

    override fun onDraw(c: Canvas) {
        val l = layout
        val s = text
        if (!justify || Build.VERSION.SDK_INT >= 26 || l == null || s !is String) { super.onDraw(c); return }
        if (l !== made) {
            made = l
            lines = arrayOfNulls(l.lineCount)
            // words that run from left to right have an order of their own: left as they are
            plain = s.none { it in '0'..'9' || it in 'a'..'z' || it in 'A'..'Z' }
        }
        if (!plain) { super.onDraw(c); return }
        paint.color = currentTextColor
        c.save()
        c.translate(compoundPaddingLeft.toFloat(), extendedPaddingTop.toFloat())
        val clip = c.clipBounds
        // a line more on each side: when they are close, the marks of one reach into the next
        for (i in (l.getLineForVertical(clip.top) - 1).coerceAtLeast(0)..(l.getLineForVertical(clip.bottom) + 1).coerceAtMost(l.lineCount - 1)) {
            val w = lines[i] ?: line(l, s, i).also { lines[i] = it }
            val y = l.getLineBaseline(i).toFloat()
            for (k in w.x.indices) c.drawText(s, w.from[k], w.to[k], w.x[k], y, paint)
        }
        c.restore()
    }

    /** Lines closer than the letters need: room for the marks under the last one, which were cut. */
    override fun onMeasure(w: Int, h: Int) {
        super.onMeasure(w, h)
        val l = layout ?: return
        val need = l.getLineBaseline(l.lineCount - 1) + paint.fontMetricsInt.descent - l.height
        if (need > 0) setMeasuredDimension(measuredWidth, measuredHeight + need)
    }

    private fun line(l: Layout, s: String, i: Int): Line {
        val end = l.getLineEnd(i)
        val from = ArrayList<Int>()
        val to = ArrayList<Int>()
        var p = l.getLineStart(i)
        while (p < end) {
            while (p < end && s[p].let { it == ' ' || it == '\n' }) p++
            if (p >= end) break
            from.add(p)
            while (p < end && s[p] != ' ' && s[p] != '\n') p++
            to.add(p)
        }
        val n = from.size
        val widths = FloatArray(n) { paint.measureText(s, from[it], to[it]) }
        val space = paint.measureText(" ")
        val last = i == l.lineCount - 1 || s[end - 1] == '\n'
        val spread = if (n > 1) (l.width - widths.sum()) / (n - 1) else space
        // the end of a passage, and a line with so few words that the gaps would look like holes
        val gap = if (last || spread > space * MAX_GAP) space else spread
        val x = FloatArray(n)
        var right = l.width.toFloat()
        for (k in 0 until n) { x[k] = right - widths[k]; right = x[k] - gap }
        return Line(from.toIntArray(), to.toIntArray(), x)
    }

    companion object {
        private const val MAX_GAP = 6f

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
            if (Build.VERSION.SDK_INT >= 26) tv.justificationMode =
                if (tv.justify) Layout.JUSTIFICATION_MODE_INTER_WORD else Layout.JUSTIFICATION_MODE_NONE
            // the font itself has no bold: the letters are thickened, also on Android 4.4
            tv.paint.isFakeBoldText = type == Item.HEADER
            fun look(scale: Float, color: Int, face: android.graphics.Typeface, side: Int, top: Int, bottom: Int) {
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, base * scale)
                tv.setTextColor(color)
                tv.typeface = face
                tv.setPadding(ui.dp(side), ui.dp(top), ui.dp(side), ui.dp(bottom))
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
