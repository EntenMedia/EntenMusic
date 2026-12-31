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
 * The spans of the automatic playlists, with the number of songs each should have.
 *
 * @property minTracks fewer than this is shown as missing, see [AutoPlaylist.shortfall]
 * @property preferredTracks how many it is filled up to when there are enough
 */
enum class AutoPeriod(val minTracks: Int, val preferredTracks: Int) {
    WEEK(25, 50),
    MONTH(100, 100),
    YEAR(150, 150),
}

/**
 * [OWN] is made of what the user listened to in the span, [ALTERNATIVE] of songs that fit it and
 * the user never listened to.
 */
enum class AutoVariant { OWN, ALTERNATIVE }

/**
 * @property tracks never padded: when there aren't enough fitting songs the playlist is shorter
 * and [shortfall] says by how many
 */
data class AutoPlaylist(
    val period: AutoPeriod,
    val variant: AutoVariant,
    val tracks: List<Track>,
) {

    val shortfall: Int
        get() = (period.minTracks - tracks.size).coerceAtLeast(0)

    val meetsMinimum: Boolean
        get() = shortfall == 0
}

/**
 * Builds the automatic playlists of one user from their own listens.
 */
class AutoPlaylistBuilder(
    private val source: CandidateSource,
    private val recommender: Recommender = Recommender(),
) {

    /**
     * The songs listened to the most in the span, once each: more listens first, the more recent
     * one on a tie. Listens that were skipped don't count.
     *
     * @param listens the listens of the span only
     */
    fun own(period: AutoPeriod, listens: List<Listen>): AutoPlaylist {
        class Tally(val track: Track, var plays: Int = 0, var latest: Long = Long.MIN_VALUE)

        val tallies = LinkedHashMap<String, Tally>()
        for (listen in listens) {
            // Any time counts as now, only skip or not matters here
            if (TasteProfile.weightOf(listen, listen.atMillis, 1.0) <= 0.0) continue

            val tally = tallies.getOrPut(listen.track.key) { Tally(listen.track) }
            tally.plays++
            if (listen.atMillis > tally.latest) tally.latest = listen.atMillis
        }
        val ranked = tallies.values
            .sortedWith(
                compareByDescending<Tally> { it.plays }
                    .thenByDescending { it.latest }
                    .thenBy { it.track.id }
            )
            .take(period.preferredTracks)
            .map { it.track }
        return AutoPlaylist(period, AutoVariant.OWN, ranked)
    }

    /**
     * Songs that fit the favourites of the span and aren't in the user's history.
     *
     * @param listens the listens of the span, the seeds come from them
     * @param history every listen of the user, what they know already
     * @return the playlist, and the recommendation behind it for the screen: how many calls to
     * the source failed and how many songs are missing
     */
    suspend fun alternative(
        period: AutoPeriod,
        listens: List<Listen>,
        history: List<Listen>,
        nowMillis: Long,
        level: SimilarityLevel = SimilarityLevel.BALANCED,
        favoriteTracks: List<Track> = emptyList(),
        likedSongIds: Set<String> = emptySet(),
        rejectedIds: Set<String> = emptySet(),
    ): Pair<AutoPlaylist, Recommendation> {
        val rankedSpan = own(period, listens.filter { it.track.id !in rejectedIds }).tracks
        val seeds = pickDiverseSeeds(rankedSpan, SEEDS, MAX_SEEDS_PER_ARTIST)
        val profile = TasteProfile.from(
            listens = history,
            nowMillis = nowMillis,
            favoriteTracks = favoriteTracks,
            likedSongIds = likedSongIds,
            excludedIds = rejectedIds,
        )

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

        val result = recommender.recommend(
            profile = profile,
            level = level,
            candidates = candidates,
            count = period.preferredTracks,
            exclude = history.map { it.track },
            rejectedIds = rejectedIds,
            seeds = seeds,
            allowHeard = false,
            failedSources = failed,
        )
        return AutoPlaylist(period, AutoVariant.ALTERNATIVE, result.tracks) to result
    }

    private companion object {
        const val SEEDS = 10
        const val MAX_SEEDS_PER_ARTIST = 2
        const val PER_SEED = 30
    }
}
