package il.hegyonlibi

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import il.hegyonlibi.data.Prefs
import il.hegyonlibi.engine.Omer
import il.hegyonlibi.prayer.Tehillim
import il.hegyonlibi.zmanim.OmerTime
import il.hegyonlibi.zmanim.Place
import il.hegyonlibi.zmanim.ReminderDays
import il.hegyonlibi.zmanim.ZmanKey
import il.hegyonlibi.zmanim.ZmanimCalc
import il.hegyonlibi.zmanim.todayAt
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Reminders before zmanim, for the Omer and for the daily תהילים. On שבת and festivals they come without a sound
 * and without a vibration, and that of תהילים not at all. One alarm waits for the next reminder; when it
 * goes off, every reminder due now is shown and the next alarm is set.
 */
object Reminders {
    private class Due(val at: Long, val title: String, val text: String, val open: String?, val tag: String, val alert: String)

    /** How a reminder is heard. The phone's own mode comes first: nothing is heard when it is silent. */
    val ALERTS = listOf("both" to "רטט וצלצול", "vibrate" to "רטט בלבד", "sound" to "צלצול בלבד")
    val ALERT_SUBS = listOf("כשהמכשיר על שקט, הוא נשאר שקט", null, null)

    /** Seen only: on שבת and festivals. */
    private const val SILENT = "none"

    /** Android 8 and up: the sound of a channel cannot be changed after it was made, so each way has its own. */
    private fun channel(nm: NotificationManager, alert: String): String {
        val id = "reminders_$alert"
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(id) == null) {
            val name = if (alert == SILENT) "תזכורות בשבת ובחג, בלי צלצול" else "תזכורות: " + ALERTS.first { it.first == alert }.second
            nm.createNotificationChannel(NotificationChannel(id, name, if (alert == SILENT) NotificationManager.IMPORTANCE_LOW else NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(alert != "sound" && alert != SILENT)
                if (alert == "vibrate" || alert == SILENT) setSound(null, null)
            })
            // the one channel of the versions before
            nm.deleteNotificationChannel("reminders")
        }
        return id
    }

    private fun known(alert: String) = if (ALERTS.any { it.first == alert }) alert else "both"

    /** What the phone does with a reminder on Android before 8. */
    fun defaults(alert: String): Int = if (alert == SILENT) 0 else Notification.DEFAULT_LIGHTS or when (alert) {
        "vibrate" -> Notification.DEFAULT_VIBRATE
        "sound" -> Notification.DEFAULT_SOUND
        else -> Notification.DEFAULT_VIBRATE or Notification.DEFAULT_SOUND
    }

    private fun upcoming(ctx: Context, from: Long): List<Due> {
        val p = Prefs.get(ctx)
        val place = Place.from(p)
        val today = todayAt(place, Date(from))
        val out = ArrayList<Due>()
        val fmt = SimpleDateFormat("H:mm", Locale.US).apply { timeZone = place.timeZone }
        val wanted = p.reminders.split(',').mapNotNull { r ->
            val k = runCatching { ZmanKey.valueOf(r.substringBefore(':')) }.getOrNull() ?: return@mapNotNull null
            k to (r.substringAfter(':').toIntOrNull() ?: return@mapNotNull null)
        }
        val omer = p.omerReminder
        val tehillim = p.tehillimAt
        if (wanted.isEmpty() && !omer && tehillim < 0) return out
        if (omer) Siddur.init(ctx)
        fun heard(at: Long, alert: String) = if (ZmanimCalc.isHoly(at, place)) SILENT else known(alert)
        // one that comes only on some days may be a week away
        val ahead = if (p.reminderDays.isEmpty()) 4 else 8
        // from yesterday: a reminder after midnight belongs to the evening before
        for (d in -1..ahead) {
            val date = today.plusDays(d)
            val z = ZmanimCalc.zmanim(date, place).associate { it.key to it.time.time }
            for ((k, before) in wanted) {
                val t = z[k] ?: continue
                if (ReminderDays.of(date) !in ReminderDays.get(p.reminderDays, k.name)) continue
                val text = if (before == 0) "עכשיו, ${fmt.format(Date(t))}" else "בעוד $before דקות, ב-${fmt.format(Date(t))}"
                val at = t - before * 60_000L
                out += Due(at, k.label, text, k.prayer, "z:$k:$date", heard(at, p.reminderAlert))
            }
            if (tehillim >= 0) {
                val at = date.at(tehillim, place.timeZone)
                if (!ZmanimCalc.isHoly(at, place)) out += Due(at, "תהילים יומי", Tehillim.on(date, place.israel, p.tehillimMode, p.tehillimFrom).let { (name, parts) ->
                    Tehillim.chapters(parts).let { if (it == name) it else "$name, $it" }
                }, "teh:today", "t:$date", known(p.reminderAlert))
            }
            if (omer) {
                val tz = z[ZmanKey.TZEIT] ?: continue
                val f = runCatching { Siddur.table.flagsFor(date.plusDays(1), Siddur.profile(p, place)) }.getOrNull()
                val n = f?.omerDay ?: 0
                if (n > 0) {
                    val at = OmerTime.at(p.omerAt, p.omerAfter, date.startMillis(place.timeZone), date.plusDays(1).startMillis(place.timeZone), tz)
                    val words = runCatching { Catalog.omerPage(p.nusach, n).second?.let { Omer.plainCount(it) } }.getOrNull()
                    out += Due(at, "ספירת העומר: הלילה ${Tehillim.hebNum(n)}", words ?: "הלילה ${Tehillim.hebNum(n)} לעומר", "omer", "o:$date", heard(at, p.omerAlert))
                }
            }
        }
        return out.sortedBy { it.at }
    }

    /** Sets the alarm for the next reminder (or cancels it when there is none). */
    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(ctx, 0, Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_FIRE), pendingFlags())
        am.cancel(pi)
        val now = System.currentTimeMillis()
        val next = runCatching { upcoming(ctx, now).firstOrNull { it.at > now + 30_000 } }.getOrNull() ?: return
        when {
            Build.VERSION.SDK_INT >= 31 && am.canScheduleExactAlarms() -> am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at, pi)
            Build.VERSION.SDK_INT >= 23 -> am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at, pi)
            else -> am.setExact(AlarmManager.RTC_WAKEUP, next.at, pi)
        }
    }

    fun fire(ctx: Context) {
        val now = System.currentTimeMillis()
        runCatching { upcoming(ctx, now - 3 * 3600_000L).filter { it.at in (now - 10 * 60_000L)..(now + 30_000L) } }
            .getOrDefault(emptyList()).forEach { notify(ctx, it) }
        schedule(ctx)
    }

    private fun notify(ctx: Context, d: Due) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val open = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (d.open != null) open.setAction(Intent.ACTION_VIEW).putExtra(MainActivity.EXTRA_ITEM, d.open)
        val pi = PendingIntent.getActivity(ctx, d.tag.hashCode(), open, pendingFlags())
        @Suppress("DEPRECATION")
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(ctx, channel(nm, d.alert)) else Notification.Builder(ctx)
        b.setSmallIcon(R.drawable.ic_notification).setContentTitle(d.title).setContentText(d.text)
            // all the words, also when they are longer than a line
            .setStyle(Notification.BigTextStyle().bigText(d.text))
            .setContentIntent(pi).setAutoCancel(true).setWhen(System.currentTimeMillis())
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT < 26) b.setDefaults(defaults(d.alert)).setPriority(if (d.alert == SILENT) Notification.PRIORITY_LOW else Notification.PRIORITY_HIGH)
        android.util.Log.i("hegyon", "[hegyon] reminder ${d.tag} ${d.alert}, opens ${d.open}: ${d.text}")
        runCatching { nm.notify(d.tag.hashCode(), b.build()) }
    }

    fun pendingFlags(): Int = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)

    const val ACTION_FIRE = "il.hegyonlibi.REMINDER"
}

/** The reminder alarm, and the events after which the alarm must be set again. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val r = goAsync()
        Thread {
            try {
                // after a restart of the phone too: not left quiet by a prayer that was open then
                if (intent.action == Quiet.ACTION || intent.action == Intent.ACTION_BOOT_COMPLETED) Quiet.check(ctx)
                if (intent.action == Quiet.ACTION) return@Thread
                if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) il.hegyonlibi.update.Updater.clean(ctx)
                if (intent.action == Reminders.ACTION_FIRE) Reminders.fire(ctx) else Reminders.schedule(ctx)
                Widgets.updateAll(ctx)
            } catch (_: Throwable) {
            } finally { r.finish() }
        }.start()
    }
}
