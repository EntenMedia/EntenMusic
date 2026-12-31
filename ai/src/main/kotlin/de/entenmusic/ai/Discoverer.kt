/*
 * EntenMusic
 * Copyright (C) 2026 EntenMusic contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package de.entenmusic.ai

/**
 * "Recommended for you": songs that fit what the user listens to lately. The seeds are the songs
 * played the most in the last [RECENT_DAYS] days, the candidates come from [source], and the
 * [Recommender] picks by the user's [SimilarityLevel]. Without any listens there is nothing to
 * start from and the result is empty with `basedOnHistory = false`, nothing is made up.
 */
class Discoverer(
    private val source: CandidateSource,
    private val recommender: Recommender = Recommender(),
) {

    /**
     * @param history every listen of the user, what they know already
     * @param nowMillis the time of now, listens older than [RECENT_DAYS] days are no seeds
     */
    suspend fun discover(
        history: List<Listen>,
        nowMillis: Long,
        level: SimilarityLevel,
        count: Int = DEFAULT_COUNT,
        rejectedIds: Set<String> = emptySet(),
        favoriteTracks: List<Track> = emptyList(),
        likedSongIds: Set<String> = emptySet(),
    ): Recommendation {
        val profile = TasteProfile.from(
            listens = history,
            nowMillis = nowMillis,
            favoriteTracks = favoriteTracks,
            likedSongIds = likedSongIds,
            excludedIds = rejectedIds,
        )
        val filteredHistory = history.filter { it.track.id !in rejectedIds }
        val filteredFavorites = favoriteTracks.filter { it.id !in rejectedIds }
        val favoriteKeys = filteredFavorites.mapTo(HashSet()) { it.key }
        val recent = filteredHistory.filter { it.atMillis >= nowMillis - RECENT_DAYS * DAY_MILLIS }

        fun rankedSeeds(sourceListens: List<Listen>, includeFavorites: Boolean): List<Track> {
            val weights = HashMap<String, Double>()
            val tracks = HashMap<String, Track>()
            if (includeFavorites) {
                for (fav in filteredFavorites) {
                    if (tracks.putIfAbsent(fav.key, fav) == null) {
                        weights[fav.key] = TasteProfile.FAVORITE_WEIGHT
                    }
                }
            }
            for (listen in sourceListens) {
                val base = TasteProfile.weightOf(listen, nowMillis, TasteProfile.DEFAULT_HALF_LIFE_DAYS)
                if (base <= 0.0) continue
                val liked = listen.track.id in likedSongIds || listen.track.key in favoriteKeys
                val weight = if (liked) base * TasteProfile.LIKED_PLAY_MULTIPLIER else base
                val key = listen.track.key
                weights[key] = (weights[key] ?: 0.0) + weight
                tracks.putIfAbsent(key, listen.track)
            }
            return weights.entries
                .sortedWith(compareByDescending<Map.Entry<String, Double>> { it.value }.thenBy { it.key })
                .map { tracks.getValue(it.key) }
        }

        val ordered = rankedSeeds(recent, includeFavorites = true)
            .ifEmpty { rankedSeeds(filteredHistory, includeFavorites = true) }
        val seeds = pickDiverseSeeds(ordered, SEEDS, MAX_SEEDS_PER_ARTIST)
        if (seeds.isEmpty()) return Recommendation(emptyList(), count, basedOnHistory = false)

        val candidates = ArrayList<Candidate>()
        var failed = 0
        for (tracks in source.similarToAll(seeds, PER_SEED)) {
            if (tracks == null) {
                failed++
                continue
            }
            tracks.forEachIndexed { index, track ->
                candidates += Candidate(track, 1.0 - index.toDouble() / tracks.size.coerceAtLeast(1))
            }
        }
        return recommender.recommend(
            profile = profile,
            level = level,
            candidates = candidates,
            count = count,
            // The seeds are what the user plays, not what is recommended
            exclude = seeds,
            rejectedIds = rejectedIds,
            seeds = seeds,
            failedSources = failed,
        )
    }

    companion object {
        const val DEFAULT_COUNT = 20
        const val RECENT_DAYS = 30
        private const val SEEDS = 5
        private const val MAX_SEEDS_PER_ARTIST = 2
        private const val PER_SEED = 25
        private const val DAY_MILLIS = 86_400_000L
    }
}
