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
package de.entenmusic.ui

import de.entenmusic.library.SongMenuSheet
import de.entenmusic.library.MenuSong
import androidx.core.net.toUri
import androidx.compose.foundation.combinedClickable
import coil3.compose.AsyncImage
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.entenmusic.playback.PlayerIcons
import de.entenmusic.playback.PlayerLayout
import de.entenmusic.playback.PlayerStyleSettings
import de.entenmusic.playback.coverShape
import de.entenmusic.playback.rememberSpin
import de.entenmusic.playback.vinylGrooves
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.entenmusic.R
import android.app.TimePickerDialog
import android.os.SystemClock
import java.util.Calendar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import de.entenmusic.audio.AudioSettings
import de.entenmusic.audio.DataSaver
import de.entenmusic.audio.EqPreset
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import de.entenmusic.audio.OutputPicker
import de.entenmusic.audio.SongFade
import de.entenmusic.home.HomeFeed
import de.entenmusic.library.AddResult
import de.entenmusic.library.NamePlaylistDialog
import de.entenmusic.library.PlaylistsViewModel
import de.entenmusic.library.SongStore
import de.entenmusic.playback.PlayableSong
import de.entenmusic.playback.PlayerConnection
import de.entenmusic.playback.PlayerState
import de.entenmusic.playback.Repeat
import de.entenmusic.playback.SleepTimer
import me.knighthat.kreate3.database.repository.RemoteSong
import me.knighthat.kreate3.provider.youtube.YouTubeItem
import me.knighthat.kreate3.provider.youtube.YouTubeSearchFilter
import me.knighthat.kreate3.provider.youtube.YouTubeAccountState
import me.knighthat.kreate3.provider.youtube.YouTubeAccountStore
import me.knighthat.kreate3.provider.youtube.YouTubeProvider
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import de.entenmusic.ai.DUPLICATE_MESSAGE

private class NavItem(
    val label: Int,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val onClick: () -> Unit,
    val primary: Boolean,
)

/** A section button: the icon first, the name beside it. */
@Composable
private fun NavButton(item: NavItem, modifier: Modifier = Modifier) {
    val iconOnly = LocalIconOnly.current
    val content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        // Without the name the icon has to say it to a screen reader
        Icon(item.icon, if (iconOnly) stringResource(item.label) else null, Modifier.size(20.dp))
        if (!iconOnly) {
            Spacer(Modifier.width(8.dp))
            Text(stringResource(item.label))
        }
    }
    if (item.primary) Button(onClick = item.onClick, modifier = modifier, content = content)
    else OutlinedButton(onClick = item.onClick, modifier = modifier, content = content)
}

/**
 * The first screen: shows that the taken over YouTube module is wired up. It reads the real
 * account state and runs a real search, nothing here is made up. It is replaced by the home
 * screen in step 6.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun StatusScreen(
    onOpenPlaylists: () -> Unit,
    onOpenRadio: () -> Unit,
    onOpenCharts: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenLiked: () -> Unit,
    onOpenRecognition: () -> Unit,
    onOpenLibrarySearch: () -> Unit,
    onOpenSmartPlaylists: () -> Unit,
    onOpenDeviceMusic: () -> Unit,
    onOpenEnte: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenAlarm: () -> Unit = {},
    onOpenPlaylist: (Long) -> Unit,
    onOpenRemote: (album: Boolean, id: String, title: String, image: String?) -> Unit,
) {
    val accounts = koinInject<YouTubeAccountStore>()
    val provider = koinInject<YouTubeProvider>()
    val player = koinInject<PlayerConnection>()
    val playerState by player.state.collectAsStateWithLifecycle()
    val songStore = koinInject<SongStore>()
    val playlistsModel = koinViewModel<PlaylistsViewModel>()
    val playlists by playlistsModel.list.collectAsStateWithLifecycle()
    val playlistCovers by playlistsModel.covers.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf<RemoteSong?>(null) }
    var creating by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    val resources = androidx.compose.ui.platform.LocalResources.current
    val account by accounts.state.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val firstFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    // The search is the activity's, so its result is still there after a song was opened
    val searchModel = koinViewModel<SearchViewModel>()
    val query by searchModel.query.collectAsStateWithLifecycle()
    val search by searchModel.state.collectAsStateWithLifecycle()
    val searchSource by searchModel.source.collectAsStateWithLifecycle()
    val serverOn by me.knighthat.kreate3.preferences.Preferences.OPEN_SUBSONIC_ENABLED.state.collectAsStateWithLifecycle()

    val tv = remember { isTelevision(context) }
    val wide = rememberIsWide()
    var menuSong by remember { mutableStateOf<MenuSong?>(null) }
    val classicNav by me.knighthat.kreate3.preferences.Preferences.NAV_CLASSIC.state.collectAsStateWithLifecycle()
    val fullNav = listOf(
        NavItem(R.string.library_search_title, PlayerIcons.Queue, onOpenLibrarySearch, true),
        NavItem(R.string.ente_title, PlayerIcons.Similar, onOpenEnte, true),
        NavItem(R.string.favorites_title, PlayerIcons.Heart, onOpenFavorites, false),
        NavItem(R.string.history_title, PlayerIcons.History, onOpenHistory, false),
        NavItem(R.string.downloads_title, PlayerIcons.Download, onOpenDownloads, false),
        NavItem(R.string.liked_title, PlayerIcons.ThumbUp, onOpenLiked, false),
        NavItem(R.string.recognize_title, PlayerIcons.Mic, onOpenRecognition, false),
        NavItem(R.string.smart_title, PlayerIcons.Similar, onOpenSmartPlaylists, false),
        NavItem(R.string.device_title, PlayerIcons.Album, onOpenDeviceMusic, false),
        NavItem(R.string.playlists_open, PlayerIcons.Queue, onOpenPlaylists, false),
        NavItem(R.string.radio_title, PlayerIcons.Radio, onOpenRadio, false),
        NavItem(R.string.charts_title, PlayerIcons.Charts, onOpenCharts, false),
        NavItem(R.string.settings_title, PlayerIcons.Settings, onOpenSettings, false),
    )
    // With the bar at the bottom the phone keeps only what the bar does not reach; the wide layout keeps all
    val nav = if (classicNav || wide) fullNav else fullNav.filter {
        it.label in setOf(R.string.recognize_title, R.string.radio_title, R.string.charts_title, R.string.settings_title)
    }
    val body: @Composable ColumnScope.() -> Unit = {
        notice?.let { Text(it, color = MaterialTheme.colorScheme.tertiary) }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = searchModel::setQuery,
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text(stringResource(R.string.search_label)) },
                // The cross ends the search: the field is emptied and the home screen is back
                trailingIcon = if (query.isNotEmpty() || search !is SearchState.Idle) {
                    {
                        IconButton(onClick = { searchModel.setQuery("") }) {
                            Icon(PlayerIcons.Close, stringResource(R.string.search_close))
                        }
                    }
                } else null,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { searchModel.search() }),
            )
            FilledIconButton(
                enabled = query.isNotBlank() && search !is SearchState.Loading,
                onClick = searchModel::search,
            ) {
                Icon(PlayerIcons.Search, stringResource(R.string.search_button))
            }
            VoiceButton { spoken -> searchModel.setQuery(spoken); searchModel.search() }
        }

        if (serverOn) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SearchSource.entries.forEach { option ->
                    androidx.compose.material3.FilterChip(
                        selected = searchSource == option,
                        onClick = { searchModel.setSource(option) },
                        label = {
                            Text(
                                stringResource(
                                    when (option) {
                                        SearchSource.ALL -> R.string.search_source_all
                                        SearchSource.YOUTUBE -> R.string.search_source_youtube
                                        SearchSource.SERVER -> R.string.search_source_server
                                    },
                                ),
                            )
                        },
                    )
                }
            }
        }

        if (search is SearchState.Idle) {
            var wish by rememberSaveable { mutableStateOf("") }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = wish,
                    onValueChange = { wish = it.take(de.entenmusic.ai.EntePrompts.MAX_WISH_CHARS) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    label = { Text(stringResource(R.string.home_ask_ente)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        if (wish.isNotBlank()) { de.entenmusic.ente.PendingWish.set(wish); wish = ""; onOpenEnte() }
                    }),
                )
                FilledIconButton(
                    enabled = wish.isNotBlank(),
                    onClick = { de.entenmusic.ente.PendingWish.set(wish); wish = ""; onOpenEnte() },
                ) { Icon(PlayerIcons.Similar, stringResource(R.string.ente_ask_button)) }
                VoiceButton { spoken -> de.entenmusic.ente.PendingWish.set(spoken); onOpenEnte() }
            }
        }

        when (val state = search) {
            SearchState.Idle -> HomeFeed(
                playlists = playlists,
                covers = playlistCovers,
                onOpenPlaylist = onOpenPlaylist,
                onOpenRemote = onOpenRemote,
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
            SearchState.Loading -> Text(stringResource(R.string.search_loading))
            is SearchState.Failed -> Text(
                text = stringResource(R.string.search_failed, state.reason.orEmpty()),
                color = MaterialTheme.colorScheme.error,
            )

            is SearchState.Done -> {
                state.note?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                if (state.songs.isEmpty())
                    Text(stringResource(R.string.search_empty))
                else
                    LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        itemsIndexed(state.songs, key = { _, hit -> hit.playable.id }) { index, hit ->
                            val song = hit.playable
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(
                                        onLongClick = {
                                            menuSong = MenuSong(song.id, song.title, song.artists, hit.cover.toUri())
                                        },
                                    ) {
                                        // All results go into the queue, so the next ones can be
                                        // heard without going back to the list; the endless mix adds
                                        // songs like them after the last. The history links to stored
                                        // songs, so they are stored before they play
                                        scope.launch {
                                            state.songs.forEach { runCatching { songStore.store(it.remote) } }
                                        }
                                        player.play(state.songs.map { it.playable }, index)
                                    }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                            AsyncImage(
                                model = hit.cover,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(6.dp)),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(song.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                                Text(
                                    song.artists.joinToString(", "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = {
                                notice = null
                                adding = hit.remote
                            }) { Icon(PlayerIcons.PlaylistAdd, stringResource(R.string.playlist_add)) }
                            }
                            HorizontalDivider()
                        }
                    }
            }
        }

        menuSong?.let { SongMenuSheet(it, onDismiss = { menuSong = null }) }
        if (playerState.hasMedia) MiniPlayer(playerState, player, onOpenPlayer, onOpenAlarm)
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        if (wide) {
            // Seen from the couch or on a tablet: the sections as a column on the left, which the remote's up and
            // down reaches one after the other, search and player on the right
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Column(
                    modifier = Modifier
                        .width(220.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
                Text(
                    text = accountText(account),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                    nav.forEachIndexed { index, item ->
                        val modifier = Modifier.fillMaxWidth()
                        // The first section has the focus when the screen opens
                        val first = if (index == 0) modifier.focusRequester(firstFocus) else modifier
                        NavButton(item, first)
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp), content = body)
            }
            LaunchedEffect(tv) { if (tv) runCatching { firstFocus.requestFocus() } }
        } else {
            Column(
                modifier = Modifier
                    .safeDrawingPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
            Text(
                text = accountText(account),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    nav.forEach { item ->
                        NavButton(item)
                    }
                }
                body()
            }
        }
    }

    adding?.let { song ->
        AlertDialog(
            onDismissRequest = { adding = null },
            title = { Text(stringResource(R.string.playlist_add_title)) },
            text = {
                Column {
                    TextButton(onClick = { creating = true }) {
                        Text(stringResource(R.string.playlist_new))
                    }
                    playlists.forEach { playlist ->
                        TextButton(onClick = {
                            adding = null
                            scope.launch {
                                notice = when (val result = playlistsModel.add(playlist, song)) {
                                    is AddResult.Added ->
                                        resources.getString(R.string.playlist_added, result.playlistName)

                                    AddResult.Duplicate -> DUPLICATE_MESSAGE
                                    is AddResult.Failed -> resources.getString(
                                        R.string.playlist_add_failed, result.reason.orEmpty()
                                    )
                                }
                            }
                        }) { Text(playlist.name) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { adding = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
    if (creating) NamePlaylistDialog(
        onDismiss = { creating = false },
        onCreate = {
            playlistsModel.create(it)
            creating = false
        },
    )
}

@Composable
private fun MiniPlayer(state: PlayerState, player: PlayerConnection, onOpen: () -> Unit, onOpenAlarm: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        MiniPlayerControls(state, player, onOpen)
        Row(verticalAlignment = Alignment.CenterVertically) {
            SleepControl(state.sleepEndsAt, player::setSleepTimer)
            SoundControl()
            OutputControl()
            IconButton(onClick = onOpenAlarm) {
                Icon(PlayerIcons.Alarm, stringResource(R.string.alarm_title), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun MiniPlayerControls(state: PlayerState, player: PlayerConnection, onOpen: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // The cover and the play button take the shape of the layout chosen for the player
            val layout = koinInject<PlayerStyleSettings>().style.collectAsStateWithLifecycle().value.layout
            val vinyl = layout == PlayerLayout.VINYL
            val spin by rememberSpin(vinyl && state.isPlaying)
            if (state.artwork != null) AsyncImage(
                model = state.artwork,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(44.dp)
                    .graphicsLayer { if (vinyl) rotationZ = spin }
                    .clip(layout.coverShape())
                    .then(if (vinyl) Modifier.vinylGrooves() else Modifier)
                    .clickable(onClick = onOpen),
            )
            // A tap on the song opens the player with the cover and the lyrics
            Column(modifier = Modifier.weight(1f).clickable(onClick = onOpen)) {
                Text(state.title.orEmpty(), maxLines = 1, style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = if (state.error != null)
                        de.entenmusic.playback.playerErrorText(state.error!!)
                    else
                        state.artist.orEmpty(),
                    maxLines = 1,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.error != null) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val active = MaterialTheme.colorScheme.secondary
            val idle = MaterialTheme.colorScheme.onSurfaceVariant
            IconButton(onClick = player::toggleShuffle) {
                Icon(
                    PlayerIcons.Shuffle, stringResource(R.string.player_shuffle),
                    tint = if (state.shuffle) active else idle,
                )
            }
            IconButton(onClick = player::cycleRepeat) {
                Icon(
                    if (state.repeat == Repeat.ONE || state.repeat == Repeat.ONCE) PlayerIcons.RepeatOne
                    else PlayerIcons.Repeat,
                    stringResource(
                        when (state.repeat) {
                            Repeat.OFF -> R.string.player_repeat_off
                            Repeat.ALL -> R.string.player_repeat_all
                            Repeat.ONCE -> R.string.player_repeat_once
                            Repeat.ONE -> R.string.player_repeat_one
                        }
                    ),
                    tint = when (state.repeat) {
                        Repeat.OFF -> idle
                        Repeat.ONCE -> MaterialTheme.colorScheme.tertiary
                        else -> active
                    },
                )
            }
            IconButton(onClick = player::previous, enabled = state.hasPrevious) {
                Icon(PlayerIcons.Previous, stringResource(R.string.player_previous))
            }
            FilledIconButton(
                onClick = player::togglePlayback,
                shape = when (layout) {
                    PlayerLayout.CLASSIC, PlayerLayout.VINYL -> CircleShape
                    PlayerLayout.POSTER -> RoundedCornerShape(12.dp)
                    PlayerLayout.COMPACT -> RoundedCornerShape(50)
                },
                modifier = if (layout == PlayerLayout.COMPACT) Modifier.width(64.dp) else Modifier,
            ) {
                Icon(
                    if (state.isPlaying) PlayerIcons.Pause else PlayerIcons.Play,
                    stringResource(if (state.isPlaying) R.string.player_pause else R.string.player_play),
                )
            }
            IconButton(onClick = player::next, enabled = state.hasNext) {
                Icon(PlayerIcons.Next, stringResource(R.string.player_next))
            }
        }
    }
}

@Composable
private fun accountText(state: YouTubeAccountState): String =
    when (state) {
        YouTubeAccountState.SignedOut -> stringResource(R.string.account_signed_out)
        YouTubeAccountState.Checking -> stringResource(R.string.account_checking)
        is YouTubeAccountState.SignedIn ->
            stringResource(R.string.account_signed_in, state.account.name)

        YouTubeAccountState.Ended -> stringResource(R.string.account_ended)
        is YouTubeAccountState.Failed ->
            stringResource(R.string.account_failed, state.reason.orEmpty())
    }

private val SLEEP_MINUTES = listOf(5, 15, 30, 45, 60)

/** The moon: sets the sleep timer, and counts down while it runs. */
@Composable
internal fun SleepControl(endsAt: Long, onSet: (Int) -> Unit, atTrackEnd: Boolean = false) {
    val context = LocalContext.current
    var choosing by remember { mutableStateOf(false) }
    val remainingMs by produceState(0L, endsAt) {
        while (endsAt != 0L) {
            value = (endsAt - SystemClock.elapsedRealtime()).coerceAtLeast(0)
            delay(1_000)
        }
        value = 0
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { choosing = true }) {
            Icon(
                PlayerIcons.Bedtime,
                stringResource(R.string.sleep_title),
                tint = if (endsAt != 0L || atTrackEnd) MaterialTheme.colorScheme.secondary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (atTrackEnd) {
            Text(stringResource(R.string.sleep_remaining_track_end), style = MaterialTheme.typography.bodySmall)
        }
        if (endsAt != 0L) {
            val seconds = remainingMs / 1_000
            Text(
                stringResource(R.string.sleep_remaining, seconds / 60, seconds % 60),
                style = MaterialTheme.typography.bodySmall,
            )
            if (remainingMs in 1..SleepTimer.WARNING_MS) {
                Text(
                    stringResource(R.string.sleep_warning),
                    modifier = Modifier.padding(start = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
        }
    }

    if (choosing) AlertDialog(
        onDismissRequest = { choosing = false },
        title = { Text(stringResource(R.string.sleep_title)) },
        text = {
            Column {
                SLEEP_MINUTES.forEach { minutes ->
                    TextButton(onClick = {
                        onSet(minutes)
                        choosing = false
                    }) { Text(pluralStringResource(R.plurals.sleep_minutes, minutes, minutes)) }
                }
                TextButton(onClick = {
                    choosing = false
                    // The platform's clock dialog, the timer ends when the clock shows the time
                    TimePickerDialog(context, { _, hour, minute ->
                        val now = Calendar.getInstance()
                        onSet(
                            SleepTimer.minutesUntil(
                                hour, minute,
                                now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), now.get(Calendar.SECOND),
                            )
                        )
                    }, 23, 0, true).show()
                }) { Text(stringResource(R.string.sleep_at_time)) }
                TextButton(onClick = {
                    onSet(de.entenmusic.playback.SLEEP_TRACK_END)
                    choosing = false
                }) { Text(stringResource(R.string.sleep_track_end)) }
                if (endsAt != 0L || atTrackEnd) TextButton(onClick = {
                    onSet(0)
                    choosing = false
                }) { Text(stringResource(R.string.sleep_off)) }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = { choosing = false }) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

/** Where the sound goes: opens the system's choice of speaker, Bluetooth and cast devices. */
@Composable
private fun OutputControl() {
    val context = LocalContext.current
    val failed = stringResource(R.string.output_failed)
    IconButton(onClick = {
        if (!OutputPicker.open(context)) Toast.makeText(context, failed, Toast.LENGTH_SHORT).show()
    }) { Icon(PlayerIcons.Cast, stringResource(R.string.output_title), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
}

/** The sound: equalizer presets and the loudness leveling. */
@Composable
private fun SoundControl() {
    val settings = koinInject<AudioSettings>()
    val state by settings.state.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }

    IconButton(onClick = { open = true }) {
        Icon(PlayerIcons.Tune, stringResource(R.string.sound_title), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(stringResource(R.string.sound_title)) },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.sound_loudness), modifier = Modifier.weight(1f))
                    Switch(checked = state.loudnessLeveling, onCheckedChange = settings::setLoudnessLeveling)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.sound_endless), modifier = Modifier.weight(1f))
                    Switch(checked = state.endlessMix, onCheckedChange = settings::setEndlessMix)
                }
                Text(stringResource(R.string.sound_data_saver), style = MaterialTheme.typography.bodyMedium)
                Row {
                    DataSaver.entries.forEach { mode ->
                        TextButton(onClick = { settings.setDataSaver(mode) }) {
                            Text(
                                stringResource(
                                    when (mode) {
                                        DataSaver.OFF -> R.string.sound_data_off
                                        DataSaver.METERED -> R.string.sound_data_metered
                                        DataSaver.ALWAYS -> R.string.sound_data_always
                                    }
                                ),
                                color = if (mode == state.dataSaver) MaterialTheme.colorScheme.secondary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Text(stringResource(R.string.sound_fade), style = MaterialTheme.typography.bodyMedium)
                Row {
                    SongFade.CHOICES.forEach { seconds ->
                        TextButton(onClick = { settings.setFadeSeconds(seconds) }) {
                            Text(
                                if (seconds == 0) stringResource(R.string.sound_fade_off) else "$seconds s",
                                color = if (seconds == state.fadeSeconds) MaterialTheme.colorScheme.secondary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.sound_equalizer), modifier = Modifier.weight(1f))
                    Switch(
                        checked = state.equalizerEnabled && state.equalizerAvailable,
                        enabled = state.equalizerAvailable,
                        onCheckedChange = settings::setEqualizerEnabled,
                    )
                }
                if (!state.equalizerAvailable) {
                    Text(
                        stringResource(R.string.sound_equalizer_unavailable),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (state.equalizerEnabled && state.equalizerAvailable) {
                    EqPreset.entries.forEach { preset ->
                        TextButton(onClick = { settings.setPreset(preset) }) {
                            Text(
                                preset.label,
                                color = if (preset == state.preset) MaterialTheme.colorScheme.secondary
                                else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.action_ok)) } },
    )
}
