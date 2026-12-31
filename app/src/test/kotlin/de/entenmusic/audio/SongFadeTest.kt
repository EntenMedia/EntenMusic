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
import org.junit.Assert.assertNull
import org.junit.Test

class SongFadeTest {

    private val song = 200_000L
    private val fade = 6_000L

    @Test
    fun theStartComesUpFromSilence() {
        assertEquals(0f, SongFade.gain(0, song, fade), 0.001f)
        assertEquals(0.5f, SongFade.gain(3_000, song, fade), 0.001f)
        assertEquals(1f, SongFade.gain(6_000, song, fade), 0.001f)
    }

    @Test
    fun theEndGoesDownToSilence() {
        assertEquals(1f, SongFade.gain(194_000, song, fade), 0.001f)
        assertEquals(0.5f, SongFade.gain(197_000, song, fade), 0.001f)
        assertEquals(0f, SongFade.gain(200_000, song, fade), 0.001f)
    }

    @Test
    fun theMiddleIsUntouched() {
        assertEquals(1f, SongFade.gain(100_000, song, fade), 0f)
    }

    @Test
    fun aShortSongFadesAtMostHalfEachWay() {
        // 8 s song, 10 s fade: 4 s up, 4 s down
        assertEquals(1f, SongFade.gain(4_000, 8_000, 10_000), 0.001f)
        assertEquals(0.5f, SongFade.gain(2_000, 8_000, 10_000), 0.001f)
    }

    @Test
    fun offOrWithoutDurationThereIsNoFade() {
        assertEquals(1f, SongFade.gain(0, song, 0), 0f)
        assertEquals(1f, SongFade.gain(5, 0, fade), 0f)
        assertNull(SongFade.msUntilFade(0, song, 0))
        assertNull(SongFade.msUntilFade(0, -9223372036854775807L, fade))
    }

    @Test
    fun theWaitUntilTheNextFadeIsKnown() {
        assertEquals(0L, SongFade.msUntilFade(1_000, song, fade))
        assertEquals(94_000L, SongFade.msUntilFade(100_000, song, fade))
        assertEquals(0L, SongFade.msUntilFade(195_000, song, fade))
    }

    @Test
    fun fadeOutOnlyDoesNotDipAfterCrossfade() {
        assertEquals(1f, SongFade.gainOut(0, song, fade), 0f)
        assertEquals(1f, SongFade.gainOut(4_500, song, fade), 0f)
        assertEquals(189_500L, SongFade.msUntilFadeOut(4_500, song, fade))
        assertEquals(0.5f, SongFade.gainOut(197_000, song, fade), 0.001f)
        assertEquals(0L, SongFade.msUntilFadeOut(195_000, song, fade))
        assertNull(SongFade.msUntilFadeOut(4_500, song, 0))
    }

    @Test
    fun crossfadeHandoffGuardsAgainstBackwardLoops() {
        assertEquals(SongFade.Handoff.START, SongFade.crossfadeHandoff(194_000, 194_000))
        assertEquals(SongFade.Handoff.START, SongFade.crossfadeHandoff(194_040, 194_000))
        assertEquals(SongFade.Handoff.WAIT, SongFade.crossfadeHandoff(193_900, 194_000))
        assertEquals(SongFade.Handoff.ABORT, SongFade.crossfadeHandoff(194_041, 194_000))
        assertEquals(SongFade.Handoff.ABORT, SongFade.crossfadeHandoff(194_750, 194_000))
        assertEquals(SongFade.Handoff.ABORT, SongFade.crossfadeHandoff(192_000, 194_000))
    }

    @Test
    fun equalPowerGainsKeepConstantPower() {
        val (outStart, inStart) = SongFade.equalPowerGains(0f)
        assertEquals(1f, outStart, 0.0001f)
        assertEquals(0f, inStart, 0.0001f)

        val (outMid, inMid) = SongFade.equalPowerGains(0.5f)
        assertEquals(1f, outMid * outMid + inMid * inMid, 0.0001f)

        val (outQuarter, inQuarter) = SongFade.equalPowerGains(0.25f)
        assertEquals(1f, outQuarter * outQuarter + inQuarter * inQuarter, 0.0001f)

        val (outEnd, inEnd) = SongFade.equalPowerGains(1f)
        assertEquals(0f, outEnd, 0.0001f)
        assertEquals(1f, inEnd, 0.0001f)
    }

    @Test
    fun combinedBoostPercentMirrorsMillibelGain() {
        assertEquals(100, SongFade.combinedBoostPercent(100, 0))
        assertEquals(150, SongFade.combinedBoostPercent(150, 0))
        assertEquals(158, SongFade.combinedBoostPercent(100, 400))
        assertEquals(200, SongFade.combinedBoostPercent(100, 602))
        assertEquals(100, SongFade.combinedBoostPercent(80, -100))
    }
}
