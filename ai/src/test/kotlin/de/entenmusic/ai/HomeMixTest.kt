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

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeMixTest {

    private val now = 1_800_000_000_000L
    private val day = 86_400_000L

    private fun track(id: String, artist: String = "Artist $id") = Track(id, "Song $id", listOf(artist), 180)

    /** [times] full listens of the song, the latest a day ago. */
    private fun listens(track: Track, times: Int) =
        List(times) { Listen(track, now - (it + 1) * day, 180) }

    /** Songs like a seed: the id says which kind of music they are. */
    private class KindSource(val failFor: Set<String> = emptySet()) : CandidateSource {
        override suspend fun similarTo(seed: Track, limit: Int): List<Track> {
            if (seed.id in failFor) error("no answer")
            val kind = if (seed.id.startsWith("rock")) "rock" else "rap"
            return List(limit) { Track("$kind-${seed.id}-$it", "Song $kind ${seed.id} $it", listOf("Band $kind ${seed.id} $it"), 180) }
        }

        override suspend fun byArtist(artistName: String, limit: Int): List<Track> = emptyList()
    }

    private val rockTracks = listOf(track("rock1"), track("rock2"), track("rock3"))
    private val rapTrack = track("rap1")

    private val history = rockTracks.flatMap { listens(it, 5) } + listens(rapTrack, 2)

    private fun build(source: CandidateSource = KindSource(), rejected: Set<String> = emptySet()) =
        runBlocking { HomeMix(source).build(history, now, 20, rejected) }

    @Test
    fun `without listens there is nothing to base a mix on`() {
        val result = runBlocking { HomeMix(KindSource()).build(emptyList(), now) }

        assertFalse(result.basedOnHistory)
        assertTrue(result.tracks.isEmpty())
    }

    @Test
    fun `about 85 percent are new, the rest are songs the user knows well`() {
        val result = build()

        assertEquals(20, result.tracks.size)
        assertEquals(3, result.familiarCount)
        assertEquals(17, result.newCount)
        // The known ones are the ones played often, the new ones were never heard
        val known = rockTracks.map { it.id }.toSet()
        assertEquals(3, result.tracks.count { it.id in known })
    }

    @Test
    fun `the new songs follow what the user listens to`() {
        val result = build()
        val novel = result.tracks.filter { it.id.contains("-") }

        // Rock is 15 of 17 parts of the listening, the rap song gets its small share
        val rock = novel.count { it.id.startsWith("rock-") }
        assertTrue("rock was $rock of ${novel.size}", rock >= 14)
        assertTrue(novel.any { it.id.startsWith("rap-") })
    }

    @Test
    fun `no artist fills the mix`() {
        val result = build()

        val perArtist = result.tracks.groupingBy { it.artistKeys.first() }.eachCount()
        assertTrue(perArtist.values.all { it <= 2 })
    }

    @Test
    fun `a song the user turned down does not come back`() {
        val first = build()
        val turnedDown = first.tracks.first { it.id.contains("-") }.id

        val again = build(rejected = setOf(turnedDown))

        assertFalse(again.tracks.any { it.id == turnedDown })
    }

    @Test
    fun `a seed the source fails for is counted, the others still give songs`() {
        val result = build(KindSource(failFor = setOf("rap1")))

        assertEquals(1, result.failedSources)
        assertEquals(20, result.tracks.size)
        assertFalse(result.tracks.any { it.id.startsWith("rap-") })
    }

    @Test
    fun `a song heard once or twice still counts as rarely heard, not as known`() {
        val result = build()

        // The rap song was played twice: it is a seed, but never one of the known songs
        assertFalse(result.tracks.any { it.id == "rap1" })
    }

    @Test
    fun `a favorited song counts as familiar and seeds the mix`() = runBlocking {
        val fav = track("rock-fav", artist = "FavBand")
        val result = HomeMix(KindSource()).build(
            history = emptyList(),
            nowMillis = now,
            count = 10,
            favoriteTracks = listOf(fav),
        )
        assertTrue(result.basedOnHistory)
        assertTrue(result.tracks.any { it.id == "rock-fav" })
        assertTrue(result.tracks.any { it.id.startsWith("rock-rock-fav-") })
    }
}
