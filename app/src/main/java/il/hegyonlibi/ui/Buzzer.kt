package il.hegyonlibi.ui

import android.annotation.TargetApi
import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Vibrates on and off until it is told to stop. It goes out as an alarm, since many phones let the
 * vibration of keys be turned off, and that would silence this one too.
 */
@Suppress("DEPRECATION")   // the old calls are for the old phones
class Buzzer(private val context: Context) {
    var running = false
        private set

    private val motor: Vibrator? by lazy {
        if (Build.VERSION.SDK_INT < 31) context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        else context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    }

    fun start() {
        running = true
        val m = motor ?: return
        // a phone that refuses to vibrate must not close the prayer
        runCatching {
            when {
                Build.VERSION.SDK_INT < 26 -> m.vibrate(RHYTHM, FROM_THE_START)
                Build.VERSION.SDK_INT < 33 -> m.vibrate(wave(), AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
                else -> m.vibrate(wave(), VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
            }
        }
    }

    fun stop() {
        if (!running) return
        running = false
        runCatching { motor?.cancel() }
    }

    @TargetApi(26)
    private fun wave() = VibrationEffect.createWaveform(RHYTHM, FROM_THE_START)

    private companion object {
        /** Milliseconds: wait, vibrate, rest; and over again. */
        val RHYTHM = longArrayOf(0, 600, 300)
        const val FROM_THE_START = 0
    }
}
