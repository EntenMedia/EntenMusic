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

import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import de.entenmusic.R
import de.entenmusic.playback.PlayableSong
import de.entenmusic.playback.PlayerConnection
import de.entenmusic.playback.PlayerIcons
import de.entenmusic.ui.BackButton
import me.knighthat.kreate3.database.model.UserSongView
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

private fun SmartPreset.title(): Int = when (this) {
    SmartPreset.MOST_PLAYED -> R.string.smart_most_played
    SmartPreset.RECENT -> R.string.smart_recent
    SmartPreset.FORGOTTEN -> R.string.smart_forgotten
    SmartPreset.FAVORITES_MIX -> R.string.smart_favorites_mix
    SmartPreset.DOWNLOADED -> R.string.smart_downloaded
    SmartPreset.LIBRARY_MIX -> R.string.smart_library_mix
    SmartPreset.DEVICE_MIX -> R.string.smart_device_mix
}

private fun SmartPreset.hint(): Int = when (this) {
    SmartPreset.MOST_PLAYED -> R.string.smart_most_played_hint
    SmartPreset.RECENT -> R.string.smart_recent_hint
    SmartPreset.FORGOTTEN -> R.string.smart_forgotten_hint
    SmartPreset.FAVORITES_MIX -> R.string.smart_favorites_mix_hint
    SmartPreset.DOWNLOADED -> R.string.smart_downloaded_hint
    SmartPreset.LIBRARY_MIX -> R.string.smart_library_mix_hint
    SmartPreset.DEVICE_MIX -> R.string.smart_device_mix_hint
}

/**
 * Smart playlists: lists that are worked out from what the user listens to each time they are
 * opened, a tap on one shows its songs, they can be played or kept as a playlist.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SmartPlaylistsScreen(onBack: () -> Unit, viewModel: SmartPlaylistsViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val player = koinInject<PlayerConnection>()
    // Only the id, so the list is not redrawn for every other change of the player
    val startId = remember(player) { player.state.value.mediaId }
    val currentId by remember(player) { player.state.map { it.mediaId }.distinctUntilChanged() }
        .collectAsStateWithLifecycle(startId)
    var menuSong by remember { mutableStateOf<MenuSong?>(null) }
    val preset = state.preset

    fun playable(song: UserSongView) = PlayableSong(
        id = song.songId,
        title = song.name ?: song.songId,
        artists = song.artists,
        artwork = song.thumbnail,
    )

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        LazyColumn(
            modifier = Modifier.safeDrawingPadding().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BackButton { if (preset != null) viewModel.close() else onBack() }
                    Text(
                        stringResource(if (preset == null) R.string.smart_title else preset.title()),
                        modifier = Modifier.padding(start = 12.dp),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
            if (preset == null) {
                SmartPreset.entries.forEach { entry ->
                    item(key = entry.name) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.open(entry) }
                                .padding(vertical = 8.dp),
                        ) {
                            Text(stringResource(entry.title()), style = MaterialTheme.typography.titleMedium)
                            Text(
                                stringResource(entry.hint()),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        HorizontalDivider()
                    }
                }
            } else {
                item {
                    Text(
                        stringResource(preset.hint()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (state.loading) item { Text(stringResource(R.string.home_loading)) }
                state.error?.let { reason ->
                    item { Text(stringResource(R.string.home_failed, reason), color = MaterialTheme.colorScheme.error) }
                }
                if (!state.loading && state.error == null && state.songs.isEmpty()) {
                    item { Text(stringResource(R.string.smart_empty)) }
                }
                if (state.songs.isNotEmpty()) {
                    item {
                        val name = stringResource(preset.title())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { player.play(state.songs.map(::playable), 0) }) {
                                Icon(PlayerIcons.Play, null, Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.player_play))
                            }
                            OutlinedButton(onClick = { viewModel.save(name) }) { Text(stringResource(R.string.smart_save)) }
                        }
                    }
                }
                state.saved?.let { name ->
                    item {
                        Text(
                            stringResource(R.string.smart_saved, name),
                            modifier = Modifier.clickable { viewModel.savedShown() },
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
                itemsIndexed(state.songs, key = { index, song -> "$index:${song.songId}" }) { index, song ->
                    val current = song.songId == currentId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = { player.play(state.songs.map(::playable), index) },
                                onLongClick = {
                                    menuSong = MenuSong(song.songId, song.name ?: song.songId, song.artists, song.thumbnail)
                                },
                            )
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            model = song.thumbnail,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(52.dp).clip(RoundedCornerShape(6.dp)),
                        )
                        Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(
                                song.name ?: song.songId,
                                maxLines = 1,
                                color = if (current) MaterialTheme.colorScheme.secondary else Color.Unspecified,
                            )
                            Text(
                                song.artists.joinToString(", "),
                                maxLines = 1,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (current) MaterialTheme.colorScheme.secondary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }
    menuSong?.let { SongMenuSheet(it, onDismiss = { menuSong = null }) }
}
