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

package de.entenmusic.widget

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import de.entenmusic.R
import de.entenmusic.playback.PlayableSong
import de.entenmusic.playback.PlayerConnection
import de.entenmusic.radio.RadioIds
import de.entenmusic.radio.RadioStation
import de.entenmusic.radio.RadioStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import me.knighthat.kreate3.database.repository.PlaylistRepository
import me.knighthat.kreate3.database.repository.SongRepository
import org.koin.android.ext.android.inject

/**
 * What the buttons of the widgets that need more than a media key do: play a playlist, start or
 * switch a radio station. It has no screen, it only gives the player its order and closes. Only the
 * app's own widgets can start it, it is not exported.
 */
class WidgetActionActivity : ComponentActivity() {

    private val playlists: PlaylistRepository by inject()
    private val songRepo: SongRepository by inject()
    private val radio: RadioStore by inject()

    // Its own connection: closing it must not cut the one of a screen that is open
    private val player by lazy { PlayerConnection(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val action = intent?.action
        lifecycleScope.launch {
            try {
                player.connect()
                when (action) {
                    ACTION_PLAY_PLAYLIST -> playPlaylist(intent.getLongExtra(EXTRA_PLAYLIST, -1L))
                    ACTION_RADIO -> radio(intent.getIntExtra(EXTRA_STEP, 0))
                    ACTION_PICK_RADIO -> pickRadio()
                }
                // Gives the order time to reach the player before the connection goes
                delay(CLOSE_DELAY_MS)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                // Nothing to do, the widget stays as it was
            } finally {
                player.disconnect()
                finish()
            }
        }
    }

    private suspend fun playPlaylist(id: Long) {
        if (id < 0) return
        val songs = playlists.songsInOrder(id).first()
        if (songs.isEmpty()) return
        val artists = songRepo.sourceValues(songs.map { it.id }).associate { it.song.id to it.artists.mapNotNull { artist -> artist.name } }
        player.play(
            songs.map { PlayableSong(it.id, it.name ?: it.id, artists[it.id].orEmpty(), artwork = it.thumbnail) },
            0,
        )
    }

    /** [step] is -1 for the station before, 1 for the next, 0 for play or pause. */
    private suspend fun radio(step: Int) {
        // Short wait so that the player can say what it plays
        delay(STATE_WAIT_MS)
        val state = player.state.value
        val radioPlays = RadioIds.isRadio(state.mediaId)
        if (step == 0 && radioPlays) {
            player.togglePlayback()
            return
        }
        val all = radio.stations.value
        val list = all.filter { it.favorite }.ifEmpty { all }
        if (list.isEmpty()) {
            noStations()
            return
        }
        val last = if (radioPlays) state.mediaId?.removePrefix(RadioIds.PREFIX) else RadioWidget.lastStation(this)
        val current = list.indexOfFirst { it.id == last }
        val target = when {
            step == 0 -> if (current >= 0) current else 0
            current < 0 -> if (step > 0) 0 else list.lastIndex
            else -> (current + step + list.size) % list.size
        }
        player.play(list.map { it.playable() }, target)
    }

    /** Nothing saved to choose from: the app opens, there the stations are searched and saved. */
    private fun noStations() {
        Toast.makeText(applicationContext, R.string.widget_radio_none, Toast.LENGTH_LONG).show()
        startActivity(Intent(this, de.entenmusic.MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Lets the person choose one of the saved stations (favorites first) and plays it. */
    private suspend fun pickRadio() {
        val all = radio.stations.value
        if (all.isEmpty()) {
            noStations()
            return
        }
        val list = all.sortedByDescending { it.favorite }
        val choice = kotlinx.coroutines.CompletableDeferred<Int>()
        val dialog = android.app.AlertDialog.Builder(this)
            .setTitle(R.string.widget_radio_pick)
            .setItems(list.map { it.name }.toTypedArray()) { _, which -> choice.complete(which) }
            .setOnCancelListener { choice.complete(-1) }
            .create()
        dialog.show()
        val which = try {
            choice.await()
        } finally {
            dialog.dismiss()
        }
        if (which < 0) return
        player.play(list.map { it.playable() }, which)
    }

    private fun RadioStation.playable() =
        PlayableSong(RadioIds.of(id), name, emptyList(), artwork = favicon?.toUri(), uri = url.toUri())

    companion object {
        const val ACTION_PLAY_PLAYLIST = "de.entenmusic.widget.PLAY_PLAYLIST"
        const val ACTION_RADIO = "de.entenmusic.widget.RADIO"
        const val ACTION_PICK_RADIO = "de.entenmusic.widget.PICK_RADIO"
        const val EXTRA_PLAYLIST = "playlist"
        const val EXTRA_STEP = "step"
        private const val CLOSE_DELAY_MS = 1_500L
        private const val STATE_WAIT_MS = 600L

        fun intent(context: Context, action: String): Intent =
            Intent(context, WidgetActionActivity::class.java).setAction(action)
    }
}
