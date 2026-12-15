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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import de.entenmusic.R
import de.entenmusic.playback.PlayableSong
import de.entenmusic.playback.PlayerConnection
import de.entenmusic.playback.PlayerIcons
import de.entenmusic.playback.PlayerControl
import de.entenmusic.ui.BackButton
import me.knighthat.kreate3.database.model.PeriodPlay
import kotlinx.coroutines.delay
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Everything that was played on the device, the newest first, a heading for every day. A song is
 * played by tapping it or its play button, the plus puts it into a playlist.
 */
@Composable
fun HistoryScreen(onBack: () -> Unit, viewModel: HistoryViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // The list is read again every few seconds: a song heard just now (10 seconds are enough) shows up
    val historyLifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(Unit) {
        historyLifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) {
                delay(2_000)
                viewModel.refresh()
            }
        }
    }
    val player = koinInject<PlayerConnection>()
    var adding by remember { mutableStateOf<PeriodPlay?>(null) }
    val zone = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now(zone) }
    val dayFormat = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
    val timeFormat = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }

    adding?.let { play ->
        val song = play.song
        SongMenuSheet(
            song = MenuSong(song.songId, song.name.orEmpty(), song.artists, song.thumbnail),
            onDismiss = { adding = null },
            directAction = PlayerControl.PLAYLIST_ADD,
        )
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack)
                Text(
                    stringResource(R.string.history_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f).padding(start = 12.dp),
                )
                val context = androidx.compose.ui.platform.LocalContext.current
                val done = stringResource(R.string.library_export_done)
                val failed = stringResource(R.string.library_export_failed)
                val exportScope = androidx.compose.runtime.rememberCoroutineScope()
                val saver = androidx.activity.compose.rememberLauncherForActivityResult(
                    androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/csv"),
                ) { uri ->
                    if (uri != null) exportScope.launch {
                        val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            try {
                                val text = historyCsv(state.plays)
                                // A byte order mark so Excel reads the umlauts as UTF-8
                                context.contentResolver.openOutputStream(uri, "wt")?.use {
                                    it.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + text.toByteArray())
                                } != null
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                false
                            }
                        }
                        android.widget.Toast.makeText(context, if (ok) done else failed, android.widget.Toast.LENGTH_LONG).show()
                    }
                }
                IconButton(enabled = state.plays.isNotEmpty(), onClick = { saver.launch("EntenMusic-Verlauf.csv") }) {
                    Icon(PlayerIcons.Download, stringResource(R.string.history_export))
                }
            }
            when {
                state.loading -> Text(stringResource(R.string.history_loading))
                state.failed != null -> Text(
                    stringResource(R.string.history_failed, state.failed.orEmpty()),
                    color = MaterialTheme.colorScheme.error,
                )
                state.plays.isEmpty() -> Text(stringResource(R.string.history_empty))
                else -> {
                    // A heading in front of the first play of each day
                    val rows = remember(state.plays) {
                        buildList<Any> {
                            var last: LocalDate? = null
                            state.plays.forEach { play ->
                                val day = Instant.ofEpochMilli(play.playedAt.toEpochMilliseconds()).atZone(zone).toLocalDate()
                                if (day != last) add(day).also { last = day }
                                add(play)
                            }
                        }
                    }
                    LazyColumn(modifier = Modifier.fillMaxWidth()) {
                        items(rows, key = { if (it is PeriodPlay) "p${it.id}" else "d$it" }) { row ->
                            if (row is LocalDate) {
                                Text(
                                    when (row) {
                                        today -> stringResource(R.string.history_today)
                                        today.minusDays(1) -> stringResource(R.string.history_yesterday)
                                        else -> row.format(dayFormat)
                                    },
                                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                            } else if (row is PeriodPlay) {
                                val song = row.song
                                val playable = PlayableSong(song.songId, song.name.orEmpty(), song.artists, artwork = song.thumbnail)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { player.play(listOf(playable), 0) }
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    AsyncImage(
                                        model = song.thumbnail,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .padding(end = 12.dp)
                                            .size(52.dp)
                                            .clip(RoundedCornerShape(6.dp)),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(song.name.orEmpty(), maxLines = 1, style = MaterialTheme.typography.bodyLarge)
                                        Text(
                                            song.artists.joinToString(),
                                            maxLines = 1,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        val time = Instant.ofEpochMilli(row.playedAt.toEpochMilliseconds()).atZone(zone).toLocalTime()
                                            .format(timeFormat)
                                        Text(
                                            listOfNotNull(time, formatDuration(song.duration)).joinToString(" · "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(onClick = { player.play(listOf(playable), 0) }) {
                                        Icon(PlayerIcons.Play, stringResource(R.string.history_play))
                                    }
                                    IconButton(onClick = { adding = row }) {
                                        Icon(PlayerIcons.PlaylistAdd, stringResource(R.string.history_add))
                                    }
                                }
                                HorizontalDivider()
                            }
                        }
                    }
                }
            }
        }
    }
}
