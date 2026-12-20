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

package de.entenmusic.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SoftwareBoostTest {

    @Test
    fun quietSoundPassesUnchangedUpToTheKnee() {
        assertEquals(1000.0, SoftwareBoost.soften(1000.0), 0.0)
        assertEquals(-20000.0, SoftwareBoost.soften(-20000.0), 0.0)
    }

    @Test
    fun loudSoundStaysBelowThePeakAndKeepsItsSign() {
        val up = SoftwareBoost.soften(90000.0)
        val down = SoftwareBoost.soften(-90000.0)
        assertTrue(up < 32767.0 && up > 22000.0)
        assertEquals(-up, down, 0.0)
    }

    @Test
    fun softeningNeverReversesTheOrder() {
        var last = 0.0
        for (v in 0..100000 step 500) {
            val s = SoftwareBoost.soften(v.toDouble())
            assertTrue(s >= last)
            last = s
        }
    }
}
