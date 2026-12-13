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

import co.touchlab.kermit.Logger
import de.entenmusic.radio.RadioIds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import de.entenmusic.debuglog.DebugLog // DEBUGLOG-TEMP
import me.knighthat.kreate3.database.repository.HistoryRepository
import me.knighthat.kreate3.database.repository.UserSongRepository
import kotlin.time.Duration.Companion.milliseconds

/**
 * Writes the plays of the player into the user's history, the source of the statistics and of what
 * the AI knows of the taste. A song heard for less than [MIN_PLAYED_MILLIS] is a skip, not a play,
 * and is not written. Radio is never written. A song that is not stored in the database is not written either, the
 * history only links to stored songs. A written song also gets a library entry, without it the history can't list it.
 */
class PlayRecorder(
    private val history: HistoryRepository,
    private val userSongs: UserSongRepository,
    private val scope: CoroutineScope,
    private val scrobbler: de.entenmusic.scrobble.ListenBrainzScrobbler? = null,
) {

    /** The row written for the play going on, set once it passed [MIN_PLAYED_MILLIS], see [live]. */
    private var openId: Long? = null
    private var openSong: String? = null
    private var openWritten = 0L

    /** Time already in the row when a pause was resumed: the pieces of one listen are one entry. */
    private var openBase = 0L

    /** The play written last, a resume after a pause continues it. */
    private var lastId: Long? = null
    private var lastSong: String? = null
    private var lastTotal = 0L
    private var lastAt = 0L
    private val lock = Mutex()

    /** Whether [songId] goes on with the entry written last: same song, a short pause, not played to its end. */
    private suspend fun continuesLast(songId: String): Boolean {
        if (lastSong != songId || lastId == null) return false
        if (System.currentTimeMillis() - lastAt > RESUME_WINDOW_MILLIS) return false
        val duration = runCatching { userSongs.find(songId).first()?.duration?.inWholeMilliseconds }.getOrNull()
        return duration == null || lastTotal < duration * 85 / 100
    }

    private fun wrote(id: Long, songId: String, total: Long) {
        lastId = id
        lastSong = songId
        lastTotal = total
        lastAt = System.currentTimeMillis()
    }

    /**
     * The play going on, called every few seconds while a song plays. Once it passed
     * [MIN_PLAYED_MILLIS] it is written at once, so the history shows it while the song still plays,
     * and its time is brought up to date every [LIVE_UPDATE_MILLIS]. [record] closes it at the end.
     */
    fun live(current: PlayTimer.Finished?) {
        if (current == null || current.millis < MIN_PLAYED_MILLIS || RadioIds.isRadio(current.songId)) return
        scope.launch {
            lock.withLock {
                try {
                    if (openSong != current.songId || openId == null) {
                        userSongs.update(current.songId) { it }
                        if (continuesLast(current.songId)) {
                            openId = lastId
                            openBase = lastTotal
                            history.updatePlay(openId!!, (openBase + current.millis).milliseconds)
                        } else {
                            openBase = 0
                            openId = history.recordPlay(current.songId, current.millis.milliseconds)
                        }
                        openSong = current.songId
                        openWritten = current.millis
                        wrote(openId!!, current.songId, openBase + current.millis)
                        DebugLog.i("History", "live ${current.songId} ${current.millis} ms") // DEBUGLOG-TEMP
                    } else if (current.millis - openWritten >= LIVE_UPDATE_MILLIS) {
                        history.updatePlay(openId!!, (openBase + current.millis).milliseconds)
                        openWritten = current.millis
                        wrote(openId!!, current.songId, openBase + current.millis)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Logger.w(e, "PlayRecorder") { "Live play of ${current.songId} not written" }
                }
            }
        }
    }

    fun record(finished: PlayTimer.Finished?) {
        if (finished != null && finished.millis >= MIN_PLAYED_MILLIS && !RadioIds.isRadio(finished.songId)) {
            scrobbler?.scrobble(finished.songId, finished.millis)
        }
        scope.launch {
            lock.withLock {
                val open = openId
                val openFor = openSong
                val base = openBase
                openBase = 0
                openId = null
                openSong = null
                if (finished == null || finished.millis < MIN_PLAYED_MILLIS) return@withLock
                // Radio is no music of the library, its titles never count into the statistics
                if (RadioIds.isRadio(finished.songId)) return@withLock
                try {
                    if (open != null && openFor == finished.songId) {
                        // Already in the history since it passed the minimum, only its time is final now
                        history.updatePlay(open, (base + finished.millis).milliseconds)
                        wrote(open, finished.songId, base + finished.millis)
                    } else if (continuesLast(finished.songId)) {
                        history.updatePlay(lastId!!, (lastTotal + finished.millis).milliseconds)
                        wrote(lastId!!, finished.songId, lastTotal + finished.millis)
                    } else {
                        // The history is read through the user's library (a play of a song that is not in it
                        // is never listed), so the song gets its library entry first, left as it is if it has one
                        userSongs.update(finished.songId) { it }
                        wrote(history.recordPlay(finished.songId, finished.millis.milliseconds), finished.songId, finished.millis)
                    }
                    DebugLog.i("History", "recorded ${finished.songId} ${finished.millis} ms") // DEBUGLOG-TEMP
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Logger.w(e, "PlayRecorder") { "Play of ${finished.songId} not recorded" }
                    DebugLog.e("History", "NOT recorded ${finished.songId}: ${e.javaClass.simpleName}: ${e.message}") // DEBUGLOG-TEMP
                }
            }
        }
    }

    companion object {
        const val MIN_PLAYED_MILLIS = 10_000L
        const val LIVE_UPDATE_MILLIS = 15_000L
        const val RESUME_WINDOW_MILLIS = 10 * 60_000L
    }
}
