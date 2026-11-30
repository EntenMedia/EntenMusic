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


class RadioM3uExporterTest {
    private val stations = listOf(
        RadioStation(1, "Rock, Eins", "https://radio.example/rock", "Rock", true),
        RadioStation(2, "Pop Radio", "https://radio.example/pop", "Pop", false),
        RadioStation(3, "Favorit Zwei", "https://radio.example/fav", null, true)
    )

    @Test fun exportsExtendedM3uWithGenresAndUrls() {
        val content = RadioM3uExporter.export(stations)
        assertEquals(true, content.startsWith("#EXTM3U\n#PLAYLIST:EntenMusic Radio-Sender\n"))
        assertEquals(true, content.contains("#EXTINF:-1 group-title=\"Rock\",Rock"))
        assertEquals(true, content.contains("https://radio.example/rock"))
        assertEquals(true, content.contains("https://radio.example/pop"))
    }

    @Test fun exportsOnlyFavoritesWhenRequested() {
        val content = RadioM3uExporter.export(stations, favoritesOnly = true)
        assertEquals(true, content.contains("EntenMusic Radio-Favoriten"))
        assertEquals(true, content.contains("https://radio.example/rock"))
        assertEquals(true, content.contains("https://radio.example/fav"))
        assertEquals(false, content.contains("https://radio.example/pop"))
    }

    @Test fun rejectsEmptyExportSelection() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            RadioM3uExporter.export(emptyList(), favoritesOnly = true)
        }
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            RadioM3uExporter.export(emptyList())
        }
    }
}


class RadioM3uFileRestoreTest {
    @Test fun parsesExportedAbsoluteStreamUrlsWithoutRemoteSource() {
        val content = """#EXTM3U
#PLAYLIST:Backup
#EXTINF:-1 group-title="Rock",Rock Radio
https://radio.example/rock
"""
        val parsed = RadioM3uParser.parse(content, "https://backup.invalid/local.m3u", "Lokales Backup", allowRelativeUrls = false)
        assertEquals("Backup", parsed.name)
        assertEquals("https://radio.example/rock", parsed.stations.single().streamUrl)
    }

    @Test fun ignoresRelativeEntriesInLocalBackup() {
        val content = "#EXTM3U\n#EXTINF:-1,Relativ\nstreams/relative.mp3\n#EXTINF:-1,Absolut\nhttps://radio.example/live"
        val parsed = RadioM3uParser.parse(content, "https://backup.invalid/local.m3u", allowRelativeUrls = false)
        assertEquals(1, parsed.stations.size)
        assertEquals("https://radio.example/live", parsed.stations.single().streamUrl)
    }

    @Test fun readsBoundedUtf8BackupFile() {
        val bytes = "#EXTM3U\nhttps://radio.example/live".toByteArray(Charsets.UTF_8)
        assertEquals(String(bytes, Charsets.UTF_8), RadioM3uFileReader.read(bytes.inputStream()))
    }

    @Test fun rejectsBackupFileLargerThanFiveMegabytes() {
        val oversized = ByteArray(RadioM3uParser.MAX_PLAYLIST_BYTES + 1)
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            RadioM3uFileReader.read(oversized.inputStream())
        }
    }
}
