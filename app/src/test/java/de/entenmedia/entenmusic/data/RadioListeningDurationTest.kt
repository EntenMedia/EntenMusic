package de.entenmedia.entenmusic.data

import org.junit.Assert.assertEquals
import org.junit.Test

class RadioListeningDurationTest {
    @Test
    fun activeSessionDurationIsMeasuredFromItsStart() {
        assertEquals(45_000L, RadioSessionDuration.inPeriod(
            startedAt = 10_000L, endedAt = null, periodStart = 0L, periodEnd = 100_000L, now = 55_000L
        ))
    }

    @Test
    fun sessionIsClippedToSelectedPeriodStart() {
        assertEquals(20_000L, RadioSessionDuration.inPeriod(
            startedAt = 10_000L, endedAt = 50_000L, periodStart = 30_000L, periodEnd = 80_000L, now = 90_000L
        ))
    }

    @Test
    fun activeSessionIsClippedToPeriodEnd() {
        assertEquals(30_000L, RadioSessionDuration.inPeriod(
            startedAt = 10_000L, endedAt = null, periodStart = 0L, periodEnd = 40_000L, now = 90_000L
        ))
    }

    @Test
    fun futureOrOutsideSessionHasNoDuration() {
        assertEquals(0L, RadioSessionDuration.inPeriod(
            startedAt = 60_000L, endedAt = null, periodStart = 0L, periodEnd = 50_000L, now = 90_000L
        ))
    }
}


class RadioSessionTrackingPolicyTest {
    @Test
    fun fallbackChecksAreThrottledToThirtySeconds() {
        assertEquals(30_000L, RadioSessionTrackingPolicy.FALLBACK_CHECK_INTERVAL_MS)
    }

    @Test
    fun statisticsRefreshIntervalIsThirtySeconds() {
        assertEquals(30_000L, RadioSessionTrackingPolicy.STATS_REFRESH_INTERVAL_MS)
    }
}
