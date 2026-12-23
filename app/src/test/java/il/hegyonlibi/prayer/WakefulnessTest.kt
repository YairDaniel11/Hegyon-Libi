package il.hegyonlibi.prayer

import org.junit.Assert.assertEquals
import org.junit.Test

class WakefulnessTest {
    /** The seconds at which the vibration begins and ends, asked every half second as the prayer's page does. */
    private fun changes(seconds: Int, touches: Set<Int> = emptySet(), quiet: Int = 60, alert: Int = 5): List<Int> {
        val w = Wakefulness(quiet * 1000L, alert * 1000L, 0)
        val out = ArrayList<Int>()
        var on = false
        for (half in 0..seconds * 2) {
            val now = half * 500L
            if (half % 2 == 0 && half / 2 in touches) w.signOfLife(now)
            if (w.vibrates(now) != on) { on = !on; out += half / 2 }
        }
        return out
    }

    @Test fun againAndAgainWhenNobodyAnswers() = assertEquals(listOf(60, 65, 125, 130, 190, 195), changes(200))

    @Test fun aKeySilencesItAndTheQuietBeginsAnew() = assertEquals(listOf(60, 62, 122), changes(124, setOf(62)))

    @Test fun whoTurnsPagesIsNotDisturbed() = assertEquals(emptyList<Int>(), changes(600, (0..600 step 50).toSet()))

    /** The page may be asked late, after the phone was busy: the vibration still has its whole time. */
    @Test fun aLateQuestion() {
        val w = Wakefulness(60_000, 5_000, 0)
        assertEquals(listOf(true, true, false), listOf(90_000L, 94_500L, 95_000L).map { w.vibrates(it) })
    }
}
