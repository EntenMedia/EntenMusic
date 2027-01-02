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

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.res.pluralStringResource
import de.entenmusic.ui.BackButton
import org.koin.compose.koinInject
import me.knighthat.kreate3.database.model.UserPlaylist
import de.entenmusic.playback.PlayerIcons
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.entenmusic.R
import de.entenmusic.ui.rememberIsWide
import org.koin.androidx.compose.koinViewModel

/** The user's playlists: open, create, delete. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PlaylistsScreen(
    onBack: () -> Unit,
    onOpen: (Long) -> Unit,
    onOpenImport: () -> Unit,
    onOpenYouTube: () -> Unit,
    viewModel: PlaylistsViewModel = koinViewModel(),
) {
    // Reload on every visit so playlists imported via CSV show up immediately.
    LaunchedEffect(Unit) { viewModel.refresh() }
    val playlists by viewModel.list.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val covers by viewModel.covers.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val flags = koinInject<PlaylistFlags>()
    val favoriteIds by flags.favorites.collectAsStateWithLifecycle()
    var renaming by remember { mutableStateOf<UserPlaylist?>(null) }
    var onlyFavorites by remember { mutableStateOf(false) }
    val categories by flags.categories.collectAsStateWithLifecycle()
    // The category that is shown, `null` for all playlists
    var category by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(categories) { if (category != null && category !in categories.names) category = null }
    var addingCategory by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<String?>(null) }
    var sorting by remember { mutableStateOf<UserPlaylist?>(null) }
    // Pinned ones first, then the favorites, the rest in the order of the list
    val shown = remember(playlists, favoriteIds, onlyFavorites, categories, category) {
        playlists
            .filter { !onlyFavorites || it.id in favoriteIds }
            .filter { category == null || categories.categoryOf(it.id) == category }
            .sortedWith(compareByDescending<UserPlaylist> { it.isPinned }.thenByDescending { it.id in favoriteIds })
    }
    val wide = rememberIsWide()
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Long?>(null) }
    // Merging: playlists are ticked, two or more become a new one
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<Long>()) }
    var merging by remember { mutableStateOf(false) }
    val notice by viewModel.notice.collectAsStateWithLifecycle()

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack)
                Text(
                    stringResource(R.string.playlists_title),
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 12.dp),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
                Button(onClick = { creating = true }) {
                    Icon(PlayerIcons.PlaylistAdd, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.playlist_new))
                }
            }
            OutlinedButton(onClick = {
                selecting = !selecting
                selected = emptySet()
            }) {
                Icon(PlayerIcons.PlaylistAdd, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(if (selecting) R.string.playlists_merge_cancel else R.string.playlists_merge))
            }
            if (selecting) {
                Text(stringResource(R.string.playlists_merge_help), style = MaterialTheme.typography.bodySmall)
                Button(enabled = selected.size >= 2, onClick = { merging = true }) {
                    Text(pluralStringResource(R.plurals.playlists_merge_do, selected.size, selected.size))
                }
            }
            notice?.let {
                Text(it, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.clickable { viewModel.clearNotice() })
            }
            OutlinedButton(onClick = onOpenYouTube) {
                Icon(PlayerIcons.Radio, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.ytplaylists_title))
            }
            OutlinedButton(onClick = onOpenImport) {
                Icon(PlayerIcons.Download, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.playlists_import_csv))
            }
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = !onlyFavorites && category == null,
                    onClick = { onlyFavorites = false; category = null },
                    label = { Text(stringResource(R.string.playlists_all)) },
                )
                FilterChip(
                    selected = onlyFavorites,
                    onClick = { onlyFavorites = !onlyFavorites },
                    label = { Text(stringResource(R.string.playlists_only_favorites)) },
                    leadingIcon = { Icon(PlayerIcons.Heart, null, Modifier.size(18.dp)) },
                )
                categories.names.forEach { name ->
                    FilterChip(
                        selected = category == name,
                        onClick = { category = if (category == name) null else name },
                        label = { Text(name) },
                    )
                }
                AssistChip(
                    onClick = { addingCategory = true },
                    label = { Text(stringResource(R.string.playlists_category_new)) },
                    leadingIcon = { Icon(PlayerIcons.PlaylistAdd, null, Modifier.size(18.dp)) },
                )
            }
            category?.let { name ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { editingCategory = name }) {
                        Text(stringResource(R.string.playlists_category_edit, name))
                    }
                }
            }
            if (categories.names.isNotEmpty()) {
                Text(
                    stringResource(R.string.playlists_category_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (playlists.isEmpty()) {
                Text(stringResource(R.string.playlists_empty))
            } else {
                // Two columns when the screen is wide, one below the other otherwise
                LazyVerticalGrid(
                    columns = GridCells.Fixed(if (wide) 2 else 1),
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(shown, key = { it.id }) { playlist ->
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(onLongClick = { if (!selecting) sorting = playlist }) {
                                        if (selecting) {
                                            selected = if (playlist.id in selected) selected - playlist.id else selected + playlist.id
                                        } else onOpen(playlist.id)
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (selecting) androidx.compose.material3.Checkbox(
                                    checked = playlist.id in selected,
                                    onCheckedChange = {
                                        selected = if (it) selected + playlist.id else selected - playlist.id
                                    },
                                )
                                PlaylistCoverImage(playlist.thumbnail, covers[playlist.id].orEmpty(), 64.dp)
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 12.dp),
                                ) {
                                    Text(playlist.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2)
                                    categories.categoryOf(playlist.id)?.let {
                                        Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                    }
                                    stats[playlist.id]?.let {
                                        Text(
                                            stringResource(R.string.playlist_stats, it.count, formatTotal(it.duration)),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                IconButton(onClick = { viewModel.togglePin(playlist) }) {
                                    Icon(
                                        PlayerIcons.Pin, stringResource(R.string.playlist_pin),
                                        tint = if (playlist.isPinned) MaterialTheme.colorScheme.secondary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = { flags.toggleFavorite(playlist.id) }) {
                                    val marked = playlist.id in favoriteIds
                                    Icon(
                                        if (marked) PlayerIcons.Heart else PlayerIcons.HeartOutline,
                                        stringResource(R.string.playlist_favorite),
                                        tint = if (marked) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = { renaming = playlist }) {
                                    Icon(PlayerIcons.Edit, stringResource(R.string.playlist_rename))
                                }
                                IconButton(onClick = { deleting = playlist.id }) {
                                    Icon(PlayerIcons.Delete, stringResource(R.string.action_delete))
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }

    if (merging) {
        // In the order of the list, so the songs of the playlist above come first
        val ids = shown.map { it.id }.filter { it in selected }
        var preview by remember { mutableStateOf<MergePreview?>(null) }
        androidx.compose.runtime.LaunchedEffect(ids) { preview = viewModel.mergePreview(ids) }
        var mergedName by remember { mutableStateOf(shown.filter { it.id in ids }.joinToString(" + ") { it.name }.take(60)) }
        AlertDialog(
            onDismissRequest = { merging = false },
            title = { Text(stringResource(R.string.playlists_merge_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = mergedName,
                        onValueChange = { mergedName = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.playlist_name)) },
                    )
                    preview?.let {
                        Text(stringResource(R.string.playlists_merge_preview, it.total, it.unique, it.doubles))
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = mergedName.isNotBlank(), onClick = {
                    viewModel.merge(ids, mergedName)
                    merging = false
                    selecting = false
                    selected = emptySet()
                }) { Text(stringResource(R.string.playlists_merge_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { merging = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    if (addingCategory) CategoryNameDialog(
        title = R.string.playlists_category_new,
        initial = "",
        onDismiss = { addingCategory = false },
        onConfirm = { name ->
            flags.editCategories { it.added(name) }
            addingCategory = false
        },
    )

    editingCategory?.let { name ->
        var renamingCategory by remember(name) { mutableStateOf(false) }
        if (renamingCategory) CategoryNameDialog(
            title = R.string.playlist_rename,
            initial = name,
            onDismiss = { editingCategory = null },
            onConfirm = { newName ->
                flags.editCategories { it.renamed(name, newName) }
                if (category == name) category = categories.names.firstOrNull { it.equals(newName.trim(), true) } ?: newName.trim()
                editingCategory = null
            },
        ) else AlertDialog(
            onDismissRequest = { editingCategory = null },
            title = { Text(name) },
            text = { Text(stringResource(R.string.playlists_category_delete_info)) },
            confirmButton = {
                TextButton(onClick = {
                    flags.editCategories { it.removed(name) }
                    editingCategory = null
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { renamingCategory = true }) { Text(stringResource(R.string.playlist_rename)) }
                    TextButton(onClick = { editingCategory = null }) { Text(stringResource(R.string.action_cancel)) }
                }
            },
        )
    }

    sorting?.let { playlist ->
        AlertDialog(
            onDismissRequest = { sorting = null },
            title = { Text(stringResource(R.string.playlists_category_pick, playlist.name)) },
            text = {
                Column {
                    if (categories.names.isEmpty()) Text(stringResource(R.string.playlists_category_none_yet))
                    val current = categories.categoryOf(playlist.id)
                    (listOf<String?>(null) + categories.names).forEach { name ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    flags.editCategories { it.assign(playlist.id, name) }
                                    sorting = null
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.material3.RadioButton(selected = current == name, onClick = null)
                            Text(
                                name ?: stringResource(R.string.playlists_category_no),
                                modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    sorting = null
                    addingCategory = true
                }) { Text(stringResource(R.string.playlists_category_new)) }
            },
            dismissButton = { TextButton(onClick = { sorting = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    if (creating) NamePlaylistDialog(
        onDismiss = { creating = false },
        onCreate = {
            viewModel.create(it)
            creating = false
        },
    )

    renaming?.let { playlist ->
        NamePlaylistDialog(
            onDismiss = { renaming = null },
            onCreate = {
                viewModel.rename(playlist, it)
                renaming = null
            },
            initial = playlist.name,
            confirm = R.string.action_save,
        )
    }

    deleting?.let { id ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            text = { Text(stringResource(R.string.playlist_delete_question)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.delete(id)
                    deleting = null
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

/** Asks for the name of a category of playlists. */
@Composable
private fun CategoryNameDialog(title: Int, initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(PlaylistCategories.MAX_NAME) },
                singleLine = true,
                label = { Text(stringResource(R.string.playlist_name)) },
            )
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onConfirm(name) }) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Asks for the name of a new playlist. */
@Composable
fun NamePlaylistDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
    initial: String = "",
    confirm: Int = R.string.action_create,
) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.playlist_new)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text(stringResource(R.string.playlist_name)) },
            )
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onCreate(name) }) {
                Text(stringResource(confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
