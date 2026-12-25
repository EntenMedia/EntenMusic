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
package de.entenmusic.library

import de.entenmusic.playback.PlayableSong
import de.entenmusic.playback.PlayerConnection
import de.entenmusic.playback.Repeat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import me.knighthat.kreate3.provider.youtube.YouTubeProvider

/**
 * Keeps the player from running dry: when a YouTube song plays and no song follows it in the
 * queue (a single song from a search or a chart, the end of a list), songs like it are taken from
 * YouTube Music's radio of that song and put in the queue, so the user can go on swiping. It waits a
 * moment first, because a screen may be filling the queue itself, and does nothing while repeat
 * is on or when a song of its own was queued meanwhile.
 */
class AutoFollow(
    private val player: PlayerConnection,
    private val youTube: YouTubeProvider,
    private val store: SongStore,
    private val audio: de.entenmusic.audio.AudioSettings,
    private val userSongs: me.knighthat.kreate3.database.repository.UserSongRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** The song that songs were already added for, so skipping back and forth doesn't add them twice. */
    private var handled: String? = null

    init {
        scope.launch {
            player.state
                .map { Triple(it.mediaId, it.hasNext, it.repeat) }
                .distinctUntilChanged()
                .collectLatest { (mediaId, hasNext, repeat) ->
                    if (mediaId == null || hasNext || repeat != Repeat.OFF || !audio.state.value.endlessMix || !YOUTUBE_ID.matches(mediaId)) return@collectLatest
                    delay(SETTLE_MS)
                    if (handled == mediaId) return@collectLatest
                    // Only if nothing was queued meanwhile
                    if (!audio.state.value.endlessMix) return@collectLatest
                    val now = player.state.value
                    if (now.mediaId != mediaId || now.hasNext) return@collectLatest
                    handled = mediaId
                    try {
                        // Songs the person marked as not liked are not queued
                        val disliked = userSongs.listDislikedIds()
                        val songs = youTube.radio(mediaId).items.map { it.song }
                            .filter { it.song.id != mediaId && it.song.id !in disliked }
                            .take(MAX_ADDED)
                        songs.forEach { runCatching { store.store(it) } }
                        songs.forEach {
                            player.addToQueue(
                                PlayableSong(
                                    id = it.song.id,
                                    title = it.song.name ?: it.song.id,
                                    artists = it.artists.mapNotNull { artist -> artist.name },
                                    artwork = it.song.thumbnail ?: it.album?.thumbnail,
                                )
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // No songs like it now; it is tried again when the song comes up the next time
                        handled = null
                    }
                }
        }
    }

    private companion object {
        const val SETTLE_MS = 2_500L
        const val MAX_ADDED = 15
        val YOUTUBE_ID = Regex("[A-Za-z0-9_-]{11}")
    }
}
