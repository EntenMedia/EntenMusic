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

package de.entenmusic.ente

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.entenmusic.R
import de.entenmusic.importing.TrackResolver
import de.entenmusic.ai.WantedTrack
import de.entenmusic.playback.PlayableSong
import de.entenmusic.playback.PlayerConnection
import de.entenmusic.scrobble.ListenBrainzStats
import de.entenmusic.scrobble.ListenEntry
import de.entenmusic.scrobble.ListenKind
import de.entenmusic.scrobble.ListenRange
import kotlinx.coroutines.launch
import me.knighthat.kreate3.preferences.Secrets
import org.koin.compose.koinInject

/** The user's ListenBrainz: the most heard artists, songs and albums, and what was heard last. */
@Composable
fun ListenBrainzSection() {
    val token by Secrets.LISTENBRAINZ_TOKEN.state.collectAsStateWithLifecycle()
    if (token.isBlank()) return
    val stats = koinInject<ListenBrainzStats>()
    val resolver = koinInject<TrackResolver>()
    val player = koinInject<PlayerConnection>()
    val scope = rememberCoroutineScope()
    // null is the list of what was heard last
    var kind by remember { mutableStateOf<ListenKind?>(ListenKind.ARTISTS) }
    var range by remember { mutableStateOf(ListenRange.MONTH) }
    var entries by remember { mutableStateOf<List<ListenEntry>?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val saver = koinInject<de.entenmusic.library.SongListSaver>()
    val rangeName = stringResource(
        when (range) {
            ListenRange.WEEK -> R.string.lb_playlist_week
            ListenRange.MONTH -> R.string.lb_playlist_month
            ListenRange.YEAR -> R.string.lb_playlist_year
            ListenRange.ALL -> R.string.lb_playlist_all
        },
    )

    LaunchedEffect(kind, range) {
        entries = null
        failure = null
        try {
            val chosen = kind
            entries = if (chosen == null) stats.recent() else stats.top(chosen, range)
        } catch (e: Exception) {
            failure = stats.explain(e)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.lb_title), style = MaterialTheme.typography.titleMedium)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(kind == ListenKind.ARTISTS, { kind = ListenKind.ARTISTS }, { Text(stringResource(R.string.lb_artists)) })
            FilterChip(kind == ListenKind.SONGS, { kind = ListenKind.SONGS }, { Text(stringResource(R.string.lb_songs)) })
            FilterChip(kind == ListenKind.ALBUMS, { kind = ListenKind.ALBUMS }, { Text(stringResource(R.string.lb_albums)) })
            FilterChip(kind == null, { kind = null }, { Text(stringResource(R.string.lb_recent)) })
        }
        if (kind != null) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(range == ListenRange.WEEK, { range = ListenRange.WEEK }, { Text(stringResource(R.string.lb_week)) })
                FilterChip(range == ListenRange.MONTH, { range = ListenRange.MONTH }, { Text(stringResource(R.string.lb_month)) })
                FilterChip(range == ListenRange.YEAR, { range = ListenRange.YEAR }, { Text(stringResource(R.string.lb_year)) })
                FilterChip(range == ListenRange.ALL, { range = ListenRange.ALL }, { Text(stringResource(R.string.lb_all)) })
            }
        }
        failure?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (failure == null && entries == null) Text(stringResource(R.string.home_loading))
        if (failure == null && entries?.isEmpty() == true) Text(stringResource(R.string.lb_empty))
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        if (kind == ListenKind.SONGS && entries?.isNotEmpty() == true) {
            androidx.compose.material3.OutlinedButton(enabled = !saving, onClick = {
                val list = entries.orEmpty()
                scope.launch {
                    saving = true
                    message = null
                    try {
                        val result = resolver.resolveAll(
                            list.map { WantedTrack(it.title, listOfNotNull(it.artist)) },
                        ) { done, total -> message = "Suche Songs: $done von $total" }
                        val name = rangeName + " " + java.time.LocalDate.now()
                        val count = if (result.songs.isEmpty()) 0 else saver.save(name, result.songs.map { it.song.id })
                        message = if (count == 0) "Nichts gefunden, keine Playlist angelegt"
                        else "Playlist \"$name\" mit $count Songs gespeichert" +
                            if (result.missing.isNotEmpty()) " (${result.missing.size} nicht gefunden)" else ""
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        message = "Fehler: ${e.message ?: e.javaClass.simpleName}"
                    } finally {
                        saving = false
                    }
                }
            }) { Text(stringResource(R.string.lb_make_playlist)) }
        }
        entries?.forEachIndexed { index, entry ->
            val playable = kind != ListenKind.ARTISTS && kind != ListenKind.ALBUMS
            Column(
                Modifier.fillMaxWidth()
                    .clickable {
                        // A song is searched on YouTube Music and played, an artist or album is searched for its songs
                        scope.launch {
                            val query = listOfNotNull(entry.artist, entry.title).joinToString(" ")
                            val found = try {
                                resolver.search(query)
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                emptyList()
                            }
                            val songs = found.map {
                                PlayableSong(it.song.id, it.song.name ?: it.song.id, it.artists.mapNotNull { a -> a.name })
                            }
                            if (songs.isEmpty()) message = "Nichts gefunden: ${entry.title}"
                            else {
                                message = null
                                player.play(if (playable) songs.take(1) else songs, 0)
                            }
                        }
                    }
                    .padding(vertical = 4.dp),
            ) {
                Text("${index + 1}. ${entry.title}", style = MaterialTheme.typography.bodyLarge)
                val detail = listOfNotNull(entry.artist, entry.count?.let { stringResource(R.string.lb_times, it) })
                    .joinToString(" · ")
                if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
