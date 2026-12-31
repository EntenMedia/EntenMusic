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

import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import de.entenmusic.ui.BackButton
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import kotlinx.coroutines.launch
import de.entenmusic.playback.PlayerIcons
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import me.knighthat.kreate3.database.model.UserPlaylist
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.entenmusic.R
import de.entenmusic.download.SongDownloads
import de.entenmusic.playback.PlayableSong
import de.entenmusic.playback.PlayerConnection
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import org.koin.core.parameter.parametersOf
import kotlin.math.roundToInt

/**
 * One playlist. The order is changed by dragging the ≡ handle or with the arrow buttons, a tap
 * plays from that song. At the end the AI's suggestions, which are only added when picked.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlaylistDetailScreen(
    playlistId: Long,
    onBack: () -> Unit,
    viewModel: PlaylistDetailViewModel = koinViewModel(key = "playlist-$playlistId", parameters = { parametersOf(playlistId) }),
) {
    val player = koinInject<PlayerConnection>()
    // Only the id, so the list is not redrawn for every other change of the player
    val startId = remember(player) { player.state.value.mediaId }
    val currentId by remember(player) { player.state.map { it.mediaId }.distinctUntilChanged() }
        .collectAsStateWithLifecycle(startId)
    val playlist by viewModel.playlist.collectAsStateWithLifecycle()
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val ytSaving by viewModel.ytSaving.collectAsStateWithLifecycle()
    val downloads = koinInject<SongDownloads>()
    val downloadState by downloads.state.collectAsStateWithLifecycle()
    var ytDialogOpen by remember { mutableStateOf(false) }

    // The order shown is the order played. Dragging only works in the own order, the other two sort
    var sortName by rememberSaveable { mutableStateOf("MANUAL") }
    val manual = sortName == "MANUAL"
    val shown = remember(entries, sortName) {
        when (sortName) {
            "TITLE" -> entries.sortedBy { (it.song.name ?: it.song.id).lowercase() }
            "ARTIST" -> entries.sortedBy { it.artists.firstOrNull().orEmpty().lowercase() }
            else -> entries
        }
    }
    val playable = shown.map {
        PlayableSong(it.song.id, it.song.name ?: it.song.id, it.artists, artwork = it.song.thumbnail)
    }
    val repo = koinInject<me.knighthat.kreate3.database.repository.PlaylistRepository>()
    val flags = koinInject<PlaylistFlags>()
    val favoriteIds by flags.favorites.collectAsStateWithLifecycle()
    // Songs marked to be skipped are left out when the playlist plays, a tap on one still plays it
    val skippedAll by flags.skipped.collectAsStateWithLifecycle()
    val skipped = skippedAll[playlistId].orEmpty()
    val context = androidx.compose.ui.platform.LocalContext.current
    // Saves the playlist as a CSV file where the user picks it
    val csvDone = stringResource(R.string.playlist_export_done)
    val csvFailed = stringResource(R.string.playlist_export_failed)
    val csvSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            val text = playlistCsv(entries)
            val ok = try {
                // A byte order mark so Excel reads the umlauts as UTF-8
                context.contentResolver.openOutputStream(uri, "wt")
                    ?.use { it.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + text.toByteArray()) } != null
            } catch (_: java.io.IOException) {
                false
            }
            android.widget.Toast.makeText(context, if (ok) csvDone else csvFailed, android.widget.Toast.LENGTH_LONG).show()
        }
    }
    fun playFrom(index: Int?) {
        val keep = shown.indices.filter { it == index || shown[it].song.id !in skipped }
        if (keep.isEmpty()) return
        player.play(keep.map { playable[it] }, if (index == null) 0 else keep.indexOf(index))
    }
    val scope = rememberCoroutineScope()
    var renaming by remember { mutableStateOf(false) }
    // The picked picture waits here until the user saves it
    var pendingCover by remember { mutableStateOf<android.net.Uri?>(null) }
    var coverFailed by remember { mutableStateOf(false) }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { picture ->
        val current = playlist
        if (picture != null && current != null) scope.launch {
            val copy = CoverFiles.import(context, picture, "playlist-${current.id}")
            if (copy != null) pendingCover = copy else coverFailed = true
        }
    }
    pendingCover?.let { picked ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pendingCover = null },
            title = { Text(stringResource(R.string.playlist_cover_title)) },
            text = {
                AsyncImage(
                    model = picked,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(220.dp).clip(RoundedCornerShape(12.dp)),
                )
            },
            confirmButton = {
                androidx.compose.material3.Button(onClick = {
                    val current = playlist
                    pendingCover = null
                    if (current != null) scope.launch { runCatching { repo.save(current.copy(thumbnail = picked)) } }
                }) { Text(stringResource(R.string.playlist_cover_save)) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { pendingCover = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
    if (coverFailed) androidx.compose.material3.AlertDialog(
        onDismissRequest = { coverFailed = false },
        text = { Text(stringResource(R.string.playlist_cover_failed)) },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = { coverFailed = false }) {
                Text(stringResource(R.string.action_ok))
            }
        },
    )
    var menuSong by remember { mutableStateOf<MenuSong?>(null) }

    val listState = rememberLazyListState()
    // The song being dragged and how far it is, it moves with the finger and is placed on release
    var draggedId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }

    // Near the top or bottom edge the list scrolls on its own while a song is held, the faster the
    // closer to the edge. The song stays under the finger: what the list scrolls is added to its offset.
    val edgePx = with(androidx.compose.ui.platform.LocalDensity.current) { 96.dp.toPx() }
    val maxStepPx = with(androidx.compose.ui.platform.LocalDensity.current) { 18.dp.toPx() }
    LaunchedEffect(draggedId) {
        val id = draggedId ?: return@LaunchedEffect
        while (draggedId == id) {
            val info = listState.layoutInfo
            val item = info.visibleItemsInfo.firstOrNull { it.key == id }
            if (item != null) {
                val center = item.offset + dragOffset + item.size / 2f
                val top = info.viewportStartOffset + edgePx
                val bottom = info.viewportEndOffset - edgePx
                val step = when {
                    center < top -> -maxStepPx * ((top - center) / edgePx).coerceIn(0.1f, 1f)
                    center > bottom -> maxStepPx * ((center - bottom) / edgePx).coerceIn(0.1f, 1f)
                    else -> 0f
                }
                if (step != 0f) dragOffset += listState.scrollBy(step)
            }
            androidx.compose.runtime.withFrameNanos { }
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BackButton(onBack)
                    Text(
                        playlist?.name.orEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 12.dp),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    Button(
                        enabled = playable.isNotEmpty(),
                        onClick = { playFrom(null) },
                    ) {
                        Icon(PlayerIcons.Play, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.player_play))
                    }
                }
            }
            item {
                val total = entries.fold(kotlin.time.Duration.ZERO) { sum, entry ->
                    sum + (entry.song.duration ?: kotlin.time.Duration.ZERO)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PlaylistCoverImage(
                        playlist?.thumbnail,
                        entries.mapNotNull { it.song.thumbnail }.distinct().take(4),
                        96.dp,
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp),
                    ) {
                        Text(
                            stringResource(R.string.playlist_stats, entries.size, formatTotal(total)),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                    playlist?.let { current ->
                        IconButton(onClick = {
                            scope.launch { runCatching { repo.save(current.copy(isPinned = !current.isPinned)) } }
                        }) {
                            Icon(
                                PlayerIcons.Pin, stringResource(R.string.playlist_pin),
                                tint = if (current.isPinned) MaterialTheme.colorScheme.secondary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { flags.toggleFavorite(current.id) }) {
                            val marked = current.id in favoriteIds
                            Icon(
                                if (marked) PlayerIcons.Heart else PlayerIcons.HeartOutline,
                                stringResource(R.string.playlist_favorite),
                                tint = if (marked) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { renaming = true }) {
                            Icon(PlayerIcons.Edit, stringResource(R.string.playlist_rename))
                        }
                        IconButton(onClick = { coverPicker.launch("image/*") }) {
                            Icon(PlayerIcons.Image, stringResource(R.string.playlist_change_cover))
                        }
                        IconButton(onClick = { csvSaver.launch(playlistCsvName(current.name)) }) {
                            Icon(PlayerIcons.Download, stringResource(R.string.playlist_export_csv))
                        }
                        IconButton(onClick = { sharePlaylist(context, current.name, entries) }) {
                            Icon(PlayerIcons.Share, stringResource(R.string.playlist_share))
                        }
                    }
                }
            }
            item {
                val linked = !playlist?.remoteId.isNullOrBlank()
                OutlinedButton(
                    enabled = entries.isNotEmpty() && !ytSaving,
                    onClick = {
                        if (linked) {
                            viewModel.saveToYouTube(songIdsInOrder = shown.map { it.song.id })
                        } else {
                            ytDialogOpen = true
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(PlayerIcons.Cloud, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(
                            when {
                                ytSaving -> R.string.playlist_yt_saving
                                linked -> R.string.playlist_yt_update
                                else -> R.string.playlist_yt_save
                            }
                        )
                    )
                }
            }
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        "MANUAL" to R.string.playlist_sort_manual,
                        "TITLE" to R.string.playlist_sort_title,
                        "ARTIST" to R.string.playlist_sort_artist,
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = sortName == key,
                            onClick = { sortName = key },
                            label = { Text(stringResource(label)) },
                            leadingIcon = if (key == "MANUAL") null else {
                                { Icon(PlayerIcons.Sort, null, Modifier.size(18.dp)) }
                            } ,
                        )
                    }
                }
            }
            item {
                // The songs of the playlist, one after the other; what is on the device stays there
                val ids = entries.map { it.song.id }
                val onDevice = ids.count { it in downloadState.downloaded }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            enabled = ids.isNotEmpty() && onDevice < ids.size,
                            onClick = { downloads.download(ids) },
                        ) { Text(stringResource(R.string.download_all)) }
                        if (downloadState.busy) {
                            TextButton(onClick = downloads::cancelAll) { Text(stringResource(R.string.download_stop)) }
                        }
                        if (onDevice > 0) {
                            TextButton(onClick = { downloads.remove(ids) }) {
                                Text(stringResource(R.string.download_remove_all))
                            }
                        }
                    }
                    if (ids.isNotEmpty()) Text(
                        "$onDevice / ${ids.size} " + stringResource(R.string.download_song_done),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (downloadState.busy) {
                        val total = downloadState.done + downloadState.failed + downloadState.queued + 1
                        Text(
                            stringResource(
                                R.string.download_progress,
                                downloadState.done + downloadState.failed + 1, total, downloadState.percent,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    } else if (downloadState.done + downloadState.failed > 0) {
                        Text(
                            stringResource(R.string.download_result, downloadState.done, downloadState.failed),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (downloadState.failed > 0) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    downloadState.message?.let { text ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(text, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.tertiary)
                            TextButton(onClick = downloads::messageShown) { Text(stringResource(R.string.action_ok)) }
                        }
                    }
                }
            }
            item {
                var mergeList by remember { mutableStateOf<List<UserPlaylist>?>(null) }
                val toolScope = rememberCoroutineScope()
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = viewModel::removeDuplicates) { Text(stringResource(R.string.pl_tool_duplicates)) }
                    OutlinedButton(
                        enabled = !manual,
                        onClick = { viewModel.applyOrder(shown.map { it.song.id }) },
                    ) { Text(stringResource(R.string.pl_tool_apply_order)) }
                    OutlinedButton(onClick = { toolScope.launch { mergeList = viewModel.otherPlaylists() } }) {
                        Text(stringResource(R.string.pl_tool_merge))
                    }
                }
                mergeList?.let { list ->
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { mergeList = null },
                        title = { Text(stringResource(R.string.pl_tool_merge_title)) },
                        text = {
                            Column(Modifier.verticalScroll(rememberScrollState())) {
                                if (list.isEmpty()) Text(stringResource(R.string.pl_tool_merge_none))
                                list.forEach { target ->
                                    TextButton(onClick = {
                                        viewModel.mergeInto(target.id, target.name)
                                        mergeList = null
                                    }) { Text(target.name) }
                                }
                            }
                        },
                        confirmButton = { TextButton(onClick = { mergeList = null }) { Text(stringResource(R.string.action_cancel)) } },
                    )
                }
            }
            message?.let { text ->
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.tertiary)
                        TextButton(onClick = viewModel::messageShown) {
                            Text(stringResource(R.string.action_ok))
                        }
                    }
                }
            }
            if (entries.isEmpty()) item { Text(stringResource(R.string.playlist_empty)) }

            itemsIndexed(shown, key = { _, entry -> entry.song.id }) { index, entry ->
                val dragged = draggedId == entry.song.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(if (dragged) 1f else 0f)
                        .graphicsLayer { translationY = if (dragged) dragOffset else 0f }
                        .combinedClickable(
                            onClick = { playFrom(index) },
                            onLongClick = {
                                menuSong = MenuSong(
                                    entry.song.id, entry.song.name ?: entry.song.id, entry.artists, entry.song.thumbnail,
                                )
                            },
                        )
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (manual) {
                        // A wide, tall grip: a thumb on a tablet finds it, the rest of the row opens the song
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .size(width = 72.dp, height = 56.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .pointerInput(entry.song.id, index, shown.size) {
                                    detectDragGestures(
                                        onDragStart = {
                                            draggedId = entry.song.id
                                            dragOffset = 0f
                                        },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            dragOffset += amount.y
                                        },
                                        onDragEnd = {
                                            val height = listState.layoutInfo.visibleItemsInfo
                                                .firstOrNull { it.key == entry.song.id }?.size
                                            if (height != null && height > 0) {
                                                val places = (dragOffset / height).roundToInt()
                                                    .coerceIn(-index, shown.lastIndex - index)
                                                if (places != 0) viewModel.move(entry.song.id, places)
                                            }
                                            draggedId = null
                                            dragOffset = 0f
                                        },
                                        onDragCancel = {
                                            draggedId = null
                                            dragOffset = 0f
                                        },
                                    )
                                },
                        ) {
                            Icon(
                                PlayerIcons.DragHandle, stringResource(R.string.playlist_drag),
                                modifier = Modifier.size(32.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    AsyncImage(
                        model = entry.song.thumbnail,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .size(48.dp)
                            .clip(RoundedCornerShape(6.dp)),
                    )
                    val skip = entry.song.id in skipped
                    // The song that is playing stands out in the accent colour, title and artist
                    val current = entry.song.id == currentId
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .then(if (skip) Modifier.alpha(0.45f) else Modifier),
                    ) {
                        Text(
                            (if (entry.song.id in downloadState.downloaded) "⬇ " else "") +
                                (entry.song.name ?: entry.song.id),
                            maxLines = 1,
                            color = if (current) MaterialTheme.colorScheme.secondary else Color.Unspecified,
                            textDecoration = if (skip) TextDecoration.LineThrough else null,
                        )
                        Text(
                            entry.artists.joinToString(", "),
                            maxLines = 1,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (current) MaterialTheme.colorScheme.secondary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    formatDuration(entry.song.duration)?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 8.dp))
                    }
                    IconButton(onClick = { flags.toggleSkipped(playlistId, entry.song.id) }) {
                        Icon(
                            PlayerIcons.Block,
                            stringResource(if (skip) R.string.playlist_unskip else R.string.playlist_skip),
                            tint = if (skip) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { viewModel.remove(entry.song.id) }) {
                        Icon(PlayerIcons.RemoveFromList, stringResource(R.string.menu_remove_from_playlist))
                    }
                }
                HorizontalDivider()
            }

            item {
                Text(
                    stringResource(R.string.suggestions_title),
                    modifier = Modifier.padding(top = 16.dp),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            when (val state = suggestions) {
                SuggestionsState.Idle -> item {
                    OutlinedButton(onClick = viewModel::suggest) {
                        Text(stringResource(R.string.suggestions_load))
                    }
                }

                SuggestionsState.Loading -> item { Text(stringResource(R.string.suggestions_loading)) }

                is SuggestionsState.Failed -> item {
                    Column {
                        Text(
                            stringResource(R.string.suggestions_failed, state.reason.orEmpty()),
                            color = MaterialTheme.colorScheme.error,
                        )
                        OutlinedButton(onClick = viewModel::suggest) {
                            Text(stringResource(R.string.suggestions_load))
                        }
                    }
                }

                is SuggestionsState.Ready -> {
                    items(state.tracks.size) { index ->
                        val track = state.tracks[index]
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.title, maxLines = 1)
                                Text(
                                    track.artists.joinToString(", "),
                                    maxLines = 1,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = { viewModel.accept(track) }) { Text("＋") }
                            TextButton(onClick = { viewModel.reject(track) }) { Text("✕") }
                        }
                    }
                    if (state.shortfall > 0) item {
                        Text(
                            pluralStringResource(
                                R.plurals.suggestions_shortfall, state.shortfall, state.shortfall
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    item {
                        OutlinedButton(onClick = viewModel::suggest) {
                            Text(stringResource(R.string.suggestions_reload))
                        }
                    }
                }
            }
        }
    }

    menuSong?.let { song ->
        SongMenuSheet(song, onDismiss = { menuSong = null }, onRemoveFromPlaylist = { viewModel.remove(song.id) })
    }
    if (ytDialogOpen) playlist?.let { current ->
        var privacy by remember { mutableStateOf(me.knighthat.kreate3.provider.youtube.PlaylistPrivacy.PRIVATE) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { ytDialogOpen = false },
            title = { Text(stringResource(R.string.playlist_yt_save)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.playlist_yt_dialog_hint, current.name),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        me.knighthat.kreate3.provider.youtube.PlaylistPrivacy.entries.forEach { option ->
                            FilterChip(
                                selected = privacy == option,
                                onClick = { privacy = option },
                                label = {
                                    Text(
                                        stringResource(
                                            when (option) {
                                                me.knighthat.kreate3.provider.youtube.PlaylistPrivacy.PUBLIC -> R.string.remote_privacy_public
                                                me.knighthat.kreate3.provider.youtube.PlaylistPrivacy.UNLISTED -> R.string.remote_privacy_unlisted
                                                me.knighthat.kreate3.provider.youtube.PlaylistPrivacy.PRIVATE -> R.string.remote_privacy_private
                                            }
                                        )
                                    )
                                },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    ytDialogOpen = false
                    viewModel.saveToYouTube(privacy = privacy, songIdsInOrder = shown.map { it.song.id })
                }) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { ytDialogOpen = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
    if (renaming) playlist?.let { current ->
        NamePlaylistDialog(
            onDismiss = { renaming = false },
            onCreate = { name ->
                scope.launch { runCatching { repo.save(current.copy(name = name.trim())) } }
                renaming = false
            },
            initial = current.name,
            confirm = R.string.action_save,
        )
    }
}

/**
 * Shares the playlist: the list of songs as text for a chat, and the CSV file along, which the
 * other person opens with the CSV import of the app.
 */
private fun sharePlaylist(context: android.content.Context, name: String, entries: List<PlaylistEntry>) {
    val dir = java.io.File(context.cacheDir, "updates").apply { mkdirs() }
    val file = java.io.File(dir, playlistCsvName(name))
    file.writeBytes(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + playlistCsv(entries).toByteArray())
    val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".updates", file)
    val text = buildString {
        appendLine(name)
        entries.forEach { entry ->
            appendLine((entry.artists.joinToString(", ").takeIf { it.isNotBlank() }?.let { "$it - " }.orEmpty()) + (entry.song.name ?: entry.song.id))
        }
    }
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "text/csv"
        putExtra(android.content.Intent.EXTRA_STREAM, uri)
        putExtra(android.content.Intent.EXTRA_SUBJECT, name)
        putExtra(android.content.Intent.EXTRA_TEXT, text)
        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(android.content.Intent.createChooser(send, null))
}
