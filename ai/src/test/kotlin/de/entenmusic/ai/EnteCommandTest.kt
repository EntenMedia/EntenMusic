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
import org.junit.Assert.assertNull

class EnteCommandTest {

    @Test
    fun `a calm command is understood`() {
        assertEquals(EnteCommand(CommandMood.CALM, null), EnteCommand.parse("Spiel was Ruhiges!"))
    }

    @Test
    fun `nothing heard this week leaves out seven days`() {
        assertEquals(EnteCommand(null, 7), EnteCommand.parse("Nichts, was ich diese Woche schon gehört habe"))
    }

    @Test
    fun `a wish naming more is no command`() {
        assertNull(EnteCommand.parse("ruhiges Klavier von Einaudi"))
        assertNull(EnteCommand.parse("spiel Musik"))
    }

    @Test
    fun `favorites are understood`() {
        assertEquals(EnteCommand(null, null, favorites = true), EnteCommand.parse("spiel meine Favoriten"))
    }
}
