package de.entenmedia.entenmusic.data

import org.junit.Assert.assertEquals
import org.junit.Test

class RadioStationFilterTest {
    private val stations = listOf(
        RadioStation(1, "Rock Radio", "https://radio.example/rock", "Rock", true),
        RadioStation(2, "Pop FM", "https://radio.example/pop", "Pop", false),
        RadioStation(3, "Local One", "https://local.example/live", null, true)
    )

    @Test fun searchesNameGenreAndStreamAddress() {
        assertEquals(1, RadioStationFilter.filter(stations, "rock", "Alle", false).single().id)
        assertEquals(2, RadioStationFilter.filter(stations, "radio.example/pop", "Alle", false).single().id)
    }

    @Test fun filtersByCustomGenreAndUncategorizedStations() {
        assertEquals(1, RadioStationFilter.filter(stations, "", "Rock", false).single().id)
        assertEquals(3, RadioStationFilter.filter(stations, "", "Sonstiges", false).single().id)
    }

    @Test fun favoritesOnlyCombinesWithOtherFilters() {
        assertEquals(listOf(1L), RadioStationFilter.filter(stations, "", "Rock", true).map { it.id })
        assertEquals(2, RadioStationFilter.filter(stations, "", "Alle", true).size)
    }

    @Test fun genreMatchingIsCaseInsensitiveAndTrimsSearch() {
        assertEquals(1, RadioStationFilter.filter(stations, "  ROCK  ", "rOcK", false).single().id)
    }
}


class RadioStationSorterTest {
    private val stations = listOf(
        RadioStation(1, "Zulu Rock", "https://radio.example/z", "Rock", true),
        RadioStation(2, "Alpha Pop", "https://radio.example/a", "Pop", false),
        RadioStation(3, "Beta Radio", "https://radio.example/b", "Rock", true)
    )
    private val recent = listOf(
        RadioRecentStation(stations[1], 500L),
        RadioRecentStation(stations[0], 900L)
    )

    @Test fun sortsAlphabeticallyWithoutChangingMembership() {
        assertEquals(listOf(2L, 3L, 1L), RadioStationSorter.sort(stations, RadioStationSortOrder.NAME, recent).map { it.id })
    }

    @Test fun putsFavoritesFirstAndKeepsNamesAlphabeticalWithinGroups() {
        assertEquals(listOf(3L, 1L, 2L), RadioStationSorter.sort(stations, RadioStationSortOrder.FAVORITES_FIRST, recent).map { it.id })
    }

    @Test fun sortsRecentlyHeardFirstAndPlacesUnheardStationsLast() {
        assertEquals(listOf(1L, 2L, 3L), RadioStationSorter.sort(stations, RadioStationSortOrder.RECENTLY_HEARD, recent).map { it.id })
    }
}


class RadioStationInputValidatorTest {
    @Test fun trimsAndLimitsEditableStationDetails() {
        val input = RadioStationInputValidator.normalize(
            "  Rock Radio  ", " https://radio.example/live ", "  Classic Rock  "
        )
        assertEquals("Rock Radio", input.name)
        assertEquals("https://radio.example/live", input.streamUrl)
        assertEquals("Classic Rock", input.genre)
    }

    @Test fun blankGenreBecomesNull() {
        val input = RadioStationInputValidator.normalize(
            "Radio", "https://radio.example/live", "   "
        )
        assertEquals(null, input.genre)
    }

    @Test fun rejectsBlankNameAndUnsupportedStreamUrl() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            RadioStationInputValidator.normalize(" ", "https://radio.example/live", "Rock")
        }
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            RadioStationInputValidator.normalize("Radio", "file:///tmp/radio", "Rock")
        }
    }
}


class RadioStationPagingTest {
    private val stations = (1L..45L).map { id ->
        RadioStation(id, "Station $id", "https://radio.example/$id", "Pop", false)
    }

    @Test fun initiallyShowsOnlyFirstTwentyStations() {
        assertEquals(20, RadioStationPaging.visible(stations, RadioStationPaging.DEFAULT_PAGE_SIZE).size)
    }

    @Test fun revealsNextBatchWithoutExceedingTotal() {
        val next = RadioStationPaging.nextLimit(20, stations.size)
        assertEquals(40, next)
        assertEquals(20, RadioStationPaging.visible(stations, next).drop(20).size)
        val finalLimit = RadioStationPaging.nextLimit(40, stations.size)
        assertEquals(45, finalLimit)
        assertEquals(5, RadioStationPaging.visible(stations, finalLimit).drop(40).size)
    }

    @Test fun handlesNegativeAndEmptyLimitsSafely() {
        assertEquals(emptyList<RadioStation>(), RadioStationPaging.visible(stations, -1))
        assertEquals(0, RadioStationPaging.nextLimit(-5, 0))
    }
}


class RadioStationImportSummaryTest {
    @Test fun formatsAddedUpdatedAndSkippedCounts() {
        assertEquals(
            "3 neu, 2 aktualisiert, 1 übersprungen",
            RadioStationImportSummary.format(RadioStationImportReport(3, 2, 1))
        )
    }

    @Test fun reportsZeroCountsClearly() {
        assertEquals(
            "0 neu, 0 aktualisiert, 0 übersprungen",
            RadioStationImportSummary.format(RadioStationImportReport(0, 0, 0))
        )
    }
}


class RadioStationListNamePolicyTest {
    @Test fun trimsAndLimitsListNames() {
        assertEquals("Meine Radios", RadioStationListNamePolicy.normalize("  Meine Radios  "))
        assertEquals(60, RadioStationListNamePolicy.normalize("x".repeat(80)).length)
    }

    @Test fun rejectsBlankListNames() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            RadioStationListNamePolicy.normalize("   ")
        }
    }
}
