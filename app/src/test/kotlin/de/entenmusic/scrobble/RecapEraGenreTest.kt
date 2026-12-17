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
package de.entenmusic.scrobble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecapEraGenreTest {

    @Test
    fun `years are grouped to decades, the most heard first`() {
        val era = ListenBrainzStats.decadesOf(listOf(1991 to 4, 1995 to 6, 2003 to 3, 2019 to 12))!!
        assertEquals(listOf(2010, 1990, 2000), era.decades.map { it.from })
        assertEquals(12, era.decades.first().listens)
        assertEquals(2019, era.decades.first().to)
        assertEquals(2019, era.topYear)
        assertEquals(12, era.topYearListens)
    }

    @Test
    fun `nothing heard gives no era`() {
        assertNull(ListenBrainzStats.decadesOf(emptyList()))
        assertNull(ListenBrainzStats.decadesOf(listOf(0 to 5, 1995 to 0)))
    }

    @Test
    fun `genres of all hours are added up`() {
        val genres = ListenBrainzStats.genresOf(listOf("Rock" to 3, "pop" to 5, "rock" to 4, " " to 9, "jazz" to 0), 5)
        assertEquals(listOf("Rock" to 7, "pop" to 5), genres.map { it.genre to it.listens })
    }

    @Test
    fun `only the asked number of genres is kept`() {
        val rows = (1..9).map { "g$it" to it }
        assertEquals(3, ListenBrainzStats.genresOf(rows, 3).size)
        assertEquals("g9", ListenBrainzStats.genresOf(rows, 3).first().genre)
    }
}
