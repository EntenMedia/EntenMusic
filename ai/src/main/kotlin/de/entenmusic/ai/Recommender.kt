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

import kotlin.math.roundToInt

/**
 * What a recommendation came to.
 *
 * @property requested how many were asked for
 * @property basedOnHistory `false` when the user has no listens yet, the picks are then the
 * sources' own order
 * @property failedSources calls to a source that failed, the result is without them
 */
data class Recommendation(
    val tracks: List<Track>,
    val requested: Int,
    val basedOnHistory: Boolean,
    val failedSources: Int = 0,
) {

    /** How many fewer than asked for. The app says so, nothing is added to fill up. */
    val shortfall: Int
        get() = (requested - tracks.size).coerceAtLeast(0)
}

/**
 * Picks from candidates, by rules only and the same way every time for the same input.
 */
class Recommender {

    private data class Scored(val track: Track, val score: Double)

    private val byScore = compareByDescending<Scored> { it.score }.thenBy { it.track.id }

    /**
     * @param exclude songs not to pick, by id and by [Track.key] (a song already in the playlist)
     * @param rejectedIds ids the user turned down
     * @param seeds the songs the candidates were asked for, which [SimilarityLevel.sameArtistOnly]
     * stays with. The top artists of [profile] when empty
     * @param allowHeard see [SimilarityLevel.allowHeard]
     */
    fun recommend(
        profile: TasteProfile,
        level: SimilarityLevel,
        candidates: List<Candidate>,
        count: Int,
        exclude: Collection<Track> = emptyList(),
        rejectedIds: Set<String> = emptySet(),
        seeds: List<Track> = emptyList(),
        allowHeard: Boolean = level.allowHeard,
        failedSources: Int = 0,
        maxPerArtist: Int = level.maxPerArtist,
    ): Recommendation {
        require(count > 0) { "Ask for at least one song" }

        val excludedIds = exclude.mapTo(HashSet()) { it.id } + rejectedIds
        val excludedKeys = exclude.mapTo(HashSet()) { it.key }
        val seedArtists: Set<String> =
            if (seeds.isNotEmpty()) seeds.flatMapTo(HashSet()) { it.artistKeys }
            else profile.topArtists(3).toSet()

        // The best relevance of a song that several sources offered, once per song
        val best = LinkedHashMap<String, Candidate>()
        for (candidate in candidates) {
            val key = candidate.track.key
            val known = best[key]
            if (known == null || candidate.relevance > known.relevance) best[key] = candidate
        }

        val pool = best.values.filter { c ->
            c.track.id !in excludedIds &&
                    c.track.key !in excludedKeys &&
                    (allowHeard || !profile.knowsTrack(c.track)) &&
                    (!level.sameArtistOnly || c.track.artistKeys.any { it in seedArtists })
        }.map { Scored(it.track, 0.6 * it.relevance + 0.4 * profile.affinity(it.track)) }

        val familiar = pool.filter { profile.knowsArtist(it.track) }.sortedWith(byScore)
        val novel = pool.filter { !profile.knowsArtist(it.track) }.sortedWith(byScore)

        val chosen = ArrayList<Scored>()
        val chosenIds = HashSet<String>()
        val perArtist = HashMap<String, Int>()

        fun take(from: List<Scored>, upTo: Int) {
            var taken = 0
            for (scored in from) {
                if (chosen.size >= count || taken >= upTo) return
                if (scored.track.id in chosenIds) continue

                val artist = scored.track.artistKeys.firstOrNull() ?: scored.track.id
                if ((perArtist[artist] ?: 0) >= maxPerArtist) continue

                chosen += scored
                chosenIds += scored.track.id
                perArtist[artist] = (perArtist[artist] ?: 0) + 1
                taken++
            }
        }

        val novelTarget = (count * level.noveltyShare).roundToInt()
        take(novel, novelTarget)
        take(familiar, count)
        // What is left of the novel ones fills the rest, when there were too few familiar ones
        take(novel, count)

        return Recommendation(
            tracks = chosen.sortedWith(byScore).map { it.track },
            requested = count,
            basedOnHistory = !profile.isEmpty,
            failedSources = failedSources,
        )
    }
}
