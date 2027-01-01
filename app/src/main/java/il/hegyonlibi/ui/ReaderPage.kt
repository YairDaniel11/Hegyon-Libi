package il.hegyonlibi.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.text.Html
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import il.hegyonlibi.Catalog
import il.hegyonlibi.MainActivity
import il.hegyonlibi.Quiet
import il.hegyonlibi.Siddur
import il.hegyonlibi.Today
import il.hegyonlibi.engine.Glide
import il.hegyonlibi.engine.Item
import il.hegyonlibi.engine.Sections
import il.hegyonlibi.engine.Teamim
import il.hegyonlibi.engine.Turn
import il.hegyonlibi.prayer.Wakefulness
import kotlin.concurrent.thread

/**
 * A prayer. The text is a list of short items, so only what is on the screen is laid out,
 * which keeps even שחרית of a Yom Tov quick on a slow phone.
 *
 * Keys: ▲▼ scroll, 2/8 a page (or the other way round, by the settings), 4/6 (◀▶) the previous or next section, 5 or OK the list of
 * sections, and held the quick menu ([quick]), * and # the size of the letters, 0 automatic scrolling, 1 the beginning, 3 and 9 the end,
 * 7 and 9 the light in night mode (then only 3 is the end),
 * menu: the sections too (on a touch screen, by the settings, with auto scroll). Back leaves the prayer.
 */
class ReaderPage(act: MainActivity, val id: String, private val section: String?) : Page(act) {
    override val inPlace get() = false
    private var opened: Catalog.Opened? = null
    private var error: String? = null
    private var loading = false
    private lateinit var list: ListView
    private lateinit var titleView: TextView
    private lateinit var sectionView: TextView
    private lateinit var progress: ProgressLine
    private lateinit var keysBar: View
    private lateinit var topBox: LinearLayout
    /** Height of the top bar, without the line of progress under it. */
    private var barH = 0
    private var barShown = true
    /** The whole screen for the text: no title and no line of keys (with touch the title comes back on scrolling up, its button is the menu). */
    private val bare get() = p.fullScreen && !Device.touch(act)
    private val hides get() = p.hideBar || p.fullScreen
    /** Until when a movement is not the user's scrolling (a jump, another size). */
    private var still = 0L
    private var seen = 0 to 0
    private var special: TextView? = null
    private val main = Handler(Looper.getMainLooper())
    private var size: Int = p.fontSize
    private var auto = false
    private var speed: Int = p.scrollSpeed
    private var restored = false
    private var lastSection = -1
    private var adapter: Adapter? = null
    /** Where the list was when the page is built again (new settings): first position and its top. */
    private var keep: Pair<Int, Int>? = null

    /** The settings [opened] was made with: first those that change the text, then its writing. */
    private var contentKey: Pair<String, String>? = null
    private fun content() = "${p.nusach} ${p.female} ${p.withMinyan} ${p.purimDate} ${p.cityId}" to "${p.divineName} ${p.teamim} ${p.sickOn} ${p.sickNames}"

    private val dayKey: String = act.day().let { (if (id == Siddur.MAARIV) it.night else it.day).toString() }

    // ---------- building ----------

    override fun build(): View {
        val t = ui.t
        if (::list.isInitialized && opened != null) keep = left ?: topPos()
        left = null
        size = p.fontSize
        speed = p.scrollSpeed
        special = null
        lastSection = -1
        // another setting changed what is said or how it is written: made again
        if (opened != null && contentKey != content()) {
            if (contentKey?.first != content().first) { keep = null; restored = true }
            opened = null
        }
        val frame = ui.vertical().apply { setBackgroundColor(t.readerBg) }
        val bar = ui.horizontal().apply {
            setBackgroundColor(t.surface)
            setPadding(ui.dp(10), ui.dp(5), ui.dp(10), ui.dp(5))
        }
        titleView = ui.text(opened?.title ?: "", ui.bodySp + 1, t.text, bold = true, lines = 1)
        sectionView = ui.text("", ui.subSp + 0.5f, t.sub, lines = 1).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL }
        bar.addView(titleView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        bar.addView(sectionView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        // a touch screen has no menu key
        if (Device.touch(act)) bar.addView(ui.iconButton(if (Device.prayerMenu(act, p) == "menu") "תפריט" else "קטעים", "קטעים ותפריט", "reader:menu") { menu() }.apply {
            setOnLongClickListener { quick(false); true }
            isFocusable = false; setTextSize(TypedValue.COMPLEX_UNIT_SP, ui.subSp + 1); setPadding(ui.dp(10), ui.dp(4), ui.dp(10), ui.dp(4))
        },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = ui.dp(6) })
        // the bar lies over the list, so hiding it does not move the text; the line of progress stays
        topBox = ui.vertical().apply { addView(bar) }
        progress = ProgressLine(act, t.line, t.readerAccent)
        topBox.addView(progress, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(3)))
        topBox.measure(View.MeasureSpec.makeMeasureSpec(act.resources.displayMetrics.widthPixels, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
        barH = if (bare) 0 else topBox.measuredHeight - ui.dp(3)
        barShown = true
        if (bare) topBox.visibility = View.GONE

        list = TextList(act).apply {
            divider = null
            dividerHeight = 0
            isVerticalScrollBarEnabled = true
            setBackgroundColor(t.readerBg)
            cacheColorHint = t.readerBg
            selector = android.graphics.drawable.ColorDrawable(0)
            itemsCanFocus = false
            isFocusable = true
            isFocusableInTouchMode = false
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            tag = "reader"
            // room after the end, so the last sections can also come to the top of the screen
            setPadding(ui.dp(12 - PrayerText.AIR), edge(true) + ui.dp(4), ui.dp(12 - PrayerText.AIR), (act.resources.displayMetrics.heightPixels * 0.55f).toInt())
            clipToPadding = false
        }
        list.setOnScrollListener(object : AbsListView.OnScrollListener {
            override fun onScrollStateChanged(v: AbsListView?, s: Int) {}
            override fun onScroll(v: AbsListView?, first: Int, visible: Int, total: Int) { follow(); onScrolled() }
        })
        touch()
        frame.addView(FrameLayout(act).apply {
            addView(list, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(topBox, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        keysBar = ui.softkeys("קטעים", (if (p.arrowsPage) "דף: ▲▼" else "דף: 2/8") + " · גלילה: 0", "חזרה")
        if (ui.showKeys && !p.fullScreen) frame.addView(keysBar)
        // the phone's clock is not seen: this one has a narrow line of its own at the bottom, so it never lies on the words
        clock = if (!p.fullScreen || !p.fullScreenClock) null else ui.text("", ui.subSp, t.readerInstr, bold = true, lines = 1).apply {
            gravity = Gravity.LEFT or Gravity.CENTER_VERTICAL
            setPadding(ui.dp(12), 0, ui.dp(12), ui.dp(1))
            setBackgroundColor(t.readerBg)
            tag = "clock"
        }
        clock?.let { frame.addView(it, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)) }

        val o = opened
        when {
            o != null -> show(o)
            error != null -> showError()
            else -> load()
        }
        return frame
    }

    // ---------- the hour, on the whole screen ----------

    private var clock: TextView? = null
    private val minute = object : Runnable {
        override fun run() {
            val c = clock ?: return
            c.text = java.text.SimpleDateFormat("H:mm", java.util.Locale.US).format(java.util.Date())
            main.postDelayed(this, 60_000L - System.currentTimeMillis() % 60_000L + 200)
        }
    }
    private fun startClock() { main.removeCallbacks(minute); if (clock != null) minute.run() }

    private fun load() {
        if (loading) return
        loading = true
        val made = content()
        contentKey = made
        titleView.text = "טוען…"
        val started = System.currentTimeMillis()
        thread(name = "open") {
            val r = runCatching { Catalog.open(act, p, act.day(), id) }
            main.post {
                loading = false
                val o = r.getOrNull()
                if (o == null) {
                    error = r.exceptionOrNull()?.let { "לא הצלחתי לפתוח את התפילה." } ?: "אין מה להציג כאן היום."
                    r.exceptionOrNull()?.let { android.util.Log.e("hegyon", "open $id", it) }
                    showError()
                } else {
                    opened = o
                    android.util.Log.i("hegyon", "[hegyon] opened $id in ${System.currentTimeMillis() - started}ms, ${o.rendered.items.size} items")
                    show(o)
                }
            }
        }
    }

    private fun showError() {
        titleView.text = Catalog.titleOf(act, id)
        list.adapter = null
        special?.let { list.removeHeaderView(it) }
        val msg = ui.text(error ?: "", ui.bodySp + 1, ui.t.readerText).apply {
            gravity = Gravity.CENTER; setPadding(ui.dp(16), ui.dp(40), ui.dp(16), ui.dp(40))
        }
        list.addHeaderView(msg, null, false)
        list.adapter = Adapter(emptyList())
    }

    private fun show(o: Catalog.Opened) {
        titleView.text = o.title
        if (list.headerViewsCount == 0 && p.specialLine && id in Siddur.SERVICE_NAMES) {
            val line = Today.special(id, act.day().flagsFor(id))
            if (line.isNotEmpty()) {
                special = ui.text("היום: $line", ui.subSp + 1, ui.t.readerInstr, bold = true).apply {
                    gravity = Gravity.CENTER
                    setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(6))
                    background = ui.rounded(Ui.blend(ui.t.readerBg, ui.t.readerAccent, 0.10f), 10)
                }
                list.addHeaderView(special, null, false)
            }
        }
        adapter = Adapter(o.rendered.items)
        list.adapter = adapter
        keep?.let { (f, top) -> keep = null; jump(f.coerceAtMost(list.count - 1), top); if (hideAgain) bar(false); hideAgain = false }
        if (!restored) {
            restored = true
            val target = section?.let { s -> il.hegyonlibi.prayer.OpenRequest.matchLabel(s, o.rendered.sections) }?.takeIf { it >= 0 }
            // in a prayer of שבת, also a passage with no heading of its own
            val passage = section?.takeIf { target == null && id.startsWith(il.hegyonlibi.prayer.OnShabbat.PREFIX) }
                ?.let { s -> il.hegyonlibi.prayer.OpenRequest.place(s, o.rendered) }?.takeIf { it >= 0 }
            // the book of תהילים goes on from where it was; a prayer only if the settings ask for it
            val left = if (target == null && passage == null && (p.resume || id == il.hegyonlibi.prayer.Tehillim.ID_ALL)) p.position(key())
                ?.takeIf { (it.third == dayKey || id == il.hegyonlibi.prayer.Tehillim.ID_ALL || id.startsWith("mine:")) && it.first < o.rendered.items.size } else null
            when {
                target != null -> toItem(o.rendered.nav[target])
                passage != null -> toItem(passage)
                left != null -> jump(pos(left.first), left.second)
                // the section chosen in the settings; on a day without it, the beginning
                else -> p.startOf(id)?.let { (name, nth) -> Sections.find(o.rendered.sections, name, nth) }?.takeIf { it > 0 }?.let { toItem(o.rendered.nav[it]) }
            }
        }
        list.post { android.util.Log.i("hegyon", "[hegyon] $id begins at ${topPos()}, section ${sectionView.text}, resume=${p.resume}") }
        list.post { list.requestFocus(); onScrolled() }
    }

    /**
     * Puts list position [position] at [y] from the top. Right after a new adapter, ListView
     * (with keys, not touch) only brings the item into view, so it is done again after the layout.
     */
    private fun jump(position: Int, y: Int) {
        left = null
        glide.stop()
        android.util.Log.i("hegyon", "[hegyon] jump to $position/${list.count} y=$y touch=${list.isInTouchMode}")
        moved()
        list.setSelectionFromTop(position, y)
        list.viewTreeObserver.addOnGlobalLayoutListener(object : android.view.ViewTreeObserver.OnGlobalLayoutListener {
            override fun onGlobalLayout() {
                list.viewTreeObserver.removeOnGlobalLayoutListener(this)
                if (topPos() != position to y) list.setSelectionFromTop(position, y)
                list.post {
                    onScrolled()
                    android.util.Log.i("hegyon", "[hegyon] at ${topPos()}, section ${sectionView.text}")
                }
            }
        })
        list.requestLayout()
    }

    /**
     * The list position at the top of the screen and its top: the first child that is really
     * seen (ListView keeps the item above it while a few pixels of it lie under the padding).
     */
    private fun topPos(): Pair<Int, Int> {
        val edge = list.paddingTop + ui.dp(3)
        for (k in 0 until list.childCount) {
            val c = list.getChildAt(k)
            if (c.bottom > edge) return (list.firstVisiblePosition + k) to (c.top - list.paddingTop)
        }
        return list.firstVisiblePosition to 0
    }

    /** List position of item [i] (after the line of the day, if shown). */
    private fun pos(i: Int) = i + list.headerViewsCount
    private fun itemAt(position: Int) = (position - list.headerViewsCount).coerceAtLeast(0)
    private fun key() = "$id:${p.nusach}"

    private fun onScrolled() {
        if (measuring) return
        val o = opened ?: return
        val first = itemAt(topPos().first)
        val nav = o.rendered.nav
        val s = Sections.current(nav, first)
        if (s != lastSection) {
            lastSection = s
            sectionView.text = if (s >= 0) o.rendered.sections[s] else ""
        }
        val total = o.rendered.items.size.coerceAtLeast(1)
        progress.set(((list.lastVisiblePosition - list.headerViewsCount + 1).toFloat() / total).coerceIn(0f, 1f))
    }

    /** Scrolling down hides the top bar, scrolling up or the beginning brings it back. */
    private fun follow() {
        if (!hides || bare || measuring) return
        val first = list.firstVisiblePosition
        val top = list.getChildAt(0)?.top ?: return
        val (f, t) = seen
        seen = first to top
        // on the way back from another app the list may pass through the beginning: the bar stays as it was
        if (left != null) return
        if (first == 0 && top >= list.paddingTop - ui.dp(4)) { bar(true); return }
        if (android.os.SystemClock.uptimeMillis() < still) return
        if (first > f || (first == f && top < t)) bar(false) else if (first < f || top > t) bar(true)
    }

    private fun bar(on: Boolean) {
        if (on == barShown) return
        barShown = on
        android.util.Log.i("hegyon", "[hegyon] top bar ${if (on) "shown" else "hidden"}")
        topBox.animate().translationY(if (on) 0f else -barH.toFloat()).setDuration(150).start()
    }

    /** The list moves by itself now: the bar is shown, and stays until the next scrolling. */
    private fun moved() { still = android.os.SystemClock.uptimeMillis() + 500; bar(true) }

    // ---------- the text ----------

    /** A space after the tag that a passage begins with: its first line would begin further in than the others. */
    private val LEAD = Regex("^((?:<[^>]*>)+) +")

    private inner class Adapter(val items: List<Item>) : BaseAdapter() {
        private val texts = arrayOfNulls<CharSequence>(items.size)
        private val accents = arrayOfNulls<Boolean>(items.size)
        override fun getCount() = items.size
        override fun getItem(i: Int) = items[i]
        override fun getItemId(i: Int) = i.toLong()
        override fun getViewTypeCount() = 1
        // enabled, or ListView ignores setSelectionFromTop when it is driven by keys
        // (it only moves to "selectable" items); the selector is transparent
        override fun isEnabled(i: Int) = true
        override fun areAllItemsEnabled() = true

        override fun getView(i: Int, convert: View?, parent: ViewGroup?): View {
            val tv = (convert as? PrayerText) ?: PrayerText.make(act)
            val it = items[i]
            val text = texts[i] ?: Fonts.fit(p.font, it.text).let { s -> if (s.startsWith("<")) s.replace(LEAD, "$1") else s }.let { s -> if (s.indexOf('<') >= 0 || s.indexOf('&') >= 0) Html.fromHtml(s.replace("\n", "<br>")) else s }
                .let { s -> if (it.type == Item.HEADER && it.lines.size > 1) PrayerText.withSub(s) else s }
                .also { t -> texts[i] = t }
            val te = accents[i] ?: Teamim.has(text).also { h -> accents[i] = h }
            PrayerText.style(tv, ui, p, it.type, te, size)
            // a space before another passage, so that two of them do not read as one
            val gap = if (it.gap == Item.PARAGRAPH) 0.3f else 0f
            if (gap > 0f) {
                val px = (gap * tv.textSize).toInt()
                val (l, t, r, b) = intArrayOf(tv.paddingLeft, tv.paddingTop, tv.paddingRight, tv.paddingBottom)
                // the box of an addition begins after the space
                tv.background?.let { box -> tv.background = android.graphics.drawable.InsetDrawable(box, 0, px, 0, 0) }
                tv.setPadding(l, t + px, r, b)
            } else if (it.cont && it.type == Item.PRAYER) tv.setPadding(tv.paddingLeft, 0, tv.paddingRight, tv.paddingBottom)
            tv.text = text
            return tv
        }
    }

    // ---------- moving ----------

    /** What is seen of the text: without the bar, if it is shown (the room after the end is text too). */
    private fun viewH() = (list.height - ui.dp(7) - (if (barShown) barH else 0)).coerceAtLeast(ui.dp(100))
    /** Where the text begins to be seen: under the bar, if it is shown, and the line of progress. */
    private fun edge(bar: Boolean) = if (bare) 0 else (if (bar) barH else 0) + ui.dp(3)

    /** A few lines: a quarter of what is seen. The text goes on as long as the key is held. */
    private fun step(dir: Int) {
        paging = false
        var px = viewH() / 4
        // the end of the prayer does not stay on the edge of the screen
        if (dir > 0 && glide.ahead == 0) endAfter(px)?.let { (end, line) -> if (end - px <= list.height) px = maxOf(px, Turn.after(end, 2 * line, list.height)) }
        glide.press(dir, px, viewH() * 9 / 10)
        roll()
    }

    /** A key that turns pages is held: another page only after a good while, and then one after the other. A press that is a little long is one page. */
    private fun pageAgain(dir: Int, e: KeyEvent) {
        if (e.eventTime - e.downTime > 900 && !glide.moving && android.os.SystemClock.uptimeMillis() - restedAt > 450) page(dir)
    }

    /** A page, by the lines that are on the screen ([Turn]): the last one that was seen whole is the first line of the next page. One press, one page: it does not go on while the key is held. */
    private fun page(dir: Int) {
        if (list.childCount == 0) return
        // a second press before the first page has come to its place: from that place on
        glide.ahead.let { left -> if (left != 0) { glide.stop(); shift(left) } }
        still = 0
        val now = edge(barShown)
        // going down the bar is not there, and going up it is: the page is measured for that
        val then = edge(!hides || dir < 0)
        val px = if (dir > 0) {
            val (tops, bottoms) = lines()
            val more = list.lastVisiblePosition < list.count - 1
            val px = Turn.down(tops, bottoms, now, then, list.height, if (more) list.getChildAt(list.childCount - 1).bottom else null)
            if (px == 0 && !more) { afterTheEnd(); return }
            endAfter(px)?.let { (end, line) -> Turn.room(tops, bottoms, px, then, list.height, end, 2 * line) } ?: px
        } else up(now, then)
        android.util.Log.i("hegyon", "[hegyon] page $dir: $px px, edge $now to $then of ${list.height}")
        if (px == 0) return
        if (hides && !bare && goesOn(dir)) bar(dir < 0)
        paging = true
        glide.press(dir, px, 0)
        glide.release()
        roll()
    }

    /** The bottom of the last line of the prayer, from the top of the list as it is now, and the height of a line, if [px] more bring it to be laid out. Goes there and comes back before anything is drawn. */
    private fun endAfter(px: Int): Pair<Int, Int>? {
        measuring = true
        val gone = shift(px)
        val last = (list.getChildAt(list.childCount - 1) as? TextView)?.takeIf { list.lastVisiblePosition == list.count - 1 && it.layout != null }
        val end = last?.let { lines().second.lastOrNull() }?.let { it + gone to last.lineHeight }
        shift(-gone)
        measuring = false
        return end
    }

    /** The last line does not stay on the edge of the screen: two empty lines are seen under it, and so it is clear that this is the end. */
    private fun afterTheEnd() {
        val (end, line) = endAfter(0) ?: return
        val px = Turn.after(end, 2 * line, list.height)
        android.util.Log.i("hegyon", "[hegyon] the end: $px px more")
        if (px == 0) return
        paging = false
        glide.press(1, px, viewH())
        glide.release()
        roll()
    }

    /** The lines over the screen are not laid out yet: goes there, measures, and comes back before anything is drawn. */
    private fun up(now: Int, then: Int): Int {
        val (tops, bottoms) = lines()
        val first = list.getChildAt(0)
        if (list.firstVisiblePosition == 0 && first.top >= now - Turn.SLACK) return 0
        measuring = true
        var turn = 1
        for (again in booleanArrayOf(true, false)) {
            val px = Turn.up(tops, bottoms, now, then, list.height, first.top, again)
            val gone = -shift(-px)
            val back = Turn.trim(lines().first, then)
            shift(gone)
            // at the beginning there is nothing to give back
            turn = if (gone < px) gone else (gone - back).coerceAtLeast(1)
            if (gone < px || turn > then - now + Turn.SLACK) break
        }
        measuring = false
        return turn
    }

    /** The tops and the bottoms of the lines that are laid out, from the top of the list. */
    private fun lines(): Pair<IntArray, IntArray> {
        val tops = ArrayList<Int>(64)
        val bottoms = ArrayList<Int>(64)
        for (k in 0 until list.childCount) {
            val tv = list.getChildAt(k) as? TextView ?: continue
            val l = tv.layout ?: continue
            val y = tv.top + tv.extendedPaddingTop
            val low = tv.paint.fontMetricsInt.descent
            for (i in 0 until l.lineCount) { tops.add(y + l.getLineTop(i)); bottoms.add(y + l.getLineBaseline(i) + low) }
        }
        return tops.toIntArray() to bottoms.toIntArray()
    }

    /**
     * Is there more of the list that way, with the room after the end? (ListView.canScrollVertically is an estimate by the number
     * of items: near the two ends it says no while there are still lines to go, and a prayer stopped on the edge of the screen.)
     */
    private fun goesOn(dir: Int): Boolean {
        if (list.childCount == 0) return false
        return if (dir > 0) list.lastVisiblePosition < list.count - 1 || list.getChildAt(list.childCount - 1).bottom > list.height - list.paddingBottom
        else list.firstVisiblePosition > 0 || list.getChildAt(0).top < list.paddingTop
    }

    /** Moves the text at once by [px] (a list moves less than its height in one go). Returns how much it moved. */
    private fun shift(px: Int): Int {
        var left = px
        val most = (list.height - list.paddingTop - list.paddingBottom - 2).coerceAtLeast(1)
        while (left != 0) {
            val d = left.coerceIn(-most, most)
            // a child that stays on the screen after the move tells how far it went
            val k = if (d > 0) list.childCount - 1 else 0
            val at = list.firstVisiblePosition + k
            val y = list.getChildAt(k)?.top ?: break
            list.scrollListBy(d)
            val went = y - (list.getChildAt(at - list.firstVisiblePosition)?.top ?: (y - d))
            left -= went
            if (went != d) break
        }
        return px - left
    }

    /** Going there and back to measure: nothing of it is seen. */
    private var measuring = false
    /** The movement under way is that of pages. */
    private var paging = false

    /** For the log: the first and the last line that are seen whole, each as <item>:<line>/<lines of the item>. */
    private fun seenLines(): String {
        val from = edge(barShown) - Turn.SLACK
        var a = "none"; var b = "none"
        for (k in 0 until list.childCount) {
            val tv = list.getChildAt(k) as? TextView ?: continue
            val l = tv.layout ?: continue
            val y = tv.top + tv.extendedPaddingTop
            for (i in 0 until l.lineCount) if (y + l.getLineTop(i) >= from && y + l.getLineBaseline(i) + tv.paint.fontMetricsInt.descent <= list.height) {
                b = "${list.firstVisiblePosition + k}:$i/${l.lineCount}"
                if (a == "none") a = b
            }
        }
        return "$a to $b"
    }

    private val glide = Glide()
    private var restedAt = 0L
    private var rolling = false
    private var frameAt = 0L
    /** For the log: frames, those that came late, the longest wait and the longest work in one of them. */
    private var frames = 0
    private var late = 0
    private var longest = 0f
    private var heaviest = 0L
    private var moved = 0

    /**
     * One step of the text on every frame of the screen. (ListView's own smooth scrolling starts
     * over with each repeat of a held key, 20 times a second, and that is seen as sticking.)
     */
    private val frame = object : android.view.Choreographer.FrameCallback {
        override fun doFrame(nanos: Long) {
            val ms = if (frameAt == 0L) 16.7f else ((nanos - frameAt) / 1e6f)
            if (frameAt != 0L) { frames++; if (ms > 25f) late++; longest = maxOf(longest, ms) }
            frameAt = nanos
            val t0 = System.nanoTime()
            // after a frame that came late: on from here, without a leap
            val px = glide.frame(ms.coerceIn(1f, 50f))
            if (px != 0) {
                if (goesOn(px)) { list.scrollListBy(px); moved += px } else glide.stop()
            }
            heaviest = maxOf(heaviest, System.nanoTime() - t0)
            if (glide.moving && act.top() === this@ReaderPage) android.view.Choreographer.getInstance().postFrameCallback(this) else rest()
        }
    }

    private fun roll() {
        if (rolling) return
        rolling = true
        frameAt = 0L; frames = 0; late = 0; longest = 0f; heaviest = 0L; moved = 0
        android.view.Choreographer.getInstance().postFrameCallback(frame)
    }

    private fun rest() {
        rolling = false
        restedAt = android.os.SystemClock.uptimeMillis()
        if (paging) android.util.Log.i("hegyon", "[hegyon] seen ${seenLines()} of ${list.count}, bar=$barShown")
        android.util.Log.i("hegyon", "[hegyon] rolled $moved px in $frames frames, $late late, longest %.0f ms, heaviest work %.1f ms".format(java.util.Locale.US, longest, heaviest / 1e6))
    }

    private fun currentSection(): Int = opened?.let { Sections.current(it.rendered.nav, itemAt(topPos().first)) } ?: -1

    private fun section(dir: Int) {
        val nav = opened?.rendered?.nav ?: return
        val (fp, top) = topPos()
        val first = itemAt(fp)
        toItem((if (dir > 0) Sections.next(nav, first) else Sections.back(nav, first, top >= -ui.dp(4))) ?: return)
    }

    /** Item [i] at the top; the beginning is with the line of the day over it. */
    private fun toItem(i: Int) {
        jump(if (i == 0) 0 else pos(i), 0)
        list.post { onScrolled() }
    }

    fun sections() {
        val o = opened ?: return
        if (o.rendered.nav.isEmpty()) { ui.toast("אין קטעים בתפילה הזו"); return }
        ui.choose("קטעים", o.rendered.sections, currentSection(), o.rendered.subs, numbered = true) { i -> toItem(o.rendered.nav[i]) }
    }

    private fun setSize(v: Int) {
        glide.stop()
        val (keep, top) = topPos()
        size = v.coerceIn(12, 48)
        still = android.os.SystemClock.uptimeMillis() + 500
        adapter?.notifyDataSetChanged()
        list.setSelectionFromTop(keep, top)
        ui.toast("גודל אותיות $size")
    }

    // ---------- automatic scrolling ----------

    private val tick = object : Runnable {
        override fun run() {
            // only while the prayer is seen: a menu, the notifications or another app over it stop it
            if (!auto || !act.inFront || act.top() !== this@ReaderPage) return
            if (!goesOn(1)) { stopAuto(); return }
            // speed 1..10: about 10 to 100 dp a second, a pixel or a few at a time
            val now = android.os.SystemClock.uptimeMillis()
            autoRest += ui.dpf(speed * 10f) * (now - autoAt).coerceIn(0L, 100L) / 1000f
            autoAt = now
            val px = autoRest.toInt()
            if (px > 0) { autoRest -= px; list.scrollListBy(px) }
            main.postDelayed(this, 33)
        }
    }

    private var autoAt = 0L
    private var autoRest = 0f

    /** Stopped by a touch: another touch goes on from the same place. */
    private var paused = false

    /** Of the scrolling: short, in one line, and only if the settings ask for it. The last one takes the place of the one before it. */
    private fun note(s: String) {
        said?.cancel()
        said = if (p.scrollNote) android.widget.Toast.makeText(act, s, android.widget.Toast.LENGTH_SHORT).also { it.show() } else null
    }
    private var said: android.widget.Toast? = null

    private fun startAuto() {
        paused = false
        if (auto) return
        glide.stop()
        auto = true
        act.keepScreenOn(true)
        note("גלילה $speed · ▲▼ מהירות · 0 עצירה")
        android.util.Log.i("hegyon", "[hegyon] auto scroll on at ${topPos()}")
        runAuto()
    }

    /** Goes on scrolling, if it is on and the prayer is in front. */
    private fun runAuto() {
        main.removeCallbacks(tick)
        autoAt = android.os.SystemClock.uptimeMillis()
        if (auto) main.postDelayed(tick, 33)
    }

    private fun stopAuto() {
        paused = false
        if (!auto) return
        auto = false
        main.removeCallbacks(tick)
        android.util.Log.i("hegyon", "[hegyon] auto scroll off at ${topPos()}")
    }

    // ---------- שמירת ערנות ----------

    private var wake: Wakefulness? = null
    private val buzzer by lazy { Buzzer(act) }
    private fun clockNow() = android.os.SystemClock.elapsedRealtime()

    /**
     * Counts from the last key or touch, not from the last movement: the automatic scrolling
     * moves the text by itself, also when the one who prays has dozed off.
     */
    private val watch = object : Runnable {
        override fun run() {
            val w = wake ?: return
            // a menu or another window over the prayer: nothing is counted
            if (!act.inFront) w.signOfLife(clockNow())
            val on = w.vibrates(clockNow())
            if (on != buzzer.running) {
                android.util.Log.i("hegyon", if (on) "[hegyon] alert, auto=$auto" else "[hegyon] alert ends")
                if (on) buzzer.start() else buzzer.stop()
            }
            main.postDelayed(this, 500)
        }
    }

    private fun startWatch() {
        stopWatch()
        if (!p.alert) return
        wake = Wakefulness(p.alertMinutes * 60_000L, p.alertSeconds * 1000L, clockNow())
        main.postDelayed(watch, 500)
    }

    private fun stopWatch() {
        main.removeCallbacks(watch)
        if (wake != null) buzzer.stop()
        wake = null
    }

    override fun onUser() { if (act.inFront) left = null; wake?.signOfLife(clockNow()) }

    override fun onWindowFocus(on: Boolean) {
        if (auto) android.util.Log.i("hegyon", "[hegyon] auto scroll ${if (on) "goes on" else "waits"} at ${topPos()}")
        if (on) runAuto() else { main.removeCallbacks(tick); glide.release(); letGoOfFive() }
        if (on && p.fullScreen && act.top() === this) act.fullScreen(true)
        if (on) comeBack() else leave()
    }

    private fun speed(d: Int) {
        speed = (speed + d).coerceIn(1, 10)
        note("גלילה $speed")
    }

    // ---------- keys ----------

    override fun onKey(e: KeyEvent): Boolean {
        val k = e.keyCode
        val down = e.action == KeyEvent.ACTION_DOWN
        val first = down && e.repeatCount == 0
        when (k) {
            // a held key: the first press starts, and the text goes on until the key is up (Glide)
            KeyEvent.KEYCODE_DPAD_DOWN -> { if (first) { if (auto) speed(1) else if (p.arrowsPage) page(1) else step(1) } else if (down && !auto && p.arrowsPage) pageAgain(1, e) else if (!down) glide.release(); return true }
            KeyEvent.KEYCODE_DPAD_UP -> { if (first) { if (auto) speed(-1) else if (p.arrowsPage) page(-1) else step(-1) } else if (down && !auto && p.arrowsPage) pageAgain(-1, e) else if (!down) glide.release(); return true }
            KeyEvent.KEYCODE_8 -> { if (first) { if (p.arrowsPage) step(1) else page(1) } else if (down && !p.arrowsPage) pageAgain(1, e) else if (!down) glide.release(); return true }
            KeyEvent.KEYCODE_2 -> { if (first) { if (p.arrowsPage) step(-1) else page(-1) } else if (down && !p.arrowsPage) pageAgain(-1, e) else if (!down) glide.release(); return true }
            // the text goes from right to left: the keys on the left (◀, 4) go on, those on the right go back
            KeyEvent.KEYCODE_4, KeyEvent.KEYCODE_DPAD_LEFT -> { if (first) section(1); return true }
            KeyEvent.KEYCODE_6, KeyEvent.KEYCODE_DPAD_RIGHT -> { if (first) section(-1); return true }
            KeyEvent.KEYCODE_5, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                // held: the quick menu, at once when it has been held long enough. Let go before that: the sections.
                if (first) { if (auto) stopAuto() else { five = true; main.postDelayed(held, HOLD) } }
                else if (!down && five) { letGoOfFive(); if (!e.isCanceled) sections() }
                return true
            }
            KeyEvent.KEYCODE_STAR -> { if (first) setSize(size - 2); return true }
            KeyEvent.KEYCODE_POUND -> { if (first) setSize(size + 2); return true }
            KeyEvent.KEYCODE_0 -> { if (first) { if (auto) stopAuto() else startAuto() }; return true }
            KeyEvent.KEYCODE_1 -> { if (first) { glide.stop(); list.setSelection(0); list.post { onScrolled() } }; return true }
            // in night mode 7 and 9 are the light; the end is on 3 always, and on 9 as before when there is no night mode
            KeyEvent.KEYCODE_7 -> { if (!act.nightOn) return false; if (first) act.nightStep(-1); return true }
            KeyEvent.KEYCODE_3, KeyEvent.KEYCODE_9 -> {
                if (first) { if (k == KeyEvent.KEYCODE_9 && act.nightOn) act.nightStep(1) else { glide.stop(); list.setSelection(list.count - 1); list.post { onScrolled() } } }
                return true
            }
            KeyEvent.KEYCODE_MENU -> { if (e.action == KeyEvent.ACTION_UP) menu(); return true }
            KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_UP -> {
                val dir = if (k == KeyEvent.KEYCODE_VOLUME_DOWN) 1 else -1
                when (p.volumeKeys) {
                    "page" -> { if (first) page(dir) else if (down) pageAgain(dir, e); return true }
                    "scroll", "speed" -> {
                        // up: start, or faster; down: slower
                        if (first) { if (!auto) { if (dir < 0) startAuto() } else speed(-dir) }
                        return true
                    }
                    else -> return false
                }
            }
        }
        return false
    }

    /** 5 is down, and nothing was done with it yet. */
    private var five = false
    private val held = Runnable { if (five) { five = false; quick(false) } }
    private fun letGoOfFive() { five = false; main.removeCallbacks(held) }

    override fun onBack(): Boolean { stopAuto(); return false }

    /**
     * What is changed in the middle of a prayer, without leaving it: 5 held, or the menu button held on a
     * touch screen. [all]: with the sections and the automatic scrolling, as the menu itself.
     */
    private fun quick(all: Boolean) {
        val items = ArrayList<Pair<String, () -> Unit>>()
        if (all) items += "קטעים" to { sections() }
        if (all || Device.touch(act)) items += (if (auto) "עצירת הגלילה" else "גלילה אוטומטית") to { if (auto) stopAuto() else startAuto() }
        items += "מצב לילה: ${onOff(act.nightOn)}" to { act.nightSwitch() }
        items += "הטלפון בתפילה: ${Quiet.CHOICES.firstOrNull { it.first == p.quiet }?.second}" to { SettingsPage.chooseQuiet(act, ui) }
        items += "שמירת ערנות: ${onOff(p.alert)}" to { p.alert = !p.alert }
        items += "מסך מלא: ${onOff(p.fullScreen)}" to { p.fullScreen = !p.fullScreen; act.fullScreen(p.fullScreen) }
        startHere()?.let { items += it }
        items += "גופן וצבעים" to { act.go("page:look") }
        items += "כל ההגדרות" to { act.go("page:settings") }
        android.util.Log.i("hegyon", "[hegyon] quick menu, ${items.size} rows")
        ui.choose("תפריט מהיר", items.map { it.first }, numbered = true) { i -> items[i].second() }
    }

    private fun onOff(on: Boolean) = if (on) "פועל" else "כבוי"

    /** Always open this prayer at the section that is seen now, or again at its beginning. */
    private fun startHere(): Pair<String, () -> Unit>? {
        val names = opened?.rendered?.sections ?: return null
        if (names.size < 2 || !(id in Siddur.SERVICE_NAMES || id.startsWith("x:") || id.startsWith("mine:"))) return null
        val s = currentSection()
        val now = p.startOf(id)?.let { (name, nth) -> Sections.find(names, name, nth) } ?: 0
        if (s <= 0 || s == now) return if (p.startOf(id) == null) null else "לפתוח שוב מההתחלה" to { p.setStart(id, null); ui.toast("התפילה תיפתח מההתחלה") }
        return "לפתוח תמיד מהקטע הזה" to {
            p.setStart(id, names[s], names.take(s).count { StartPage.bare(it) == StartPage.bare(names[s]) })
            ui.toast("התפילה תיפתח מ: ${StartPage.bare(names[s])}")
        }
    }

    /**
     * The menu key, and the menu button of a touch screen: the sections at once, or first in a menu
     * with the automatic scrolling and what else is changed in a prayer ([Device.prayerMenu]).
     */
    private fun menu() { if (Device.prayerMenu(act, p) == "sections") sections() else quick(true) }

    // ---------- touch ----------

    private fun touch() {
        var scaling = false
        var startSize = size
        val scale = ScaleGestureDetector(act, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(d: ScaleGestureDetector): Boolean { scaling = true; startSize = size; return true }
            // false: the factor keeps counting from the start of the gesture
            override fun onScale(d: ScaleGestureDetector): Boolean {
                val want = Math.round(startSize * d.scaleFactor).coerceIn(12, 48)
                if (want != size) setSizeQuiet(want)
                return false
            }
        })
        val tap = GestureDetector(act, object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapUp(ev: MotionEvent): Boolean {
                if (auto) { stopAuto(); paused = true; note("נעצרה. נגיעה ממשיכה"); return true }
                val h = list.height
                // where a touch turns pages, the middle of the screen goes on with the scrolling
                if (paused && (!p.tapPaging || ev.y in h / 3f..h * 2 / 3f)) { startAuto(); return true }
                if (!p.tapPaging) return false
                when {
                    ev.y < h / 3f -> page(-1)
                    ev.y > h * 2 / 3f -> page(1)
                }
                return true
            }
        })
        list.setOnTouchListener { _, ev ->
            if (ev.actionMasked == MotionEvent.ACTION_DOWN) glide.stop()
            scale.onTouchEvent(ev)
            tap.onTouchEvent(ev)
            if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
                val was = scaling; scaling = false
                if (was) return@setOnTouchListener true
            }
            scaling
        }
    }

    private fun setSizeQuiet(v: Int) {
        val (keep, top) = topPos()
        size = v
        still = android.os.SystemClock.uptimeMillis() + 500
        adapter?.notifyDataSetChanged()
        list.setSelectionFromTop(keep, top)
    }

    // ---------- life ----------

    /**
     * Where the text was when another app, or the home screen, came over it. A ListView that gets the
     * window back moves the item that it was in the middle of to its beginning, when what was in front was
     * driven by touch and this by keys, or the other way round.
     */
    private var left: Pair<Int, Int>? = null

    private fun leave() { if (left == null && opened != null && ::list.isInitialized && list.childCount > 0) left = topPos() }

    /** Back to the very line, now and after what the list still does by itself. */
    private fun comeBack() {
        val at = left ?: return
        for (wait in longArrayOf(0, 60, 250)) main.postDelayed({
            if (left === at && act.top() === this) {
                if (topPos() != at && at.first < list.count) {
                    android.util.Log.i("hegyon", "[hegyon] back to $at from ${topPos()}")
                    still = android.os.SystemClock.uptimeMillis() + 300
                    list.setSelectionFromTop(at.first, at.second)
                    list.requestLayout()
                }
                if (wait == 250L && act.inFront) left = null
            }
        }, wait)
    }

    /** What to open again if the system closes the app while it is behind: the prayer, the place, the day and the hour. */
    fun leftAt(): String? {
        if (opened == null || !::list.isInitialized) return null
        val (i, top) = left ?: topPos()
        return listOf(dayKey, System.currentTimeMillis(), key().substringAfterLast(':'), i, top, if (barShown) 1 else 0, id).joinToString(",")
    }

    /** Opens at the place that [leftAt] gave, and not at the beginning. */
    private fun openAt(i: Int, top: Int, bar: Boolean) { keep = i to top; restored = true; hideAgain = !bar }
    private var hideAgain = false

    private fun savePosition() {
        if (opened == null || !::list.isInitialized) return
        val (first, top) = topPos()
        if (first < list.headerViewsCount) p.setPosition(key(), 0, 0, dayKey)
        else p.setPosition(key(), itemAt(first), top, dayKey)
        if (id.startsWith("teh:")) currentSection().takeIf { it >= 0 }?.let { s ->
            opened?.rendered?.sections?.getOrNull(s)?.let { label -> chapterOf(label)?.let { p.tehillimLast = it } }
        }
    }

    private fun chapterOf(label: String): Int? {
        if (!label.startsWith("פרק ")) return null
        val h = label.removePrefix("פרק ").trim()
        return (1..150).firstOrNull { il.hegyonlibi.prayer.Tehillim.hebNum(it) == h }
    }

    /** Size and speed changed with keys are kept quietly (a setting's change would build every page again). */
    private fun saveReading() { p.saveReading(size, speed) }

    override fun onShown() { act.keepScreenOn(true); act.fullScreen(p.fullScreen); startWatch(); startClock(); Quiet.enter(act) }
    override fun onHidden() { away(); savePosition(); saveReading(); act.keepScreenOn(false); act.fullScreen(false) }
    override fun onPause() { away(); leave(); savePosition(); saveReading() }
    override fun onResume() { startWatch(); startClock(); Quiet.enter(act); comeBack() }
    private fun away() { glide.stop(); stopAuto(); stopWatch(); letGoOfFive(); main.removeCallbacks(minute); Quiet.leave(act) }

    companion object {
        /** How long an app that was closed while it was behind opens again in the prayer: half an hour. */
        private const val AGAIN = 30 * 60_000L

        /** The prayer that [leftAt] wrote down, at its place; null if it was long ago, of another day or of another nusach. */
        fun again(act: MainActivity, at: String?, now: Long = System.currentTimeMillis(), always: Boolean = false): ReaderPage? {
            val v = at?.split(',', limit = 7)?.takeIf { it.size == 7 } ?: return null
            val since = now - (v[1].toLongOrNull() ?: return null)
            if (!always && since !in 0..AGAIN) return null
            val page = ReaderPage(act, v[6], null)
            if (page.dayKey != v[0] || act.prefs.nusach != v[2]) return null
            page.openAt(v[3].toIntOrNull() ?: return null, v[4].toIntOrNull() ?: return null, v[5] == "1")
            return page
        }

        /** How long 5 is held for the quick menu, in milliseconds. */
        private const val HOLD = 500L
    }
}

/** A thin bar: how far into the prayer the screen is. */
class ProgressLine(ctx: android.content.Context, private val bg: Int, private val fg: Int) : View(ctx) {
    private var f = 0f
    private val paint = Paint()
    fun set(v: Float) { if (kotlin.math.abs(v - f) > 0.002f) { f = v; invalidate() } }
    override fun onDraw(c: Canvas) {
        paint.color = bg
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.color = fg
        // right to left
        c.drawRect(width * (1 - f), 0f, width.toFloat(), height.toFloat(), paint)
    }
}
