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
package de.entenmusic.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GesturesTest {

    @Test
    fun `right plays the next song and left the one before`() {
        val config = GestureConfig()
        assertEquals(GestureAction.NEXT, config.actionFor(PlayerGesture.RIGHT))
        assertEquals(GestureAction.PREVIOUS, config.actionFor(PlayerGesture.LEFT))
    }

    @Test
    fun `a gesture that is off does nothing and keeps its action`() {
        val config = GestureConfig().assign(PlayerGesture.UP, GestureAction.FAVORITE).enable(PlayerGesture.UP, false)
        assertEquals(GestureAction.NONE, config.actionFor(PlayerGesture.UP))
        assertEquals(GestureAction.FAVORITE, GestureConfig.decode(config.encode()).assigned(PlayerGesture.UP))
        assertEquals(GestureAction.NONE, GestureConfig.decode(config.encode()).actionFor(PlayerGesture.UP))
    }

    @Test
    fun `damaged text gives the defaults`() {
        assertEquals(GestureAction.NEXT, GestureConfig.decode("RIGHT,xyz;;nonsense").actionFor(PlayerGesture.RIGHT))
    }

    @Test
    fun `the longer side decides the swipe`() {
        assertEquals(PlayerGesture.RIGHT, swipeOf(100f, 40f, 72f))
        assertEquals(PlayerGesture.UP, swipeOf(40f, -100f, 72f))
        assertNull(swipeOf(20f, 30f, 72f))
    }
}
