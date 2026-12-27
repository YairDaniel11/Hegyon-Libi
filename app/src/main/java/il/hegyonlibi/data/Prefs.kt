package il.hegyonlibi.data

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import il.hegyonlibi.zmanim.ReminderDays

/** The user's settings, kept in SharedPreferences. Listeners hear about every change on the main thread. */
class Prefs private constructor(ctx: Context) {
    private val p: SharedPreferences = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val listeners = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()
    private val main = Handler(Looper.getMainLooper())

    fun addListener(l: () -> Unit) { listeners.add(l) }
    fun removeListener(l: () -> Unit) { listeners.remove(l) }
    private val tell = Runnable { listeners.forEach { it() } }
    /** Several changes of one press are told once. */
    private fun changed() { main.removeCallbacks(tell); main.post(tell) }

    private fun str(k: String, d: String) = p.getString(k, d) ?: d
    private fun setStr(k: String, v: String) { p.edit().putString(k, v).apply(); changed() }
    private fun int(k: String, d: Int) = p.getInt(k, d)
    private fun setInt(k: String, v: Int) { p.edit().putInt(k, v).apply(); changed() }
    private fun bool(k: String, d: Boolean) = p.getBoolean(k, d)
    private fun setBool(k: String, v: Boolean) { p.edit().putBoolean(k, v).apply(); changed() }

    // ---- look ----
    var style: String get() = str("style", "clean"); set(v) = setStr("style", v)
    var mode: String get() = str("mode", "system"); set(v) = setStr("mode", v)
    var font: String get() = str("font", "david"); set(v) = setStr("font", v)
    var fontSize: Int get() = int("fontSize", 22); set(v) = setInt("fontSize", v.coerceIn(12, 48))
    /** Line spacing in tenths (15 = 1.5): one of [LINE_STEPS]. */
    var lineSpacing: Int get() = int("lineSpacing", 10).coerceAtLeast(LINE_STEPS.first()); set(v) = setInt("lineSpacing", v.coerceIn(LINE_STEPS.first(), LINE_STEPS.last()))
    fun lineStep(dir: Int) { nextStep(lineSpacing, dir)?.let { lineSpacing = it } }
    var showNumbers: Boolean get() = bool("showNumbers", false); set(v) = setBool("showNumbers", v)
    var showKeys: Boolean get() = bool("showKeys", true); set(v) = setBool("showKeys", v)
    /** The menu key is the left one of the two under the screen (Qin and most keypad phones). */
    var menuKeyLeft: Boolean get() = bool("menuKeyLeft", true); set(v) = setBool("menuKeyLeft", v)
    /** The top bar of a prayer goes away while scrolling down, and comes back on scrolling up. */
    var hideBar: Boolean get() = bool("hideBar", true); set(v) = setBool("hideBar", v)
    /** A prayer on the whole screen: without the bars of the phone and of the app. */
    var fullScreen: Boolean get() = bool("fullScreen", false); set(v) = setBool("fullScreen", v)
    /** The hour in a line at the bottom of a prayer on the whole screen, where the phone's own clock is not seen. */
    var fullScreenClock: Boolean get() = bool("fullScreenClock", false); set(v) = setBool("fullScreenClock", v)
    /** Night mode (ui/Night.kt): off | shema | dark | on; its filter: none | warm | strong; and its light, 1 to 10. */
    var night: String get() = str("night", "off"); set(v) = setStr("night", v)
    var nightFilter: String get() = str("nightFilter", "warm"); set(v) = setStr("nightFilter", v)
    var nightLight: Int get() = int("nightLight", 4); set(v) = setInt("nightLight", v.coerceIn(1, 10))
    /** From the keys in a prayer: kept without telling the listeners. */
    fun saveNightLight(v: Int) { p.edit().putInt("nightLight", v.coerceIn(1, 10)).apply() }
    /** Lines that reach both sides. */
    var justify: Boolean get() = bool("justify", false); set(v) = setBool("justify", v)
    /** Colors (ui/PrayerText.kt) of instructions and headings, and of additions; "" = the theme's. */
    var colorInstr: String get() = str("colorInstr", ""); set(v) = setStr("colorInstr", v)
    var colorSpecial: String get() = str("colorSpecial", ""); set(v) = setStr("colorSpecial", v)
    var keepScreenOn: Boolean get() = bool("keepScreenOn", true); set(v) = setBool("keepScreenOn", v)

    // ---- prayer ----
    var nusach: String get() = str("nusach", "sfard"); set(v) = setStr("nusach", v)
    var female: Boolean get() = bool("female", false); set(v) = setBool("female", v)
    var withMinyan: Boolean get() = bool("withMinyan", true); set(v) = setBool("withMinyan", v)
    var purimDate: String get() = str("purimDate", "fourteenth"); set(v) = setStr("purimDate", v)
    var divineName: String get() = str("divineName", "yy"); set(v) = setStr("divineName", v)

    /** Te'amim in the verses of the prayers: usual | all | none (engine/Teamim.kt). */
    var teamim: String get() = str("teamim", "usual"); set(v) = setStr("teamim", v)

    // ---- the sick: in a file of its own, which is left out of the phone's backup (res/xml/backup_rules.xml) ----
    private val sick: SharedPreferences = ctx.getSharedPreferences("sick", Context.MODE_PRIVATE)
    /** Their names as typed, one in a line. */
    var sickNames: String get() = sick.getString("names", "") ?: ""; set(v) { sick.edit().putString("names", v).apply(); changed() }
    /** Whether they are shown in רפאנו. */
    var sickOn: Boolean get() = bool("sickOn", true); set(v) = setBool("sickOn", v)

    // ---- place ----
    var cityId: String get() = str("cityId", "jerusalem"); set(v) = setStr("cityId", v)

    // ---- keys ----
    /** ▲▼ in a prayer turn a page, and 2 and 8 a few lines (false: the other way round). */
    var arrowsPage: Boolean get() = bool("arrowsPage", false); set(v) = setBool("arrowsPage", v)
    /** What the volume keys do in a prayer: page | scroll | off. */
    var volumeKeys: String get() = str("volumeKeys", "page"); set(v) = setStr("volumeKeys", v)
    /** Touch: tapping the top or bottom of the prayer turns a page. */
    var tapPaging: Boolean get() = bool("tapPaging", false); set(v) = setBool("tapPaging", v)
    /** What the menu of a prayer shows: "sections" at once, "menu" (sections and auto scroll), "" = by the phone. */
    var prayerMenu: String get() = str("prayerMenu", ""); set(v) = setStr("prayerMenu", v)
    /** Auto scroll speed, 1 to 10. */
    var scrollSpeed: Int get() = int("scrollSpeed", 3); set(v) = setInt("scrollSpeed", v.coerceIn(1, 10))

    /** The phone while a prayer is open (Quiet.kt): off (as it is) | vibrate | silent. */
    var quiet: String get() = str("quiet", "off"); set(v) = setStr("quiet", v)
    /** The app opens at the prayer of this hour and not at the home page. */
    var openNow: Boolean get() = bool("openNow", false); set(v) = setBool("openNow", v)

    // ---- שמירת ערנות: the phone vibrates when no key or touch came for a while in a prayer ----
    var alert: Boolean get() = bool("alert", false); set(v) = setBool("alert", v)
    var alertMinutes: Int get() = int("alertMinutes", 3); set(v) = setInt("alertMinutes", v.coerceIn(1, 30))
    var alertSeconds: Int get() = int("alertSeconds", 5); set(v) = setInt("alertSeconds", v.coerceIn(1, 30))

    /** A line at the top of the prayer with what is special today (יעלה ויבוא, הלל …). */
    var specialLine: Boolean get() = bool("specialLine", true); set(v) = setBool("specialLine", v)
    /** Open each prayer where it was left (within the same day), not at its beginning. */
    var resume: Boolean get() = bool("resume", false); set(v) = setBool("resume", v)

    /** The section that the prayer [id] opens at: its name, and which one of that name (0 = the first); null = the beginning. */
    fun startOf(id: String): Pair<String, Int>? =
        p.getString("start:$id", null)?.let { it.substringBeforeLast('|') to (it.substringAfterLast('|').toIntOrNull() ?: 0) }
    fun setStart(id: String, name: String?, nth: Int = 0) {
        p.edit().apply { if (name == null) remove("start:$id") else putString("start:$id", "$name|$nth") }.apply(); changed()
    }

    /** What keys 1–9 open on the home page: "1=shacharit,2=mincha,…". */
    var homeKeys: String get() = str("homeKeys", DEFAULT_KEYS); set(v) = setStr("homeKeys", v)
    fun homeKey(digit: Int): String? = homeKeys.split(',').firstOrNull { it.startsWith("$digit=") }?.substringAfter('=')?.takeIf { it.isNotEmpty() }
    fun setHomeKey(digit: Int, id: String?) {
        val m = (1..9).associateWith { homeKey(it) }.toMutableMap()
        m[digit] = id
        homeKeys = m.entries.joinToString(",") { "${it.key}=${it.value ?: ""}" }
    }

    /** The rows of the home page (prayer/HomeOrder.kt): their order, and those that are not shown; "" = as they always were. */
    var homeOrder: String get() = str("homeOrder", ""); set(v) = setStr("homeOrder", v)
    var homeHidden: String get() = str("homeHidden", ""); set(v) = setStr("homeHidden", v)

    // ---- reminders ----
    /** Zmanim reminders: "SUNSET:15,SOF_SHMA_GRA:30" (minutes before). */
    var reminders: String get() = str("reminders", ""); set(v) = setStr("reminders", v)
    fun reminderFor(key: String): Int? = reminders.split(',').firstOrNull { it.startsWith("$key:") }?.substringAfter(':')?.toIntOrNull()
    fun setReminder(key: String, minutes: Int?) {
        val m = reminders.split(',').filter { it.contains(':') && !it.startsWith("$key:") }.toMutableList()
        if (minutes != null) m += "$key:$minutes"
        else reminderDays = ReminderDays.with(reminderDays, key, ReminderDays.ALL)
        reminders = m.joinToString(",")
    }
    /** The days of the week of each reminder (zmanim/ReminderDays.kt); "" = all of them every day. */
    var reminderDays: String get() = str("reminderDays", ""); set(v) = setStr("reminderDays", v)
    /** How a reminder is heard: both | vibrate | sound (Reminders.kt), of the zmanim and of the Omer. */
    var reminderAlert: String get() = str("reminderAlert", "both"); set(v) = setStr("reminderAlert", v)
    var omerAlert: String get() = str("omerAlert", "both"); set(v) = setStr("omerAlert", v)
    var omerReminder: Boolean get() = bool("omerReminder", false); set(v) = setBool("omerReminder", v)
    /** Minutes after tzeit for the Omer reminder (0 = at tzeit). */
    var omerAfter: Int get() = int("omerAfter", 0); set(v) { p.edit().putInt("omerAfter", v.coerceIn(0, 600)).putInt("omerAt", -1).apply(); changed() }
    /** Or a fixed hour for it, in minutes of the day (-1 = by tzeit). */
    var omerAt: Int get() = int("omerAt", -1); set(v) = setInt("omerAt", v)

    /** The hour of the reminder of the daily תהילים, in minutes of the day (-1 = none). Not on שבת and festivals. */
    var tehillimAt: Int get() = int("tehillimAt", -1); set(v) = setInt("tehillimAt", v)

    // ---- widgets ----
    /** Their color: dark (as they always were) | clear | light | theme (WidgetLook). */
    var widgetLook: String get() = str("widgetLook", "dark"); set(v) = setStr("widgetLook", v)
    fun widgetItem(id: Int): String? = p.getString("widget:$id", null)
    fun setWidgetItem(id: Int, item: String?) { p.edit().apply { if (item == null) remove("widget:$id") else putString("widget:$id", item) }.apply() }

    /** The prayer page keeps its size and speed without telling the listeners. */
    fun saveReading(size: Int, speed: Int) {
        p.edit().putInt("fontSize", size.coerceIn(12, 48)).putInt("scrollSpeed", speed.coerceIn(1, 10)).apply()
    }

    // ---- tehillim ----
    var tehillimMode: String get() = str("tehillimMode", "month"); set(v) = setStr("tehillimMode", v)
    /** Of the divisions that count days ([setTehillim]): the day on which the first portion was, or would have been, said. */
    val tehillimFrom: Int get() = int("tehillimFrom", 0)
    fun setTehillim(mode: String, from: Int) { p.edit().putString("tehillimMode", mode).putInt("tehillimFrom", from).apply(); changed() }
    var tehillimLast: Int get() = int("tehillimLast", 1); set(v) { p.edit().putInt("tehillimLast", v).apply() }

    /** The words over the text when the automatic scrolling begins, stops or changes its speed. */
    var scrollNote: Boolean get() = bool("scrollNote", true); set(v) = setBool("scrollNote", v)

    // ---- where each prayer was left (no listeners: not a setting) ----
    /** Where [key] was left: item and pixel offset, and the day it was saved (yyyy-mm-dd). */
    fun position(key: String): Triple<Int, Int, String>? =
        p.getString("pos:$key", null)?.split(',')?.let {
            if (it.size >= 2) Triple(it[0].toIntOrNull() ?: 0, it[1].toIntOrNull() ?: 0, it.getOrElse(2) { "" }) else null
        }
    fun setPosition(key: String, item: Int, offset: Int, day: String) { p.edit().putString("pos:$key", "$item,$offset,$day").apply() }

    /** The prayer that was open when the app was left for another one, and the place in it; null = none was. Not a setting. */
    var left: String? get() = p.getString("left", null); set(v) { if (v != p.getString("left", null)) p.edit().apply { if (v == null) remove("left") else putString("left", v) }.apply() }

    companion object {
        const val DEFAULT_KEYS = "1=shacharit,2=mincha,3=maariv,4=page:tehillim,5=x:birkat_hamazon,6=sec:עלינו לשבח,7=x:asher_yatzar,8=x:tefilat_haderech,9=page:zmanim"
        val LINE_STEPS = (7..25).toList()
        /** The step after [now] (dir 1) or before it (-1); null at the end. */
        fun nextStep(now: Int, dir: Int): Int? = if (dir > 0) LINE_STEPS.firstOrNull { it > now } else LINE_STEPS.lastOrNull { it < now }
        @Volatile private var inst: Prefs? = null
        fun get(ctx: Context): Prefs = inst ?: synchronized(this) { inst ?: Prefs(ctx.applicationContext).also { inst = it } }
    }
}
