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

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import de.entenmusic.download.SongDownloads
import me.knighthat.kreate3.provider.youtube.PlaylistPrivacy
import de.entenmusic.playback.PlayerIcons
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.Icon
import de.entenmusic.ui.BackButton
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import androidx.compose.foundation.lazy.items
import de.entenmusic.R
import de.entenmusic.playback.PlayerConnection
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

/**
 * A playlist or album of YouTube Music: the cover and the songs with their length first, a tap on
 * a song or on "Play" starts it. Opening the list plays nothing.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RemoteListScreen(
    kind: RemoteKind,
    id: String,
    title: String,
    image: String?,
    onBack: () -> Unit,
    viewModel: RemoteListViewModel = koinViewModel(),
) {
    val player = koinInject<PlayerConnection>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(kind, id) { viewModel.load(kind, id, title, image) }
    val downloads = koinInject<SongDownloads>()
    val navigator = koinInject<RemoteNavigator>()
    var menuSong by remember { mutableStateOf<MenuSong?>(null) }
    var placeIndex by remember { mutableStateOf<Int?>(null) }
    var editing by remember { mutableStateOf(false) }

    val wide = de.entenmusic.ui.rememberIsWide()
    val headerItems: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BackButton(onBack)
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    PlaylistCoverImage((state.image ?: image)?.let(Uri::parse), emptyList(), 120.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            state.name ?: title,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        state.summary?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            state.description?.takeIf { it.isNotBlank() }?.let { text ->
                item { Text(text, style = MaterialTheme.typography.bodyMedium, maxLines = 4) }
            }
            item {
                val enabled = state.songs.isNotEmpty()
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(enabled = enabled, onClick = { viewModel.playable { player.play(it, 0) } }) {
                        Icon(PlayerIcons.Play, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.player_play))
                    }
                    OutlinedButton(enabled = enabled, onClick = { viewModel.playable(shuffled = true) { player.play(it, 0) } }) {
                        Icon(PlayerIcons.Shuffle, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.player_shuffle))
                    }
                    OutlinedButton(
                        enabled = enabled,
                        onClick = { viewModel.playable { list -> list.forEach(player::addToQueue) } },
                    ) { Text(stringResource(R.string.remote_queue_add)) }
                    OutlinedButton(
                        enabled = enabled,
                        onClick = { viewModel.songIds { ids -> downloads.download(ids) } },
                    ) { Text(stringResource(R.string.download_all)) }
                    if ((kind == RemoteKind.ALBUM && state.saved == null) || (kind == RemoteKind.ARTIST && !state.loading)) {
                        OutlinedButton(onClick = viewModel::toggleKept) {
                            Text(stringResource(if (state.kept) R.string.remote_kept else R.string.remote_keep))
                        }
                    }
                    state.saved?.let { saved ->
                        OutlinedButton(onClick = viewModel::toggleSaved) {
                            Text(stringResource(if (saved) R.string.remote_saved else R.string.remote_save))
                        }
                    }
                    if (kind == RemoteKind.PLAYLIST || kind == RemoteKind.ALBUM) {
                        OutlinedButton(enabled = enabled, onClick = viewModel::reverse) {
                            Text(stringResource(R.string.remote_reverse))
                        }
                    }
                    if (state.editable) {
                        OutlinedButton(onClick = { editing = true }) {
                            Icon(PlayerIcons.Edit, null, Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.remote_edit))
                        }
                    }
                }
                val saver = koinInject<SongListSaver>()
                val songStore = koinInject<SongStore>()
                // A playlist of an artist is named for the artist, one of an album "artist - album"
                val listName = when (kind) {
                    RemoteKind.ALBUM -> state.songs.firstOrNull()?.artists?.mapNotNull { it.name }?.joinToString(", ")
                        .orEmpty().let { who -> if (who.isBlank()) title else who + " - " + title }
                    else -> state.name ?: title
                }
                SaveListButton(listName, enabled, withDate = kind == RemoteKind.PLAYLIST) { name ->
                    state.songs.forEach { runCatching { songStore.store(it) } }
                    saver.save(name, state.songs.map { it.song.id })
                }
            }
            state.message?.let { reason ->
                item {
                    Text(
                        stringResource(R.string.remote_failed, reason),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.clickable(onClick = viewModel::messageShown),
                    )
                }
            }
    }
    val listItems: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {
            if (state.loading) item { Text(stringResource(R.string.home_loading)) }
            state.error?.let { reason ->
                item { Text(stringResource(R.string.home_failed, reason), color = MaterialTheme.colorScheme.error) }
            }
            if (!state.loading && state.error == null && state.songs.isEmpty()) {
                item { Text(stringResource(R.string.remote_list_empty)) }
            }
            if (kind == RemoteKind.ARTIST && state.entries.isNotEmpty()) {
                item { Text(stringResource(R.string.artist_top_songs), style = MaterialTheme.typography.titleMedium) }
            }
            val shownEntries = state.songLimit?.let { state.entries.take(it) } ?: state.entries
            itemsIndexed(shownEntries, key = { index, entry -> "$index:${entry.remote.song.id}" }) { index, entry ->
                val remote = entry.remote
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(
                            onClick = { viewModel.playable { player.play(it, index) } },
                            onLongClick = {
                                if (state.editable && entry.setVideoId != null) {
                                    placeIndex = index
                                } else {
                                    menuSong = remote.toMenuSong()
                                }
                            },
                        )
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(
                        model = remote.song.thumbnail ?: remote.album?.thumbnail,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(6.dp)),
                    )
                    Column(modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp)) {
                        Text(remote.song.name ?: remote.song.id, maxLines = 1)
                        Text(
                            remote.artists.mapNotNull { it.name }.joinToString(", "),
                            maxLines = 1,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    formatDuration(remote.song.duration)?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                HorizontalDivider()
            }
            if (kind == RemoteKind.ARTIST) {
                if (state.moreSongs && state.songLimit != null) {
                    item {
                        TextButton(enabled = !state.loadingMore, onClick = { viewModel.showMoreSongs() }) {
                            Text(stringResource(R.string.artist_more_songs))
                        }
                    }
                }
                if (state.albums.isNotEmpty()) {
                    item { Text(stringResource(R.string.artist_top_albums), style = MaterialTheme.typography.titleMedium) }
                    val shownAlbums = state.albumLimit?.let { state.albums.take(it) } ?: state.albums
                    items(shownAlbums, key = { "album:" + it.id }) { album ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { navigator.open(RemoteKind.ALBUM, album.id, album.name.orEmpty(), album.thumbnail?.toString()) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AsyncImage(
                                model = album.thumbnail,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(52.dp).clip(RoundedCornerShape(6.dp)),
                            )
                            Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(album.name ?: album.id, maxLines = 1)
                                Text(
                                    listOfNotNull(album.releaseType?.name?.lowercase()?.replaceFirstChar { it.uppercase() }, album.year?.toString())
                                        .joinToString(" - "),
                                    maxLines = 1,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        HorizontalDivider()
                    }
                    if (state.moreAlbums && state.albumLimit != null) {
                        item {
                            TextButton(enabled = !state.loadingMore, onClick = { viewModel.showMoreAlbums() }) {
                                Text(stringResource(R.string.artist_more_albums))
                            }
                        }
                    }
                }
                if (state.loadingMore) item { Text(stringResource(R.string.home_loading)) }
            }
    }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        if (wide) {
            // Two columns on a wide screen: the cover and the buttons stay at the left, the songs scroll at the right
            Row(
                modifier = Modifier.safeDrawingPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                LazyColumn(modifier = Modifier.width(380.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = headerItems)
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), content = listItems)
            }
        } else {
            LazyColumn(
                modifier = Modifier.safeDrawingPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                headerItems()
                listItems()
            }
        }
    }
    menuSong?.let { SongMenuSheet(it, onDismiss = { menuSong = null }) }

    placeIndex?.let { index ->
        val entry = state.entries.getOrNull(index)
        if (entry == null) {
            placeIndex = null
        } else {
            AlertDialog(
                onDismissRequest = { placeIndex = null },
                title = { Text(entry.remote.song.name ?: entry.remote.song.id, maxLines = 2) },
                text = {
                    Column {
                        TextButton(onClick = { menuSong = entry.remote.toMenuSong(); placeIndex = null }) {
                            Text(stringResource(R.string.remote_place_menu))
                        }
                        TextButton(enabled = index > 0, onClick = { viewModel.move(index, up = true); placeIndex = null }) {
                            Text(stringResource(R.string.queue_move_up))
                        }
                        TextButton(
                            enabled = index < state.entries.lastIndex,
                            onClick = { viewModel.move(index, up = false); placeIndex = null },
                        ) { Text(stringResource(R.string.queue_move_down)) }
                        TextButton(onClick = { viewModel.remove(index); placeIndex = null }) {
                            Text(stringResource(R.string.remote_place_remove), color = MaterialTheme.colorScheme.error)
                        }
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = { placeIndex = null }) { Text(stringResource(R.string.action_cancel)) } },
            )
        }
    }

    if (editing) {
        var name by remember { mutableStateOf(state.name ?: title) }
        var description by remember { mutableStateOf(state.description ?: "") }
        var privacy by remember { mutableStateOf(state.privacy ?: PlaylistPrivacy.PRIVATE) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text(stringResource(R.string.remote_edit)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.remote_edit_name)) },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text(stringResource(R.string.remote_edit_description)) },
                        maxLines = 4,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        PlaylistPrivacy.entries.forEach { option ->
                            FilterChip(
                                selected = privacy == option,
                                onClick = { privacy = option },
                                label = {
                                    Text(
                                        stringResource(
                                            when (option) {
                                                PlaylistPrivacy.PUBLIC -> R.string.remote_privacy_public
                                                PlaylistPrivacy.UNLISTED -> R.string.remote_privacy_unlisted
                                                PlaylistPrivacy.PRIVATE -> R.string.remote_privacy_private
                                            },
                                        ),
                                    )
                                },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.update(name, description, privacy); editing = false }) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

private fun me.knighthat.kreate3.database.repository.RemoteSong.toMenuSong() = MenuSong(
    song.id,
    song.name ?: song.id,
    artists.mapNotNull { it.name },
    song.thumbnail ?: album?.thumbnail,
)
