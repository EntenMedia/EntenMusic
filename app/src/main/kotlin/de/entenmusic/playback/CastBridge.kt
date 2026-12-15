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

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaSeekOptions
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.common.images.WebImage
import de.entenmusic.debuglog.DebugLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

/**
 * Plays the queue on a Chromecast. The player in the service stays the owner of the queue, the
 * notification and the history, it keeps running without sound ([onActive] mutes it) and the
 * song it is at is what the Cast device plays: when the song changes, the Cast device is told
 * the new stream, play, pause and seek are passed on. The stream address is the one the phone
 * asked YouTube for; YouTube binds it to the network, so the Cast device has to be in the same
 * network (or at least behind the same public address).
 */
internal class CastBridge(
    private val context: Context,
    private val player: ExoPlayer,
    private val picker: StreamPicker,
    private val scope: CoroutineScope,
    private val onActive: (Boolean) -> Unit,
) {
    private var session: CastSession? = null
    private var loading: Job? = null

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = load()

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            val remote = session?.remoteMediaClient ?: return
            if (playWhenReady) remote.play() else remote.pause()
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            if (reason != Player.DISCONTINUITY_REASON_SEEK) return
            session?.remoteMediaClient?.seek(MediaSeekOptions.Builder().setPosition(newPosition.positionMs).build())
        }
    }

    private val sessionListener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarted(session: CastSession, sessionId: String) = attach(session)
        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) = attach(session)
        override fun onSessionEnding(session: CastSession) = Unit
        override fun onSessionEnded(session: CastSession, error: Int) = detach()
        override fun onSessionSuspended(session: CastSession, reason: Int) = detach()
        override fun onSessionStarting(session: CastSession) = Unit
        override fun onSessionStartFailed(session: CastSession, error: Int) {
            DebugLog.w("Cast", "session start failed: $error") // DEBUGLOG-TEMP
        }
        override fun onSessionResuming(session: CastSession, sessionId: String) = Unit
        override fun onSessionResumeFailed(session: CastSession, error: Int) = detach()
    }

    /** Starts to watch for a Cast session; without Google Play services nothing happens. */
    fun start() {
        try {
            CastContext.getSharedInstance(context, Executors.newSingleThreadExecutor())
                .addOnSuccessListener { cast ->
                    cast.sessionManager.addSessionManagerListener(sessionListener, CastSession::class.java)
                    cast.sessionManager.currentCastSession?.let(::attach)
                }
                .addOnFailureListener { DebugLog.w("Cast", "unavailable: ${it.message}") } // DEBUGLOG-TEMP
        } catch (e: Exception) {
            DebugLog.w("Cast", "unavailable: ${e.message}") // DEBUGLOG-TEMP
        }
    }

    fun release() {
        loading?.cancel()
        try {
            CastContext.getSharedInstance()?.sessionManager?.removeSessionManagerListener(sessionListener, CastSession::class.java)
        } catch (_: Exception) {
        }
        detach()
    }

    private fun attach(newSession: CastSession) {
        if (session === newSession) return
        session = newSession
        player.addListener(playerListener)
        onActive(true)
        load()
    }

    private fun detach() {
        if (session == null) return
        loading?.cancel()
        player.removeListener(playerListener)
        session?.remoteMediaClient?.stop()
        session = null
        onActive(false)
    }

    private fun load() {
        val item = player.currentMediaItem ?: return
        val id = item.mediaId
        if (!SongIds.isYouTube(id)) return
        val position = player.currentPosition
        val play = player.playWhenReady
        loading?.cancel()
        loading = scope.launch {
            val stream = try {
                withContext(Dispatchers.IO) { picker.pick(id) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                DebugLog.w("Cast", "no stream for $id: ${e.message}") // DEBUGLOG-TEMP
                return@launch
            }
            val meta = MediaMetadata(MediaMetadata.MEDIA_TYPE_MUSIC_TRACK).apply {
                putString(MediaMetadata.KEY_TITLE, item.mediaMetadata.title?.toString().orEmpty())
                putString(MediaMetadata.KEY_ARTIST, item.mediaMetadata.artist?.toString().orEmpty())
                // The TV can only load a cover from the internet, so a local address never goes
                // there; a YouTube song then shows the picture YouTube keeps for its video
                val art = item.mediaMetadata.artworkUri?.takeIf { it.scheme == "https" || it.scheme == "http" }
                    ?: id.takeIf { Regex("[A-Za-z0-9_-]{11}").matches(it) }
                        ?.let { android.net.Uri.parse("https://i.ytimg.com/vi/$it/hqdefault.jpg") }
                art?.let { addImage(WebImage(it)) }
                item.mediaMetadata.albumTitle?.toString()?.takeIf { it.isNotBlank() }
                    ?.let { putString(MediaMetadata.KEY_ALBUM_TITLE, it) }
            }
            val info = MediaInfo.Builder(stream.url)
                .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
                .setContentType(stream.mimeType ?: "audio/mp4")
                .setMetadata(meta)
                .build()
            session?.remoteMediaClient?.load(
                MediaLoadRequestData.Builder().setMediaInfo(info).setAutoplay(play).setCurrentTime(position).build(),
            )
            DebugLog.i("Cast", "load $id ${stream.mimeType} at $position") // DEBUGLOG-TEMP
        }
    }
}
