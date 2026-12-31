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

import kotlin.math.pow

/**
 * What one user listens to, worked out from their own listens and nothing else. Nothing of other
 * users goes in, and radio is no listen: the app leaves it out before it gets here.
 *
 * A listen counts by gentle steps without punishing single skips: under [MIN_PLAY_SECONDS] seconds
 * does not count (accidental zap), between that and a full listen counts [PARTIAL_WEIGHT], and at
 * least [FULL_PLAY_SECONDS] seconds or [FULL_PLAY_SHARE] of the song counts in full. Older listens
 * lose half their weight every [DEFAULT_HALF_LIFE_DAYS] days. Favorited songs (hearts) and liked
 * songs (thumbs up) boost their artists; excluded songs (disliked or rejected) never add weight.
 */
class TasteProfile private constructor(
    private val artistWeights: Map<String, Double>,
    private val heardKeys: Set<String>,
    private val favoriteKeys: Set<String>,
    private val excludedSongIds: Set<String>,
    val listenCount: Int,
) {

    private val maxWeight = artistWeights.values.maxOrNull() ?: 0.0

    /** Whether there is anything to go by. */
    val isEmpty: Boolean
        get() = artistWeights.isEmpty()

    /** 0 for an artist never listened to, 1 for the one listened to the most. */
    fun affinity(track: Track): Double {
        if (maxWeight <= 0.0) return 0.0
        val best = track.artistKeys.maxOfOrNull { artistWeights[it] ?: 0.0 } ?: 0.0
        return best / maxWeight
    }

    fun knowsArtist(track: Track): Boolean = track.artistKeys.any { it in artistWeights }

    fun knowsTrack(track: Track): Boolean = track.key in heardKeys

    fun isFavorite(track: Track): Boolean = track.key in favoriteKeys

    fun isExcluded(track: Track): Boolean = track.id in excludedSongIds

    /** Normalised names of the artists listened to the most, the most first. */
    fun topArtists(limit: Int): List<String> =
        artistWeights.entries
            .sortedWith(compareByDescending<Map.Entry<String, Double>> { it.value }.thenBy { it.key })
            .take(limit)
            .map { it.key }

    companion object {

        const val DEFAULT_HALF_LIFE_DAYS = 30.0

        /** Minimum seconds played to count as a listen (filters accidental zapping). */
        const val MIN_PLAY_SECONDS = 20

        /** Seconds played to count as a full listen regardless of total song length. */
        const val FULL_PLAY_SECONDS = 60

        /** Share of a song played to count as a full listen (for short tracks). */
        const val FULL_PLAY_SHARE = 0.5

        /** Base weight for a listen between [MIN_PLAY_SECONDS] and a full listen. */
        const val PARTIAL_WEIGHT = 0.6

        /** Base artist weight added once per unique favorited song (heart). */
        const val FAVORITE_WEIGHT = 2.5

        /** Multiplier applied to listens of favorited or liked (thumbs-up) songs. */
        const val LIKED_PLAY_MULTIPLIER = 1.5

        private const val FALLBACK_LENGTH_SECONDS = 180
        private const val DAY_MILLIS = 86_400_000.0

        /** How much the listen counts, 0 for a short zap under [MIN_PLAY_SECONDS]. */
        internal fun weightOf(listen: Listen, nowMillis: Long, halfLifeDays: Double): Double {
            if (listen.playedSeconds < MIN_PLAY_SECONDS) return 0.0
            val length = listen.track.durationSeconds?.takeIf { it > 0 } ?: FALLBACK_LENGTH_SECONDS
            val isFull = listen.playedSeconds >= FULL_PLAY_SECONDS ||
                listen.playedSeconds.toDouble() / length >= FULL_PLAY_SHARE
            val base = if (isFull) 1.0 else PARTIAL_WEIGHT

            val ageDays = (nowMillis - listen.atMillis).coerceAtLeast(0L) / DAY_MILLIS
            return base * 0.5.pow(ageDays / halfLifeDays)
        }

        fun from(
            listens: List<Listen>,
            nowMillis: Long,
            halfLifeDays: Double = DEFAULT_HALF_LIFE_DAYS,
            favoriteTracks: List<Track> = emptyList(),
            likedSongIds: Set<String> = emptySet(),
            excludedIds: Set<String> = emptySet(),
        ): TasteProfile {
            require(halfLifeDays > 0.0) { "The half life must be positive" }

            val artists = HashMap<String, Double>()
            val keys = HashSet<String>()
            val favoriteKeys = HashSet<String>()
            var counted = 0

            for (favorite in favoriteTracks) {
                if (favorite.id in excludedIds) continue
                if (!favoriteKeys.add(favorite.key)) continue
                for (artist in favorite.artistKeys.distinct()) {
                    artists[artist] = (artists[artist] ?: 0.0) + FAVORITE_WEIGHT
                }
            }

            for (listen in listens) {
                val baseWeight = weightOf(listen, nowMillis, halfLifeDays)
                if (baseWeight <= 0.0) continue

                counted++
                keys += listen.track.key
                if (listen.track.id in excludedIds) continue

                val liked = listen.track.id in likedSongIds || listen.track.key in favoriteKeys
                val weight = if (liked) baseWeight * LIKED_PLAY_MULTIPLIER else baseWeight
                for (artist in listen.track.artistKeys.distinct()) {
                    artists[artist] = (artists[artist] ?: 0.0) + weight
                }
            }
            return TasteProfile(artists, keys, favoriteKeys, excludedIds, counted)
        }
    }
}
