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

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

class SongReasonTest {

    private val day = 86_400_000L
    private val now = 100 * day
    private val song = Track("a", "Song", listOf("Band"))

    @Test
    fun `the running play does not count`() {
        val reason = SongReason.of(song, listOf(Listen(song, now - 30_000, 30)), now, emptyList(), emptySet())
        assertTrue(reason.isNew)
    }

    @Test
    fun `plays of the song and the artist are counted`() {
        val other = Track("b", "Other", listOf("Band"))
        val listens = listOf(Listen(song, now - 3 * day, 100), Listen(other, now - day, 100))
        val reason = SongReason.of(song, listens, now, listOf(song), emptySet())
        assertEquals(SongReason(favorite = true, liked = false, plays = 1, daysSinceLast = 3, artistPlays = 2), reason)
    }
}
