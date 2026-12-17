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

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** What the app says when a song is already in the playlist it is added to. */
const val DUPLICATE_MESSAGE = "Dieser Song ist bereits in deiner Playlist."

/** Whether [track] is in [playlist] already, by id or as the same song under another id. */
fun isDuplicate(playlist: Collection<Track>, track: Track): Boolean =
    playlist.any { it.id == track.id || it.key == track.key }

/**
 * Suggestions for the end of a playlist the user made. Nothing is added by itself, the user picks.
 * The screen shows [DEFAULT_COUNT] and asks again with the song in `rejected` for a replacement
 * of one turned down.
 */
class PlaylistSuggester(
    private val source: CandidateSource,
    private val recommender: Recommender = Recommender(),
) {

    /**
     * @param shown suggestions on the screen now, so a replacement isn't one of them
     * @param rejected ids of suggestions the user turned down
     */
    suspend fun suggest(
        playlist: List<Track>,
        profile: TasteProfile,
        level: SimilarityLevel,
        shown: List<Track> = emptyList(),
        rejected: Set<String> = emptySet(),
        count: Int = DEFAULT_COUNT,
    ): Recommendation {
        val seeds = seedsOf(playlist)
        var failed = 0
        val candidates = ArrayList<Candidate>()

        val answers = coroutineScope {
            seeds.map { seed ->
                async {
                    runCatching {
                        val similar = source.similarTo(seed, PER_SEED)
                        val sameArtist =
                            if (level.sameArtistOnly)
                                seed.artists.firstOrNull()?.let { source.byArtist(it, PER_SEED) }
                                    .orEmpty()
                            else
                                emptyList()
                        similar + sameArtist
                    }.onFailure { if (it is CancellationException) throw it }
                }
            }.awaitAll()
        }
        for (answer in answers) {
            val tracks = answer.getOrNull()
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
            exclude = playlist + shown,
            rejectedIds = rejected,
            seeds = seeds,
            failedSources = failed,
        )
    }

    /** The last songs added and a few from the start, so a long playlist isn't judged by its end. */
    internal fun seedsOf(playlist: List<Track>): List<Track> =
        (playlist.takeLast(3) + playlist.take(2)).distinctBy { it.id }

    companion object {
        const val DEFAULT_COUNT = 8
        private const val PER_SEED = 25
    }
}
