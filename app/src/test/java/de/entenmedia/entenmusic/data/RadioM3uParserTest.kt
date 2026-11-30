package de.entenmedia.entenmusic.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RadioM3uParserTest {
    @Test fun parsesExtendedEntriesAndGenres() {
        val parsed = RadioM3uParser.parse(
            """#EXTM3U
#PLAYLIST:Meine Sender
#EXTINF:-1 tvg-name="Radio Eins" group-title="Rock",Radio Eins
https://example.org/live.mp3
#EXTINF:-1,Pop Radio
https://example.org/pop
""",
            "https://example.org/list.m3u"
        )
        assertEquals("Meine Sender", parsed.name)
        assertEquals(2, parsed.stations.size)
        assertEquals("Radio Eins", parsed.stations[0].name)
        assertEquals("Rock", parsed.stations[0].genre)
    }

    @Test fun resolvesRelativeStreamUrls() {
        val parsed = RadioM3uParser.parse(
            "#EXTM3U\n#EXTINF:-1,Local\nstreams/local.mp3",
            "https://example.org/radio/list.m3u"
        )
        assertEquals("https://example.org/radio/streams/local.mp3", parsed.stations.single().streamUrl)
    }

    @Test fun rejectsHlsVideoPlaylists() {
        assertThrows(IllegalArgumentException::class.java) {
            RadioM3uParser.parse("#EXTM3U\n#EXT-X-TARGETDURATION:10\nhttps://example.org/seg.ts", "https://example.org/list.m3u")
        }
    }

    @Test fun formatsRefreshErrorsWithoutExposingPlaylistUrls() {
        val message = RadioM3uErrorMessage.format(
            IllegalStateException("Serverfehler bei https://radio.example/private/list.m3u")
        )
        assertEquals("Serverfehler bei Playlist-Adresse", message)
    }

    @Test fun suppliesFallbackForEmptyRefreshErrors() {
        assertEquals("Unbekannter Fehler", RadioM3uErrorMessage.format(IllegalStateException()))
    }

    @Test fun rejectsPlaylistWithoutValidStations() {
        assertThrows(IllegalArgumentException::class.java) {
            RadioM3uParser.parse("#EXTM3U\n#EXTINF:-1,Invalid\nfile:///etc/passwd", "https://example.org/list.m3u")
        }
    }
}
