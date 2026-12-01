package de.entenmedia.entenmusic.youtube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class YouTubePlaybackLinkTest {
    @Test fun createsOfficialYouTubeMusicUrl() {
        assertEquals("https://music.youtube.com/watch?v=abcdefghijk", YouTubePlaybackLink.watchUri("abcdefghijk").toString())
    }

    @Test fun rejectsMalformedVideoIds() {
        assertThrows(IllegalArgumentException::class.java) { YouTubePlaybackLink.watchUri("not-a-valid-id") }
    }
}
