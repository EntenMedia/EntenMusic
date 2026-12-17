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

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CollectionFilterTest {

    @Test
    fun `a normal song is kept`() {
        assertFalse(YouTubeCandidateSource.isCollection("Blinding Lights", 3))
        assertFalse(YouTubeCandidateSource.isCollection("Song ohne Laenge", null))
    }

    @Test
    fun `long videos are mixes`() {
        assertTrue(YouTubeCandidateSource.isCollection("Sommer", 12))
        assertFalse(YouTubeCandidateSource.isCollection("Sommer", 11))
    }

    @Test
    fun `titles that name a collection are dropped`() {
        listOf("Summer Hits Megamix", "80s Non-Stop Party", "Best of 2010", "Top 50 Songs", "Greatest Hits", "Full Album")
            .forEach { assertTrue(it, YouTubeCandidateSource.isCollection(it, 4)) }
    }

    @Test
    fun `words inside other words do not count`() {
        assertFalse(YouTubeCandidateSource.isCollection("Playlisting Blues", 3))
        assertFalse(YouTubeCandidateSource.isCollection("Topic of Love", 3))
    }
}
