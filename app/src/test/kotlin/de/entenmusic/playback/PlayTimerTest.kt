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

class PlayTimerTest {

    private val timer = PlayTimer()

    @Test
    fun `only the time it was playing counts`() {
        timer.songChanged("a", 0)
        timer.playingChanged(true, 1_000)
        timer.playingChanged(false, 31_000)
        timer.playingChanged(true, 100_000)

        assertEquals(PlayTimer.Finished("a", 30_000 + 5_000), timer.songChanged("b", 105_000))
    }

    @Test
    fun `a change of song ends the play of the song before`() {
        timer.songChanged("a", 0)
        timer.playingChanged(true, 0)

        assertEquals(PlayTimer.Finished("a", 40_000), timer.songChanged("b", 40_000))
        assertEquals(PlayTimer.Finished("b", 20_000), timer.songChanged("c", 60_000))
    }

    @Test
    fun `a song that comes again is a new play`() {
        timer.songChanged("a", 0)
        timer.playingChanged(true, 0)
        assertEquals(PlayTimer.Finished("a", 10_000), timer.songChanged("a", 10_000))
        assertEquals(PlayTimer.Finished("a", 5_000), timer.finish(15_000))
    }

    @Test
    fun `nothing current means nothing to end`() {
        assertNull(timer.finish(5_000))
        assertNull(timer.songChanged(null, 6_000))
    }

    @Test
    fun `playing without a song counts nothing`() {
        timer.playingChanged(true, 0)
        timer.songChanged("a", 10_000)
        assertEquals(PlayTimer.Finished("a", 0), timer.finish(20_000))
    }

    @Test
    fun `pausing twice does not count twice`() {
        timer.songChanged("a", 0)
        timer.playingChanged(true, 0)
        timer.playingChanged(false, 10_000)
        timer.playingChanged(false, 50_000)
        assertEquals(PlayTimer.Finished("a", 10_000), timer.finish(60_000))
    }

    @Test
    fun `peek shows the play so far and ends nothing`() {
        val timer = PlayTimer()
        timer.songChanged("a", 0)
        timer.playingChanged(true, 1_000)
        assertEquals(PlayTimer.Finished("a", 4_000), timer.peek(5_000))
        assertEquals(PlayTimer.Finished("a", 9_000), timer.peek(10_000))
        assertEquals(PlayTimer.Finished("a", 9_000), timer.finish(10_000))
    }
}
