package de.entenmedia.entenmusic.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioSleepTimerPolicyTest {
    @Test fun computesRemainingTimeWithoutGoingNegative() {
        assertEquals(5_000L, RadioSleepTimerPolicy.remainingMillis(15_000L, 10_000L))
        assertEquals(0L, RadioSleepTimerPolicy.remainingMillis(10_000L, 15_000L))
    }

    @Test fun stopsOnlyRadioPlaybackWhenTimerExpires() {
        assertTrue(RadioSleepTimerPolicy.shouldStopRadio(true, 0L))
        assertTrue(RadioSleepTimerPolicy.shouldStopRadio(true, -1L))
        assertFalse(RadioSleepTimerPolicy.shouldStopRadio(false, 0L))
        assertFalse(RadioSleepTimerPolicy.shouldStopRadio(true, 1L))
    }
}


class RadioSleepTimerEnergyPolicyTest {
    @Test
    fun countdownRefreshesEveryTenSecondsInsteadOfEverySecond() {
        assertEquals(10_000L, RadioSleepTimerPolicy.UI_UPDATE_INTERVAL_MS)
    }
}
