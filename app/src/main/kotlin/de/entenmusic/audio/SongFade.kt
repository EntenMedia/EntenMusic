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

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Fading out the end of a song and fading in the start of the next one.
 *
 * The fade of one song. The crossfade between two songs uses equal-power gains while the old song
 * fades out on a short second player (see `PlaybackService`); when that can't be used the song
 * goes quiet at its end and the next one comes up after it.
 */
object SongFade {

    /** The choices in seconds, 0 is off. */
    val CHOICES = listOf(0, 3, 6, 10)

    /** Whether a prepared crossfade tail can start immediately, wait briefly, or must abort. */
    enum class Handoff { START, WAIT, ABORT }

    /** A fade is never longer than half the song, so a short song doesn't fade all through. */
    private fun effective(durationMs: Long, fadeMs: Long) = minOf(fadeMs, durationMs / 2)

    /** The volume factor, 1 outside the fades. */
    fun gain(positionMs: Long, durationMs: Long, fadeMs: Long): Float {
        val fade = effective(durationMs, fadeMs)
        if (fade <= 0 || durationMs <= 0) return 1f
        val fadeIn = positionMs.toFloat() / fade
        val fadeOut = (durationMs - positionMs).toFloat() / fade
        return minOf(fadeIn, fadeOut, 1f).coerceIn(0f, 1f)
    }

    /**
     * Volume factor for a song that already faded in through a crossfade: stays at 1 until the end
     * fade starts, then ramps down to 0.
     */
    fun gainOut(positionMs: Long, durationMs: Long, fadeMs: Long): Float {
        val fade = effective(durationMs, fadeMs)
        if (fade <= 0 || durationMs <= 0) return 1f
        val fadeOut = (durationMs - positionMs).toFloat() / fade
        return minOf(fadeOut, 1f).coerceIn(0f, 1f)
    }

    /**
     * How long it is until the volume has to change, `0` when it has to now, `null` when a fade
     * is off or can't be told (no duration, as with radio).
     */
    fun msUntilFade(positionMs: Long, durationMs: Long, fadeMs: Long): Long? {
        val fade = effective(durationMs, fadeMs)
        if (fade <= 0 || durationMs <= 0) return null
        if (positionMs < fade) return 0
        val endStarts = durationMs - fade
        return if (positionMs >= endStarts) 0 else endStarts - positionMs
    }

    /**
     * Like [msUntilFade], but ignores the opening fade-in for a song that already entered via
     * crossfade, preventing a second dip and fade-in after the crossfade finishes.
     */
    fun msUntilFadeOut(positionMs: Long, durationMs: Long, fadeMs: Long): Long? {
        val fade = effective(durationMs, fadeMs)
        if (fade <= 0 || durationMs <= 0) return null
        val endStarts = durationMs - fade
        return if (positionMs >= endStarts) 0 else endStarts - positionMs
    }

    /**
     * Decides if the crossfade tail at [tailPosMs] lines up with the main player at [playerPosMs].
     * A tail lagging behind by more than [maxBackwardDriftMs] is aborted instead of seeking back
     * and repeating audio; one slightly ahead waits until the main player catches up.
     */
    fun crossfadeHandoff(
        playerPosMs: Long,
        tailPosMs: Long,
        maxBackwardDriftMs: Long = 40L,
        maxAheadWaitMs: Long = 1_500L,
    ): Handoff {
        val drift = playerPosMs - tailPosMs
        return when {
            drift < 0 -> if (-drift <= maxAheadWaitMs) Handoff.WAIT else Handoff.ABORT
            drift <= maxBackwardDriftMs -> Handoff.START
            else -> Handoff.ABORT
        }
    }

    /** Equal-power crossfade gains `(outgoing, incoming)` for normalized [progress] in `0..1`. */
    fun equalPowerGains(progress: Float): Pair<Float, Float> {
        val t = progress.coerceIn(0f, 1f)
        val angle = t * (PI.toFloat() / 2f)
        return cos(angle).coerceIn(0f, 1f) to sin(angle).coerceIn(0f, 1f)
    }

    /**
     * Combines the user's software boost percent with a loudness enhancer gain in millibels so an
     * isolated crossfade player keeps the same perceived loudness without sharing an audio session.
     */
    fun combinedBoostPercent(userBoostPercent: Int, levelBoostMb: Int): Int {
        val base = userBoostPercent.coerceAtLeast(100)
        val mb = levelBoostMb.coerceAtLeast(0)
        if (mb == 0) return base
        return (base * 10.0.pow(mb / 2000.0)).roundToInt().coerceAtLeast(base)
    }
}
