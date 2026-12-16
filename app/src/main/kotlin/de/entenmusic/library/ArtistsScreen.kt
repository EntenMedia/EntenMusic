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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import de.entenmusic.R
import de.entenmusic.ui.BackButton
import me.knighthat.kreate3.database.model.UserArtistView
import me.knighthat.kreate3.database.paging.SortDirection
import me.knighthat.kreate3.database.paging.SortOrder
import me.knighthat.kreate3.database.paging.UserArtistSort
import me.knighthat.kreate3.database.repository.UserArtistRepository
import org.koin.compose.koinInject

/** The artists of the library by name; a tap opens the page of the artist. */
@Composable
internal fun ArtistsScreen(onBack: () -> Unit) {
    val repository = koinInject<UserArtistRepository>()
    val navigator = koinInject<RemoteNavigator>()
    var artists by remember { mutableStateOf<List<UserArtistView>?>(null) }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(UserArtistSort.NAME) }
    LaunchedEffect(query, sort) {
        val order = SortOrder(sort, if (sort == UserArtistSort.SONG_COUNT) SortDirection.DESCENDING else SortDirection.ASCENDING)
        artists = runCatching {
            if (query.isBlank()) repository.list(order) else repository.listSearch(query.trim(), order)
        }.getOrDefault(emptyList())
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.safeDrawingPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack)
                Text(stringResource(R.string.hub_artists), style = MaterialTheme.typography.headlineMedium)
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                singleLine = true,
                placeholder = { Text(stringResource(R.string.hub_search_artists)) },
            )
            Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(sort == UserArtistSort.NAME, { sort = UserArtistSort.NAME }, { Text(stringResource(R.string.hub_sort_name)) })
                FilterChip(sort == UserArtistSort.SONG_COUNT, { sort = UserArtistSort.SONG_COUNT }, { Text(stringResource(R.string.hub_sort_songs)) })
            }
            val list = artists
            when {
                list == null -> Text(stringResource(R.string.home_loading))
                list.isEmpty() -> Text(stringResource(if (query.isBlank()) R.string.hub_artists_empty else R.string.hub_none_found))
                else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(list, key = { it.artistId }) { artist ->
                        val name = artist.name ?: artist.artistId
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable { navigator.open(RemoteKind.ARTIST, artist.artistId, name, artist.thumbnail?.toString()) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            AsyncImage(
                                model = artist.thumbnail?.toString(),
                                contentDescription = null,
                                modifier = Modifier.size(48.dp).clip(CircleShape),
                                contentScale = ContentScale.Crop,
                            )
                            Column(Modifier.weight(1f)) {
                                Text(name, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    stringResource(R.string.hub_artist_songs, artist.songCount),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
