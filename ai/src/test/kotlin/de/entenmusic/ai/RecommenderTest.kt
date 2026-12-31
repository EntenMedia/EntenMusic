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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommenderTest {

    private val now = 100 * DAY
    private val recommender = Recommender()
    private val empty = TasteProfile.from(emptyList(), now)

    private fun candidates(vararg tracks: Track) =
        tracks.mapIndexed { i, t -> Candidate(t, 1.0 - i.toDouble() / tracks.size) }

    /** A profile that knows the artists [names]. */
    private fun knowing(vararg names: String) = TasteProfile.from(
        names.mapIndexed { i, n -> listen(track("known$i", artist = n), now) },
        now,
    )

    @Test
    fun `a song already in the playlist is not picked, under any id`() {
        val inPlaylist = Track("z", "Song", listOf("X"))
        val result = recommender.recommend(
            empty, SimilarityLevel.BALANCED,
            candidates(
                Track("a", "Song", listOf("X")),
                Track("b", "Song (feat. Y)", listOf("X")),
                Track("c", "Fresh", listOf("X")),
            ),
            count = 5,
            exclude = listOf(inPlaylist),
        )
        assertEquals(listOf("c"), result.tracks.map { it.id })
    }

    @Test
    fun `rejected songs are not picked`() {
        val result = recommender.recommend(
            empty, SimilarityLevel.BALANCED,
            candidates(track("a"), track("b")),
            count = 2,
            rejectedIds = setOf("a"),
        )
        assertEquals(listOf("b"), result.tracks.map { it.id })
    }

    @Test
    fun `one song offered twice is picked once`() {
        val result = recommender.recommend(
            empty, SimilarityLevel.BALANCED,
            candidates(track("a"), track("a")),
            count = 5,
        )
        assertEquals(1, result.tracks.size)
    }

    @Test
    fun `one artist does not fill the list`() {
        val same = (1..5).map { Track("s$it", "Title $it", listOf("Same")) }
        val result = recommender.recommend(
            empty, SimilarityLevel.BALANCED,
            candidates(*same.toTypedArray(), track("other")),
            count = 5,
        )
        assertEquals(3, result.tracks.size)
        assertEquals(2, result.tracks.count { it.artists == listOf("Same") })
    }

    @Test
    fun `too few candidates are reported and nothing is made up`() {
        val result = recommender.recommend(
            empty, SimilarityLevel.BALANCED, candidates(track("a"), track("b")), count = 8,
        )
        assertEquals(2, result.tracks.size)
        assertEquals(6, result.shortfall)
    }

    @Test
    fun `without listens the result says it is not based on any`() {
        val result = recommender.recommend(
            empty, SimilarityLevel.BALANCED, candidates(track("a")), count = 1,
        )
        assertFalse(result.basedOnHistory)
        assertEquals(listOf("a"), result.tracks.map { it.id })
    }

    @Test
    fun `with listens the result says it is based on them`() {
        val result = recommender.recommend(
            knowing("K"), SimilarityLevel.BALANCED, candidates(track("a")), count = 1,
        )
        assertTrue(result.basedOnHistory)
    }

    @Test
    fun `a known artist is ahead of an unknown one of the same relevance`() {
        val known = Track("k", "K song", listOf("Known"))
        val unknown = Track("u", "U song", listOf("Unknown"))
        val result = recommender.recommend(
            knowing("Known"), SimilarityLevel.VERY_SIMILAR,
            listOf(Candidate(unknown, 0.8), Candidate(known, 0.8)),
            count = 2,
        )
        assertEquals(listOf("k", "u"), result.tracks.map { it.id })
    }

    @Test
    fun `discover keeps most picks from unknown artists and never repeats heard songs`() {
        val names = (1..10).map { "K$it" }
        val profile = knowing(*names.toTypedArray())
        val heardAgain = Track("again", "Known song", listOf("K1"))
        val withHeard = TasteProfile.from(
            names.mapIndexed { i, n -> listen(track("known$i", artist = n), now) } +
                    listen(heardAgain, now),
            now,
        )
        val familiar = names.mapIndexed { i, n -> Track("f$i", "Familiar $i", listOf(n)) }
        val novel = (1..10).map { Track("n$it", "Novel $it", listOf("N$it")) }
        val result = recommender.recommend(
            withHeard, SimilarityLevel.DISCOVER,
            candidates(heardAgain, *(familiar + novel).toTypedArray()),
            count = 10,
        )
        assertEquals(10, result.tracks.size)
        assertEquals(7, result.tracks.count { it.id.startsWith("n") })
        assertFalse(result.tracks.any { it.id == "again" })
        assertTrue(profile.knowsArtist(familiar[0]))
    }

    @Test
    fun `balanced keeps a smaller share for unknown artists`() {
        val names = (1..10).map { "K$it" }
        val profile = knowing(*names.toTypedArray())
        val familiar = names.mapIndexed { i, n -> Track("f$i", "Familiar $i", listOf(n)) }
        val novel = (1..10).map { Track("n$it", "Novel $it", listOf("N$it")) }
        val result = recommender.recommend(
            profile, SimilarityLevel.BALANCED,
            candidates(*(familiar + novel).toTypedArray()),
            count = 10,
        )
        assertEquals(3, result.tracks.count { it.id.startsWith("n") })
    }

    @Test
    fun `same artist stays with the artist of the seeds`() {
        val seed = Track("seed", "Seed", listOf("Band"))
        val result = recommender.recommend(
            empty, SimilarityLevel.SAME_ARTIST,
            candidates(
                Track("a1", "A1", listOf("Band")),
                Track("a2", "A2", listOf("Band")),
                Track("a3", "A3", listOf("Band")),
                Track("b1", "B1", listOf("Other")),
            ),
            count = 4,
            seeds = listOf(seed),
        )
        assertEquals(setOf("a1", "a2", "a3"), result.tracks.map { it.id }.toSet())
        assertEquals(1, result.shortfall)
    }

    @Test
    fun `the same input gives the same result`() {
        val input = candidates(track("c"), track("a"), track("b"))
        val first = recommender.recommend(empty, SimilarityLevel.BALANCED, input, 3)
        val second = recommender.recommend(empty, SimilarityLevel.BALANCED, input, 3)
        assertEquals(first, second)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `at least one song must be asked for`() {
        recommender.recommend(empty, SimilarityLevel.BALANCED, emptyList(), 0)
    }

    @Test
    fun `a song offered multiple times receives a consensus bonus`() {
        val once = track("once", artist = "A")
        val twice = track("twice", artist = "B")
        val result = recommender.recommend(
            empty,
            SimilarityLevel.BALANCED,
            listOf(Candidate(once, 0.9), Candidate(twice, 0.85), Candidate(twice, 0.7)),
            count = 2,
        )
        assertEquals(listOf("twice", "once"), result.tracks.map { it.id })
    }

    @Test
    fun `max per artist also counts secondary artists`() {
        val t1 = Track("1", "One", listOf("Lead1", "Shared"))
        val t2 = Track("2", "Two", listOf("Lead2", "Shared"))
        val t3 = Track("3", "Three", listOf("Lead3", "Shared"))
        val other = Track("4", "Four", listOf("Other"))
        val result = recommender.recommend(
            empty,
            SimilarityLevel.BALANCED,
            candidates(t1, t2, t3, other),
            count = 4,
            maxPerArtist = 2,
        )
        assertEquals(listOf("1", "2", "4"), result.tracks.map { it.id })
    }

    @Test
    fun `excluded tracks in the profile are never recommended`() {
        val profile = TasteProfile.from(emptyList(), now, excludedIds = setOf("bad"))
        val result = recommender.recommend(
            profile,
            SimilarityLevel.BALANCED,
            candidates(track("bad"), track("good")),
            count = 2,
        )
        assertEquals(listOf("good"), result.tracks.map { it.id })
    }

    @Test
    fun `higher relevance weight favors better matching wish results over affinity`() {
        val known = Track("k", "K song", listOf("Known"))
        val bestMatch = Track("u", "U song", listOf("Unknown"))
        val result = recommender.recommend(
            knowing("Known"),
            SimilarityLevel.VERY_SIMILAR,
            listOf(Candidate(bestMatch, 1.0), Candidate(known, 0.8)),
            count = 2,
            relevanceWeight = 0.85,
            affinityWeight = 0.15,
        )
        assertEquals(listOf("u", "k"), result.tracks.map { it.id })
    }
}
