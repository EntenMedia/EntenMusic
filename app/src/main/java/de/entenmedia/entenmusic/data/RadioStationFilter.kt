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


enum class RadioStationSortOrder(val label: String) {
    NAME("Name"),
    FAVORITES_FIRST("Favoriten zuerst"),
    RECENTLY_HEARD("Zuletzt gehört")
}

/** Sorts an already filtered station list without changing the underlying catalogue order. */
object RadioStationSorter {
    fun sort(
        stations: List<RadioStation>,
        order: RadioStationSortOrder,
        recentStations: List<RadioRecentStation>
    ): List<RadioStation> {
        val recentTimes = recentStations.associate { it.station.id to it.lastHeardAt }
        val nameComparator = compareBy<RadioStation> { it.name.trim().lowercase() }.thenBy { it.id }
        return when (order) {
            RadioStationSortOrder.NAME -> stations.sortedWith(nameComparator)
            RadioStationSortOrder.FAVORITES_FIRST -> stations.sortedWith(
                compareByDescending<RadioStation> { it.isFavorite }.then(nameComparator)
            )
            RadioStationSortOrder.RECENTLY_HEARD -> stations.sortedWith(
                compareByDescending<RadioStation> { recentTimes[it.id] ?: Long.MIN_VALUE }
                    .then(nameComparator)
            )
        }
    }
}


/** Keeps large radio catalogues responsive by revealing stations in predictable batches. */
object RadioStationPaging {
    const val DEFAULT_PAGE_SIZE = 20

    fun visible(stations: List<RadioStation>, limit: Int): List<RadioStation> =
        stations.take(limit.coerceAtLeast(0))

    fun nextLimit(currentLimit: Int, total: Int, pageSize: Int = DEFAULT_PAGE_SIZE): Int =
        minOf(total.coerceAtLeast(0), currentLimit.coerceAtLeast(0) + pageSize.coerceAtLeast(1))
}


/** Builds stable Android Auto genre folders, including a folder for unclassified stations. */
object RadioStationGenreCatalog {
    fun genres(stations: List<RadioStation>): List<String> {
        val named = stations.mapNotNull { it.genre?.trim()?.takeIf(String::isNotEmpty) }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }
            .toMutableList()
        if (stations.any { it.genre.isNullOrBlank() } &&
            named.none { it.equals("Sonstiges", ignoreCase = true) }
        ) {
            named += "Sonstiges"
        }
        return named
    }

    fun filter(stations: List<RadioStation>, genre: String): List<RadioStation> =
        if (genre.equals("Sonstiges", ignoreCase = true)) {
            stations.filter { it.genre.isNullOrBlank() || it.genre.trim().equals("Sonstiges", ignoreCase = true) }
        } else {
            stations.filter { it.genre?.trim().equals(genre.trim(), ignoreCase = true) }
        }
}
