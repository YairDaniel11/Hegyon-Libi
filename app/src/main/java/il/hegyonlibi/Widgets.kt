package il.hegyonlibi

import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import il.hegyonlibi.data.Prefs
import il.hegyonlibi.prayer.Tehillim
import il.hegyonlibi.ui.Theme
import il.hegyonlibi.ui.Themes
import il.hegyonlibi.ui.Ui
import il.hegyonlibi.zmanim.Place
import il.hegyonlibi.zmanim.ZmanKey
import il.hegyonlibi.zmanim.ZmanimCalc
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

/** The colors of the widgets: the background and how much of it is seen (0 to 255), the title and the small lines. */
class WidgetLook(val back: Int, val alpha: Int, val title: Int, val sub: Int) {
    companion object {
        val CHOICES = listOf("dark" to "כהה", "clear" to "שקוף", "light" to "בהיר", "theme" to "לפי ערכת הנושא")

        fun of(id: String, t: Theme): WidgetLook = when (id) {
            // the wallpaper is seen through it, and is dimmed so that the words are read also on a white one
            "clear" -> WidgetLook(0xFF000000.toInt(), 0x99, 0xFFFFFFFF.toInt(), 0xFFF5EEDF.toInt())
            "light" -> WidgetLook(0xFFFFFFFF.toInt(), 0xF2, 0xFF141210.toInt(), 0xFF4A443B.toInt())
            "theme" -> WidgetLook(t.surface, 0xFF, t.text, t.sub)
            else -> WidgetLook(0xFF141210.toInt(), 0xF2, 0xFFFFFFFF.toInt(), 0xCCF2E6CF.toInt())
        }
    }
}

/** What a widget shows: a small label, a title, a line under it, and what a tap opens. */
class WidgetView(val label: String, val title: String, val sub: String, val open: String)

/** The home screen widgets. Each kind is a receiver of its own (Android needs a class for each). */
abstract class WidgetBase(private val kind: String) : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) {
        val r = goAsync()
        thread(name = "widget") {
            try { ids.forEach { Widgets.update(ctx, m, kind, it) } } catch (_: Throwable) { } finally { r.finish() }
        }
    }

    override fun onDeleted(ctx: Context, ids: IntArray) {
        val p = Prefs.get(ctx)
        ids.forEach { p.setWidgetItem(it, null) }
    }
}

class WNow : WidgetBase("now")
class WBirkat : WidgetBase("birkat")
class WAleinu : WidgetBase("aleinu")
class WAsher : WidgetBase("asher")
class WHaderech : WidgetBase("haderech")
class WZmanim : WidgetBase("zmanim")
class WTehillim : WidgetBase("tehillim")
class WDate : WidgetBase("date")
class WOmer : WidgetBase("omer")
class WChoice : WidgetBase("choice")

object Widgets {
    private val KINDS = mapOf(
        "now" to WNow::class.java, "birkat" to WBirkat::class.java, "aleinu" to WAleinu::class.java,
        "asher" to WAsher::class.java, "haderech" to WHaderech::class.java, "zmanim" to WZmanim::class.java,
        "tehillim" to WTehillim::class.java, "date" to WDate::class.java, "omer" to WOmer::class.java,
        "choice" to WChoice::class.java,
    )

    /** Every widget of the app, again (after a change of day, place or settings). Call off the main thread. */
    fun updateAll(ctx: Context) {
        val m = AppWidgetManager.getInstance(ctx)
        for ((kind, cls) in KINDS) {
            val ids = runCatching { m.getAppWidgetIds(ComponentName(ctx, cls)) }.getOrNull() ?: continue
            ids.forEach { runCatching { update(ctx, m, kind, it) } }
        }
    }

    fun updateAllLater(ctx: Context) { val app = ctx.applicationContext; thread(name = "widgets") { runCatching { updateAll(app) } } }

    fun update(ctx: Context, m: AppWidgetManager, kind: String, id: Int) {
        val v = runCatching { view(ctx, kind, id) }.getOrElse { WidgetView("", "הגיון ליבי", "", "now") }
        val rv = RemoteViews(ctx.packageName, R.layout.widget)
        val look = look(ctx)
        rv.setInt(R.id.widget_back, "setColorFilter", look.back)
        rv.setInt(R.id.widget_back, "setImageAlpha", look.alpha)
        rv.setTextColor(R.id.widget_title, look.title)
        rv.setTextColor(R.id.widget_label, look.sub)
        rv.setTextColor(R.id.widget_sub, look.sub)
        rv.setTextViewText(R.id.widget_label, v.label)
        rv.setViewVisibility(R.id.widget_label, if (v.label.isEmpty()) View.GONE else View.VISIBLE)
        rv.setTextViewText(R.id.widget_title, v.title)
        rv.setTextViewText(R.id.widget_sub, v.sub)
        rv.setViewVisibility(R.id.widget_sub, if (v.sub.isEmpty()) View.GONE else View.VISIBLE)
        val pi = PendingIntent.getActivity(ctx, 1000 + id, MainActivity.intentFor(ctx, v.open), Reminders.pendingFlags())
        rv.setOnClickPendingIntent(R.id.widget_root, pi)
        m.updateAppWidget(id, rv)
    }

    private fun look(ctx: Context): WidgetLook {
        val p = Prefs.get(ctx)
        val dark = (ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        val night = p.mode == "sun" && p.widgetLook == "theme" && runCatching { Day.now(p).current == Siddur.MAARIV }.getOrDefault(false)
        return WidgetLook.of(p.widgetLook, Themes.resolve(p.style, p.mode, night, dark))
    }

    private fun view(ctx: Context, kind: String, id: Int): WidgetView {
        Siddur.init(ctx)
        val p = Prefs.get(ctx)
        val day = Day.now(p)
        val place = day.place
        return when (kind) {
            "now" -> {
                val name = Siddur.SERVICE_NAMES[day.current]!!
                WidgetView("התפילה עכשיו", name, listOf(day.untilLabel, Today.special(day.current, day.flagsFor(day.current)))
                    .filter { it.isNotEmpty() }.joinToString(" · "), "now")
            }
            "birkat" -> WidgetView("", "ברכת המזון", "", "x:birkat_hamazon")
            "aleinu" -> WidgetView("", "עלינו לשבח", "", "sec:עלינו לשבח")
            "asher" -> WidgetView("", "אשר יצר", "", "x:asher_yatzar")
            "haderech" -> WidgetView("", "תפילת הדרך", "", "x:tefilat_haderech")
            "zmanim" -> {
                val fmt = SimpleDateFormat("H:mm", Locale.US).apply { timeZone = place.timeZone }
                val now = System.currentTimeMillis()
                val next = (ZmanimCalc.zmanim(day.civil, place) + ZmanimCalc.zmanim(day.civil.plusDays(1), place))
                    .firstOrNull { it.time.time > now && it.key != ZmanKey.MISHEYAKIR }
                if (next == null) WidgetView("זמני היום", place.name, "", "page:zmanim")
                else WidgetView("הזמן הבא", "${next.key.label} ${fmt.format(next.time)}", place.name, "page:zmanim")
            }
            "tehillim" -> WidgetView("תהילים יומי", Tehillim.today(day, p.tehillimMode).first,
                Tehillim.today(day, p.tehillimMode).second.let { s -> "פרקים " + Tehillim.hebNum(s.first().ch) + "–" + Tehillim.hebNum(s.last().ch) }, "teh:today")
            "date" -> {
                val info = ZmanimCalc.dayInfo(day.day, place.israel)
                val f = com.kosherjava.zmanim.hebrewcalendar.HebrewDateFormatter().apply { isHebrewFormat = true; isUseGershGershayim = true }
                // the parasha of the coming Shabbat
                val sat = day.civil.plusDays((6 - day.civil.dayOfWeek.value % 7 + 7) % 7)
                val parsha = runCatching { f.formatParsha(ZmanimCalc.jewishCalendar(sat, place.israel)) }.getOrNull().orEmpty()
                WidgetView(il.hegyonlibi.ui.HomePage.WEEKDAYS[day.civil.dayOfWeek.value % 7], ZmanimCalc.hebrewDate(day.civil, place.israel),
                    listOf(info, if (parsha.isNotEmpty()) "פרשת $parsha" else "").filter { it.isNotEmpty() }.joinToString(" · "), "page:calendar")
            }
            "omer" -> {
                val n = Catalog.omerDay(day)
                if (n > 0) WidgetView("ספירת העומר", "${Tehillim.hebNum(n)} לעומר", if (day.current == Siddur.MAARIV) "הלילה" else "היום", "omer")
                else WidgetView("ספירת העומר", "לא בימי הספירה", "", "page:calendar")
            }
            else -> {
                val item = p.widgetItem(id) ?: "now"
                WidgetView("", Catalog.titleOf(ctx, item), "", item)
            }
        }
    }
}

/** Choose what the "prayer of your choice" widget opens. */
class WidgetConfigActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        Siddur.init(this)
        val p = Prefs.get(this)
        val night = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        val ui = Ui(this, Themes.resolve(p.style, p.mode, false, night), p.showKeys, p.menuKeyLeft)
        val (frame, c) = ui.page("מה הווידג'ט יפתח?", null, { finish() })
        if (android.os.Build.VERSION.SDK_INT >= 35) frame.fitsSystemWindows = true
        frame.layoutDirection = View.LAYOUT_DIRECTION_RTL
        il.hegyonlibi.Catalog.choices(this).forEach { (item, name) ->
            c.addView(ui.row(name, null, null, "w:$item") {
                p.setWidgetItem(id, item)
                Widgets.update(this, AppWidgetManager.getInstance(this), "choice", id)
                setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                finish()
            }, android.widget.LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = ui.dp(3) })
        }
        setContentView(frame)
    }
}
