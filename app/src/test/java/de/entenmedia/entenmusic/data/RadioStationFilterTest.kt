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
