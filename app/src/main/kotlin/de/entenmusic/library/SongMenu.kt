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

import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import de.entenmusic.R
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import de.entenmusic.playback.PlayableSong
import de.entenmusic.playback.PlayerControl
import de.entenmusic.playback.PlayerConnection
import de.entenmusic.playback.PlayerIcons
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

private enum class MenuDialog { TITLE, ARTISTS, PLAYLIST, DETAILS, DELETE, RESET, ARTIST_PICK }

/**
 * The menu of a song, opened by a long press or the three dots: the heart and share on top, then
 * radio, play next, queue, playlists, the edits of title and artists, the album and every artist
 * of the song, its details, and removing it from the playlist it is shown in ([onRemoveFromPlaylist]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongMenuSheet(
    song: MenuSong,
    onDismiss: () -> Unit,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    /**
     * When set, the sheet is not shown: the one action of the menu this button stands for is done
     * at once (with its dialog, if it has one) and [onDismiss] is called when it is finished.
     */
    directAction: PlayerControl? = null,
    viewModel: SongMenuViewModel = koinViewModel(),
    favorites: FavoritesViewModel = koinViewModel(),
    playlistsModel: PlaylistsViewModel = koinViewModel(),
) {
    val context = LocalContext.current
    val player = koinInject<PlayerConnection>()
    val details by viewModel.details.collectAsStateWithLifecycle()
    val favorite by remember(song.id) { favorites.isFavorite(song.id) }.collectAsStateWithLifecycle(false)
    val disliked by remember(song.id) { favorites.isDisliked(song.id) }.collectAsStateWithLifecycle(false)
    val likedStore = koinInject<LikedStore>()
    var askOpen by remember { mutableStateOf(false) }
    if (askOpen) de.entenmusic.ente.AskEnteDialog(song.title, song.artists.joinToString(", "), song.id) { askOpen = false }
    val likedIds by likedStore.ids.collectAsStateWithLifecycle()
    val playlists by playlistsModel.list.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<MenuDialog?>(null) }

    LaunchedEffect(song.id) { viewModel.load(song.id) }
    LaunchedEffect(Unit) {
        viewModel.message.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }

    val playable = PlayableSong(song.id, song.title, song.artists, artwork = song.cover)
    val downloads = koinInject<de.entenmusic.download.SongDownloads>()
    val downloadState by downloads.state.collectAsStateWithLifecycle()
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { target ->
        if (target != null) viewModel.export(context, song.id, target)
        onDismiss()
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { picture ->
        if (picture != null) viewModel.setThumbnail(context, song.id, picture)
        onDismiss()
    }

    val closeDialog = {
        dialog = null
        if (directAction != null) onDismiss()
    }
    val detailsReady = details?.song?.id == song.id
    var handled by remember(directAction) { mutableStateOf(false) }
    LaunchedEffect(directAction, detailsReady) {
        if (directAction == null || handled) return@LaunchedEffect
        val artists = details?.artists.orEmpty().filter { it.name != null }
        when (directAction) {
            PlayerControl.SHARE -> {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "https://music.youtube.com/watch?v=${song.id}")
                }
                context.startActivity(Intent.createChooser(send, null))
                onDismiss()
            }
            PlayerControl.EDIT_TITLE -> dialog = MenuDialog.TITLE
            PlayerControl.EDIT_ARTISTS -> dialog = MenuDialog.ARTISTS
            PlayerControl.CHANGE_COVER -> picker.launch("image/*")
            PlayerControl.SONG_RADIO -> {
                onDismiss()
                viewModel.radio(song.id)
            }
            PlayerControl.PLAY_NEXT -> {
                player.playNext(playable)
                onDismiss()
            }
            PlayerControl.ADD_TO_QUEUE -> {
                player.addToQueue(playable)
                onDismiss()
            }
            PlayerControl.PLAYLIST_ADD -> dialog = MenuDialog.PLAYLIST
            // These two need the details of the song, which are loaded a moment after the start
            PlayerControl.SHOW_ALBUM -> {
                if (!detailsReady) return@LaunchedEffect
                val album = details?.album?.takeIf { it.name != null }
                onDismiss()
                if (album != null) viewModel.open(RemoteKind.ALBUM, album.id, album.name.orEmpty(), album.thumbnail)
            }
            PlayerControl.GO_TO_ARTIST -> {
                if (!detailsReady) return@LaunchedEffect
                when (artists.size) {
                    0 -> onDismiss()
                    1 -> {
                        val artist = artists.first()
                        onDismiss()
                        viewModel.open(RemoteKind.ARTIST, artist.id, artist.name.orEmpty(), artist.thumbnail)
                    }
                    else -> dialog = MenuDialog.ARTIST_PICK
                }
            }
            PlayerControl.DETAILS -> dialog = MenuDialog.DETAILS
            PlayerControl.EXPORT -> exporter.launch(song.title.take(60))
            PlayerControl.RESET -> dialog = MenuDialog.RESET
            PlayerControl.DELETE -> dialog = MenuDialog.DELETE
            PlayerControl.DISLIKE -> {
                if (!disliked) likedStore.remove(song.id)
                dislikeWithGrace(context, player, favorites, song.id, disliked)
                onDismiss()
            }
            else -> onDismiss()
        }
        handled = true
    }

    if (directAction == null) ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState()),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsyncImage(
                    model = song.cover,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(8.dp)),
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                ) {
                    Text(song.title, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                    Text(
                        song.artists.joinToString(", "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                Column {
                    IconButton(onClick = { favorites.toggle(song.id, favorite) }) {
                        Icon(
                            if (favorite) PlayerIcons.Heart else PlayerIcons.HeartOutline,
                            stringResource(if (favorite) R.string.favorite_remove else R.string.favorite_add),
                            tint = if (favorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "https://music.youtube.com/watch?v=${song.id}")
                        }
                        context.startActivity(Intent.createChooser(send, null))
                    }) { Icon(PlayerIcons.Share, stringResource(R.string.menu_share)) }
                }
            }
            HorizontalDivider()

            MenuRow(PlayerIcons.Edit, R.string.menu_update_title) { dialog = MenuDialog.TITLE }
            MenuRow(PlayerIcons.Person, R.string.menu_update_artists) { dialog = MenuDialog.ARTISTS }
            MenuRow(PlayerIcons.Image, R.string.menu_change_cover) { picker.launch("image/*") }
            MenuRow(PlayerIcons.Sensors, R.string.menu_radio) {
                onDismiss()
                viewModel.radio(song.id)
            }
            MenuRow(PlayerIcons.Next, R.string.menu_play_next) {
                player.playNext(playable)
                onDismiss()
            }
            MenuRow(PlayerIcons.List, R.string.menu_add_to_queue) {
                player.addToQueue(playable)
                onDismiss()
            }
            MenuRow(PlayerIcons.PlaylistAdd, R.string.menu_add_to_playlist) { dialog = MenuDialog.PLAYLIST }
            onRemoveFromPlaylist?.let {
                MenuRow(PlayerIcons.RemoveFromList, R.string.menu_remove_from_playlist) {
                    it()
                    onDismiss()
                }
            }
            details?.album?.takeIf { it.name != null }?.let { album ->
                MenuRow(PlayerIcons.Album, R.string.menu_show_album) {
                    onDismiss()
                    viewModel.open(RemoteKind.ALBUM, album.id, album.name.orEmpty(), album.thumbnail)
                }
            }
            // One entry per artist of the song
            details?.artists.orEmpty().forEach { artist ->
                val name = artist.name ?: return@forEach
                MenuRow(PlayerIcons.Person, stringResource(R.string.menu_go_to_artist, name)) {
                    onDismiss()
                    viewModel.open(RemoteKind.ARTIST, artist.id, name, artist.thumbnail)
                }
            }
            MenuRow(PlayerIcons.Info, R.string.menu_details) { dialog = MenuDialog.DETAILS }
            if (song.id in downloadState.downloaded) {
                MenuRow(PlayerIcons.Export, R.string.menu_export) { exporter.launch(song.title.take(60)) }
            }
            MenuRow(if (song.id in likedIds) PlayerIcons.ThumbUp else PlayerIcons.ThumbUpOutline, if (song.id in likedIds) R.string.menu_unlike else R.string.menu_like) {
                likedStore.toggle(song.id)
                onDismiss()
            }
            MenuRow(if (disliked) PlayerIcons.ThumbDown else PlayerIcons.ThumbDownOutline, if (disliked) R.string.menu_undislike else R.string.menu_dislike) {
                dislikeWithGrace(context, player, favorites, song.id, disliked)
                onDismiss()
            }
            MenuRow(PlayerIcons.Similar, R.string.menu_ask_ente) { askOpen = true }
            MenuRow(PlayerIcons.Alarm, R.string.alarm_title) {
                de.entenmusic.ScreenRequests.flow.tryEmit(de.entenmusic.Screen.ALARM)
                onDismiss()
            }
            MenuRow(PlayerIcons.Reset, R.string.menu_reset) { dialog = MenuDialog.RESET }
            MenuRow(PlayerIcons.Delete, R.string.menu_delete) { dialog = MenuDialog.DELETE }
        }
    }

    when (dialog) {
        MenuDialog.TITLE -> TextDialog(R.string.menu_update_title, song.title, closeDialog) {
            viewModel.rename(song.id, it)
            dialog = null
            onDismiss()
        }

        MenuDialog.ARTISTS -> TextDialog(R.string.menu_update_artists, song.artists.joinToString(", "), closeDialog) {
            viewModel.setArtists(song.id, it)
            dialog = null
            onDismiss()
        }

        MenuDialog.PLAYLIST -> AlertDialog(
            onDismissRequest = closeDialog,
            title = { Text(stringResource(R.string.menu_add_to_playlist)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    if (playlists.isEmpty()) Text(stringResource(R.string.playlists_empty))
                    playlists.forEach { playlist ->
                        TextButton(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                viewModel.addToPlaylist(playlist.id, playlist.name, song.id)
                                dialog = null
                                onDismiss()
                            },
                        ) { Text(playlist.name, maxLines = 1) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = closeDialog) { Text(stringResource(R.string.action_cancel)) } },
        )

        MenuDialog.DETAILS -> AlertDialog(
            onDismissRequest = closeDialog,
            title = { Text(song.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.menu_detail_artists, song.artists.joinToString(", ")))
                    details?.album?.name?.let { Text(stringResource(R.string.menu_detail_album, it)) }
                    formatDuration(details?.song?.duration)?.let { Text(stringResource(R.string.menu_detail_length, it)) }
                    Text(stringResource(R.string.menu_detail_id, song.id))
                }
            },
            confirmButton = { TextButton(onClick = closeDialog) { Text(stringResource(R.string.action_ok)) } },
        )

        MenuDialog.DELETE -> ConfirmDialog(R.string.menu_delete_question, closeDialog) {
            viewModel.delete(song.id)
            dialog = null
            onDismiss()
        }

        MenuDialog.RESET -> ConfirmDialog(R.string.menu_reset_question, closeDialog) {
            viewModel.reset(song.id)
            dialog = null
            onDismiss()
        }

        MenuDialog.ARTIST_PICK -> AlertDialog(
            onDismissRequest = closeDialog,
            title = { Text(stringResource(R.string.player_control_artist)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    details?.artists.orEmpty().forEach { artist ->
                        val name = artist.name ?: return@forEach
                        TextButton(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                dialog = null
                                onDismiss()
                                viewModel.open(RemoteKind.ARTIST, artist.id, name, artist.thumbnail)
                            },
                        ) { Text(name, maxLines = 1) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = closeDialog) { Text(stringResource(R.string.action_cancel)) } },
        )

        null -> Unit
    }
}

@Composable
private fun MenuRow(icon: ImageVector, label: Int, onClick: () -> Unit) =
    MenuRow(icon, stringResource(label), onClick)

@Composable
private fun MenuRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(24.dp))
        Spacer(Modifier.width(20.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun TextDialog(title: Int, initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = { OutlinedTextField(value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = { onSave(text) }) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun ConfirmDialog(question: Int, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(stringResource(question)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.action_ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

private val graceScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main)

/** How long the song that plays goes on after "Mag ich nicht", time to take it back. */
private const val DISLIKE_GRACE_MS = 5_000L

/**
 * "Mag ich nicht" (or taking it back). The song that plays is not skipped at once but after
 * [DISLIKE_GRACE_MS], and only if it is still disliked then and still the one playing: a second tap on the
 * button in that time takes the dislike back and the song stays.
 */
internal fun dislikeWithGrace(
    context: android.content.Context,
    player: de.entenmusic.playback.PlayerConnection,
    favorites: FavoritesViewModel,
    songId: String,
    currentlyDisliked: Boolean,
) {
    favorites.dislike(songId, currentlyDisliked)
    if (currentlyDisliked) {
        android.widget.Toast.makeText(context, R.string.dislike_taken_back, android.widget.Toast.LENGTH_SHORT).show()
        return
    }
    if (player.state.value.mediaId != songId) return
    android.widget.Toast.makeText(context, R.string.dislike_skips_soon, android.widget.Toast.LENGTH_LONG).show()
    graceScope.launch {
        kotlinx.coroutines.delay(DISLIKE_GRACE_MS)
        val stillDisliked = try {
            favorites.isDisliked(songId).first()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        if (stillDisliked && player.state.value.mediaId == songId) player.next()
    }
}
