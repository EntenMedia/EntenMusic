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

import de.entenmusic.debuglog.DebugLog // DEBUGLOG-TEMP
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import de.entenmusic.radio.StationListParser
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import co.touchlab.kermit.Logger
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/** A song the player can play. */
data class PlayableSong(
    val id: String,
    val title: String,
    val artists: List<String>,
    val artwork: Uri? = null,
    /** Where it plays from, `null` for a YouTube song, whose address is asked for when it plays. */
    val uri: Uri? = null,
)

/**
 * What the screens show of the player.
 *
 * @property hasMedia whether there is a song in the queue
 * @property isPlaying whether it plays or is about to, a pause button is shown then
 * @property error the code of the failure of the current song, `null` while it is fine
 */
data class PlayerState(
    val hasMedia: Boolean = false,
    /** The id of the current song, `null` when there is none. */
    val mediaId: String? = null,
    /** The cover's address when the song brought one. */
    val artwork: String? = null,
    val title: String? = null,
    val artist: String? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false,
    val repeat: Repeat = Repeat.OFF,
    val shuffle: Boolean = false,
    /** When the sleep timer ends in [android.os.SystemClock.elapsedRealtime], `0` while it is off. */
    val sleepEndsAt: Long = 0,
    /** The sleep timer waits for the end of the song that plays. */
    val sleepAtTrackEnd: Boolean = false,
    val speed: Float = 1f,
    val pitch: Float = 1f,
    val skipSilence: Boolean = false,
    val error: String? = null,
    /** The songs from just before the current one to a few dozen after it, see [QueueEntry]. */
    val queue: List<QueueEntry> = emptyList(),
    /** Where the current song is in the whole queue. */
    val queueIndex: Int = 0,
    /** How many songs the queue holds. */
    val queueSize: Int = 0,
)

/** A song of the queue, as the strip of the next songs shows it. [index] is its place in the queue. */
data class QueueEntry(val index: Int, val id: String, val title: String, val artist: String, val artwork: String? = null)

/**
 * The screens' way to the player in [PlaybackService]. It connects while the app is in front
 * ([connect] and [disconnect] follow the activity), so the service is not held when nothing is
 * shown or playing. Commands given before it is connected wait for it. Use it on the main thread.
 */
class PlayerConnection(private val context: Context) {

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val _playStarted = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Emits when a screen starts a queue, the app then shows the player. */
    val playStarted: SharedFlow<Unit> = _playStarted.asSharedFlow()

    private var future: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private val waiting = ArrayList<(MediaController) -> Unit>()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = publish(player)
    }

    private val controllerListener = object : MediaController.Listener {
        override fun onExtrasChanged(controller: MediaController, extras: Bundle) = publish(controller)
    }

    fun connect() {
        if (future != null) return

        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val connecting = MediaController.Builder(context, token).setListener(controllerListener).buildAsync()
        future = connecting
        connecting.addListener({
            val connected = try {
                connecting.get()
            } catch (e: Exception) {
                Logger.w(e, TAG) { "Couldn't connect to the player" }
                if (future === connecting) future = null
                return@addListener
            }
            controller = connected
            connected.addListener(listener)
            publish(connected)
            waiting.forEach { it(connected) }
            waiting.clear()
        }, ContextCompat.getMainExecutor(context))
    }

    fun disconnect() {
        controller?.removeListener(listener)
        future?.let { MediaController.releaseFuture(it) }
        future = null
        controller = null
        waiting.clear()
        _state.value = PlayerState()
    }

    /** Plays [songs] as the queue, starting with the one at [startIndex]. */
    fun play(songs: List<PlayableSong>, startIndex: Int) {
        if (songs.isEmpty()) return

        val items = songs.map { it.toMediaItem() }
        _playStarted.tryEmit(Unit)
        run {
            it.setMediaItems(items, startIndex.coerceIn(songs.indices), C.TIME_UNSET)
            it.prepare()
            it.play()
        }
    }

    /** Where the current song is and how long it is in milliseconds, the length `0` while unknown. */
    fun progress(): Pair<Long, Long> {
        val connected = controller ?: return 0L to 0L
        return connected.currentPosition.coerceAtLeast(0) to connected.duration.coerceAtLeast(0)
    }

    fun seekTo(positionMs: Long) = run { it.seekTo(positionMs) }

    /** Jumps [deltaMs] forward, back when negative, never out of the song. */
    fun seekBy(deltaMs: Long) = run {
        val length = it.duration.takeIf { duration -> duration > 0 } ?: Long.MAX_VALUE
        it.seekTo((it.currentPosition + deltaMs).coerceIn(0, length))
    }

    /** Plays the song at [index] of the queue. */
    fun skipTo(index: Int) = run { it.seekToDefaultPosition(index) }

    /** The whole queue, at most [QUEUE_PAGE_MAX] songs, empty while the player isn't connected. */
    fun fullQueue(): List<QueueEntry> {
        val connected = controller ?: return emptyList()
        return (0 until minOf(connected.mediaItemCount, QUEUE_PAGE_MAX)).map { position ->
            val item = connected.getMediaItemAt(position)
            QueueEntry(
                position,
                item.mediaId,
                item.mediaMetadata.title?.toString().orEmpty(),
                item.mediaMetadata.artist?.toString().orEmpty(),
                item.mediaMetadata.artworkUri?.toString(),
            )
        }
    }

    /** Takes the song at [index] out of the queue, the one that plays stays. */
    fun removeFromQueue(index: Int) = run {
        if (index in 0 until it.mediaItemCount && index != it.currentMediaItemIndex) it.removeMediaItem(index)
    }

    /** Moves the song at [from] to the place [to]. */
    fun moveInQueue(from: Int, to: Int) = run {
        if (from in 0 until it.mediaItemCount && to in 0 until it.mediaItemCount && from != to) it.moveMediaItem(from, to)
    }

    /** Removes every song after the one that plays. */
    fun clearUpcoming() = run {
        val first = it.currentMediaItemIndex + 1
        if (first < it.mediaItemCount) it.removeMediaItems(first, it.mediaItemCount)
    }

    /** Moves the song at [index] of the queue right behind the one that plays, so it comes next. */
    fun moveToNext(index: Int) = run {
        val target = it.currentMediaItemIndex + 1
        if (index > target && index < it.mediaItemCount) it.moveMediaItem(index, target)
    }

    /** Puts [song] right after the one that plays. */
    fun playNext(song: PlayableSong) = enqueue(song, next = true)

    /** Puts [song] at the end of the queue. */
    fun addToQueue(song: PlayableSong) = enqueue(song, next = false)

    private fun enqueue(song: PlayableSong, next: Boolean) {
        val item = song.toMediaItem()
        run {
            if (it.mediaItemCount == 0) {
                it.setMediaItem(item)
                it.prepare()
                it.play()
            } else {
                it.addMediaItem(if (next) it.currentMediaItemIndex + 1 else it.mediaItemCount, item)
            }
        }
    }

    fun pausePlayback() = run { it.pause() }

    fun resumePlayback() = run { it.play() }

    fun togglePlayback() = run { if (it.playWhenReady) it.pause() else it.play() }

    /** Off, whole playlist, the song once more, the song endlessly, see [Repeat]. */
    fun cycleRepeat() = run { controller ->
        val once = controller.sessionExtras.getBoolean(EXTRA_REPEAT_ONCE)
        val next = Repeat.of(controller.repeatMode, once).next()
        // The service sets it, it alone knows the single repeat
        val args = Bundle().apply { putInt(ARG_REPEAT, next.ordinal) }
        controller.sendCustomCommand(SessionCommand(COMMAND_SET_REPEAT, Bundle.EMPTY), args)
    }

    /** Sets the sleep timer, `0` minutes turns it off. */
    fun setSleepTimer(minutes: Int) = run { controller ->
        val args = Bundle().apply { putInt(ARG_SLEEP_MINUTES, minutes) }
        controller.sendCustomCommand(SessionCommand(COMMAND_SET_SLEEP, Bundle.EMPTY), args)
    }

    /** Sets speed and pitch (1 is as the song is) and the skipping of silences. */
    fun setTempo(speed: Float, pitch: Float, skipSilence: Boolean) = run { controller ->
        val args = Bundle().apply {
            putFloat(ARG_SPEED, speed)
            putFloat(ARG_PITCH, pitch)
            putBoolean(ARG_SKIP_SILENCE, skipSilence)
        }
        controller.sendCustomCommand(SessionCommand(COMMAND_SET_TEMPO, Bundle.EMPTY), args)
    }

    fun toggleShuffle() = run { it.shuffleModeEnabled = !it.shuffleModeEnabled }

    fun next() = run { it.seekToNextMediaItem() }

    fun previous() = run { it.seekToPrevious() }

    private fun run(command: (MediaController) -> Unit) {
        val connected = controller
        if (connected != null) {
            command(connected)
        } else {
            waiting += command
            connect()
        }
    }

    private fun publish(player: Player) {
        val metadata = player.mediaMetadata
        val state = player.playbackState
        DebugLog.change( // DEBUGLOG-TEMP
            "controller", // DEBUGLOG-TEMP
            "item=${player.currentMediaItem?.mediaId} state=$state playWhenReady=${player.playWhenReady} " + // DEBUGLOG-TEMP
                "error=${player.playerError?.errorCodeName}", // DEBUGLOG-TEMP
            "PlayerConnection", // DEBUGLOG-TEMP
        ) // DEBUGLOG-TEMP
        _state.value = PlayerState(
            hasMedia = player.currentMediaItem != null,
            mediaId = player.currentMediaItem?.mediaId,
            artwork = metadata.artworkUri?.toString(),
            title = metadata.title?.toString(),
            artist = metadata.artist?.toString(),
            isPlaying = player.playWhenReady &&
                    state != Player.STATE_IDLE && state != Player.STATE_ENDED,
            isBuffering = state == Player.STATE_BUFFERING,
            hasPrevious = player.hasPreviousMediaItem(),
            hasNext = player.hasNextMediaItem(),
            repeat = Repeat.of(
                player.repeatMode,
                (player as? MediaController)?.sessionExtras?.getBoolean(EXTRA_REPEAT_ONCE) == true,
            ),
            shuffle = player.shuffleModeEnabled,
            sleepEndsAt = (player as? MediaController)?.sessionExtras?.getLong(EXTRA_SLEEP_ENDS_AT) ?: 0,
            sleepAtTrackEnd = (player as? MediaController)?.sessionExtras?.getBoolean(EXTRA_SLEEP_TRACK_END) == true,
            speed = (player as? MediaController)?.sessionExtras?.getFloat(EXTRA_SPEED, 1f) ?: 1f,
            pitch = (player as? MediaController)?.sessionExtras?.getFloat(EXTRA_PITCH, 1f) ?: 1f,
            skipSilence = (player as? MediaController)?.sessionExtras?.getBoolean(EXTRA_SKIP_SILENCE) == true,
            queueIndex = player.currentMediaItemIndex,
            queueSize = player.mediaItemCount,
            queue = queueWindow(player),
            error = player.playerError?.let { failure ->
                // The code says what kind of failure it is, the message why (the controller gets no cause)
                listOfNotNull(failure.errorCodeName, failure.message?.take(120)).joinToString(": ")
            },
        )
    }

    /** Only a window around the song: a queue may hold a thousand radio stations. */
    private fun queueWindow(player: Player): List<QueueEntry> {
        val current = player.currentMediaItemIndex
        val first = (current - 1).coerceAtLeast(0)
        val last = minOf(player.mediaItemCount, current + 1 + QUEUE_SHOWN)
        val entries = mutableListOf<QueueEntry>()
        for (position in first until last) {
            val item = player.getMediaItemAt(position)
            entries += QueueEntry(
                position,
                item.mediaId,
                item.mediaMetadata.title?.toString().orEmpty(),
                item.mediaMetadata.artist?.toString().orEmpty(),
            )
        }
        return entries
    }

    private companion object {
        const val TAG = "PlayerConnection"
    }
}

internal fun PlayableSong.toMediaItem(): MediaItem =
    MediaItem.Builder()
        .setMediaId(id)
        .setUri(uri ?: uriForId(id))
        // A station that is an HLS playlist is read by the HLS source, see RoutingMediaSourceFactory
        .setMimeType(if (uri != null && StationListParser.isHlsAddress(uri.toString())) MimeTypes.APPLICATION_M3U8 else null)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artists.joinToString(", "))
                .setArtworkUri(artwork)
                .build()
        )
        .build()

/** How many songs the queue page lists at most. */
private const val QUEUE_PAGE_MAX = 1000

/** How many songs after the current one the queue in [PlayerState] holds. */
private const val QUEUE_SHOWN = 500
