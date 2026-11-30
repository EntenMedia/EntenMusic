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

    @Test fun singleListBackupContainsOnlySelectedListAndItsStations() {
        val source = RadioStationBackup(
            stations = listOf(
                RadioStationBackupStation("Rock", "https://radio.example/rock", "Rock", true),
                RadioStationBackupStation("Pop", "https://radio.example/pop", "Pop", false),
                RadioStationBackupStation("Jazz", "https://radio.example/jazz", "Jazz", false)
            ),
            lists = listOf(
                RadioStationBackupList("Rock Mix", setOf("https://radio.example/rock", "https://radio.example/pop")),
                RadioStationBackupList("Jazz Mix", setOf("https://radio.example/jazz"))
            )
        )
        val selected = RadioStationBackupSelection.singleList(source, "rock mix")
        assertEquals(listOf("Rock", "Pop"), selected.stations.map { it.name })
        assertEquals(listOf("Rock Mix"), selected.lists.map { it.name })
        assertEquals(setOf("https://radio.example/rock", "https://radio.example/pop"), selected.lists.single().stationUrls)
        assertEquals(selected, RadioStationBackupCodec.parse(RadioStationBackupCodec.encode(selected)))
    }

    @Test fun singleListBackupSupportsAnEmptyList() {
        val source = RadioStationBackup(sample.stations, listOf(RadioStationBackupList("Leer", emptySet())))
        val selected = RadioStationBackupSelection.singleList(source, "Leer")
        assertTrue(selected.stations.isEmpty())
        assertTrue(selected.lists.single().stationUrls.isEmpty())
    }

    @Test fun restorePreviewCountsAddsUpdatesAndListMembershipMerges() {
        val backup = RadioStationBackup(
            stations = listOf(
                RadioStationBackupStation("A", "https://radio.example/a", null, true),
                RadioStationBackupStation("B", "https://radio.example/b", "Rock", false),
                RadioStationBackupStation("C", "https://radio.example/c", "Pop", false)
            ),
            lists = listOf(
                RadioStationBackupList(
                    "Rock",
                    setOf("https://radio.example/a", "https://radio.example/b", "https://radio.example/c")
                ),
                RadioStationBackupList("Pop", setOf("https://radio.example/c")),
                RadioStationBackupList("Unvollständig", setOf("https://radio.example/missing"))
            )
        )
        val preview = RadioStationBackupPreviewPlanner.create(
            backup,
            existingStationIdsByUrl = mapOf(
                "https://radio.example/a" to 10L,
                "https://radio.example/b" to 20L
            ),
            existingLists = listOf(RadioStationList(5L, "rock", setOf(10L)))
        )

        assertEquals(1, preview.stationsToAdd)
        assertEquals(2, preview.stationsToUpdate)
        assertEquals(2, preview.listsToAdd)
        assertEquals(1, preview.listsAlreadyPresent)
        assertEquals(3, preview.membershipsToAdd)
        assertEquals(1, preview.membershipsAlreadyPresent)
        assertEquals(1, preview.membershipsWithoutStation)
    }

    @Test fun restorePreviewSummaryExplainsMergeCounts() {
        val preview = RadioStationBackupPreview(2, 3, 1, 4, 5, 6, 7)
        assertEquals(
            "2 Sender neu, 3 Sender aktualisieren; 1 Listen neu, 4 Listen ergänzen; " +
                "5 Zuordnungen ergänzen, 6 bereits vorhanden, 7 ohne passenden Sender; " +
                "Favoriten: 0 aktivieren, 0 deaktivieren",
            RadioStationBackupPreviewSummary.format(preview)
        )
    }


    @Test fun restorePreviewCountsFavoriteChangesForExistingStations() {
        val backup = RadioStationBackup(
            stations = listOf(
                RadioStationBackupStation("A", "https://radio.example/a", null, true),
                RadioStationBackupStation("B", "https://radio.example/b", null, false),
                RadioStationBackupStation("C", "https://radio.example/c", null, true)
            ),
            lists = listOf(RadioStationBackupList("Mix", emptySet()))
        )
        val preview = RadioStationBackupPreviewPlanner.create(
            backup = backup,
            existingStationIdsByUrl = mapOf(
                "https://radio.example/a" to 1L,
                "https://radio.example/b" to 2L
            ),
            existingLists = emptyList(),
            existingFavoritesByUrl = mapOf(
                "https://radio.example/a" to false,
                "https://radio.example/b" to true
            )
        )
        assertEquals(1, preview.favoritesToEnable)
        assertEquals(1, preview.favoritesToDisable)
        assertEquals(1, preview.stationsToAdd)
    }

    @Test fun singleListRestoreCanTargetAnotherExistingListAndPreviewChanges() {
        val backup = RadioStationBackup(
            stations = listOf(
                RadioStationBackupStation("Rock", "https://radio.example/rock", "Rock", true),
                RadioStationBackupStation("Pop", "https://radio.example/pop", "Pop", false)
            ),
            lists = listOf(RadioStationBackupList("Alte Liste", setOf("https://radio.example/rock")))
        )
        val existing = listOf(RadioStationList(1L, "Ziel Liste", setOf(10L)))
        val ids = mapOf("https://radio.example/rock" to 10L, "https://radio.example/pop" to 20L)
        val originalPreview = RadioStationBackupPreviewPlanner.create(backup, ids, existing, "Alte Liste")
        val targetPreview = RadioStationBackupPreviewPlanner.create(backup, ids, existing, "Ziel Liste")
        assertEquals(1, originalPreview.listsToAdd)
        assertEquals(0, targetPreview.listsToAdd)
        assertEquals(1, targetPreview.listsAlreadyPresent)
        val retargeted = RadioStationBackupRetargeting.singleList(backup, "Ziel Liste")
        assertEquals("Ziel Liste", retargeted.lists.single().name)
        assertEquals(backup.lists.single().stationUrls, retargeted.lists.single().stationUrls)
    }

    @Test fun singleListRetargetRejectsMultipleListsAndBlankNames() {
        assertThrows(IllegalArgumentException::class.java) {
            RadioStationBackupRetargeting.singleList(sample, "Ziel")
        }
        val one = RadioStationBackup(emptyList(), listOf(RadioStationBackupList("Quelle", emptySet())))
        assertThrows(IllegalArgumentException::class.java) {
            RadioStationBackupRetargeting.singleList(one, "   ")
        }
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
