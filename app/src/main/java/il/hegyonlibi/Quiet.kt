package il.hegyonlibi

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.telephony.TelephonyManager
import il.hegyonlibi.data.Prefs

/**
 * The phone vibrates or is silent while a prayer is open, and rings again as before when it is left.
 * It is only ever made quieter, and what the user changed meanwhile stays. The way it was is kept in a
 * file, so that it comes back also after a crash or a restart, and an alarm sees to it when the app
 * was left with the screen off and not opened again.
 */
object Quiet {
    val CHOICES = listOf("off" to "בלי שינוי", "vibrate" to "רטט", "silent" to "שקט")
    const val ACTION = "il.hegyonlibi.QUIET"

    private const val WAIT = 60 * 60_000L
    private val main = Handler(Looper.getMainLooper())
    /** A prayer is seen now. */
    @Volatile private var open = false

    private fun kept(ctx: Context) = ctx.getSharedPreferences("quiet", Context.MODE_PRIVATE)
    private fun audio(ctx: Context) = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    /** From Android 7 an app may make the phone silent only when the user allows it in the phone's settings; to vibrate it needs nothing. */
    fun mayBeSilent(ctx: Context): Boolean = Build.VERSION.SDK_INT < 24 ||
        (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).isNotificationPolicyAccessGranted

    private fun loud(mode: Int) = when (mode) { AudioManager.RINGER_MODE_SILENT -> 0; AudioManager.RINGER_MODE_VIBRATE -> 1; else -> 2 }

    /** A prayer is seen (also again and again, and after the setting was changed). */
    @Synchronized fun enter(context: Context) {
        val ctx = context.applicationContext
        open = true
        main.removeCallbacksAndMessages(null)
        val want = when (Prefs.get(ctx).quiet) {
            "silent" -> if (mayBeSilent(ctx)) AudioManager.RINGER_MODE_SILENT else AudioManager.RINGER_MODE_VIBRATE
            "vibrate" -> AudioManager.RINGER_MODE_VIBRATE
            else -> { giveBack(ctx); return }
        }
        val k = kept(ctx)
        if (k.contains("was")) {
            if (k.getInt("put", -1) == want) { arm(ctx); return }
            giveBack(ctx)
        }
        runCatching {
            val a = audio(ctx)
            val was = a.ringerMode
            if (loud(was) <= loud(want)) return
            k.edit().putInt("was", was).putInt("put", want).commit()
            a.ringerMode = want
            arm(ctx)
            android.util.Log.i("hegyon", "[hegyon] quiet: $was to ${a.ringerMode}")
        }
    }

    /** The prayer is not seen any more. A moment later, since a page that is built again or another window comes and goes. */
    fun leave(context: Context) {
        val ctx = context.applicationContext
        open = false
        if (!kept(ctx).contains("was")) return
        main.removeCallbacksAndMessages(null)
        main.postDelayed({ left(ctx) }, 1500)
    }

    private fun left(ctx: Context) {
        if (open) return
        // a call over the prayer would begin to ring; it is asked again when the call may be over
        if (inCall(ctx)) { main.postDelayed({ left(ctx) }, 20_000); return }
        // the screen went off over the prayer: still praying, until the alarm
        val power = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        @Suppress("DEPRECATION")
        if (!(if (Build.VERSION.SDK_INT >= 20) power.isInteractive else power.isScreenOn)) { arm(ctx); return }
        giveBack(ctx)
    }

    @SuppressLint("MissingPermission")   // asked only where it needs none
    private fun inCall(ctx: Context): Boolean = runCatching {
        @Suppress("DEPRECATION")
        audio(ctx).mode != AudioManager.MODE_NORMAL ||
            Build.VERSION.SDK_INT < 31 && (ctx.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager).callState != TelephonyManager.CALL_STATE_IDLE
    }.getOrDefault(false)

    /** From the alarm, and when the app or the phone starts: nothing stays quiet with no prayer open. */
    fun check(context: Context) {
        val ctx = context.applicationContext
        if (!kept(ctx).contains("was")) return
        if (open || inCall(ctx)) arm(ctx) else giveBack(ctx)
    }

    @Synchronized private fun giveBack(ctx: Context) {
        val k = kept(ctx)
        if (!k.contains("was")) return
        val was = k.getInt("was", AudioManager.RINGER_MODE_NORMAL)
        val put = k.getInt("put", -1)
        k.edit().clear().commit()
        alarm(ctx).let { (am, pi) -> am.cancel(pi) }
        runCatching {
            val a = audio(ctx)
            // changed by hand meanwhile: as the user left it
            if (a.ringerMode == put) a.ringerMode = was
            android.util.Log.i("hegyon", "[hegyon] quiet: back to ${a.ringerMode}")
        }
    }

    private fun alarm(ctx: Context) = (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager) to
        PendingIntent.getBroadcast(ctx, 1, Intent(ctx, ReminderReceiver::class.java).setAction(ACTION), Reminders.pendingFlags())

    private fun arm(ctx: Context) {
        val (am, pi) = alarm(ctx)
        val at = System.currentTimeMillis() + WAIT
        if (Build.VERSION.SDK_INT >= 23) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) else am.set(AlarmManager.RTC_WAKEUP, at, pi)
    }
}
