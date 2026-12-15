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
