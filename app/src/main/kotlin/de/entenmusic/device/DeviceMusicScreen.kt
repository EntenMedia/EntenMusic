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
package de.entenmusic.device

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import android.content.pm.PackageManager
import de.entenmusic.R
import de.entenmusic.library.formatDuration
import de.entenmusic.playback.PlayerConnection
import de.entenmusic.playback.PlayerIcons
import de.entenmusic.ui.BackButton
import org.koin.compose.koinInject
import kotlin.time.Duration.Companion.milliseconds

/**
 * The music files on the device, read from the system's media store. They play like any other
 * song, but they are not put into the library: favorites, history and the saved queue do not know
 * them yet.
 */
@Composable
fun DeviceMusicScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val player = koinInject<PlayerConnection>()
    var allowed by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, DeviceMusic.permission) == PackageManager.PERMISSION_GRANTED)
    }
    val asker = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    var songs by remember { mutableStateOf<List<DeviceSong>?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }

    LaunchedEffect(allowed) {
        if (allowed) {
            failure = null
            songs = try {
                DeviceMusic.list(context.contentResolver)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = e.message ?: e.javaClass.simpleName
                emptyList()
            }
        }
    }
    val preference = me.knighthat.kreate3.preferences.Preferences.DEVICE_IN_LIBRARY
    var inLibrary by remember { mutableStateOf(preference.value) }
    val saverForLibrary = koinInject<de.entenmusic.library.SongListSaver>()
    // As a fixed source the files come into the library, the library shows them with the rest
    LaunchedEffect(songs, inLibrary) {
        val files = songs
        if (inLibrary && files != null) runCatching { saverForLibrary.adopt(files) }
    }
    val shown = remember(songs, query) { songs.orEmpty().filter { it.matches(query) } }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.safeDrawingPadding().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack)
                Text(
                    stringResource(R.string.device_title),
                    modifier = Modifier.padding(start = 12.dp),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            if (allowed) Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.device_in_library), modifier = Modifier.weight(1f))
                androidx.compose.material3.Switch(checked = inLibrary, onCheckedChange = {
                    inLibrary = it
                    preference.update(it)
                })
            }
            if (!allowed) {
                Text(stringResource(R.string.device_permission_hint))
                Button(onClick = { asker.launch(DeviceMusic.permission) }) { Text(stringResource(R.string.device_permission_ask)) }
            } else if (songs == null) {
                Text(stringResource(R.string.home_loading))
            } else {
                failure?.let { Text(stringResource(R.string.home_failed, it), color = MaterialTheme.colorScheme.error) }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.library_search_hint)) },
                )
                if (shown.isEmpty()) Text(stringResource(R.string.device_empty))
                else Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { player.play(shown.map { it.playable() }, 0) }) {
                        Icon(PlayerIcons.Play, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.player_play))
                    }
                    OutlinedButton(onClick = { player.play(shown.shuffled().map { it.playable() }, 0) }) {
                        Text(stringResource(R.string.player_shuffle))
                    }
                    Text(pluralStringResource(R.plurals.device_count, shown.size, shown.size), style = MaterialTheme.typography.bodySmall)
                }
                if (shown.isNotEmpty()) {
                    val saver = koinInject<de.entenmusic.library.SongListSaver>()
                    de.entenmusic.library.SaveListButton(
                        title = stringResource(R.string.device_title),
                        enabled = true,
                    ) { name -> saver.saveFiles(name, shown) }
                }
                LazyColumn {
                    itemsIndexed(shown, key = { _, song -> song.mediaId }) { index, song ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { player.play(shown.map { it.playable() }, index) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(song.title, maxLines = 1)
                                Text(
                                    listOf(song.artist, song.album).filter { it.isNotEmpty() }.joinToString(" - "),
                                    maxLines = 1,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            formatDuration(song.durationMs.milliseconds)?.let {
                                Text(it, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
