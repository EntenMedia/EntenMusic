package de.entenmedia.entenmusic.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioStreamUrlTest {
    @Test fun acceptsHttpAndHttpsStreams() {
        assertTrue(RadioStreamUrl.isSupported("http://radio.example/live"))
        assertTrue(RadioStreamUrl.isSupported("https://radio.example:8443/live?token=abc"))
        assertTrue(RadioStreamUrl.isSupported("HTTPS://RADIO.EXAMPLE/stream"))
    }

    @Test fun rejectsUnsupportedSchemesAndLocalFiles() {
        assertFalse(RadioStreamUrl.isSupported("ftp://radio.example/live"))
        assertFalse(RadioStreamUrl.isSupported("file:///storage/radio.mp3"))
        assertFalse(RadioStreamUrl.isSupported("content://radio/live"))
        assertFalse(RadioStreamUrl.isSupported("javascript:alert(1)"))
    }

    @Test fun rejectsMissingHostsCredentialsAndInvalidPorts() {
        assertFalse(RadioStreamUrl.isSupported("https:///live"))
        assertFalse(RadioStreamUrl.isSupported("https://user:password@radio.example/live"))
        assertFalse(RadioStreamUrl.isSupported("https://radio.example:70000/live"))
        assertFalse(RadioStreamUrl.isSupported("https://radio.example:abc/live"))
    }

    @Test fun rejectsBlankOrWhitespaceContainingAddresses() {
        assertFalse(RadioStreamUrl.isSupported(""))
        assertFalse(RadioStreamUrl.isSupported("   "))
        assertFalse(RadioStreamUrl.isSupported("https://radio.example/live stream"))
    }
}
