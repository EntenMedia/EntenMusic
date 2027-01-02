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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import android.text.format.DateUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import me.knighthat.kreate3.database.repository.HistoryRepository
import me.knighthat.kreate3.database.repository.UserSongRepository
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

/** How often an artist was heard (a play of any of the songs) and when last. */
private class ArtistStats(val plays: Int, val lastMillis: Long)

private enum class ArtistOrder { NAME, SONGS, MOST_HEARD, RECENT }

/** The artists of the library with search, sorting, a row of favorites and a jump bar; a tap opens the page of the artist. */
@Composable
internal fun ArtistsScreen(onBack: () -> Unit) {
    val repository = koinInject<UserArtistRepository>()
    val navigator = koinInject<RemoteNavigator>()
    var artists by remember { mutableStateOf<List<UserArtistView>?>(null) }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(ArtistOrder.NAME) }
    val songs = koinInject<UserSongRepository>()
    val history = koinInject<HistoryRepository>()
    var stats by remember { mutableStateOf<Map<String, ArtistStats>>(emptyMap()) }
    LaunchedEffect(Unit) {
        stats = runCatching {
            // The plays of the history belong to songs, and the songs to their artists
            val artistsOfSong = songs.list().associate { it.songId to it.artistIds }
            val counts = HashMap<String, Pair<Int, Long>>()
            for (play in history.recentPlays(PLAY_LIMIT).first()) {
                val at = play.createdAt.toEpochMilliseconds()
                for (artist in artistsOfSong[play.songId].orEmpty().distinct()) {
                    val old = counts[artist]
                    counts[artist] = ((old?.first ?: 0) + 1) to maxOf(old?.second ?: 0L, at)
                }
            }
            counts.mapValues { ArtistStats(it.value.first, it.value.second) }
        }.getOrDefault(emptyMap())
    }
    // Artists known only from their songs have no picture yet, it is fetched and kept, a few at a time
    val catalog = koinInject<me.knighthat.kreate3.database.repository.ArtistRepository>()
    val youTube = koinInject<me.knighthat.kreate3.provider.youtube.YouTubeProvider>()
    var pictures by remember { mutableStateOf(0) }
    val tried = remember { mutableSetOf<String>() }
    LaunchedEffect(artists == null) {
        val missing = artists.orEmpty().filter { it.thumbnail == null && it.artistId.startsWith("UC") && it.artistId !in tried }
        for (artist in missing.take(PICTURES_PER_VISIT)) {
            tried += artist.artistId
            try {
                val found = youTube.artistPage(artist.artistId)?.artist
                if (found?.thumbnail != null) {
                    catalog.save(found)
                    pictures++
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                // The artist stays without a picture, the next visit tries again
            }
        }
    }
    LaunchedEffect(query, sort, pictures) {
        val db = if (sort == ArtistOrder.SONGS) UserArtistSort.SONG_COUNT else UserArtistSort.NAME
        val order = SortOrder(db, if (db == UserArtistSort.SONG_COUNT) SortDirection.DESCENDING else SortDirection.ASCENDING)
        artists = runCatching {
            if (query.isBlank()) repository.list(order) else repository.listSearch(query.trim(), order)
        }.getOrDefault(emptyList())
    }
    val shown = remember(artists, sort, stats) {
        val base = artists ?: return@remember null
        when (sort) {
            ArtistOrder.MOST_HEARD -> base.sortedByDescending { stats[it.artistId]?.plays ?: 0 }
            ArtistOrder.RECENT -> base.sortedByDescending { stats[it.artistId]?.lastMillis ?: 0L }
            else -> base
        }
    }
    val favorites = remember(artists, stats) {
        (artists ?: emptyList()).filter { (stats[it.artistId]?.plays ?: 0) > 0 }
            .sortedByDescending { stats[it.artistId]?.plays ?: 0 }.take(FAVORITES)
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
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
                Text(stringResource(R.string.hub_sort_by), style = MaterialTheme.typography.labelLarge, modifier = Modifier.align(Alignment.CenterVertically))
                FilterChip(sort == ArtistOrder.NAME, { sort = ArtistOrder.NAME }, { Text(stringResource(R.string.hub_sort_name)) })
                FilterChip(sort == ArtistOrder.SONGS, { sort = ArtistOrder.SONGS }, { Text(stringResource(R.string.hub_sort_songs)) })
                FilterChip(sort == ArtistOrder.MOST_HEARD, { sort = ArtistOrder.MOST_HEARD }, { Text(stringResource(R.string.hub_sort_most)) })
                FilterChip(sort == ArtistOrder.RECENT, { sort = ArtistOrder.RECENT }, { Text(stringResource(R.string.hub_sort_recent)) })
            }
            if (query.isBlank() && favorites.isNotEmpty()) {
                Text(stringResource(R.string.hub_favorites), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyRow(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(favorites, key = { it.artistId }) { artist ->
                        val name = artist.name ?: artist.artistId
                        Column(
                            Modifier.width(72.dp).clickable { navigator.open(RemoteKind.ARTIST, artist.artistId, name, artist.thumbnail?.toString()) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            AsyncImage(
                                model = artist.thumbnail?.toString(),
                                contentDescription = null,
                                modifier = Modifier.size(60.dp).clip(CircleShape),
                                contentScale = ContentScale.Crop,
                            )
                            Text(name, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
            val list = shown
            when {
                list == null -> Text(stringResource(R.string.home_loading))
                list.isEmpty() -> Text(stringResource(if (query.isBlank()) R.string.hub_artists_empty else R.string.hub_none_found))
                else -> Box(Modifier.fillMaxSize()) {
                  LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(end = 20.dp)) {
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
                                val heard = stats[artist.artistId]
                                val extra = if (heard == null) "" else
                                    " · " + stringResource(R.string.hub_artist_heard, heard.plays) + " · " +
                                        DateUtils.getRelativeTimeSpanString(heard.lastMillis, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS)
                                Text(
                                    pluralStringResource(R.plurals.hub_artist_songs, artist.songCount, artist.songCount) + extra,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                  }
                  // Jump bar, only with the list by name and enough artists to need one
                  val letters = remember(list) { list.map { firstLetter(it.name) }.distinct() }
                  if (sort == ArtistOrder.NAME && query.isBlank() && list.size > JUMP_BAR_FROM) {
                      Column(Modifier.align(Alignment.CenterEnd).width(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                          letters.forEach { letter ->
                              Text(
                                  letter.toString(),
                                  style = MaterialTheme.typography.labelSmall,
                                  color = MaterialTheme.colorScheme.secondary,
                                  modifier = Modifier.clickable {
                                      val index = list.indexOfFirst { firstLetter(it.name) == letter }
                                      if (index >= 0) scope.launch { listState.scrollToItem(index) }
                                  },
                              )
                          }
                      }
                  }
                }
            }
        }
    }
}

private fun firstLetter(name: String?): Char = name?.trim()?.firstOrNull()?.uppercaseChar()?.takeIf { it.isLetter() } ?: '#'

private const val PLAY_LIMIT = 20_000
private const val FAVORITES = 8
private const val PICTURES_PER_VISIT = 60
private const val JUMP_BAR_FROM = 25
