package il.hegyonlibi

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ScrollView
import android.widget.TextView
import il.hegyonlibi.data.Prefs
import il.hegyonlibi.engine.Rites
import il.hegyonlibi.prayer.OnShabbat
import il.hegyonlibi.prayer.OpenRequest
import il.hegyonlibi.ui.Audit
import il.hegyonlibi.ui.HomePage
import il.hegyonlibi.ui.Morph
import il.hegyonlibi.ui.Night
import il.hegyonlibi.ui.NightFrame
import il.hegyonlibi.ui.Page
import il.hegyonlibi.ui.ReaderPage
import il.hegyonlibi.ui.Theme
import il.hegyonlibi.ui.Themes
import il.hegyonlibi.ui.Ui
import kotlin.concurrent.thread

/**
 * The only activity. Pages (home, prayer, settings …) are plain views on a stack, so the app
 * runs on Android 4.4 and every control can be reached with the keypad.
 */
class MainActivity : Activity() {
    lateinit var prefs: Prefs; private set
    lateinit var ui: Ui; private set
    var theme: Theme = Themes.CLEAN_LIGHT; private set
    private lateinit var root: NightFrame
    private val stack = ArrayList<Page>()
    private val views = HashMap<Page, View>()
    private val focusOf = HashMap<Page, Any?>()
    /** Opened by another app (the assistant): back from that prayer returns there. */
    private var backToCaller = false
    /** The widgets follow when the app is left ([onPause]): they are not seen before that. */
    private val onPrefs: () -> Unit = { refresh() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs.get(this)
        Siddur.init(this)
        applyTheme()
        root = NightFrame(this).apply { layoutDirection = View.LAYOUT_DIRECTION_RTL }
        if (Build.VERSION.SDK_INT >= 35) root.fitsSystemWindows = true
        setContentView(root)
        prefs.addListener(onPrefs)
        stack.add(HomePage(this))
        showTop()
        Quiet.check(this)
        if (savedInstanceState == null) {
            handleIntent(intent)
            val crash = CrashLog.take(this)
            if (crash != null) showCrash(crash) else if (!goOn(prefs.left, false)) straightIn(intent)
        } else goOn(savedInstanceState.getString(LEFT), true)
        prefs.left = null
    }

    override fun onDestroy() { prefs.removeListener(onPrefs); super.onDestroy() }

    override fun onPause() {
        inFront = false
        top()?.onPause()
        prefs.left = (top() as? ReaderPage)?.leftAt()
        Widgets.updateAllLater(this)
        super.onPause()
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        (top() as? ReaderPage)?.leftAt()?.let { out.putString(LEFT, it) }
    }

    /**
     * The system closed the app while it was behind another one: it opens in the prayer that was open, at
     * the same line. [kept]: Android itself kept the state; else only if it was opened by its icon, soon after.
     */
    private fun goOn(left: String?, kept: Boolean): Boolean {
        if (left == null || stack.size != 1 || !kept && (intent?.action != Intent.ACTION_MAIN || intent.getStringExtra(EXTRA_ITEM) != null)) return false
        val page = runCatching { ReaderPage.again(this, left, always = kept) }.getOrNull() ?: return false
        android.util.Log.i("hegyon", "[hegyon] opens again where it was: ${page.id}")
        push(page)
        return true
    }

    override fun onResume() {
        super.onResume()
        inFront = hasWindowFocus()
        refreshTheme()
        applyNight()
        top()?.onResume()
    }

    /** In front of the user: resumed, and no other window over it. */
    var inFront = false; private set

    override fun onUserInteraction() { super.onUserInteraction(); top()?.onUser() }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        inFront = hasFocus
        top()?.onWindowFocus(hasFocus)
    }

    // ---------- theme ----------

    fun day(): Day = Day.now(prefs)

    /** The theme [style] in light or in dark, by the settings, the hour and the phone. */
    fun themeOf(style: String): Theme {
        val night = runCatching { day().current == Siddur.MAARIV }.getOrDefault(false)
        val systemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        return Themes.resolve(style, prefs.mode, night, systemDark)
    }

    private fun applyTheme(): Boolean {
        val t = themeOf(prefs.style)
        val changed = !::ui.isInitialized || t != theme || ui.showKeys != prefs.showKeys || ui.menuLeft != prefs.menuKeyLeft
        theme = t
        if (changed) ui = Ui(this, t, prefs.showKeys, prefs.menuKeyLeft)
        bars()
        return changed
    }

    /** What is around the pages: behind them, and the bars of the phone. */
    private fun bars() {
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Night.under(theme.bg)))
        if (Build.VERSION.SDK_INT < 21) return
        window.statusBarColor = Night.under(theme.surface)
        window.navigationBarColor = Night.under(theme.bg)
    }

    // ---------- night mode, full screen ----------

    /** Night mode is on now: always, by the hour, or in the prayer that is open. */
    var nightOn = false; private set

    /** Switched in the prayer that is open, over the settings, until the prayers are left. */
    private var nightHere: Boolean? = null

    /** On or off from the quick menu of a prayer. A night mode that follows the hour or the prayer stays so in the settings. */
    fun nightSwitch() {
        val on = !nightOn
        if (prefs.night == "on" || prefs.night == "off") prefs.night = if (on) "on" else "off" else { nightHere = on; applyNight() }
    }

    private fun isNight(): Boolean = nightHere ?: when (prefs.night) {
        "on" -> true
        "dark" -> runCatching { isDark() }.getOrDefault(false)
        "shema" -> stack.any { it is ReaderPage && it.id == Night.SHEMA }
        else -> false
    }

    private fun isDark(): Boolean {
        val place = il.hegyonlibi.zmanim.Place.from(prefs)
        val now = System.currentTimeMillis()
        val z = il.hegyonlibi.zmanim.ZmanimCalc.zmanim(il.hegyonlibi.zmanim.todayAt(place), place).associate { it.key to it.time.time }
        val alos = z[il.hegyonlibi.zmanim.ZmanKey.ALOS]
        val tzeit = z[il.hegyonlibi.zmanim.ZmanKey.TZEIT]
        return (alos != null && now < alos) || (tzeit != null && now >= tzeit)
    }

    /** Puts the filter and the light as the settings, the hour and the open prayer ask. */
    fun applyNight() {
        if (!::root.isInitialized) return
        if (stack.none { it is ReaderPage }) nightHere = null
        nightOn = isNight()
        val changed = Night.set(nightOn, prefs.nightFilter, prefs.nightLight)
        val light = if (nightOn) Night.light(prefs.nightLight) else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        if (window.attributes.screenBrightness != light) window.attributes = window.attributes.apply { screenBrightness = light }
        if (changed) { root.filter(); bars() }
        if (changed) android.util.Log.i("hegyon", "[hegyon] night $nightOn, light $light, tint ${Integer.toHexString(Night.tint)}")
    }

    /** From the keys of a prayer: a little less light, or a little more. */
    fun nightStep(d: Int) {
        val v = (prefs.nightLight + d).coerceIn(1, Night.LEVELS)
        prefs.saveNightLight(v)
        applyNight()
        ui.toast("בהירות $v מתוך ${Night.LEVELS}")
    }

    /** Without the bars of the phone, as long as a prayer that asks for it is open. */
    fun fullScreen(on: Boolean) {
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN) else window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = if (on) View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY else 0
    }

    /**
     * Settings changed. The page that is seen changes in its place; only another theme (or the bar at
     * the bottom) builds it again. The pages under it are built again when they are returned to.
     */
    fun refresh() {
        val anew = applyTheme()
        applyNight()
        val page = top() ?: return
        if (!anew) { views.keys.retainAll { it === page }; update(page); return }
        val f = captureFocus()
        views.clear()
        showTop(f)
    }

    /** The day moved on (sunset, dawn): a new theme if it follows the sun. */
    fun refreshTheme() { if (applyTheme()) refresh() }

    // ---------- pages ----------

    fun top(): Page? = stack.lastOrNull()

    fun push(page: Page) {
        top()?.let { focusOf[it] = captureFocus(); it.onHidden() }
        stack.add(page)
        showTop()
    }

    fun pop() {
        if (stack.size <= 1) { finish(); return }
        val gone = stack.removeAt(stack.lastIndex)
        gone.onHidden()
        views.remove(gone); focusOf.remove(gone)
        if (backToCaller && stack.size == 1) { backToCaller = false; showTop(); moveTaskToBack(true); return }
        showTop(focusOf[top()])
    }

    /** Back to the home page. */
    fun home() {
        while (stack.size > 1) { val g = stack.removeAt(stack.lastIndex); g.onHidden(); views.remove(g) }
        showTop()
    }

    fun rebuild(page: Page) {
        if (top() === page) update(page) else views.remove(page)
    }

    /** Builds [page], which is seen, and changes in its views only what is different (Morph.kt). */
    private fun update(page: Page) {
        val f = captureFocus()
        val old = views[page] as? ViewGroup
        val t0 = android.os.SystemClock.uptimeMillis()
        val new = if (old != null && page.inPlace) page.build() else null
        if (old == null || new == null || !Morph.can(old, new)) { views.remove(page); showTop(f); return }
        // the row in focus, and its place among the others in case it is gone after the change
        val row = currentFocus?.takeIf { isInside(it, old) }
        val column = row?.parent as? ViewGroup
        val at = column?.indexOfChild(row) ?: -1
        // while rows come and go the focus stays put, or the page would scroll to wherever it lands
        val way = old.descendantFocusability
        old.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        val n = Morph.apply(old, new)
        old.descendantFocusability = way
        val kept = row != null && currentFocus === row
        if (!kept && row != null) {
            val again = (f?.first)?.let { old.findViewWithTag<View>(it) }?.takeIf { it.isFocusable }
                ?: column?.let { c -> (minOf(at, c.childCount - 1) downTo 0).map(c::getChildAt).firstOrNull { it.isFocusable } } ?: firstFocusable(old)
            again?.requestFocus()
        }
        android.util.Log.i("hegyon", "[hegyon] in place: $n views, focus ${if (kept) "kept" else "moved"}, ${android.os.SystemClock.uptimeMillis() - t0}ms")
        audit(page, old)
    }

    private fun audit(page: Page, v: View) { if (Audit.on) Audit.page("${page.javaClass.simpleName} ${ui.t.style}", v) }

    private fun showTop(focus: Any? = null) {
        val page = top() ?: return
        applyNight()
        val v = views[page] ?: page.build().also { views[page] = it }
        if (v.parent !== root) {
            (v.parent as? ViewGroup)?.removeView(v)
            root.removeAllViews()
            root.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        page.onShown()
        audit(page, v)
        // after the layout and before anything is drawn, so that the page is never seen at another place
        root.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean { root.viewTreeObserver.removeOnPreDrawListener(this); settle(page, v, focus); return true }
        })
        root.invalidate()
    }

    /** The scroll and the focus of a page that was just put on the screen. */
    private fun settle(page: Page, v: View, focus: Any?) {
        if (top() !== page || v.parent !== root) return
        val f = focus as? Pair<*, *>
        val sv = v.findViewWithTag<View>("scroll") as? ScrollView
        if (f != null && sv != null) sv.scrollTo(0, f.second as Int)
        val target = (f?.first as? String ?: page.startAt)?.let { v.findViewWithTag<View>(it) }
        if (target != null && target.isFocusable) target.requestFocus()
        else if (currentFocus == null || !isInside(currentFocus!!, v)) firstFocusable(v)?.requestFocus()
    }

    private fun captureFocus(): Pair<String?, Int>? {
        val v = views[top()] ?: return null
        val sv = v.findViewWithTag<View>("scroll") as? ScrollView
        return (currentFocus?.tag as? String) to (sv?.scrollY ?: 0)
    }

    private fun isInside(child: View, parent: View): Boolean {
        var p: Any? = child
        while (p is View) { if (p === parent) return true; p = p.parent }
        return false
    }

    private fun firstFocusable(v: View): View? {
        if (v.isFocusable && v.visibility == View.VISIBLE && v.tag != "back") return v
        if (v is ViewGroup) for (i in 0 until v.childCount) firstFocusable(v.getChildAt(i))?.let { return it }
        return null
    }

    // ---------- keys ----------

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val top = top()
        if (top != null && top.onKey(event)) return true
        // the menu key does what the bar at the bottom says: on a page of rows, the row in focus
        if (event.keyCode == KeyEvent.KEYCODE_MENU && currentFocus !is android.widget.EditText) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) currentFocus?.performClick()
            return true
        }
        // 0 opens the prayer of this hour from every page (not while typing)
        if (event.keyCode == KeyEvent.KEYCODE_0 && top !is ReaderPage && currentFocus !is android.widget.EditText) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) go("now")
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    @Deprecated("Back key; the newer callback API needs Android 13")
    override fun onBackPressed() {
        val top = top() ?: return finish()
        if (top.onBack()) return
        pop()
    }

    // ---------- opening ----------

    /** Opens anything by its id: a prayer, "sec:<section>", "now", or a page ("page:zmanim"). */
    fun go(id: String) {
        when {
            id == "now" -> open(day().current)
            id.startsWith("sec:") -> openRequest(OpenRequest("current", id.removePrefix("sec:")))
            id == "page:tehillim" -> push(il.hegyonlibi.ui.TehillimPage(this))
            id == "page:more" -> push(il.hegyonlibi.ui.MorePage(this))
            id == "page:mine" -> push(il.hegyonlibi.ui.MinePage(this))
            id == "page:zmanim" -> push(il.hegyonlibi.ui.ZmanimPage(this))
            id == "page:calendar" -> push(il.hegyonlibi.ui.CalendarPage(this))
            id == "page:settings" -> push(il.hegyonlibi.ui.SettingsPage(this))
            id == "page:look" -> push(il.hegyonlibi.ui.LookPage(this))
            id == "page:theme" -> push(il.hegyonlibi.ui.ThemePage(this))
            id == "page:start" -> push(il.hegyonlibi.ui.StartPage(this))
            id == "page:rows" -> push(il.hegyonlibi.ui.HomeRowsPage(this))
            id == "page:keys" -> push(il.hegyonlibi.ui.KeysPage(this))
            id == "page:about" -> push(il.hegyonlibi.ui.AboutPage(this))
            else -> open(id)
        }
    }

    /** Opens a prayer by its catalog id, at a section if [section] names one. */
    fun open(id: String, section: String? = null) {
        push(ReaderPage(this, id, section))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
        straightIn(intent)
    }

    /** Requests from "עוזר אישי" (il.ozerishi.action.OPEN_ITEM) and from widgets. */
    private fun handleIntent(intent: Intent?) {
        intent ?: return
        val action = intent.action
        if (action == ACTION_OPEN_ITEM || action == ACTION_OPEN) {
            val req = OpenRequest.parse(
                intent.getStringExtra("id") ?: intent.getStringExtra("section")?.let { "section=$it" }
                    ?: intent.getStringExtra("prayer")?.let { "prayer=$it" },
                intent.getStringExtra("text"))
            home()
            if (req == null) { ui.toast("לא הבנתי מה לפתוח"); return }
            backToCaller = intent.getStringExtra("source") != null
            openRequest(req)
        } else intent.getStringExtra(EXTRA_ITEM)?.let { home(); go(it) }
    }

    /** Opened by its icon: at the prayer of this hour, if the settings ask for it. Back from there is the home page. */
    private fun straightIn(intent: Intent?) {
        if (prefs.openNow && intent?.action == Intent.ACTION_MAIN && intent.getStringExtra(EXTRA_ITEM) == null && stack.size == 1) go("now")
    }

    /**
     * A prayer named by the request, or a section: looked for in the prayer said now first
     * ("עלינו לשבח" at night opens the one of ערבית), then in the others of the day, and then in
     * those of שבת ("נשמת כל חי" on a weekday), which are said to be of שבת.
     */
    fun openRequest(req: OpenRequest) {
        val day = day()
        val prayer = req.prayer?.let { if (it == "current") day.current else it }
        if (req.section == null) { if (prayer != null) open(prayer); return }
        // a whole prayer named as a "section": "ברכת המזון", "תהילים"
        if (prayer == null) OpenRequest.idByName(req.section)?.let { open(it); return }
        thread(name = "find") {
            val order = if (prayer != null) listOf(prayer) else OpenRequest.searchOrder(day.current)
            var found: Pair<String, String>? = null
            for (svc in order) {
                val o = runCatching { Catalog.open(this, prefs, day, svc) }.getOrNull() ?: continue
                val i = OpenRequest.matchLabel(req.section!!, o.rendered.sections)
                if (i >= 0) { found = svc to o.rendered.sections[i]; break }
            }
            // "current" is of a row or a widget of the app itself: only the prayer of this hour
            if (found == null && req.prayer != "current") for (id in OnShabbat.ids(prayer, prefs.nusach)) {
                val o = runCatching { Catalog.open(this, prefs, day, id) }.getOrNull() ?: continue
                if (OpenRequest.place(req.section!!, o.rendered) >= 0) { found = id to req.section; break }
            }
            android.util.Log.i("hegyon", "[hegyon] request prayer=${req.prayer} section=${req.section} found=$found")
            runOnUiThread {
                when {
                    found != null -> {
                        open(found!!.first, found!!.second)
                        if (found!!.first.startsWith(OnShabbat.PREFIX)) ui.toast("לא מהתפילות של היום: ${Catalog.titleOf(this, found!!.first)}", long = true)
                    }
                    prayer != null -> { open(prayer); ui.toast("לא מצאתי את \"${req.section}\" בתפילה הזו") }
                    else -> ui.toast("לא מצאתי את \"${req.section}\" בנוסח ${Rites.name(prefs.nusach)}, לא בתפילות היום ולא בתפילות שבת" +
                        if (prefs.nusach in Rites.PARTIAL) ". חלק מתפילות השבת חסרות בנוסח הזה" else "", long = true)
                }
            }
        }
    }

    /** The previous run crashed: show what happened, so the user can send it. */
    private fun showCrash(text: String) {
        val body = ui.vertical().apply {
            addView(ui.note("האפליקציה נסגרה בפעם הקודמת בגלל שגיאה. כדאי לצלם את המסך הזה ולשלוח אותו, כדי שאפשר יהיה לתקן."))
            addView(TextView(this@MainActivity).apply {
                this.text = text
                textSize = 11f
                setTextColor(theme.sub)
                layoutDirection = View.LAYOUT_DIRECTION_LTR
                textDirection = View.TEXT_DIRECTION_LTR
                setPadding(ui.dp(8), ui.dp(4), ui.dp(8), ui.dp(4))
            })
        }
        root.post { if (!isFinishing) ui.dialog("שגיאה בפעם הקודמת", body) }
    }

    /** Keep the screen on while a prayer is open (if the setting asks). */
    fun keepScreenOn(on: Boolean) {
        if (on && prefs.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    companion object {
        const val ACTION_OPEN_ITEM = "il.ozerishi.action.OPEN_ITEM"
        const val ACTION_OPEN = "il.hegyonlibi.OPEN"
        const val EXTRA_ITEM = "item"
        private const val LEFT = "left"

        fun intentFor(ctx: Context, item: String): Intent = Intent(ctx, MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW).putExtra(EXTRA_ITEM, item)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}
