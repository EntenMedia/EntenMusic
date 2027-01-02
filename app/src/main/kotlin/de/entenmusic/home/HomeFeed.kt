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
package de.entenmusic.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import de.entenmusic.R
import de.entenmusic.ente.EnteViewModel
import de.entenmusic.playback.PlayerConnection
import de.entenmusic.radio.RadioStore
import me.knighthat.kreate3.database.model.UserPlaylist
import org.koin.androidx.compose.koinViewModel
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import androidx.compose.ui.graphics.asImageBitmap
import de.entenmusic.ente.CoverText
import de.entenmusic.ente.PeriodCover
import de.entenmusic.library.PlaylistCoverImage

/**
 * What the home screen shows while nothing is searched: the user's own playlists, playlists for
 * the season and the rows of YouTube Music's home page (new releases, quick picks and the like).
 */
@Composable
fun HomeFeed(
    playlists: List<UserPlaylist>,
    covers: Map<Long, List<android.net.Uri>>,
    onOpenPlaylist: (Long) -> Unit,
    onOpenRemote: (album: Boolean, id: String, title: String, image: String?) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = koinViewModel(),
    ente: EnteViewModel = koinViewModel(),
) {
    val player = koinInject<PlayerConnection>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val enteState by ente.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var openBestOfDays by remember { mutableStateOf<Int?>(null) }
    // A song plays at once, a playlist or album opens its list first
    // [row] are the cards of the row the card is in: after a song the songs that follow it in the row go into the queue
    val onCard: (HomeCard, List<HomeCard>) -> Unit = { card, row ->
        when (val action = card.action) {
            is HomeAction.Song -> viewModel.playSong(
                action,
                row.dropWhile { it.key != card.key }.drop(1).mapNotNull { (it.action as? HomeAction.Song) },
                player,
            )
            is HomeAction.Album -> onOpenRemote(true, action.id, card.title, card.image?.toString())
            is HomeAction.Playlist -> onOpenRemote(false, action.remoteId, card.title, card.image?.toString())
        }
    }
    val layout by koinInject<HomeLayoutSettings>().layout.collectAsStateWithLifecycle()
    val radioStations by koinInject<RadioStore>().stations.collectAsStateWithLifecycle()
    val radioFavorites = remember(radioStations) { radioStations.filter { it.favorite } }

    enteState.bestOf.firstOrNull { it.days == openBestOfDays }?.let { list ->
        @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
        androidx.compose.material3.ModalBottomSheet(onDismissRequest = { openBestOfDays = null }) {
            LazyColumn(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item {
                    Text(list.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary)
                    TextButton(onClick = {
                        ente.playFrom(list.tracks, 0, player)
                        openBestOfDays = null
                    }) { Text(stringResource(R.string.home_best_of_play_all)) }
                }
                itemsIndexed(list.tracks, key = { _, track -> track.id }) { index, track ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                ente.playFrom(list.tracks, index, player)
                                openBestOfDays = null
                            }
                            .padding(vertical = 6.dp),
                    ) {
                        Text(track.title, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        Text(
                            track.artists.joinToString(),
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    LazyColumn(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        state.notice?.let { text ->
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.tertiary)
                    TextButton(onClick = viewModel::noticeShown) { Text(stringResource(R.string.action_ok)) }
                }
            }
        }

        layout.visible.forEach { section ->
            when (section) {
                HomeSection.ENTE -> {
                if (enteState.bestOf.isNotEmpty()) item(key = "section:bestof") {
                    RowOfCards(stringResource(R.string.home_best_of), stringResource(R.string.home_best_of_note)) {
                        items(enteState.bestOf, key = { it.days }) { list ->
                            val art = remember(list.days) {
                                val span = when (list.days) {
                                    7 -> "Woche"
                                    21 -> "3 Wochen"
                                    30 -> "Monat"
                                    90 -> "3 Monate"
                                    else -> "${list.days} Tage"
                                }
                                PeriodCover.render(CoverText(listOf("Best-of", span), "Ente · Meine Top-Songs"), 420)
                                    .asImageBitmap()
                            }
                            Card(
                                list.title,
                                pluralStringResource(R.plurals.home_best_of_count, list.tracks.size, list.tracks.size),
                                null,
                                art,
                            ) {
                                // The list is shown first, a song of it or "play all" starts the music
                                openBestOfDays = list.days
                            }
                        }
                    }
                }
                item(key = "section:ente") {
                    val mix = enteState.homeMix
                    when {
                        mix == null -> Text(stringResource(R.string.home_ente_loading))
                        mix.tracks.isEmpty() -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                stringResource(R.string.home_ente),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                            Text(
                                stringResource(
                                    if (mix.basedOnHistory) R.string.home_ente_none else R.string.home_ente_empty_history
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }

                        else -> RowOfCards(stringResource(R.string.home_ente), stringResource(R.string.home_ente_note)) {
                            items(mix.tracks, key = { it.id }) { track ->
                                Card(
                                    track.title,
                                    track.artists.joinToString(", ").ifBlank { null },
                                    "https://i.ytimg.com/vi/${track.id}/hqdefault.jpg",
                                ) {
                                    ente.playFrom(mix.tracks, mix.tracks.indexOf(track), player)
                                }
                            }
                        }
                    }
                }
                }

                HomeSection.GENRES -> {
                    item(key = "section:genres") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                stringResource(R.string.home_genres),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                            GenreGrid(selected = state.genre, onSelect = viewModel::selectGenre)
                        }
                    }
                    state.genre?.let { genre ->
                        item(key = "section:genre-row") {
                            val row = state.genreRow
                            when {
                                row == null -> Text(stringResource(R.string.home_genre_loading))
                                row.cards.isEmpty() -> Text(stringResource(R.string.home_genre_empty))
                                else -> RowOfCards(genre.label) {
                                    items(row.cards, key = { it.key }) { card ->
                                        Card(card.title, card.subtitle, card.image?.toString()) {
                                            onCard(card, row.cards)
                                        }
                                    }
                                }
                            }
                        }
                        // The top songs of the genre: YouTube Music's search ranking, in order
                        state.genreCharts?.takeIf { it.cards.isNotEmpty() }?.let { charts ->
                            item(key = "section:genre-charts") {
                                RowOfCards(
                                    stringResource(R.string.home_genre_charts, genre.label),
                                    stringResource(if (state.genreChartsFromFeed) R.string.home_genre_charts_feed_note else R.string.home_genre_charts_note),
                                ) {
                                    itemsIndexed(charts.cards, key = { _, card -> card.key }) { index, card ->
                                        Card("${index + 1}. ${card.title}", card.subtitle, card.image?.toString()) {
                                            viewModel.playChart(charts, index) { songs, start -> player.play(songs, start) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HomeSection.SEASONAL -> state.seasonal.forEach { row -> rowItem(row, onCard) }

                HomeSection.FEATURED -> {
                    state.trending?.let { rowItem(it, onCard) }
                    state.newAlbums?.let { rowItem(it, onCard) }
                    state.rows.forEach { row -> rowItem(row, onCard) }
                }

                HomeSection.MINE -> {
                    val own = playlists.filter { PeriodCover.periodOf(it.name) == null }
                    if (own.isNotEmpty()) item(key = "section:mine") {
                        RowOfCards(stringResource(R.string.home_my_playlists)) {
                            items(own, key = { it.id }) { playlist ->
                                // Its own cover, or the mosaic of the covers of its songs
                                Card(
                                    playlist.name, null, null, null,
                                    cover = {
                                        PlaylistCoverImage(playlist.thumbnail, covers[playlist.id].orEmpty(), 140.dp)
                                    },
                                ) { onOpenPlaylist(playlist.id) }
                            }
                        }
                    }
                    // The favorite radio stations, right below the own playlists
                    if (radioFavorites.isNotEmpty()) item(key = "section:radiofav") {
                        RadioFavoritesRow(radioFavorites, player)
                    }
                    // The best-of playlists: the four newest of each kind, "Mehr" opens all of them
                    val kept = keptListsOf(playlists)
                    if (kept.isNotEmpty()) item(key = "section:keptbestof") {
                        KeptBestOf(kept, covers, onOpenPlaylist)
                    }
                }
            }
        }

        item(key = "clipboard-link") {
            val context = androidx.compose.ui.platform.LocalContext.current
            val openWith = koinInject<de.entenmusic.playback.OpenWith>()
            val notFound = stringResource(R.string.clipboard_link_none)
            androidx.compose.material3.TextButton(onClick = {
                val clip = (context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                    .primaryClip?.getItemAt(0)?.text?.toString()
                scope.launch {
                    if (!openWith.openText(clip))
                        android.widget.Toast.makeText(context, notFound, android.widget.Toast.LENGTH_LONG).show()
                }
            }) { Text(stringResource(R.string.clipboard_link)) }
        }

        if (state.loading) item { Text(stringResource(R.string.home_loading)) }
        state.error?.let { reason ->
            item {
                Column {
                    Text(stringResource(R.string.home_failed, reason), color = MaterialTheme.colorScheme.error)
                    OutlinedButton(onClick = viewModel::load) { Text(stringResource(R.string.home_retry)) }
                }
            }
        }
        if (state.offline) item { Text(stringResource(R.string.offline_home)) }
        if (!state.offline && !state.loading && state.error == null && state.rows.isEmpty() && state.seasonal.isEmpty()) item {
            Column {
                Text(stringResource(R.string.home_empty))
                OutlinedButton(onClick = viewModel::load) { Text(stringResource(R.string.home_retry)) }
            }
        }
    }
}

/** A row of YouTube Music or of the season as one item of the home screen. */
private fun androidx.compose.foundation.lazy.LazyListScope.rowItem(
    row: HomeRow,
    onCard: (HomeCard, List<HomeCard>) -> Unit,
) {
    item(key = "row:" + row.title) {
        RowOfCards(row.title) {
            items(row.cards, key = { it.key }) { card ->
                Card(card.title, card.subtitle, card.image?.toString()) {
                    onCard(card, row.cards)
                }
            }
        }
    }
}

@Composable
private fun RowOfCards(
    title: String,
    note: String? = null,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary)
        note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
private fun Card(
    title: String,
    subtitle: String?,
    image: String?,
    art: androidx.compose.ui.graphics.ImageBitmap? = null,
    cover: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(140.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        when {
            cover != null -> cover()
            art != null -> androidx.compose.foundation.Image(
                bitmap = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(140.dp)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(8.dp)),
            )
            else -> AsyncImage(
                model = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(140.dp)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(8.dp)),
            )
        }
        Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        subtitle?.let {
            Text(
                it,
                modifier = Modifier.padding(bottom = 4.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
