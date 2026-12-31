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

class TasteProfileTest {

    private val now = 100 * DAY

    @Test
    fun `no listens give an empty profile`() {
        val profile = TasteProfile.from(emptyList(), now)
        assertTrue(profile.isEmpty)
        assertEquals(0.0, profile.affinity(track("a")), 0.0)
    }

    @Test
    fun `a skipped song does not count`() {
        val profile = TasteProfile.from(listOf(listen(track("a"), now, playedSeconds = 10)), now)
        assertTrue(profile.isEmpty)
        assertEquals(0, profile.listenCount)
    }

    @Test
    fun `a listen loses half its weight every half life`() {
        val profile = TasteProfile.from(
            listOf(
                listen(track("new", artist = "New"), now),
                listen(track("old", artist = "Old"), now - 60 * DAY),
            ),
            now,
            halfLifeDays = 30.0,
        )
        assertEquals(1.0, profile.affinity(track("x", artist = "New")), 1e-9)
        assertEquals(0.25, profile.affinity(track("x", artist = "Old")), 1e-9)
    }

    @Test
    fun `listens use softly stepped weighting without punishing single skips`() {
        val longTrack = Track("long", "Long Song", listOf("Long"), durationSeconds = 240)
        val shortTrack = Track("short", "Short Song", listOf("Short"), durationSeconds = 60)
        val profile = TasteProfile.from(
            listOf(
                listen(track("zap", artist = "Zap"), now, playedSeconds = 19),
                listen(longTrack, now, playedSeconds = 40),
                listen(Track("late", "Late Skip", listOf("Late"), durationSeconds = 240), now, playedSeconds = 210),
                listen(shortTrack, now, playedSeconds = 30),
                listen(track("full", artist = "Full"), now, playedSeconds = 200),
            ),
            now,
        )
        assertEquals(0.0, profile.affinity(track("x", artist = "Zap")), 1e-9)
        assertEquals(0.6, profile.affinity(track("x", artist = "Long")), 1e-9)
        assertEquals(1.0, profile.affinity(track("x", artist = "Late")), 1e-9)
        assertEquals(1.0, profile.affinity(track("x", artist = "Short")), 1e-9)
        assertEquals(1.0, profile.affinity(track("x", artist = "Full")), 1e-9)
        assertEquals(4, profile.listenCount)
    }

    @Test
    fun `favorited and liked songs boost their artists`() {
        val fav = track("fav", artist = "FavArtist")
        val liked = track("liked", artist = "LikedArtist")
        val plain = track("plain", artist = "PlainArtist")
        val profile = TasteProfile.from(
            listens = listOf(listen(liked, now), listen(plain, now)),
            nowMillis = now,
            favoriteTracks = listOf(fav),
            likedSongIds = setOf("liked"),
        )
        assertTrue(profile.isFavorite(fav))
        assertEquals(1.0, profile.affinity(fav), 1e-9)
        assertTrue(profile.affinity(liked) > profile.affinity(plain))
    }

    @Test
    fun `excluded songs never add artist weight and are flagged`() {
        val disliked = track("bad", artist = "BadArtist")
        val good = track("good", artist = "GoodArtist")
        val profile = TasteProfile.from(
            listens = listOf(listen(disliked, now), listen(good, now)),
            nowMillis = now,
            favoriteTracks = listOf(disliked),
            excludedIds = setOf("bad"),
        )
        assertTrue(profile.isExcluded(disliked))
        assertFalse(profile.isFavorite(disliked))
        assertEquals(0.0, profile.affinity(disliked), 1e-9)
        assertEquals(1.0, profile.affinity(good), 1e-9)
    }

    @Test
    fun `artists are told apart by normalised name`() {
        val profile = TasteProfile.from(listOf(listen(track("a", artist = "The Band"), now)), now)
        assertTrue(profile.knowsArtist(track("b", artist = "THE BAND ")))
        assertFalse(profile.knowsArtist(track("c", artist = "Other")))
    }

    @Test
    fun `heard songs are known under any id`() {
        val heard = Track("1", "Song", listOf("X"), 200)
        val profile = TasteProfile.from(listOf(listen(heard, now)), now)
        assertTrue(profile.knowsTrack(Track("2", "Song (feat. Y)", listOf("X"))))
        assertFalse(profile.knowsTrack(Track("3", "Other", listOf("X"))))
    }

    @Test
    fun `top artists come the most listened first, ties by name`() {
        val profile = TasteProfile.from(
            listOf(
                listen(track("1", artist = "B"), now),
                listen(track("2", artist = "A"), now),
                listen(track("3", artist = "C"), now),
                listen(track("4", artist = "C"), now),
            ),
            now,
        )
        assertEquals(listOf("c", "a", "b"), profile.topArtists(5))
        assertEquals(listOf("c"), profile.topArtists(1))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a half life must be positive`() {
        TasteProfile.from(emptyList(), now, halfLifeDays = 0.0)
    }
}
