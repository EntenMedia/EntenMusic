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

/**
 * Fading out the end of a song and fading in the start of the next one.
 *
 * The fade of one song. The crossfade between two songs uses it for the fade in of the next song,
 * the fading out of the old one is done by a short second player (see `PlaybackService`); when that
 * can't be used the song goes quiet at its end and the next one comes up after it.
 */
object SongFade {

    /** The choices in seconds, 0 is off. */
    val CHOICES = listOf(0, 3, 6, 10)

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
}
