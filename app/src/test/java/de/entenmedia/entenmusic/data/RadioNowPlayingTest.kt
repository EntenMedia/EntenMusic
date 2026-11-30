package de.entenmedia.entenmusic.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RadioNowPlayingTest {
    @Test fun formatsTitleAndArtist() {
        assertEquals("Songtitel · Interpret", RadioNowPlaying.format(" Songtitel ", " Interpret ", "Radio Eins"))
    }

    @Test fun displaysTitleWhenArtistIsUnavailable() {
        assertEquals("Songtitel", RadioNowPlaying.format("Songtitel", null, "Radio Eins"))
    }

    @Test fun ignoresStationNameWhenNoArtistIsTransmitted() {
        assertNull(RadioNowPlaying.format("Radio Eins", null, "Radio Eins"))
    }

    @Test fun ignoresBlankMetadata() {
        assertNull(RadioNowPlaying.format("  ", "Interpret", "Radio Eins"))
        assertNull(RadioNowPlaying.format(null, null, "Radio Eins"))
    }

    @Test fun doesNotIgnoreStationNameWhenArtistIsPresent() {
        assertEquals("Radio Eins · Studio", RadioNowPlaying.format("Radio Eins", "Studio", "Radio Eins"))
    }
}
