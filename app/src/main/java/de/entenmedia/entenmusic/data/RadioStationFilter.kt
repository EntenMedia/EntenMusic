package de.entenmedia.entenmusic.data

/** Applies the radio catalogue's search, genre and favorites filters consistently. */
object RadioStationFilter {
    fun filter(
        stations: List<RadioStation>,
        query: String,
        genre: String,
        favoritesOnly: Boolean
    ): List<RadioStation> {
        val normalizedQuery = query.trim()
        return stations.filter { station ->
            val matchesQuery = normalizedQuery.isEmpty() ||
                station.name.contains(normalizedQuery, ignoreCase = true) ||
                station.genre.orEmpty().contains(normalizedQuery, ignoreCase = true) ||
                station.streamUrl.contains(normalizedQuery, ignoreCase = true)
            val matchesGenre = genre.equals("Alle", ignoreCase = true) ||
                (genre.equals("Sonstiges", ignoreCase = true) && station.genre.isNullOrBlank()) ||
                station.genre.equals(genre, ignoreCase = true)
            matchesQuery && matchesGenre && (!favoritesOnly || station.isFavorite)
        }
    }
}
