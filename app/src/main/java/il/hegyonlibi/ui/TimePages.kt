package il.hegyonlibi.ui

import android.os.Build
import android.view.KeyEvent
import android.view.View
import android.widget.LinearLayout
import com.kosherjava.zmanim.hebrewcalendar.HebrewDateFormatter
import com.kosherjava.zmanim.hebrewcalendar.JewishCalendar
import il.hegyonlibi.MainActivity
import il.hegyonlibi.Reminders
import il.hegyonlibi.util.LocalDate
import il.hegyonlibi.zmanim.Cities
import il.hegyonlibi.zmanim.Place
import il.hegyonlibi.zmanim.ReminderDays
import il.hegyonlibi.zmanim.ZmanimCalc
import il.hegyonlibi.zmanim.todayAt
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The zmanim of a day, with a reminder before any of them. ◀ and 4 the next day, ▶ and 6 the one before. */
class ZmanimPage(act: MainActivity, private var date: LocalDate? = null) : Page(act) {
    override fun build(): View {
        val place = Place.from(p)
        val d = date ?: todayAt(place)
        val today = d == todayAt(place)
        val head = (if (today) "היום, " else "") + ZmanimCalc.hebrewDate(d, place.israel)
        val prev = ui.iconButton("›", "יום קודם", "z:prev") { move(-1) }
        val next = ui.iconButton("‹", "יום הבא", "z:next") { move(1) }
        // the city on a line of its own at the top; it is chosen in the settings only
        val (frame, c) = ui.page("זמני היום", "${place.name}\n$head", { back() }, listOf(prev, next), Triple("תזכורת", "▶ ◀ יום", "חזרה"))
        val info = ZmanimCalc.dayInfo(d, place.israel)
        if (info.isNotEmpty()) c.addView(ui.note(info))
        val fmt = SimpleDateFormat("H:mm", Locale.US).apply { timeZone = place.timeZone }
        val now = System.currentTimeMillis()
        near = null
        val list = ZmanimCalc.zmanim(d, place)
        // the nearest time still ahead: bold, in red
        soon = if (today) list.filter { it.time.time > now }.minByOrNull { it.time.time }?.time?.time ?: 0L else 0L
        for (z in list) {
            val next = z.time.time == soon
            val r = p.reminderFor(z.key.name)
            val days = ReminderDays.get(p.reminderDays, z.key.name)
            val sub = r?.let { (if (it == 0) "תזכורת בזמן" else "תזכורת $it דקות לפני") + (if (days == ReminderDays.ALL) "" else " · " + ReminderDays.label(days)) }
            val row = ui.row(z.key.label, sub, fmt.format(z.time), "z:${z.key}", if (next) ui.t.soon else null) { remind(z.key.name, z.key.label) }
            if (next && near == null) near = "z:${z.key}"
            c.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = ui.dp(3) })
        }
        c.addView(ui.note("לחיצה על זמן מוסיפה תזכורת לפניו, בכל יום או רק בימים שבוחרים. בשבת ובחג היא מגיעה בלי צלצול ובלי רטט. את העיר בוחרים בהגדרות."))
        c.addView(ui.note("הזמנים מחושבים לפי מיקום העיר ועלולים לזוז מעט. לא לסמוך עליהם בצמצום."))
        return frame
    }

    private var near: String? = null
    override val startAt get() = near

    /** The time marked as the nearest, in milliseconds (0 on another day). */
    private var soon = 0L
    override fun onResume() { if (soon in 1..System.currentTimeMillis()) act.rebuild(this) }

    private fun move(n: Int) {
        val place = Place.from(p)
        date = (date ?: todayAt(place)).plusDays(n)
        act.rebuild(this)
    }

    private fun remind(key: String, label: String) {
        val opts = listOf<Int?>(null, 0, 5, 10, 15, 20, 30, 45, 60)
        val names = opts.map { if (it == null) "בלי תזכורת" else if (it == 0) "בזמן" else "$it דקות לפני" }
        val cur = p.reminderFor(key)
        fun set(m: Int?) {
            p.setReminder(key, m)
            if (m != null) askNotifications(act)
            Reminders.schedule(act)
        }
        // first in the list: any number of minutes
        val at = opts.indexOf(cur)
        val free = if (at < 0) "זמן אחר: $cur דקות לפני" else "הזנת זמן חופשית"
        val days = ReminderDays.get(p.reminderDays, key)
        // then the days of the week, and last how it is heard, for all of them
        val how = "רטט או צלצול: " + (Reminders.ALERTS.firstOrNull { it.first == p.reminderAlert } ?: Reminders.ALERTS[0]).second
        ui.choose("תזכורת: $label", listOf(free) + names + "באילו ימים: ${ReminderDays.label(days)}" + how, at + 1, listOf<String?>(null) + names.map { null } + "רק לזמן הזה" + "לכל תזכורות הזמנים") { i ->
            if (i == names.size + 1) days(key, label, days)
            else if (i > names.size) ui.choose("צורת התזכורת לזמנים", Reminders.ALERTS.map { it.second }, Reminders.ALERTS.indexOfFirst { it.first == p.reminderAlert }, Reminders.ALERT_SUBS) { k -> p.reminderAlert = Reminders.ALERTS[k].first }
            else if (i == 0) ui.minutes("כמה דקות לפני?", cur ?: 0, 600) { set(it) } else set(opts[i - 1])
        }
    }

    /** The days of the week of the reminder; without a reminder yet, its time is asked for next. */
    private fun days(key: String, label: String, now: Set<Int>) {
        ui.chooseMany("באילו ימים? $label", ReminderDays.NAMES, now.map { it - 1 }.toSet()) { on ->
            if (on.isEmpty()) { ui.toast("צריך לבחור לפחות יום אחד"); return@chooseMany false }
            p.reminderDays = ReminderDays.with(p.reminderDays, key, on.map { it + 1 }.toSet())
            Reminders.schedule(act)
            if (p.reminderFor(key) == null) remind(key, label)
            true
        }
    }

    override fun onKey(e: KeyEvent): Boolean {
        val first = e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0
        when (e.keyCode) {
            // as the arrows on the screen: left is the next day, right the one before
            KeyEvent.KEYCODE_4, KeyEvent.KEYCODE_DPAD_LEFT -> { if (first) move(1); return true }
            KeyEvent.KEYCODE_6, KeyEvent.KEYCODE_DPAD_RIGHT -> { if (first) move(-1); return true }
        }
        return false
    }

    companion object {
        fun chooseCity(act: MainActivity, ui: Ui) {
            val p = act.prefs
            val all = Cities.all
            ui.choose("עיר", all.map { it.name }, all.indexOfFirst { it.id == p.cityId }) { i ->
                p.cityId = all[i].id
                Reminders.schedule(act)
            }
        }

        /** Android 13 and up asks before an app shows notifications. */
        fun askNotifications(act: MainActivity) {
            if (Build.VERSION.SDK_INT >= 33 &&
                act.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                act.requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 7)
            }
        }
    }
}

/** A Hebrew month, a row a day, with holidays and the parasha. ◀ and 4 the next month, ▶ and 6 the one before; OK shows the day's zmanim. */
class CalendarPage(act: MainActivity) : Page(act) {
    /** Any day in the month shown. */
    private var anchor: LocalDate? = null

    override fun build(): View {
        val place = Place.from(p)
        val today = todayAt(place)
        val a = anchor ?: today
        val jc = ZmanimCalc.jewishCalendar(a, place.israel)
        val first = JewishCalendar(jc.jewishYear, jc.jewishMonth, 1).apply { inIsrael = place.israel }
        val start = LocalDate.of(first.gregorianYear, first.gregorianMonth + 1, first.gregorianDayOfMonth)
        val days = first.daysInJewishMonth
        val f = HebrewDateFormatter().apply { isHebrewFormat = true; isUseGershGershayim = true }
        val title = f.formatMonth(first) + " " + f.formatHebrewNumber(first.jewishYear % 1000)
        val prev = ui.iconButton("›", "חודש קודם", "c:prev") { move(start.minusDays(1)) }
        val next = ui.iconButton("‹", "חודש הבא", "c:next") { move(start.plusDays(days)) }
        val (frame, c) = ui.page(title, null, { back() }, listOf(prev, next), Triple("זמנים", "▶ ◀ חודש", "חזרה"))
        here = null
        for (i in 0 until days) {
            val d = start.plusDays(i)
            val djc = ZmanimCalc.jewishCalendar(d, place.israel)
            val dow = d.dayOfWeek.value % 7
            val parts = ArrayList<String>()
            ZmanimCalc.dayInfo(d, place.israel).takeIf { it.isNotEmpty() }?.let { parts += it }
            if (dow == 6) runCatching { f.formatParsha(djc) }.getOrNull()?.takeIf { it.isNotBlank() }?.let { parts += "פרשת $it" }
            val label = "${f.formatHebrewNumber(i + 1)} · ${DAYS[dow]}"
            val row = ui.row(label, parts.joinToString(" · ").ifEmpty { null }, "${d.dayOfMonth}.${d.monthValue}", "c:$i") {
                act.push(ZmanimPage(act, d))
            }
            if (d == today) { row.isSelected = true; here = "c:$i" }
            c.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = ui.dp(2) })
        }
        return frame
    }

    private var here: String? = null
    override val startAt get() = here

    private fun move(to: LocalDate) { anchor = to; act.rebuild(this) }

    override fun onKey(e: KeyEvent): Boolean {
        val first = e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0
        val ahead = e.keyCode == KeyEvent.KEYCODE_4 || e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT
        if (!ahead && e.keyCode != KeyEvent.KEYCODE_6 && e.keyCode != KeyEvent.KEYCODE_DPAD_RIGHT) return false
        if (first) {
            val place = Place.from(p)
            val a = anchor ?: todayAt(place)
            val jc = ZmanimCalc.jewishCalendar(a, place.israel)
            val d1 = a.minusDays(jc.jewishDayOfMonth - 1)
            move(if (ahead) d1.plusDays(jc.daysInJewishMonth) else d1.minusDays(1))
        }
        return true
    }

    companion object {
        val DAYS = listOf("א׳", "ב׳", "ג׳", "ד׳", "ה׳", "ו׳", "שבת")
    }
}
