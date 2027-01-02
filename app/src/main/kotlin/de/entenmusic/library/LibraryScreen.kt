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

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.res.pluralStringResource
import me.knighthat.kreate3.database.paging.SortOrder
import me.knighthat.kreate3.database.paging.UserSongSort
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.repeatOnLifecycle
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
import coil3.compose.AsyncImage
import de.entenmusic.R
import de.entenmusic.playback.PlayableSong
import de.entenmusic.playback.PlayerConnection
import de.entenmusic.ui.BackButton
import kotlinx.coroutines.delay
import me.knighthat.kreate3.database.model.UserSongView
import me.knighthat.kreate3.database.repository.UserSongRepository
import org.koin.compose.koinInject

/**
 * The library: every song the user has, whatever source it comes from, with a search field on top
 * (title, artists and album). It does not ask YouTube, that is the search of the home screen. The
 * list follows the database, songs added or played elsewhere show up within seconds.
 */
@OptIn(ExperimentalFoundationApi::class)
/** Lets the library hub open the library already grouped by album; read once when the screen opens. */
internal object LibraryEntry {
    @Volatile
    var albums = false

    fun takeAlbums(): Boolean = albums.also { albums = false }
}

@Composable
fun LibraryScreen(onBack: () -> Unit) {
    val songs = koinInject<UserSongRepository>()
    val player = koinInject<PlayerConnection>()
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(UserSongSort.NAME) }
    var hits by remember { mutableStateOf<List<UserSongView>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var menuSong by remember { mutableStateOf<MenuSong?>(null) }
    var albumsView by remember { mutableStateOf(LibraryEntry.takeAlbums()) }
    val navigator = koinInject<RemoteNavigator>()

    // Reads again and again while the screen is open: the database has no way to tell this screen
    // about a song stored elsewhere. A search waits for a pause in typing, the first load is at once.
    val context = androidx.compose.ui.platform.LocalContext.current
    val listSaver = koinInject<SongListSaver>()
    // The music files of the device join the library once when it opens, if that is asked for
    LaunchedEffect(Unit) {
        if (me.knighthat.kreate3.preferences.Preferences.DEVICE_IN_LIBRARY.value &&
            androidx.core.content.ContextCompat.checkSelfPermission(context, de.entenmusic.device.DeviceMusic.permission) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) runCatching { listSaver.adopt(de.entenmusic.device.DeviceMusic.list(context.contentResolver)) }
    }
    val libraryLifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(query, sort) {
        if (loaded && query.isNotBlank()) delay(250)
        // Not while the app is in the background: it would only wake the database for nobody
        libraryLifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
        while (true) {
            try {
                // Songs played or stored without a library entry get theirs first
                runCatching { songs.adoptPlayedSongs() }
                val order = SortOrder(sort)
                val found = (if (query.isBlank()) songs.list(order) else songs.listSearch(query.trim(), order))
                    .filter { it.isAvailable }
                if (found != hits) hits = found
                loaded = true
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                loaded = true
            }
            // Reads again when the database says that songs changed; the long wait is only a safety net
            kotlinx.coroutines.withTimeoutOrNull(SAFETY_MS) {
                songs.origins().drop(1).first()
                delay(SETTLE_MS)
            }
        }
        }
    }

    fun playable(song: UserSongView) = PlayableSong(
        id = song.songId,
        title = song.name ?: song.songId,
        artists = song.artists,
        artwork = song.thumbnail,
    )

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.safeDrawingPadding().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack)
                Text(
                    stringResource(R.string.library_search_title),
                    modifier = Modifier.padding(start = 12.dp),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.library_search_hint)) },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(
                    UserSongSort.NAME to R.string.library_sort_title,
                    UserSongSort.ARTISTS to R.string.library_sort_artist,
                    UserSongSort.ALBUM to R.string.library_sort_album,
                    UserSongSort.DURATION to R.string.library_sort_length,
                ).forEach { (option, label) ->
                    FilterChip(selected = sort == option, onClick = { sort = option }, label = { Text(stringResource(label)) })
                }
                FilterChip(
                    selected = albumsView,
                    onClick = { albumsView = !albumsView },
                    label = { Text(stringResource(R.string.library_albums_view)) },
                )
            }
            if (loaded) Text(
                pluralStringResource(R.plurals.library_count, hits.size, hits.size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (hits.isNotEmpty()) {
                val saver = koinInject<SongListSaver>()
                val shown = hits
                val base = stringResource(R.string.library_search_title)
                SaveListButton(
                    title = if (query.isBlank()) base else (base + ": " + query.trim()).take(60),
                    enabled = true,
                ) { name -> saver.save(name, shown.map { it.songId }) }
            }
            if (loaded && hits.isEmpty()) {
                Text(stringResource(if (query.isBlank()) R.string.library_empty else R.string.library_search_none))
            }
            if (albumsView) {
                // One row per album: cover, album title and the artists
                val albums = remember(hits) {
                    hits.filter { !it.albumName.isNullOrBlank() }
                        .groupBy { it.albumId ?: ("name:" + it.albumName) }
                        .values.toList()
                }
                LazyColumn {
                    itemsIndexed(albums, key = { _, group -> group.first().albumId ?: group.first().albumName.orEmpty() }) { _, group ->
                        val first = group.first()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(onClick = {
                                    if (first.albumId != null && first.origin == me.knighthat.kreate3.model.Origin.YOUTUBE) {
                                        navigator.open(
                                            RemoteKind.ALBUM, first.albumId!!, first.albumName.orEmpty(), first.thumbnail?.toString(),
                                        )
                                    } else {
                                        player.play(group.map(::playable), 0)
                                    }
                                })
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AsyncImage(
                                model = first.thumbnail,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(52.dp).clip(RoundedCornerShape(6.dp)),
                            )
                            Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(first.albumName.orEmpty(), maxLines = 1)
                                Text(
                                    first.artists.joinToString(", ") + " - " + group.size,
                                    maxLines = 1,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        HorizontalDivider()
                    }
                }
            } else LazyColumn {
                itemsIndexed(hits, key = { index, song -> "$index:${song.songId}" }) { index, song ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = { player.play(hits.map(::playable), index) },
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
                            Text(song.name ?: song.songId, maxLines = 1)
                            Text(
                                song.artists.joinToString(", "),
                                maxLines = 1,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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

private const val SAFETY_MS = 30_000L
private const val SETTLE_MS = 400L
