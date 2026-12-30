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
package de.entenmusic.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubePlaylistSyncTest {

    @Test
    fun `already matching playlist produces no changes`() {
        val plan = planPlaylistSync(
            localSongIds = listOf("a", "b"),
            remotePlaces = listOf(
                RemotePlaylistPlace("a", "s1"),
                RemotePlaylistPlace("b", "s2"),
            ),
        )
        assertFalse(plan.hasChanges)
        assertEquals(2, plan.unchanged)
        assertTrue(plan.toAdd.isEmpty())
        assertTrue(plan.toRemove.isEmpty())
    }

    @Test
    fun `adds missing songs and removes removed songs`() {
        val plan = planPlaylistSync(
            localSongIds = listOf("a", "c", "d"),
            remotePlaces = listOf(
                RemotePlaylistPlace("a", "s1"),
                RemotePlaylistPlace("b", "s2"),
            ),
        )
        assertTrue(plan.hasChanges)
        assertEquals(1, plan.unchanged)
        assertEquals(listOf("c", "d"), plan.toAdd)
        assertEquals(listOf("s2" to "b"), plan.toRemove)
    }

    @Test
    fun `removes duplicate copy on youtube music and deduplicates local list`() {
        val plan = planPlaylistSync(
            localSongIds = listOf("a", "a", "b"),
            remotePlaces = listOf(
                RemotePlaylistPlace("a", "s1"),
                RemotePlaylistPlace("a", "s2"),
            ),
        )
        assertEquals(1, plan.unchanged)
        assertEquals(listOf("b"), plan.toAdd)
        assertEquals(listOf("s2" to "a"), plan.toRemove)
    }

    @Test
    fun `skips removal when youtube gave no setVideoId`() {
        val plan = planPlaylistSync(
            localSongIds = listOf("a"),
            remotePlaces = listOf(
                RemotePlaylistPlace("old", null),
            ),
        )
        assertEquals(listOf("a"), plan.toAdd)
        assertTrue(plan.toRemove.isEmpty())
    }

    @Test
    fun `finds existing remote playlist by trimmed case-insensitive name`() {
        val match = findMatchingRemoteId(
            localName = "  Meine Lieblinge ",
            candidates = listOf(
                "PL1" to "Andere",
                "PL2" to "meine lieblinge",
            ),
        )
        assertEquals("PL2", match)
        assertNull(findMatchingRemoteId("Unbekannt", listOf("PL1" to "Andere")))
    }
}
