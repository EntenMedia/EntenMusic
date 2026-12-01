package de.entenmedia.entenmusic.data

import org.junit.Assert.assertEquals
import org.junit.Test

class RadioStationGenreCatalogTest {
    private val stations = listOf(
        RadioStation(1, "Rock One", "https://radio.example/rock", "Rock", false),
        RadioStation(2, "Rock Two", "https://radio.example/rock2", " rock ", false),
        RadioStation(3, "Pop FM", "https://radio.example/pop", "Pop", false),
        RadioStation(4, "Local", "https://radio.example/local", null, false),
        RadioStation(5, "Other", "https://radio.example/other", "Sonstiges", false)
    )

    @Test fun listsGenresOnceIgnoringCaseAndAddsUnclassifiedFolder() {
        assertEquals(listOf("Pop", "Rock", "Sonstiges"), RadioStationGenreCatalog.genres(stations))
    }

    @Test fun filtersGenreAndUnclassifiedStations() {
        assertEquals(listOf(1L, 2L), RadioStationGenreCatalog.filter(stations, "ROCK").map { it.id })
        assertEquals(listOf(4L, 5L), RadioStationGenreCatalog.filter(stations, "Sonstiges").map { it.id })
    }
}
