package il.hegyonlibi

import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ListView
import il.hegyonlibi.data.Prefs
import il.hegyonlibi.ui.PrayerText
import il.hegyonlibi.ui.ReaderPage

/**
 * Reads whole prayers on the phone as the user does, page after page with 8 and back with 2, and checks by the
 * pixels and the places of the lines that
 *  - every line is seen whole on one of the pages, and the last one of a page again on the next;
 *  - no letter is at the very edge of the text, where it would be cut, no line begins further in, and the words are apart;
 *  - the last line of the prayer has two empty lines under it.
 * No test library is needed: am instrument -w -e rites hagra -e mode fast il.hegyonlibi.test/il.hegyonlibi.Walk
 * ("fast" jumps to the end of each movement; "keys" sends real keys, also long ones, and looks at the screen itself).
 */
class Walk : Instrumentation() {
    private lateinit var args: Bundle
    private lateinit var act: MainActivity
    private val out = StringBuilder()
    private var faults = 0

    override fun onCreate(a: Bundle) { super.onCreate(a); args = a; start() }

    override fun onStart() {
        super.onStart()
        try { run() } catch (e: Throwable) { faults++; say("FAULT ${android.util.Log.getStackTraceString(e)}") }
        finish(if (faults == 0) -1 else 1, Bundle().apply { putString("stream", "\nwalk done, faults: $faults\n") })
    }

    private fun say(s: String) { sendStatus(0, Bundle().apply { putString("stream", "$s\n") }) }
    private var told = 0
    private fun fault(s: String) { faults++; if (told++ < 12) say("  FAULT $s") }

    private class V(val name: String, val size: Int, val font: String = "david", val space: Int = 10, val justify: Boolean = true, val teamim: String = "usual",
                    val full: Boolean = false, val hide: Boolean = true, val name2: String = "yy")

    private val fast = listOf(
        V("the user's", 22), V("26", 26, space = 8), V("18 dense", 18, space = 7), V("34", 34, space = 9), V("not justified", 22, justify = false, space = 7),
        V("frank 24", 24, "frank", 12), V("keter 22", 22, "keter", 7), V("noto te'amim", 20, "noto", 10, teamim = "all"), V("full screen", 23, full = true, space = 15),
        V("bar stays", 27, "hadasim", 10, hide = false), V("rashi 16", 16, "rashi", 7), V("alef 30", 30, "alef", 20), V("shofar", 21, "shofar", 7), V("miriam 25", 25, "miriam", 8))
    private val keys = listOf(V("the user's", 22), V("26", 26, space = 8), V("full screen", 24, full = true, space = 7))

    private fun run() {
        val p = Prefs.get(targetContext)
        act = startActivitySync(Intent(targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
        waitForIdleSync()
        val mode = args.getString("mode") ?: "fast"
        val ids = (args.getString("ids") ?: "shacharit,mincha,maariv").split(',')
        val only = args.getString("only")
        for (rite in (args.getString("rites") ?: "ashkenaz").split(',')) for (v in (if (mode == "fast") fast else keys)) {
            if (only != null && only !in v.name) continue
            main {
                p.nusach = rite; p.fontSize = v.size; p.font = v.font; p.lineSpacing = v.space; p.justify = v.justify; p.teamim = v.teamim
                p.fullScreen = v.full; p.hideBar = v.hide; p.divineName = v.name2; p.resume = false; p.withMinyan = true; p.alert = false
            }
            for (id in ids) { told = 0; walk(rite, v, id, mode == "fast") }
        }
    }

    private fun main(f: () -> Unit) = runOnMainSync(f)
    private fun <T> get(f: () -> T): T { var x: T? = null; main { x = f() }; @Suppress("UNCHECKED_CAST") return x as T }

    // what is private in the page
    private fun field(o: Any, n: String): Any? = o.javaClass.getDeclaredField(n).apply { isAccessible = true }.get(o)
    private fun call(o: Any, n: String, t: Array<Class<*>>, vararg a: Any?): Any? = o.javaClass.getDeclaredMethod(n, *t).apply { isAccessible = true }.invoke(o, *a)
    private val I = Int::class.javaPrimitiveType!!
    private val B = Boolean::class.javaPrimitiveType!!

    private lateinit var page: ReaderPage
    private lateinit var list: ListView

    /** The lines that are seen whole now, each as item * 1000 + line; [edge] and the bottom of the list are the sides. */
    private class Seen(val whole: List<Int>, val end: Int, val line: Int, val height: Int)
    private fun seen(): Seen = get {
        val edge = call(page, "edge", arrayOf(B), field(page, "barShown")) as Int
        val w = ArrayList<Int>()
        var end = Int.MAX_VALUE; var line = 0
        for (k in 0 until list.childCount) {
            val tv = list.getChildAt(k) as? PrayerText ?: continue
            val l = tv.layout ?: continue
            val y = tv.top + tv.paddingTop; val low = tv.paint.fontMetricsInt.descent
            val at = list.firstVisiblePosition + k
            for (i in 0 until l.lineCount) {
                // the marks of the line before may reach into the top of this one, and its own air may be over the edge
                if (y + l.getLineTop(i) >= edge - 2 && y + l.getLineBaseline(i) + low <= list.height) w.add(at * 1000 + i)
                total.add(at * 1000 + i)
            }
            if (at == list.count - 1) { end = y + l.getLineBaseline(l.lineCount - 1) + low; line = tv.lineHeight }
        }
        Seen(w, end, line, list.height)
    }
    /** Every line that was laid out. */
    private val total = java.util.TreeSet<Int>()

    private fun findList(v: View): ListView? {
        if (v is ListView && v.tag == "reader") return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findList(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun walk(rite: String, v: V, id: String, quick: Boolean) {
        main { while (act.top() is ReaderPage) act.pop(); act.open(id) }
        val until = SystemClock.uptimeMillis() + 20000
        while (true) {
            waitForIdleSync(); SystemClock.sleep(60)
            val l = get { (act.top() as? ReaderPage)?.takeIf { field(it, "opened") != null }?.let { page = it; findList(act.window.decorView) }?.takeIf { it.childCount > 0 && it.count > 1 } }
            if (l != null) { list = l; break }
            if (SystemClock.uptimeMillis() > until) { fault("$rite $id did not open"); return }
        }
        SystemClock.sleep(300); waitForIdleSync()
        total.clear(); drawn.clear(); narrow = 99f; most = 0f; pitch = 0
        val all = java.util.TreeSet<Int>()
        var pages = 1; var again = 0; var back = 0
        var was = seen(); all.addAll(was.whole); look(quick)
        val t0 = SystemClock.uptimeMillis()
        // to the end
        while (pages < 1500) {
            turn(8, quick, pages); if (quick && v.size == 22) disturb()
            val now = seen()
            if (now.whole == was.whole) break
            look(quick); pages++
            if (now.whole.isEmpty()) { fault("$rite $id ${v.name}: a page with no whole line after ${was.whole.lastOrNull()}"); continue }
            val a = was.whole.last(); val b = now.whole.first()
            if (b <= a) again++ else if (next(a) != b) fault("$rite $id ${v.name}: after line ${a / 1000}:${a % 1000} comes ${b / 1000}:${b % 1000}")
            if (now.end != Int.MAX_VALUE && now.end <= now.height && now.end + 2 * now.line > now.height + 2) fault("$rite $id ${v.name}: the end is at ${now.end} of ${now.height}, a line is ${now.line}")
            all.addAll(now.whole); was = now
        }
        val lost = total.filter { it !in all }
        if (lost.isNotEmpty()) fault("$rite $id ${v.name}: never seen whole: ${lost.take(5).map { "${it / 1000}:${it % 1000}" }} and in all ${lost.size}")
        if (get { list.lastVisiblePosition != list.count - 1 }) fault("$rite $id ${v.name}: it did not come to the end")
        // and back
        val up = java.util.TreeSet<Int>(was.whole); var n = 0
        while (n++ < 1500) {
            turn(2, quick, n); if (quick && v.size == 22) disturb()
            val now = seen()
            if (now.whole == was.whole) break
            val a = was.whole.first(); val b = now.whole.last()
            if (b >= a) back++ else if (next(b) != a) fault("$rite $id ${v.name}: going up, over line ${a / 1000}:${a % 1000} comes ${b / 1000}:${b % 1000}")
            up.addAll(now.whole); was = now
        }
        val gone = total.filter { it !in up }
        if (gone.isNotEmpty()) fault("$rite $id ${v.name}: not seen going up: ${gone.take(5).map { "${it / 1000}:${it % 1000}" }} and in all ${gone.size}")
        say("$rite $id, ${v.name}: ${total.size} lines, $pages pages down ($again with the line again), $n up ($back); ${SystemClock.uptimeMillis() - t0} ms; drawn ${drawn.size}, smallest space $narrow px, old way off by %.1f px, a line $pitch px".format(most))
    }

    /** What an accessibility service does when it reads the screen, and a list that is laid out again: the text stays at its place. */
    private fun disturb() {
        fun at() = get { list.firstVisiblePosition to (list.getChildAt(0)?.top ?: 0) }
        val was = at()
        main { for (k in 0 until list.childCount) (list.getChildAt(k) as? PrayerText)?.let { it.setText(it.text, android.widget.TextView.BufferType.SPANNABLE) } }
        waitForIdleSync(); SystemClock.sleep(25); waitForIdleSync()
        if (at() != was) fault("read by a service: from $was to ${at()}")
        main { list.getChildAt(list.childCount / 2).requestLayout() }
        waitForIdleSync(); SystemClock.sleep(25); waitForIdleSync()
        if (at() != was) fault("laid out again: from $was to ${at()}")
    }

    private fun next(a: Int): Int? = total.higher(a)

    private fun turn(digit: Int, quick: Boolean, n: Int) {
        if (quick) main {
            call(page, "page", arrayOf(I), if (digit == 8) 1 else -1)
            // to the end of the movement at once
            val g = field(page, "glide") as il.hegyonlibi.engine.Glide
            val left = g.ahead; g.stop()
            if (left != 0) call(page, "shift", arrayOf(I), left)
        } else {
            // a press of a tenth of a second, and now and then one of half a second with the repeats of a held key
            val code = if (digit == 8) KeyEvent.KEYCODE_8 else KeyEvent.KEYCODE_2
            val t = SystemClock.uptimeMillis()
            main { act.dispatchKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0)) }
            val hold = if (n % 3 == 0) 650 else if (n % 3 == 1) 90 else 300
            var r = 0
            while (SystemClock.uptimeMillis() - t < hold) { SystemClock.sleep(40); if (SystemClock.uptimeMillis() - t > 400) main { act.dispatchKeyEvent(KeyEvent(t, SystemClock.uptimeMillis(), KeyEvent.ACTION_DOWN, code, ++r)) } }
            main { act.dispatchKeyEvent(KeyEvent(t, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, code, 0)) }
            var a = -1; var k = 0
            while (k < 3) { SystemClock.sleep(50); val b = get { if ((field(page, "glide") as il.hegyonlibi.engine.Glide).moving) -2 else list.firstVisiblePosition * 10000 + (list.getChildAt(0)?.top ?: 0) }; if (b != -2 && a == b) k++ else k = 0; a = b }
        }
    }

    // ---------- how the lines are drawn ----------

    private val drawn = HashSet<Int>()
    private var narrow = 99f
    /** How far a word was from its place when its width was measured at 1 and multiplied. */
    private var most = 0f
    private var pitch = 0

    private fun look(quick: Boolean) = main {
        for (k in 0 until list.childCount) (list.getChildAt(k) as? PrayerText)?.let { ink(it, list.firstVisiblePosition + k) }
    }

    private fun how(tv: PrayerText, l: android.text.Layout, i: Int): String {
        val x = PrayerText::class.java.getDeclaredMethod("line", android.text.Layout::class.java, CharSequence::class.java, I).apply { isAccessible = true }.invoke(tv, l, tv.text, i)!!
        val xs = field(x, "x") as FloatArray; val raw = field(tv, "raw") as CharSequence
        return "scale ${field(x, "scale")}, words at ${xs.toList()}, room ${l.width} of ${tv.width - tv.paddingLeft - tv.paddingRight}, line $i of ${l.lineCount}, same text ${raw.length == tv.text.length}, paint ${tv.paint.textScaleX} ${tv.paint.textSize}: ${tv.text.subSequence(l.getLineStart(i), l.getLineEnd(i))}"
    }

    private fun px0(tv: PrayerText, s: CharSequence) = android.text.TextPaint(tv.paint).apply { textScaleX = 1f }.measureText(s.toString())

    /** Draws the letters of [tv] alone, and looks where they are in each line. */
    private fun ink(tv: PrayerText, at: Int) {
        val l = tv.layout ?: return
        if (tv.justify && tv.text.any { it in 'א'..'ת' } && tv.text.none { it in 'a'..'z' } && !(field(tv, "ours") as Boolean)) fault("item $at is not written to the two sides: ${tv.text.take(40)}")
        if (tv.isLayoutRequested) fault("item $at was not measured")
        (list.adapter.getItem(at) as? il.hegyonlibi.engine.Item)?.let { x -> val r = field(tv, "raw") as CharSequence; if (!x.text.contains("<br") && r.count { it == '\n' } != x.lines.size - 1) fault("item $at was given ${x.lines.size} lines, and has ${r.count { it == '\n' } + 1}: ${r.take(60)}") }
        // what is seen again is looked at again: another view of the list may hold it now
        if ((!drawn.add(at * 1000) && at % 4 != 0) || tv.width <= 0 || tv.height <= 0) return
        val h = tv.height
        val bmp = Bitmap.createBitmap(tv.width, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        android.view.View::class.java.getDeclaredMethod("onDraw", Canvas::class.java)
        PrayerText::class.java.getDeclaredMethod("onDraw", Canvas::class.java).apply { isAccessible = true }.invoke(tv, c)
        val w = tv.width; val px = IntArray(w * h); bmp.getPixels(px, 0, w, 0, 0, w, h); bmp.recycle()
        val s = tv.text
        val ours = tv.justify && field(tv, "ours") as Boolean
        val left = tv.paddingLeft; val right = w - tv.paddingRight
        val space = android.text.TextPaint(tv.paint).apply { textScaleX = 1f }.measureText(" ")
        for (i in 0 until l.lineCount) {
            drawn.add(at * 1000 + i)
            val base = tv.paddingTop + l.getLineBaseline(i)
            // from the top of the letters to their foot: the marks of other lines are not in it
            val top = (base - tv.textSize * 0.55f).toInt().coerceIn(0, h - 1); val foot = base.coerceIn(0, h - 1)
            val cols = BooleanArray(w)
            for (y in top until foot) for (x in 0 until w) if ((px[y * w + x] ushr 24) > 90) cols[x] = true
            val a = cols.indexOf(true); val b = cols.lastIndexOf(true)
            val words = s.subSequence(l.getLineStart(i), l.getLineEnd(i)).split(' ', '\n').filter { x -> x.any { it in 'א'..'ת' } }
            if (words.isEmpty() && l.getLineEnd(i) - l.getLineStart(i) > 0 && s.subSequence(l.getLineStart(i), l.getLineEnd(i)).isBlank()) fault("item $at line $i of ${l.lineCount} is empty")
            if (a < 0) { if (words.isNotEmpty()) fault("item $at line $i: nothing is drawn: ${words.take(3)}"); continue }
            if (a <= 0 || b >= w - 1) fault("item $at line $i is cut at the side: $a to $b of $w: ${words.take(3)}")
            if (tv.gravity and android.view.Gravity.HORIZONTAL_GRAVITY_MASK != android.view.Gravity.CENTER_HORIZONTAL && right - b > 4 + tv.textSize / 8 && s[l.getLineStart(i)] !in "\"'”“״׳(") fault("item $at line $i begins ${right - b} px further in ($a to $b, measured ${px0(tv, s.subSequence(l.getLineStart(i), l.getLineEnd(i)))}): ${s.subSequence(l.getLineStart(i), l.getLineEnd(i))}")
            if (i > 0 && s.length > 200) pitch = l.getLineBaseline(i) - l.getLineBaseline(i - 1)
            if (!ours || words.size < 2) continue
            // the spaces between the words: as many as there are words, and each is wide enough to be seen
            val runs = ArrayList<Int>(); var n = 0
            for (x in a..b) if (cols[x]) { if (n > 0) runs.add(n); n = 0 } else n++
            runs.sortDescending()
            val g = runs.getOrElse(words.size - 2) { 0 }
            if (g < narrow) narrow = g.toFloat()
            if (g < 2) fault("item $at line $i: a space of $g px, a usual one is $space: ${words.joinToString(" ")}")
            val p = android.text.TextPaint(tv.paint)
            for (x in words) { p.textScaleX = 1f; val one = p.measureText(x); p.textScaleX = 1.08f; most = maxOf(most, Math.abs(p.measureText(x) - one * 1.08f)) }
            // a line that goes on reaches the left side too, but for two or three words that would be at the two sides of the screen
            val raw = field(tv, "raw") as CharSequence; val e = l.getLineEnd(i) - 1
            val item = list.adapter.getItem(at) as? il.hegyonlibi.engine.Item
            if (i < l.lineCount - 1 && (raw[e] != '\n' || item?.lines?.size == 1 && !item.text.contains("<br")) && a - left > 5 + tv.textSize / 8 && (a - left) / (words.size - 1) < 2 * space) fault("item $at line $i does not reach the left side: $a, ${how(tv, l, i)}")
        }
    }
}
