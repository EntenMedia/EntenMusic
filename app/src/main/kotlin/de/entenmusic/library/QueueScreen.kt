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

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.entenmusic.R
import de.entenmusic.playback.PlayerConnection
import de.entenmusic.playback.PlayerIcons
import de.entenmusic.ui.BackButton
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * The whole queue: tap a song to play it, move it up or down, take it out, remove everything after
 * the current song, or fill the queue up with songs like the current one.
 */
@Composable
fun QueueScreen(onBack: () -> Unit) {
    val player = koinInject<PlayerConnection>()
    val filler = koinInject<QueueFill>()
    val state by player.state.collectAsStateWithLifecycle()
    // Counts up after every change of this screen, so the list is read again
    var version by remember { mutableIntStateOf(0) }
    val entries = remember(state.queue, state.queueSize, state.queueIndex, version) { player.fullQueue() }
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    val context = LocalContext.current
    var filling by remember { mutableStateOf(false) }
    var addEntry by remember { mutableStateOf<de.entenmusic.playback.QueueEntry?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    // The list opens at the song that plays
    LaunchedEffect(Unit) { if (state.queueIndex > 0) listState.scrollToItem((state.queueIndex - 1).coerceAtLeast(0)) }

    addEntry?.let { entry ->
        SongMenuSheet(
            song = MenuSong(
                entry.id,
                entry.title,
                entry.artist.split(", ").filter { it.isNotBlank() },
                entry.artwork?.let { it.toUri() },
            ),
            onDismiss = { addEntry = null },
            directAction = de.entenmusic.playback.PlayerControl.PLAYLIST_ADD,
        )
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.safeDrawingPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack)
                Text(
                    stringResource(R.string.queue_title, entries.size),
                    modifier = Modifier.padding(start = 8.dp),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    enabled = !filling && entries.isNotEmpty(),
                    onClick = {
                        filling = true
                        scope.launch {
                            notice = when (val result = filler.fill()) {
                                is QueueFill.Result.Added -> resources.getQuantityString(R.plurals.queue_filled, result.count, result.count)
                                QueueFill.Result.Nothing -> resources.getString(R.string.queue_fill_nothing)
                                QueueFill.Result.NoSeed -> resources.getString(R.string.queue_fill_no_seed)
                                is QueueFill.Result.Failed -> resources.getString(R.string.queue_fill_failed, result.reason.orEmpty())
                            }
                            filling = false
                            version++
                        }
                    },
                ) { Text(stringResource(if (filling) R.string.queue_filling else R.string.queue_fill)) }
                OutlinedButton(
                    enabled = state.queueIndex < entries.lastIndex,
                    onClick = {
                        player.clearUpcoming()
                        notice = resources.getString(R.string.queue_cleared)
                        version++
                    },
                ) { Text(stringResource(R.string.queue_clear_next)) }
            }
            notice?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (entries.isEmpty()) {
                Text(stringResource(R.string.queue_empty), modifier = Modifier.padding(top = 16.dp))
            }
            LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
                items(entries, key = { it.index }) { entry ->
                    val current = entry.index == state.queueIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { player.skipTo(entry.index) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(modifier = Modifier.size(48.dp).clip(RoundedCornerShape(6.dp))) {
                            AsyncImage(
                                model = entry.artwork,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            if (current) Icon(
                                PlayerIcons.Play,
                                null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
                        Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(
                                entry.title.ifBlank { entry.id },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (current) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                            )
                            if (entry.artist.isNotBlank()) Text(
                                entry.artist,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { addEntry = entry }) {
                            Icon(PlayerIcons.PlaylistAdd, stringResource(R.string.queue_add_playlist))
                        }
                        IconButton(
                            enabled = entry.index > 0,
                            onClick = { player.moveInQueue(entry.index, entry.index - 1); version++ },
                        ) { Icon(PlayerIcons.Collapse, stringResource(R.string.queue_move_up), Modifier.rotate(180f)) }
                        IconButton(
                            enabled = entry.index < entries.lastIndex,
                            onClick = { player.moveInQueue(entry.index, entry.index + 1); version++ },
                        ) { Icon(PlayerIcons.Collapse, stringResource(R.string.queue_move_down)) }
                        IconButton(
                            enabled = !current,
                            onClick = { player.removeFromQueue(entry.index); version++ },
                        ) { Icon(PlayerIcons.Close, stringResource(R.string.queue_remove)) }
                    }
                }
            }
        }
    }
}
