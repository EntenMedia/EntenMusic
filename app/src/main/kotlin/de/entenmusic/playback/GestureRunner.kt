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
import android.media.AudioManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import de.entenmusic.library.FavoritesViewModel
import de.entenmusic.radio.RadioIds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

/**
 * Carries out what playback can do by itself. The actions that open something of a screen (lyrics,
 * queue, "why this song", drive mode) are left to [onScreenAction].
 */
@Composable
fun gestureRunner(onScreenAction: (GestureAction) -> Unit = {}): (GestureAction) -> Unit {
    val player = koinInject<PlayerConnection>()
    val favorites = koinViewModel<FavoritesViewModel>()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return { action ->
        when (action) {
            GestureAction.NONE -> Unit
            GestureAction.NEXT -> player.next()
            GestureAction.PREVIOUS -> player.previous()
            GestureAction.TOGGLE -> player.togglePlayback()
            GestureAction.FORWARD -> player.seekBy(SEEK_STEP_MS)
            GestureAction.REWIND -> player.seekBy(-SEEK_STEP_MS)
            GestureAction.SHUFFLE -> player.toggleShuffle()
            GestureAction.REPEAT -> player.cycleRepeat()
            GestureAction.VOLUME_UP -> changeVolume(context, AudioManager.ADJUST_RAISE)
            GestureAction.VOLUME_DOWN -> changeVolume(context, AudioManager.ADJUST_LOWER)
            GestureAction.FAVORITE -> {
                val id = player.state.value.mediaId
                if (id != null && !RadioIds.isRadio(id)) scope.launch {
                    favorites.toggle(id, favorites.isFavorite(id).first())
                }
            }

            GestureAction.LYRICS, GestureAction.QUEUE, GestureAction.WHY, GestureAction.DRIVE -> onScreenAction(action)
        }
    }
}

private fun changeVolume(context: Context, direction: Int) {
    context.getSystemService(AudioManager::class.java)
        ?.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
}

private const val SEEK_STEP_MS = 10_000L
