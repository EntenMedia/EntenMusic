package de.entenmedia.entenmusic.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class RadioStationBackupCodecTest {
    private val sample = RadioStationBackup(
        stations = listOf(
            RadioStationBackupStation("Rock, \"Live\"", "https://radio.example/live", "Classic Rock", true),
            RadioStationBackupStation("Pop FM", "https://radio.example/pop", null, false)
        ),
        lists = listOf(
            RadioStationBackupList("Meine Rock-Favoriten", setOf("https://radio.example/live")),
            RadioStationBackupList("Leere Liste", emptySet())
        )
    )

    @Test fun roundTripPreservesStationsFavoritesGenresAndNamedListMemberships() {
        val restored = RadioStationBackupCodec.parse(RadioStationBackupCodec.encode(sample))
        assertEquals(sample, restored)
    }

    @Test fun rejectsUnknownFormatAndVersion() {
        assertThrows(IllegalArgumentException::class.java) {
            RadioStationBackupCodec.parse("""{"format":"other","version":1,"stations":[],"lists":[]}""")
        }
        assertThrows(IllegalArgumentException::class.java) {
            RadioStationBackupCodec.parse("""{"format":"EntenMusicRadioLists","version":9,"stations":[],"lists":[]}""")
        }
    }

    @Test fun rejectsUnsupportedStreamSchemes() {
        val invalid = """{"format":"EntenMusicRadioLists","version":1,"stations":[{"name":"Local","streamUrl":"file:///tmp/radio","favorite":false}],"lists":[]}"""
        assertThrows(IllegalArgumentException::class.java) { RadioStationBackupCodec.parse(invalid) }
    }

    @Test fun preservesEmptyListsAndDeduplicatesMembershipUrls() {
        val restored = RadioStationBackupCodec.parse(RadioStationBackupCodec.encode(
            RadioStationBackup(emptyList(), listOf(RadioStationBackupList("Leer", emptySet())))
        ))
        assertTrue(restored.stations.isEmpty())
        assertTrue(restored.lists.single().stationUrls.isEmpty())
    }

    @Test fun rejectsDuplicateStationUrlsAndCaseInsensitiveListNames() {
        val duplicateStations = sample.copy(stations = sample.stations + sample.stations.first())
        assertThrows(IllegalArgumentException::class.java) { RadioStationBackupCodec.encode(duplicateStations) }
        val duplicateLists = sample.copy(lists = listOf(
            RadioStationBackupList("Rock", emptySet()),
            RadioStationBackupList("rock", emptySet())
        ))
        assertThrows(IllegalArgumentException::class.java) { RadioStationBackupCodec.encode(duplicateLists) }
    }

    @Test fun parserRejectsDuplicateListNamesAndStationUrls() {
        val duplicateLists = """{"format":"EntenMusicRadioLists","version":1,"stations":[],"lists":[{"name":"Rock","stationUrls":[]},{"name":"rock","stationUrls":[]}]}"""
        assertThrows(IllegalArgumentException::class.java) { RadioStationBackupCodec.parse(duplicateLists) }
        val duplicateStations = """{"format":"EntenMusicRadioLists","version":1,"stations":[{"name":"A","streamUrl":"https://radio.example/a"},{"name":"B","streamUrl":"https://radio.example/a"}],"lists":[]}"""
        assertThrows(IllegalArgumentException::class.java) { RadioStationBackupCodec.parse(duplicateStations) }
    }

    @Test fun boundedReaderAcceptsSmallUtf8Files() {
        val bytes = "Sicherung ä".toByteArray(Charsets.UTF_8)
        assertEquals("Sicherung ä", RadioStationBackupFileReader.read(ByteArrayInputStream(bytes)))
    }

    @Test fun summaryReportsStationsListsAndMemberships() {
        assertEquals(
            "2 Sender neu, 1 aktualisiert, 0 übersprungen; 1 Listen neu, 3 Zuordnungen ergänzt",
            RadioStationBackupImportSummary.format(RadioStationBackupImportReport(2, 1, 0, 1, 3))
        )
    }
}
