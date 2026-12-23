package il.hegyonlibi.prayer

/**
 * When שמירת ערנות vibrates. After [quietMs] without a sign of life the phone is to vibrate for
 * [alertMs], or until there is one, and then the quiet is counted anew, as long as the prayer is open.
 * A key and a touch are signs of life; text that rolls by itself is not.
 * It has no clock of its own, so a test can run through hours of it.
 */
class Wakefulness(private val quietMs: Long, private val alertMs: Long, now: Long) {
    private var quietFrom = now
    private var alertFrom: Long? = null

    fun signOfLife(now: Long) {
        quietFrom = now
        alertFrom = null
    }

    /** Asked again and again: is the phone to vibrate at this moment? */
    fun vibrates(now: Long): Boolean {
        if (alertFrom == null && now - quietFrom >= quietMs) alertFrom = now
        val from = alertFrom ?: return false
        if (now - from < alertMs) return true
        signOfLife(now)   // it has rung long enough
        return false
    }
}
