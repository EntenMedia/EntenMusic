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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import de.entenmusic.R
import de.entenmusic.ui.BackButton
import me.knighthat.kreate3.database.model.UserAlbumView
import me.knighthat.kreate3.database.paging.SortDirection
import me.knighthat.kreate3.database.paging.SortOrder
import me.knighthat.kreate3.database.paging.UserAlbumSort
import me.knighthat.kreate3.database.repository.UserAlbumRepository
import org.koin.compose.koinInject

/** The albums of the library as a grid of covers with search and sorting; a tap opens the album. */
@Composable
internal fun AlbumsScreen(onBack: () -> Unit) {
    val repository = koinInject<UserAlbumRepository>()
    val navigator = koinInject<RemoteNavigator>()
    var albums by remember { mutableStateOf<List<UserAlbumView>?>(null) }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(UserAlbumSort.NAME) }
    LaunchedEffect(query, sort) {
        val order = SortOrder(sort, if (sort == UserAlbumSort.SONG_COUNT) SortDirection.DESCENDING else SortDirection.ASCENDING)
        albums = runCatching {
            if (query.isBlank()) repository.list(order) else repository.listSearch(query.trim(), order)
        }.getOrDefault(emptyList())
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.safeDrawingPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack)
                Text(stringResource(R.string.hub_albums), style = MaterialTheme.typography.headlineMedium)
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                singleLine = true,
                placeholder = { Text(stringResource(R.string.hub_search_albums)) },
            )
            Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.hub_sort_by), style = MaterialTheme.typography.labelLarge, modifier = Modifier.align(Alignment.CenterVertically))
                FilterChip(sort == UserAlbumSort.NAME, { sort = UserAlbumSort.NAME }, { Text(stringResource(R.string.hub_sort_name)) })
                FilterChip(sort == UserAlbumSort.ARTISTS, { sort = UserAlbumSort.ARTISTS }, { Text(stringResource(R.string.hub_sort_artist)) })
                FilterChip(sort == UserAlbumSort.YEAR, { sort = UserAlbumSort.YEAR }, { Text(stringResource(R.string.hub_sort_year)) })
                FilterChip(sort == UserAlbumSort.SONG_COUNT, { sort = UserAlbumSort.SONG_COUNT }, { Text(stringResource(R.string.hub_sort_songs)) })
            }
            val list = albums
            when {
                list == null -> Text(stringResource(R.string.home_loading))
                list.isEmpty() -> Text(stringResource(if (query.isBlank()) R.string.hub_albums_empty else R.string.hub_none_found))
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(150.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(list, key = { it.albumId }) { album ->
                        val name = album.name ?: album.albumId
                        Column(
                            Modifier.clickable { navigator.open(RemoteKind.ALBUM, album.albumId, name, album.thumbnail?.toString()) },
                        ) {
                            AsyncImage(
                                model = album.thumbnail?.toString(),
                                contentDescription = null,
                                modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp)),
                                contentScale = ContentScale.Crop,
                            )
                            Text(name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                            val artists = album.artists.joinToString(", ").ifBlank { "-" }
                            val year = album.year?.let { "$it · " }.orEmpty()
                            Text(
                                year + pluralStringResource(R.plurals.hub_album_line, album.songCount, artists, album.songCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
