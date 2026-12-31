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
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * The songs like each of the [seeds], asked a few at a time instead of one after the other, a
 * request takes about a second. The answers are in the order of the seeds.
 *
 * @return per seed its songs, `null` where the source failed for it
 */
internal suspend fun CandidateSource.similarToAll(
    seeds: List<Track>,
    limit: Int,
    parallel: Int = PARALLEL_REQUESTS,
): List<List<Track>?> = coroutineScope {
    val gate = Semaphore(parallel)
    seeds.map { seed ->
        async {
            gate.withPermit {
                try {
                    similarTo(seed, limit)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            }
        }
    }.awaitAll()
}

private const val PARALLEL_REQUESTS = 4

/**
 * Picks up to [limit] unique songs from [ordered], allowing at most [maxPerArtist] per artist in
 * the first pass. Songs held back by the artist cap fill remaining slots so small libraries still
 * get enough seeds.
 */
internal fun pickDiverseSeeds(
    ordered: List<Track>,
    limit: Int,
    maxPerArtist: Int,
): List<Track> {
    if (limit <= 0 || ordered.isEmpty()) return emptyList()
    val picked = ArrayList<Track>(limit)
    val deferred = ArrayList<Track>()
    val seenKeys = HashSet<String>()
    val perArtist = HashMap<String, Int>()
    for (track in ordered) {
        if (!seenKeys.add(track.key)) continue
        if (picked.size >= limit) break
        val artists = track.artistKeys.distinct().ifEmpty { listOf(track.id) }
        if (artists.any { (perArtist[it] ?: 0) >= maxPerArtist }) {
            deferred += track
        } else {
            picked += track
            for (artist in artists) perArtist[artist] = (perArtist[artist] ?: 0) + 1
        }
    }
    for (track in deferred) {
        if (picked.size >= limit) break
        picked += track
    }
    return picked
}

