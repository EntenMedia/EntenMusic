package de.entenmedia.entenmusic.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioStreamUrlTest {
    @Test
    fun acceptsHttpAndHttpsStreams() {
        assertTrue(RadioStreamUrl.isSupported("https://radio.example.org/live.mp3"))
        assertTrue(RadioStreamUrl.isSupported("http://stream.example.org:8000/radio"))
        assertTrue(RadioStreamUrl.isSupported("https://radio.example.org/listen?format=aac"))
    }

    @Test
    fun rejectsUnsupportedOrMalformedAddresses() {
        assertFalse(RadioStreamUrl.isSupported(""))
        assertFalse(RadioStreamUrl.isSupported("   "))
        assertFalse(RadioStreamUrl.isSupported("ftp://radio.example.org/live"))
        assertFalse(RadioStreamUrl.isSupported("file:///music/song.mp3"))
        assertFalse(RadioStreamUrl.isSupported("https:///missing-host"))
        assertFalse(RadioStreamUrl.isSupported("https://user:password@radio.example.org/live"))
        assertFalse(RadioStreamUrl.isSupported("https://radio.example.org:70000/live"))
        assertFalse(RadioStreamUrl.isSupported("not a url"))
    }
}
