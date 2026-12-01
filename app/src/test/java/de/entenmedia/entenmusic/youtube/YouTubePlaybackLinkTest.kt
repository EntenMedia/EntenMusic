package de.entenmedia.entenmusic.youtube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class YouTubePlaybackLinkTest {
    @Test fun createsOfficialYouTubeMusicUrl() {
        assertEquals("https://music.youtube.com/watch?v=abcdefghijk", YouTubePlaybackLink.watchUrl("abcdefghijk"))
    }

    @Test fun createsOfficialWatchLaterShortcut() {
        assertEquals("https://www.youtube.com/playlist?list=WL", YouTubePlaybackLink.watchLaterUrl())
    }

    @Test fun rejectsMalformedVideoIds() {
        assertThrows(IllegalArgumentException::class.java) { YouTubePlaybackLink.watchUrl("not-a-valid-id") }
    }
}
