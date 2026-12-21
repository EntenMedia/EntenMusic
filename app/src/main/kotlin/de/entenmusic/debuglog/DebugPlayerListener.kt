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
// DEBUGLOG-TEMP: part of the temporary log, see docs/DEBUGLOG_ENTFERNEN.md
package de.entenmusic.debuglog

import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks

/**
 * Logs what the player does: state, position and length at every change, the audio format that
 * plays, and a failure with its whole chain of causes. A song that stops after 30 seconds shows up
 * as the position and length at the moment it ends.
 */
internal class DebugPlayerListener : Player.Listener {

    override fun onEvents(player: Player, events: Player.Events) {
        val names = (0 until events.size()).map { eventName(events.get(it)) }
        if (names.none { it in LOGGED }) return
        DebugLog.i(
            "Player",
            "${names.joinToString("+")}: state=${stateName(player.playbackState)} playWhenReady=${player.playWhenReady} " +
                "item=${player.currentMediaItem?.mediaId} pos=${player.currentPosition} dur=${durationOf(player)} " +
                "buffered=${player.bufferedPosition} queue=${player.currentMediaItemIndex + 1}/${player.mediaItemCount}",
        )
    }

    // Why the player stopped without a tap of the user: audio focus lost, headphones out, another app, ...
    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        val why = when (reason) {
            Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST -> "USER_REQUEST"
            Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS -> "AUDIO_FOCUS_LOSS"
            Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY -> "AUDIO_BECOMING_NOISY"
            Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE -> "REMOTE"
            Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM -> "END_OF_MEDIA_ITEM"
            Player.PLAY_WHEN_READY_CHANGE_REASON_SUPPRESSED_TOO_LONG -> "SUPPRESSED_TOO_LONG"
            else -> reason.toString()
        }
        DebugLog.i("Player", "playWhenReady=$playWhenReady reason=$why")
    }

    override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
        DebugLog.i("Player", "suppression=$playbackSuppressionReason (0 none, 1 transient audio focus loss)")
    }

    override fun onPlayerError(error: PlaybackException) {
        val chain = generateSequence<Throwable>(error) { it.cause }.take(6)
            .joinToString(" <- ") { "${it.javaClass.simpleName}: ${it.message?.take(160)}" }
        DebugLog.e("PlayerError", "${error.errorCodeName} (${error.errorCode}) $chain")
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    override fun onTracksChanged(tracks: Tracks) {
        val audio = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }
            .flatMap { group -> (0 until group.length).filter { group.isTrackSelected(it) }.map { group.getTrackFormat(it) } }
        if (audio.isNotEmpty()) {
            DebugLog.i(
                "Player",
                "audio: " + audio.joinToString { "${it.sampleMimeType} ${it.bitrate / 1000} kbit/s ${it.sampleRate} Hz ${it.channelCount} ch" },
            )
        }
    }

    private fun durationOf(player: Player): String =
        if (player.duration == C.TIME_UNSET) "unknown" else player.duration.toString()

    private fun stateName(state: Int) = when (state) {
        Player.STATE_IDLE -> "IDLE"
        Player.STATE_BUFFERING -> "BUFFERING"
        Player.STATE_READY -> "READY"
        Player.STATE_ENDED -> "ENDED"
        else -> state.toString()
    }

    private fun eventName(event: Int) = when (event) {
        Player.EVENT_PLAYBACK_STATE_CHANGED -> "state"
        Player.EVENT_IS_PLAYING_CHANGED -> "playing"
        Player.EVENT_MEDIA_ITEM_TRANSITION -> "item"
        Player.EVENT_POSITION_DISCONTINUITY -> "jump"
        Player.EVENT_PLAYER_ERROR -> "error"
        Player.EVENT_PLAY_WHEN_READY_CHANGED -> "playWhenReady"
        else -> event.toString()
    }

    private companion object {
        val LOGGED = setOf("state", "playing", "item", "jump", "error", "playWhenReady")
    }
}
