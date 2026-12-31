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

import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * The mix of the home screen.
 *
 * @property familiarCount how many of the [tracks] the user knows well already, the rest are new
 * or rarely heard
 * @property requested how many were asked for
 * @property basedOnHistory `false` when there are no listens to go by, the mix is then empty
 * @property failedSources calls to the source that failed, the mix is without them
 */
data class HomeMixResult(
    val tracks: List<Track>,
    val familiarCount: Int,
    val requested: Int,
    val basedOnHistory: Boolean,
    val failedSources: Int = 0,
) {
    val newCount: Int get() = tracks.size - familiarCount
}

/**
 * "The Ente recommends": songs for the top of the home screen, by what the user listens to, with
 * room to discover. About [FAMILIAR_SHARE] of the mix are songs the user knows well, the rest are
 * songs never heard or heard only up to [RARE_MAX_PLAYS] times.
 *
 * The AI has no genre data of a song. The taste comes from the songs the user plays: the ones
 * played the most lately are the seeds, [CandidateSource.similarTo] gives songs like each seed, and
 * each seed gets as many places in the mix as it has of the listening. Someone who plays mostly rock
 * gets mostly songs like those rock songs, a seed of something else gets its small share and not
 * more. Nothing is made up: every song of the mix is one the source returned or one the user played.
 */
class HomeMix(private val source: CandidateSource) {

    private class Seed(val track: Track, val weight: Double)

    private class Pick(val track: Track, val seed: Int, val score: Double)

    suspend fun build(
        history: List<Listen>,
        nowMillis: Long,
        count: Int = DEFAULT_COUNT,
        rejectedIds: Set<String> = emptySet(),
        favoriteTracks: List<Track> = emptyList(),
        likedSongIds: Set<String> = emptySet(),
    ): HomeMixResult {
        require(count > 0) { "Ask for at least one song" }

        val profile = TasteProfile.from(
            listens = history,
            nowMillis = nowMillis,
            favoriteTracks = favoriteTracks,
            likedSongIds = likedSongIds,
            excludedIds = rejectedIds,
        )
        if (profile.isEmpty) return HomeMixResult(emptyList(), 0, count, basedOnHistory = false)

        val favoriteKeys = favoriteTracks.filter { it.id !in rejectedIds }.mapTo(HashSet()) { it.key }

        // How often each song was played (a short zap is no play) and how much it counts lately
        val plays = HashMap<String, Int>()
        val weights = HashMap<String, Double>()
        val tracks = HashMap<String, Track>()
        for (fav in favoriteTracks) {
            if (fav.id in rejectedIds) continue
            if (tracks.putIfAbsent(fav.key, fav) == null) {
                weights[fav.key] = TasteProfile.FAVORITE_WEIGHT
            }
        }
        for (listen in history) {
            if (listen.track.id in rejectedIds) continue
            val base = TasteProfile.weightOf(listen, nowMillis, TasteProfile.DEFAULT_HALF_LIFE_DAYS)
            if (base <= 0.0) continue
            val key = listen.track.key
            val liked = listen.track.id in likedSongIds || key in favoriteKeys
            val weight = if (liked) base * TasteProfile.LIKED_PLAY_MULTIPLIER else base
            plays[key] = (plays[key] ?: 0) + 1
            weights[key] = (weights[key] ?: 0.0) + weight
            tracks.putIfAbsent(key, listen.track)
        }

        val byWeight = weights.entries
            .sortedWith(compareByDescending<Map.Entry<String, Double>> { it.value }.thenBy { it.key })
        val seeds = pickDiverseSeeds(
            ordered = byWeight.map { tracks.getValue(it.key) },
            limit = SEEDS,
            maxPerArtist = MAX_SEEDS_PER_ARTIST,
        ).map { Seed(it, weights[it.key] ?: 0.0) }
        val seedKeys = seeds.mapTo(HashSet()) { it.track.key }

        val picks = ArrayList<Pick>()
        var failed = 0
        val answers = source.similarToAll(seeds.map { it.track }, PER_SEED)
        answers.forEachIndexed { index, found ->
            if (found == null) {
                failed++
                return@forEachIndexed
            }
            found.forEachIndexed { rank, track ->
                val relevance = 1.0 - rank.toDouble() / found.size.coerceAtLeast(1)
                picks += Pick(track, index, 0.7 * relevance + 0.3 * profile.affinity(track))
            }
        }

        // New or rarely heard, each song once with the seed that fits it best
        val novel = LinkedHashMap<String, Pick>()
        for (pick in picks.sortedByDescending { it.score }) {
            val key = pick.track.key
            if (pick.track.id in rejectedIds || key in seedKeys || key in favoriteKeys) continue
            if ((plays[key] ?: 0) > RARE_MAX_PLAYS) continue
            novel.putIfAbsent(key, pick)
        }

        // Known well: the user's favorites and songs played often
        val familiar = byWeight
            .filter { (plays[it.key] ?: 0) > RARE_MAX_PLAYS || it.key in favoriteKeys }
            .map { tracks.getValue(it.key) }
            .filter { it.id !in rejectedIds }

        val familiarTarget = (count * FAMILIAR_SHARE).roundToInt().coerceAtMost(familiar.size)
        val novelTarget = count - familiarTarget

        val perArtist = HashMap<String, Int>()
        fun fits(track: Track): Boolean {
            val artists = track.artistKeys.distinct().ifEmpty { listOf(track.id) }
            return artists.none { (perArtist[it] ?: 0) >= MAX_PER_ARTIST }
        }

        fun note(track: Track) {
            val artists = track.artistKeys.distinct().ifEmpty { listOf(track.id) }
            for (artist in artists) perArtist[artist] = (perArtist[artist] ?: 0) + 1
        }

        val chosenNovel = ArrayList<Track>()
        val chosenKeys = HashSet<String>()

        // Every seed gets the places its share of the listening earns
        val sharing = seeds.indices.filter { index -> novel.values.any { it.seed == index } }
        val total = sharing.sumOf { seeds[it].weight }
        if (total > 0.0) {
            val exact = sharing.associateWith { novelTarget * seeds[it].weight / total }
            val quota = exact.mapValues { floor(it.value).toInt() }.toMutableMap()
            // The places left over go to the seeds with the biggest remainder
            val left = novelTarget - quota.values.sum()
            exact.entries
                .sortedByDescending { it.value - floor(it.value) }
                .take(left.coerceAtLeast(0))
                .forEach { quota[it.key] = (quota[it.key] ?: 0) + 1 }

            for (index in sharing.sortedByDescending { seeds[it].weight }) {
                var taken = 0
                for (pick in novel.values.filter { it.seed == index }) {
                    if (taken >= (quota[index] ?: 0) || chosenNovel.size >= novelTarget) break
                    if (!fits(pick.track)) continue
                    chosenNovel += pick.track
                    chosenKeys += pick.track.key
                    note(pick.track)
                    taken++
                }
            }
        }
        // A seed that had too few songs leaves places, the best of the rest fill them
        for (pick in novel.values) {
            if (chosenNovel.size >= novelTarget) break
            if (pick.track.key in chosenKeys || !fits(pick.track)) continue
            chosenNovel += pick.track
            chosenKeys += pick.track.key
            note(pick.track)
        }

        // Too few new songs: known ones fill up, the result says how many of each there are
        val chosenFamiliar = ArrayList<Track>()
        val familiarWanted = (count - chosenNovel.size).coerceAtMost(familiar.size)
        for (track in familiar) {
            if (chosenFamiliar.size >= familiarWanted) break
            if (!fits(track)) continue
            chosenFamiliar += track
            note(track)
        }

        return HomeMixResult(
            tracks = interleave(chosenNovel.sortedByDescending { score(novel, it) }, chosenFamiliar),
            familiarCount = chosenFamiliar.size,
            requested = count,
            basedOnHistory = true,
            failedSources = failed,
        )
    }

    private fun score(novel: Map<String, Pick>, track: Track): Double = novel[track.key]?.score ?: 0.0

    /** The known songs spread evenly between the new ones, so they don't sit in one block. */
    private fun interleave(novel: List<Track>, familiar: List<Track>): List<Track> {
        if (familiar.isEmpty()) return novel
        val result = ArrayList<Track>(novel.size + familiar.size)
        val gap = (novel.size / (familiar.size + 1)).coerceAtLeast(1)
        var next = 0
        for ((index, track) in novel.withIndex()) {
            result += track
            if ((index + 1) % gap == 0 && next < familiar.size) result += familiar[next++]
        }
        while (next < familiar.size) result += familiar[next++]
        return result
    }

    companion object {
        const val DEFAULT_COUNT = 20

        /** About this share of the mix are songs the user knows well. */
        const val FAMILIAR_SHARE = 0.15

        /** A song played up to this often still counts as rarely heard. */
        const val RARE_MAX_PLAYS = 2

        private const val SEEDS = 6
        private const val MAX_SEEDS_PER_ARTIST = 2
        private const val PER_SEED = 25
        private const val MAX_PER_ARTIST = 2
    }
}
