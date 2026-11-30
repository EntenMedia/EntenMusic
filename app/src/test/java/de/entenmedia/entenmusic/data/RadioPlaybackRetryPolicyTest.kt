package de.entenmedia.entenmusic.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RadioPlaybackRetryPolicyTest {
    @Test
    fun retriesUseIncreasingDelaysAndStopAfterThreeAttempts() {
        assertEquals(2_000L, RadioPlaybackRetryPolicy.delayMillis(1))
        assertEquals(4_000L, RadioPlaybackRetryPolicy.delayMillis(2))
        assertEquals(8_000L, RadioPlaybackRetryPolicy.delayMillis(3))
        assertNull(RadioPlaybackRetryPolicy.delayMillis(0))
        assertNull(RadioPlaybackRetryPolicy.delayMillis(4))
        assertEquals(3, RadioPlaybackRetryPolicy.MAX_ATTEMPTS)
    }
}
