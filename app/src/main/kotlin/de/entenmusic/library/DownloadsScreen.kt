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

import android.text.format.Formatter
import androidx.annotation.OptIn
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.ContentMetadata
import coil3.compose.AsyncImage
import de.entenmusic.R
import de.entenmusic.download.DownloadCache
import de.entenmusic.download.SongDownloads
import de.entenmusic.download.downloadKey
import de.entenmusic.playback.PlayableSong
import de.entenmusic.playback.PlayerConnection
import de.entenmusic.playback.PlayerIcons
import de.entenmusic.ui.BackButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import me.knighthat.kreate3.database.repository.UserSongRepository
import org.koin.compose.koinInject

/** One downloaded song as the list shows it. */
private data class DownloadRow(val id: String, val title: String, val artists: List<String>, val cover: android.net.Uri?, val bytes: Long)

/**
 * Everything kept on the device for offline listening: what it is, how much room it takes, play it,
 * delete single songs or all of them.
 */
@OptIn(UnstableApi::class)
@Composable
fun DownloadsScreen(onBack: () -> Unit) {
    val downloads = koinInject<SongDownloads>()
    val cache = koinInject<DownloadCache>().cache
    val userSongs = koinInject<UserSongRepository>()
    val player = koinInject<PlayerConnection>()
    val context = LocalContext.current
    val state by downloads.state.collectAsStateWithLifecycle()
    var rows by remember { mutableStateOf<List<DownloadRow>>(emptyList()) }
    // The folders of the song cache and the picture cache, summed up next to the downloads
    var cacheBytes by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    LaunchedEffect(state.usedBytes) {
        cacheBytes = withContext(Dispatchers.IO) {
            context.cacheDir.resolve("song_cache").walkTopDown().filter { it.isFile }.sumOf { it.length() } to
                context.cacheDir.resolve("image_cache").walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }
    }

    LaunchedEffect(state.downloaded) {
        rows = withContext(Dispatchers.IO) {
            state.downloaded.map { id ->
                val song = runCatching { userSongs.find(id).first() }.getOrNull()
                val bytes = ContentMetadata.getContentLength(cache.getContentMetadata(downloadKey(id))).coerceAtLeast(0)
                DownloadRow(id, song?.name ?: id, song?.artists.orEmpty(), song?.thumbnail, bytes)
            }.sortedBy { it.title.lowercase() }
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.safeDrawingPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack)
                Text(
                    stringResource(R.string.downloads_title),
                    modifier = Modifier.padding(start = 8.dp),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            // What is stored and what is free, one line each
            val stat = remember { android.os.StatFs(context.filesDir.absolutePath) }
            val free = stat.availableBytes
            val total = stat.totalBytes
            androidx.compose.material3.Card(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
                    StorageLine(pluralStringResource(R.plurals.storage_downloads, rows.size, rows.size), Formatter.formatShortFileSize(context, state.usedBytes))
                    cacheBytes?.let { (songs, images) ->
                        StorageLine(stringResource(R.string.storage_song_cache), Formatter.formatShortFileSize(context, songs))
                        StorageLine(stringResource(R.string.storage_images), Formatter.formatShortFileSize(context, images))
                        StorageLine(
                            stringResource(R.string.storage_all),
                            Formatter.formatShortFileSize(context, state.usedBytes + songs + images),
                            strong = true,
                        )
                    }
                    StorageLine(
                        stringResource(R.string.storage_free),
                        Formatter.formatShortFileSize(context, free) + " / " + Formatter.formatShortFileSize(context, total),
                        strong = true,
                    )
                }
            }
            Text(
                stringResource(R.string.downloads_where),
                modifier = Modifier.padding(vertical = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (state.busy) Text(
                stringResource(R.string.downloads_busy, state.queued + 1, state.percent),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
            )
            Row(modifier = Modifier.padding(vertical = 8.dp)) {
                OutlinedButton(
                    enabled = rows.isNotEmpty(),
                    onClick = { downloads.removeAll() },
                ) { Text(stringResource(R.string.downloads_delete_all)) }
            }
            if (rows.isEmpty()) Text(stringResource(R.string.downloads_empty), modifier = Modifier.padding(top = 16.dp))
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(rows, key = { it.id }) { row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val playable = rows.map { PlayableSong(it.id, it.title, it.artists, it.cover) }
                                player.play(playable, rows.indexOf(row))
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            model = row.cover,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(6.dp)),
                        )
                        Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(row.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                (row.artists.joinToString(", ").takeIf { it.isNotBlank() }?.plus(" • ").orEmpty()) +
                                    Formatter.formatShortFileSize(context, row.bytes),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { downloads.remove(listOf(row.id)) }) {
                            Icon(PlayerIcons.Delete, stringResource(R.string.downloads_delete))
                        }
                    }
                }
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun StorageLine(label: String, value: String, strong: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(label, modifier = Modifier.weight(1f), fontWeight = if (strong) androidx.compose.ui.text.font.FontWeight.Bold else null)
        Text(value, fontWeight = if (strong) androidx.compose.ui.text.font.FontWeight.Bold else null)
    }
}
