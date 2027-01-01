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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.entenmusic.R
import de.entenmusic.ente.EnteViewModel
import de.entenmusic.library.FavoritesViewModel
import de.entenmusic.radio.RadioIds
import de.entenmusic.ui.VoiceButton
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

/**
 * Drive mode: the title in large letters, large buttons and nothing else, the screen stays on.
 * The gestures of the player work on the whole area above the buttons.
 */
@Composable
fun DriveScreen(onBack: () -> Unit) {
    val player = koinInject<PlayerConnection>()
    val favorites = koinViewModel<FavoritesViewModel>()
    val ente = koinViewModel<EnteViewModel>()
    val state by player.state.collectAsStateWithLifecycle()
    val enteState by ente.state.collectAsStateWithLifecycle()
    val gestures by koinInject<GestureSettings>().config.collectAsStateWithLifecycle()
    val run = gestureRunner()
    val id = state.mediaId

    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    // A wish spoken here is played at once
    LaunchedEffect(enteState.wishAutoPlay) {
        if (enteState.wishAutoPlay) ente.playWish(player)
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.safeDrawingPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text(stringResource(R.string.drive_exit), style = MaterialTheme.typography.titleMedium)
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .playerGestures { run(gestures.actionFor(it)) },
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    if (state.hasMedia) state.title.orEmpty() else stringResource(R.string.player_nothing),
                    style = MaterialTheme.typography.headlineLarge,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    state.artist.orEmpty(),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                // What the Ente answered to the last spoken wish
                val answer = if (enteState.wishWorking) stringResource(R.string.ente_loading) else enteState.wishReply
                if (answer != null) Text(
                    answer,
                    color = MaterialTheme.colorScheme.tertiary,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val size = Modifier.weight(1f).height(112.dp)
                FilledTonalButton(onClick = player::previous, modifier = size) {
                    Icon(PlayerIcons.Previous, stringResource(R.string.player_previous), Modifier.size(56.dp))
                }
                Button(onClick = player::togglePlayback, modifier = size) {
                    Icon(
                        if (state.isPlaying) PlayerIcons.Pause else PlayerIcons.Play,
                        stringResource(if (state.isPlaying) R.string.player_pause else R.string.player_play),
                        Modifier.size(64.dp),
                    )
                }
                FilledTonalButton(onClick = player::next, modifier = size) {
                    Icon(PlayerIcons.Next, stringResource(R.string.player_next), Modifier.size(56.dp))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (id != null && !RadioIds.isRadio(id)) {
                    val favorite by remember(id) { favorites.isFavorite(id) }.collectAsStateWithLifecycle(false)
                    FilledTonalButton(onClick = { favorites.toggle(id, favorite) }, modifier = Modifier.height(72.dp)) {
                        Icon(
                            if (favorite) PlayerIcons.Heart else PlayerIcons.HeartOutline,
                            stringResource(if (favorite) R.string.favorite_remove else R.string.favorite_add),
                            Modifier.size(40.dp),
                        )
                    }
                }
                VoiceButton { ente.wish(it) }
            }
        }
    }
}
