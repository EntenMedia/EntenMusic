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

import kotlinx.coroutines.runBlocking
import me.knighthat.kreate3.provider.youtube.YouTubeStream
import java.io.IOException
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes

/** YouTube has no stream to play for the song, or none that can be read. */
class SongUnavailableException(songId: String) :
    IOException("YouTube has no playable stream for $songId")

/**
 * Chooses the stream the player reads a YouTube song from. The idea is Kreate's
 * `DataSourceResolver`, in a form without Android types so the rules can be tested:
 *
 * - A stream is asked for when the player opens the song, not when it is queued, YouTube's
 *   addresses expire.
 * - A stream is used again until [EXPIRY_MARGIN] before it expires, a seek then needs no request.
 * - A client that answers only a range of bytes at a time is skipped, the player reads to the
 *   end in one request and would stop after the first range.
 * - A client whose address YouTube refused ([refuse]) is left out of the next request. One that was
 *   refused for [AVOID_AFTER] songs is left out of every request from then on, so the next songs
 *   don't lose seconds on its refusal first. When nothing else answers it is asked again.
 *
 * Runs on the player's loading thread, so it blocks on [ask].
 *
 * @param ask the songs's stream without the clients in `refused`, `null` when there is none
 */
class StreamPicker(
    private val ask: suspend (songId: String, refused: Set<String>) -> YouTubeStream?,
    private val clock: Clock = Clock.System,
) {

    private class Known(val stream: YouTubeStream?, val refused: Set<String>)

    /** How often each client's address was refused since the app started. */
    private val refusals = HashMap<String, Int>()

    private fun avoided(): Set<String> = synchronized(known) {
        refusals.filterValues { it >= AVOID_AFTER }.keys.toSet()
    }

    /** What is known of the songs, the least recently read first. */
    private val known = object : LinkedHashMap<String, Known>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Known>) =
            size > MAX_KNOWN_SONGS
    }

    /** @throws SongUnavailableException when no client gave a stream that can be read */
    fun pick(songId: String): YouTubeStream {
        val remembered = synchronized(known) { known[songId] }
        remembered?.stream?.takeIf(::isFresh)?.let { return it }

        var refused = remembered?.refused.orEmpty()
        for (ignored in 1..MAX_ASKS) {
            val avoid = avoided()
            val stream = runBlocking {
                ask(songId, refused + avoid) ?: if (avoid.isNotEmpty()) ask(songId, refused) else null
            } ?: break
            if (stream.rangeSize != null) {
                refused = refused + stream.client
                continue
            }
            synchronized(known) { known[songId] = Known(stream, refused) }
            return stream
        }

        // The next try starts with every client again, a refusal may not last
        synchronized(known) { known.remove(songId) }
        throw SongUnavailableException(songId)
    }

    /** Drops what is known, the next [pick] asks again. For a change of the quality asked for. */
    fun forgetAll() {
        synchronized(known) { known.clear() }
    }

    /** What YouTube says of the loudness of [songId] from its last stream, `null` when unknown. */
    fun loudnessOf(songId: String): Double? =
        synchronized(known) { known[songId]?.stream?.loudnessDb }

    /**
     * YouTube refused the address of [songId], the next [pick] asks without the client that gave
     * it.
     */
    fun refuse(songId: String) {
        synchronized(known) {
            val current = known[songId] ?: return
            val client = current.stream?.client ?: return
            known[songId] = Known(null, current.refused + client)
            refusals[client] = (refusals[client] ?: 0) + 1
        }
    }

    private fun isFresh(stream: YouTubeStream): Boolean {
        val expiresAt = stream.expiresAt ?: return true
        return clock.now() < expiresAt - EXPIRY_MARGIN
    }

    private companion object {
        const val AVOID_AFTER = 2
        const val MAX_ASKS = 4
        const val MAX_KNOWN_SONGS = 32
        val EXPIRY_MARGIN = 10.minutes
    }
}
