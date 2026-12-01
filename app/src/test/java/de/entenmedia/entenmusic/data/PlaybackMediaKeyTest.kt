package de.entenmedia.entenmusic.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackMediaKeyTest {
    @Test
    fun metadataKeyIgnoresCaseAndRepeatedWhitespace() {
        val first = TrackPlaybackMetadata("Song  Title", "The Artist", "The Album", 240_000L)
        val second = TrackPlaybackMetadata(" song title ", "the artist", "the album", 241_000L)

        assertEquals(PlaybackMediaKey.fromMetadata(first), PlaybackMediaKey.fromMetadata(second))
    }

    @Test
    fun differentArtistsProduceDifferentKeys() {
        val first = TrackPlaybackMetadata("Song", "Artist One", null, 200_000L)
        val second = TrackPlaybackMetadata("Song", "Artist Two", null, 200_000L)

        assertNotEquals(PlaybackMediaKey.fromMetadata(first), PlaybackMediaKey.fromMetadata(second))
    }

    @Test
    fun missingArtistIsNotPortableAcrossDevices() {
        assertNull(PlaybackMediaKey.fromMetadata(TrackPlaybackMetadata("Song", null, null, null)))
    }

    @Test
    fun localFallbackIsDeterministicAndClearlySeparate() {
        val first = PlaybackMediaKey.localOnly("content://device/file/1")
        val second = PlaybackMediaKey.localOnly("content://device/file/1")

        assertEquals(first, second)
        assertEquals(true, first.startsWith("local:"))
    }
}
