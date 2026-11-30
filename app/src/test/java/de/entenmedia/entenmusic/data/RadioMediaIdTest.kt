package de.entenmedia.entenmusic.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioMediaIdTest {
    @Test
    fun stationIdsUseDedicatedRadioNamespace() {
        assertEquals("radio:42", RadioMediaId.forStation(42L))
        assertTrue(RadioMediaId.isRadio(RadioMediaId.forStation(42L)))
    }

    @Test
    fun ordinaryMusicIdsAreNotClassifiedAsRadio() {
        assertFalse(RadioMediaId.isRadio("track:content://media/1"))
        assertFalse(RadioMediaId.isRadio("content://media/1"))
        assertFalse(RadioMediaId.isRadio(""))
    }
}
