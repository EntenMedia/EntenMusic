package de.entenmedia.entenmusic.data

import org.junit.Assert.assertEquals
import org.junit.Test

class RadioRecentStationTimeTest {
    @Test
    fun labelsRecentListeningWithinAMinute() {
        assertEquals("Gerade eben", RadioRecentStationTime.label(59_000L, 100_000L))
    }

    @Test
    fun labelsMinutesAndHours() {
        assertEquals("Vor 5 Min.", RadioRecentStationTime.label(700_000L, 1_000_000L))
        assertEquals("Vor 2 Std.", RadioRecentStationTime.label(1_000_000L, 8_200_000L))
    }

    @Test
    fun labelsDaysAndClampsFutureTimestamps() {
        assertEquals("Vor 3 Tagen", RadioRecentStationTime.label(0L, 259_200_000L))
        assertEquals("Gerade eben", RadioRecentStationTime.label(200L, 100L))
    }
}
