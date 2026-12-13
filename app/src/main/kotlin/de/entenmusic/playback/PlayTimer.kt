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

/**
 * Counts how long each song really played, pauses and buffering left out. No Android types and no
 * clock of its own, the caller says what time it is, so the rules can be tested.
 *
 * A song that comes again (repeat) is a new play. Seeking is not looked at: time spent is the
 * time the song was playing, not how far it got.
 */
class PlayTimer {

    /** A play that is over. */
    data class Finished(val songId: String, val millis: Long)

    private var songId: String? = null
    private var playingSince: Long? = null
    private var accumulated = 0L

    /**
     * The song changed to [newId], `null` when there is none now. Counting goes on for the new song
     * when the player was playing.
     *
     * @return the play of the song before, `null` when there was none
     */
    fun songChanged(newId: String?, now: Long): Finished? {
        // The player keeps playing across the change, it says nothing more about it
        val wasPlaying = playingSince != null
        val finished = finish(now)
        songId = newId
        if (wasPlaying && newId != null) playingSince = now
        return finished
    }

    /** Playback started or stopped, buffering counts as stopped. */
    fun playingChanged(isPlaying: Boolean, now: Long) {
        if (isPlaying) {
            if (playingSince == null && songId != null) playingSince = now
        } else {
            playingSince?.let { accumulated += (now - it).coerceAtLeast(0) }
            playingSince = null
        }
    }

    /** The play so far, without ending it, `null` when no song is current. */
    fun peek(now: Long): Finished? {
        val id = songId ?: return null
        val running = playingSince?.let { (now - it).coerceAtLeast(0) } ?: 0L
        return Finished(id, accumulated + running)
    }

    /**
     * Ends the current play, the song stays the current one with nothing played of it yet.
     *
     * @return the play, `null` when no song is current
     */
    fun finish(now: Long): Finished? {
        playingChanged(false, now)
        val id = songId ?: return null
        val finished = Finished(id, accumulated)
        accumulated = 0
        return finished
    }
}
