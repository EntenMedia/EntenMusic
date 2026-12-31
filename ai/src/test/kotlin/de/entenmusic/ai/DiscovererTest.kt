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

class DiscovererTest {

    private val now = 400 * DAY

    @Test
    fun `without listens nothing is made up`() = runBlocking {
        val result = Discoverer(FakeSource()).discover(emptyList(), now, SimilarityLevel.BALANCED)
        assertTrue(result.tracks.isEmpty())
        assertFalse(result.basedOnHistory)
    }

    @Test
    fun `songs like the recent favourites are recommended`() = runBlocking {
        val seed = track("seed", artist = "Fav")
        val source = FakeSource(similar = mapOf("seed" to listOf(track("n1", artist = "New"), track("n2", artist = "Other"))))
        val history = listOf(listen(seed, now - DAY), listen(seed, now - 2 * DAY))

        val result = Discoverer(source).discover(history, now, SimilarityLevel.BALANCED, count = 5)

        assertEquals(setOf("n1", "n2"), result.tracks.map { it.id }.toSet())
        assertTrue(result.basedOnHistory)
    }

    @Test
    fun `the seed itself is not recommended`() = runBlocking {
        val seed = track("seed", artist = "Fav")
        val source = FakeSource(similar = mapOf("seed" to listOf(seed, track("n1", artist = "New"))))
        val result = Discoverer(source).discover(listOf(listen(seed, now - DAY)), now, SimilarityLevel.BALANCED)
        assertEquals(listOf("n1"), result.tracks.map { it.id })
    }

    @Test
    fun `discover mode leaves out what the user has heard`() = runBlocking {
        val seed = track("seed", artist = "Fav")
        val heard = track("heard", artist = "Fav2")
        val source = FakeSource(similar = mapOf("seed" to listOf(heard, track("n1", artist = "New"))))
        val history = listOf(listen(seed, now - DAY), listen(heard, now - 100 * DAY))

        val result = Discoverer(source).discover(history, now, SimilarityLevel.DISCOVER)
        assertEquals(listOf("n1"), result.tracks.map { it.id })
    }

    @Test
    fun `old listens seed when the last month was quiet`() = runBlocking {
        val seed = track("seed", artist = "Fav")
        val source = FakeSource(similar = mapOf("seed" to listOf(track("n1", artist = "New"))))
        val result = Discoverer(source).discover(
            listOf(listen(seed, now - 200 * DAY)), now, SimilarityLevel.BALANCED
        )
        assertEquals(listOf("n1"), result.tracks.map { it.id })
    }

    @Test
    fun `a failing source is counted and the rest is used`() = runBlocking {
        val a = track("a", artist = "A")
        val b = track("b", artist = "B")
        val source = FakeSource(similar = mapOf("b" to listOf(track("n1", artist = "New"))), failFor = setOf("a"))
        val history = listOf(listen(a, now - DAY), listen(a, now - 2 * DAY), listen(b, now - DAY))

        val result = Discoverer(source).discover(history, now, SimilarityLevel.BALANCED)
        assertEquals(1, result.failedSources)
        assertEquals(listOf("n1"), result.tracks.map { it.id })
    }

    @Test
    fun `rejected songs do not come back`() = runBlocking {
        val seed = track("seed", artist = "Fav")
        val source = FakeSource(similar = mapOf("seed" to listOf(track("n1", artist = "N1"), track("n2", artist = "N2"))))
        val result = Discoverer(source).discover(
            listOf(listen(seed, now - DAY)), now, SimilarityLevel.BALANCED, rejectedIds = setOf("n1")
        )
        assertEquals(listOf("n2"), result.tracks.map { it.id })
    }

    @Test
    fun `one artist does not take all seed slots`() = runBlocking {
        val dominant = (1..5).map { track("d$it", artist = "Dominant") }
        val other = track("o1", artist = "Other")
        val history = dominant.flatMap { listOf(listen(it, now - DAY), listen(it, now - 2 * DAY)) } +
            listOf(listen(other, now - DAY))
        val source = FakeSource(similar = mapOf("o1" to listOf(track("from-other", artist = "NewOther"))))

        val result = Discoverer(source).discover(history, now, SimilarityLevel.BALANCED, count = 5)
        assertTrue(result.tracks.any { it.id == "from-other" })
    }

    @Test
    fun `favorites seed recommendations even without listening history`() = runBlocking {
        val fav = track("fav", artist = "FavBand")
        val source = FakeSource(similar = mapOf("fav" to listOf(track("rec", artist = "NewBand"))))

        val result = Discoverer(source).discover(
            history = emptyList(),
            nowMillis = now,
            level = SimilarityLevel.BALANCED,
            favoriteTracks = listOf(fav),
        )
        assertTrue(result.basedOnHistory)
        assertEquals(listOf("rec"), result.tracks.map { it.id })
    }
}
