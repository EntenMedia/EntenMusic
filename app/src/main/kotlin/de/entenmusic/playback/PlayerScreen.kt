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
package de.entenmusic.playback

import de.entenmusic.library.SongMenuSheet
import de.entenmusic.library.MenuSong
import androidx.core.net.toUri
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.CompositionLocalProvider
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.runtime.mutableIntStateOf
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.blur
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import coil3.compose.AsyncImage
import de.entenmusic.R
import de.entenmusic.ai.DUPLICATE_MESSAGE
import de.entenmusic.ai.Track
import de.entenmusic.ai.YouTubeCandidateSource
import de.entenmusic.ui.SleepControl
import de.entenmusic.library.AddResult
import de.entenmusic.library.PlaylistsViewModel
import de.entenmusic.download.SongDownloads
import de.entenmusic.lyrics.LyricsRepository
import de.entenmusic.lyrics.LyricsSettings
import de.entenmusic.lyrics.ShownLyrics
import me.knighthat.kreate3.lyrics.LyricsException
import me.knighthat.kreate3.lyrics.PlainLyrics
import me.knighthat.kreate3.lyrics.SyncedLyrics
import me.knighthat.kreate3.model.LyricsProvider
import me.knighthat.kreate3.model.Origin
import de.entenmusic.radio.RadioIds
import de.entenmusic.ui.isTelevision
import de.entenmusic.ui.rememberIsWide
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.knighthat.kreate3.provider.youtube.YouTubeProvider
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

/** What the button for similar songs shows. */
private sealed interface SimilarState {
    data object Loading : SimilarState
    data class Failed(val reason: String?) : SimilarState
    data class Found(val songs: List<Track>) : SimilarState
}

/**
 * The player in full: the cover, title and artist, a bar to seek, the controls, the song's lyrics
 * (only YouTube Music's own, plain) and adding the song to a playlist. Opened with a tap on the
 * small player of the home screen.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerScreen(
    onBack: () -> Unit,
    onOpenQueue: () -> Unit = {},
    onOpenAlarm: () -> Unit = {},
    onOpenDrive: () -> Unit = {},
) {
    val player = koinInject<PlayerConnection>()
    val provider = koinInject<YouTubeProvider>()
    val lyricsRepo = koinInject<LyricsRepository>()
    val lyricsSettings = koinInject<LyricsSettings>()
    val settings = koinInject<PlayerSettings>()
    val look by koinInject<PlayerStyleSettings>().style.collectAsStateWithLifecycle()
    val candidates = koinInject<YouTubeCandidateSource>()
    val audioSettings = koinInject<de.entenmusic.audio.AudioSettings>()
    val audio by audioSettings.state.collectAsStateWithLifecycle()
    var openOnPlay by remember { mutableStateOf(settings.openOnPlay) }
    val playlistsModel = koinViewModel<PlaylistsViewModel>()
    val favorites = koinViewModel<de.entenmusic.library.FavoritesViewModel>()
    var menuOpen by remember { mutableStateOf(false) }
    var headerMenuOpen by remember { mutableStateOf(false) }
    var castOpen by remember { mutableStateOf(false) }
    var equalizerOpen by remember { mutableStateOf(false) }
    val playlists by playlistsModel.list.collectAsStateWithLifecycle()
    val state by player.state.collectAsStateWithLifecycle()
    val downloads = koinInject<SongDownloads>()
    val downloadState by downloads.state.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val songStore = koinInject<de.entenmusic.library.SongStore>()
    val navigator = koinInject<de.entenmusic.library.RemoteNavigator>()
    var artistChoices by remember { mutableStateOf<List<me.knighthat.kreate3.database.model.Artist>>(emptyList()) }
    // The history links to stored songs: the songs of the list are stored first, then they play
    val playSimilar: (List<Track>, Int) -> Unit = { songs, start ->
        scope.launch {
            songs.forEach { track ->
                candidates.remoteSong(track.id)?.let { runCatching { songStore.store(it) } }
            }
            player.play(songs.map(Track::toPlayable), start)
        }
    }

    val id = state.mediaId
    val radio = RadioIds.isRadio(id)
    var showLyrics by remember { mutableStateOf(false) }
    var lyrics by remember(id) { mutableStateOf<LyricsState>(LyricsState.Hidden) }
    var adding by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var similar by remember(id) { mutableStateOf<SimilarState?>(null) }

    // Counts up when lyrics were imported or removed, so they are looked for again
    var lyricsVersion by remember { mutableIntStateOf(0) }
    LaunchedEffect(id, showLyrics, lyricsVersion) {
        if (!showLyrics || id == null || radio) {
            lyrics = LyricsState.Hidden
            return@LaunchedEffect
        }
        lyrics = LyricsState.Loading
        lyrics = try {
            val artists = state.artist.orEmpty().split(",").map { it.trim() }.filter { it.isNotEmpty() }
            val title = state.title
            val found = if (title.isNullOrBlank()) null else try {
                lyricsRepo.find(id, SongIds.originOf(id), title, artists, player.progress().second)
            } catch (_: LyricsException) {
                null
            }
            found?.toState()
                ?: (if (SongIds.isYouTube(id)) provider.lyrics(id) else null)?.let { LyricsState.Found(it.text, it.credit) }
                ?: LyricsState.None
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LyricsState.Failed(e.message)
        }
    }

    val importContext = LocalContext.current
    val importLyrics = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val song = id
        if (uri == null || song == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    importContext.contentResolver.openInputStream(uri)?.use { stream ->
                        val buffer = ByteArray(LYRICS_FILE_LIMIT + 1)
                        var filled = 0
                        while (filled < buffer.size) {
                            val read = stream.read(buffer, filled, buffer.size - filled)
                            if (read < 0) break
                            filled += read
                        }
                        if (filled > LYRICS_FILE_LIMIT) null else String(buffer, 0, filled, Charsets.UTF_8)
                    }
                }.getOrNull()
            }
            if (text.isNullOrBlank() || lyricsRepo.import(song, text) == null) {
                notice = resources.getString(R.string.player_lyrics_import_failed)
            } else {
                lyricsVersion++
            }
        }
    }

    // Where the song is, asked twice a second, but only while a song plays and the screen is in
    // front: a paused player or one in the background doesn't wake the processor for it
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val playing = state.isPlaying
    // Leaving the app while the player is in front and plays shrinks it to a window (if enabled)
    val pip = koinInject<PictureInPicture>()
    androidx.compose.runtime.DisposableEffect(playing) {
        pip.setReady(playing && settings.pictureInPicture)
        onDispose { pip.setReady(false) }
    }
    val progress by produceState(0L to 0L, id, playing) {
        value = player.progress()
        if (playing) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = player.progress()
                delay(PROGRESS_MS)
            }
        }
    }
    var dragging by remember { mutableStateOf<Float?>(null) }

    val context = LocalContext.current
    val tv = remember { isTelevision(context) }
    val wide = rememberIsWide()
    val playFocus = remember { FocusRequester() }
    // On a television the remote starts on the play button
    LaunchedEffect(tv, state.hasMedia) { if (tv && state.hasMedia) runCatching { playFocus.requestFocus() } }
    // A song brings its cover, for the others YouTube's picture of the video is used
    val cover = state.artwork ?: id?.takeIf { !radio }?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }
    val gestures by koinInject<GestureSettings>().config.collectAsStateWithLifecycle()
    var whyOpen by remember(id) { mutableStateOf(false) }
    val runGesture = gestureRunner { action ->
        when (action) {
            GestureAction.LYRICS -> showLyrics = !showLyrics
            GestureAction.QUEUE -> onOpenQueue()
            GestureAction.WHY -> if (id != null && !radio) whyOpen = true
            GestureAction.DRIVE -> onOpenDrive()
            else -> Unit
        }
    }
    var swipe by remember { mutableStateOf(Offset.Zero) }
    // The cover follows the finger a little and does what the gesture was given
    // The finger is read before the shift, or the moving cover would change what it measures
    val gestureArea = Modifier
        .playerGestures(onDrag = { swipe = it }) { runGesture(gestures.actionFor(it)) }
        .graphicsLayer {
            translationX = swipe.x * 0.35f
            translationY = swipe.y * 0.35f
        }
    if (whyOpen && id != null) WhySongDialog(
        Track(id, state.title.orEmpty(), state.artist.orEmpty().split(", ").filter { it.isNotBlank() }),
    ) { whyOpen = false }
    val coverImage: @Composable () -> Unit = {
        val vinyl = look.layout == PlayerLayout.VINYL
        val spin by rememberSpin(vinyl && playing)
        if (look.layout != PlayerLayout.COMPACT) AsyncImage(
            model = cover,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = (if (look.layout == PlayerLayout.POSTER) Modifier.fillMaxWidth()
            else Modifier.heightIn(max = if (wide) 420.dp else 380.dp))
                .aspectRatio(1f)
                .then(gestureArea)
                .graphicsLayer { if (vinyl) rotationZ = spin }
                .clip(look.layout.coverShape())
                .then(if (vinyl) Modifier.vinylGrooves() else Modifier),
        )
    }
    val artistNotFound = stringResource(R.string.player_artist_not_found)
    // The artists of the song with their ids; a song without any is looked up by the name
    val openArtist: () -> Unit = {
        val songId = state.mediaId
        val names = state.artist.orEmpty()
        scope.launch {
            try {
                var found = songId?.let { provider.songDetails(it) }?.artists.orEmpty()
                if (found.isEmpty()) {
                    found = provider.search(names.substringBefore(",").trim(), me.knighthat.kreate3.provider.youtube.YouTubeSearchFilter.ARTISTS)
                        .items.filterIsInstance<me.knighthat.kreate3.provider.youtube.YouTubeItem.ArtistItem>()
                        .take(1).map { it.artist }
                }
                when (found.size) {
                    0 -> android.widget.Toast.makeText(context, artistNotFound, android.widget.Toast.LENGTH_SHORT).show()
                    1 -> found[0].let { navigator.open(de.entenmusic.library.RemoteKind.ARTIST, it.id, it.name.orEmpty(), it.thumbnail?.toString()) }
                    else -> artistChoices = found
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.widget.Toast.makeText(context, artistNotFound, android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
    if (artistChoices.isNotEmpty()) AlertDialog(
        onDismissRequest = { artistChoices = emptyList() },
        confirmButton = {},
        text = {
            Column {
                artistChoices.forEach { artist ->
                    Text(
                        artist.name.orEmpty(),
                        modifier = Modifier.fillMaxWidth().clickable {
                            artistChoices = emptyList()
                            navigator.open(de.entenmusic.library.RemoteKind.ARTIST, artist.id, artist.name.orEmpty(), artist.thumbnail?.toString())
                        }.padding(vertical = 12.dp),
                    )
                }
            }
        },
    )
    val details: @Composable ColumnScope.() -> Unit = {
            val startAligned = look.layout == PlayerLayout.POSTER || look.layout == PlayerLayout.COMPACT
            val error = state.error
            val titleAndArtist: @Composable ColumnScope.() -> Unit = {
                Text(
                    state.title.orEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                    style = if (look.layout == PlayerLayout.POSTER) MaterialTheme.typography.headlineSmall
                    else MaterialTheme.typography.titleLarge,
                    fontWeight = if (look.layout == PlayerLayout.POSTER) FontWeight.Bold else null,
                    textAlign = if (startAligned) TextAlign.Start else TextAlign.Center,
                    maxLines = 2,
                )
                Text(
                    text = if (error != null) playerErrorText(error)
                    else state.artist.orEmpty(),
                    modifier = Modifier.fillMaxWidth()
                        .clickable(enabled = error == null && !state.artist.isNullOrBlank()) { openArtist() },
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = if (startAligned) TextAlign.Start else TextAlign.Center,
                    color = if (error != null) MaterialTheme.colorScheme.error
                    else Color.White.copy(alpha = 0.7f),
                )
            }
            if (look.layout == PlayerLayout.COMPACT) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    AsyncImage(
                        model = cover,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(104.dp).then(gestureArea).clip(look.layout.coverShape()),
                    )
                    Column(modifier = Modifier.weight(1f), content = titleAndArtist)
                }
            } else titleAndArtist()

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                if (id != null && !radio) TextButton(onClick = { whyOpen = true }) {
                    Text(stringResource(R.string.why_title))
                }
                TextButton(onClick = onOpenDrive) { Text(stringResource(R.string.drive_title)) }
            }

            val (position, length) = progress
            if (length > 0) {
                PlayerProgress(
                    style = look.progress,
                    value = dragging ?: position.toFloat(),
                    max = length.toFloat(),
                    seed = id.orEmpty(),
                    playing = playing,
                    waveform = Waveforms.of(id),
                    onScrub = { dragging = it },
                    onSeek = {
                        player.seekTo(it.toLong())
                        dragging = null
                    },
                )
                val shown = (dragging ?: position.toFloat()).toLong()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Ten seconds back and forth, like the arrows beside the times in Kreate
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { player.seekBy(-SKIP_MS) }
                            .padding(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (look.skipButtons) {
                            Icon(
                                PlayerIcons.Rewind, stringResource(R.string.player_rewind),
                                Modifier.size(20.dp), tint = MaterialTheme.colorScheme.secondary,
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(clock(shown), style = MaterialTheme.typography.bodyMedium)
                    }
                    Text("-" + clock((length - shown).coerceAtLeast(0)), style = MaterialTheme.typography.bodyMedium)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { player.seekBy(SKIP_MS) }
                            .padding(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(clock(length), style = MaterialTheme.typography.bodyMedium)
                        if (look.skipButtons) {
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                PlayerIcons.Forward, stringResource(R.string.player_forward),
                                Modifier.size(20.dp), tint = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }
                }
            }

            val active = MaterialTheme.colorScheme.secondary
            val idle = Color.White.copy(alpha = 0.6f)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlayerIcon(
                    PlayerIcons.Previous, stringResource(R.string.player_previous), player::previous,
                    enabled = state.hasPrevious, iconSize = 36.dp,
                )
                PlayButton(
                    look.layout,
                    state.isPlaying,
                    stringResource(if (state.isPlaying) R.string.player_pause else R.string.player_play),
                    player::togglePlayback,
                    Modifier.focusRequester(playFocus),
                )
                PlayerIcon(
                    PlayerIcons.Next, stringResource(R.string.player_next), player::next,
                    enabled = state.hasNext, iconSize = 36.dp,
                )
            }

            val offline = id != null && id in downloadState.downloaded
            var direct by remember { mutableStateOf<PlayerControl?>(null) }
            // The buttons the user chose, in the order the user chose
            if (look.controls.isNotEmpty()) FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.Center,
            ) {
                look.controls.forEach { control ->
                    key(control) {
                        when (control) {
                            PlayerControl.SHUFFLE -> PlayerIcon(
                                PlayerIcons.Shuffle, stringResource(R.string.player_shuffle), player::toggleShuffle,
                                tint = if (state.shuffle) active else idle,
                            )

                            PlayerControl.REPEAT -> PlayerIcon(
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
                                player::cycleRepeat,
                                tint = when (state.repeat) {
                                    Repeat.OFF -> idle
                                    Repeat.ONCE -> MaterialTheme.colorScheme.tertiary
                                    else -> active
                                },
                            )

                            PlayerControl.FAVORITE -> if (id != null && !RadioIds.isRadio(id)) {
                                val favorite by remember(id) { favorites.isFavorite(id) }.collectAsStateWithLifecycle(false)
                                PlayerIcon(
                                    if (favorite) PlayerIcons.Heart else PlayerIcons.HeartOutline,
                                    stringResource(if (favorite) R.string.favorite_remove else R.string.favorite_add),
                                    { favorites.toggle(id, favorite) },
                                    tint = if (favorite) MaterialTheme.colorScheme.error else null,
                                )
                            }

                            PlayerControl.PLAYLIST_ADD -> PlayerIcon(
                                PlayerIcons.PlaylistAdd, stringResource(R.string.playlist_add),
                                { notice = null; adding = true }, enabled = !radio,
                            )

                            PlayerControl.DOWNLOAD -> PlayerIcon(
                                if (offline) PlayerIcons.DownloadDone else PlayerIcons.Download,
                                stringResource(if (offline) R.string.download_song_remove else R.string.download_song),
                                {
                                    if (id != null) {
                                        if (offline) downloads.remove(listOf(id)) else downloads.download(listOf(id))
                                    }
                                },
                                enabled = !radio && id != null,
                                tint = if (offline) active else null,
                            )

                            PlayerControl.LYRICS -> PlayerIcon(
                                PlayerIcons.Lyrics,
                                stringResource(if (showLyrics) R.string.player_lyrics_hide else R.string.player_lyrics),
                                { showLyrics = !showLyrics },
                                tint = if (showLyrics) active else null,
                            )

                            PlayerControl.ALARM -> PlayerIcon(
                                PlayerIcons.Alarm, stringResource(R.string.alarm_title), onOpenAlarm,
                            )

                            PlayerControl.SLEEP -> SleepControl(state.sleepEndsAt, player::setSleepTimer, state.sleepAtTrackEnd)

                            PlayerControl.ENDLESS -> PlayerIcon(
                                PlayerIcons.Endless,
                                stringResource(R.string.sound_endless),
                                { audioSettings.setEndlessMix(!audio.endlessMix) },
                                tint = if (audio.endlessMix) active else null,
                            )

                            PlayerControl.NORMALIZE -> PlayerIcon(
                                PlayerIcons.Leveling,
                                stringResource(R.string.sound_loudness),
                                { audioSettings.setLoudnessLeveling(!audio.loudnessLeveling) },
                                tint = if (audio.loudnessLeveling) active else null,
                            )

                            PlayerControl.EQUALIZER -> {
                                PlayerIcon(
                                    PlayerIcons.Tune,
                                    stringResource(R.string.sound_equalizer),
                                    { equalizerOpen = true },
                                    tint = if (audio.equalizerEnabled && audio.equalizerAvailable) active else null,
                                )
                                if (equalizerOpen) de.entenmusic.audio.EqualizerDialog(audioSettings) { equalizerOpen = false }
                            }

                            PlayerControl.MORE -> if (id != null && !radio) {
                                PlayerIcon(PlayerIcons.More, stringResource(R.string.menu_more), { menuOpen = true })
                                if (menuOpen) SongMenuSheet(
                                    MenuSong(
                                        id,
                                        state.title.orEmpty(),
                                        state.artist.orEmpty().split(", ").filter { it.isNotBlank() },
                                        cover?.toUri(),
                                    ),
                                    onDismiss = { menuOpen = false },
                                )
                            }

                            PlayerControl.SIMILAR -> PlayerIcon(
                                PlayerIcons.Similar, stringResource(R.string.player_similar),
                                {
                                    val songId = id
                                    if (songId != null) {
                                        similar = SimilarState.Loading
                                        scope.launch {
                                            similar = try {
                                                val seed = Track(songId, state.title.orEmpty(), listOfNotNull(state.artist))
                                                SimilarState.Found(candidates.similarTo(seed, SIMILAR_COUNT))
                                            } catch (e: CancellationException) {
                                                throw e
                                            } catch (e: Exception) {
                                                SimilarState.Failed(e.message)
                                            }
                                        }
                                    }
                                },
                                enabled = !radio && id != null,
                            )

                            // The entries of the "more" menu as buttons of their own; the menu does the work
                            else -> PlayerIcon(
                                control.icon(), stringResource(control.label()), { direct = control },
                                enabled = !radio && id != null && (control != PlayerControl.EXPORT || offline),
                            )
                        }
                    }
                }
            }
            val directAction = direct
            if (directAction != null && id != null) SongMenuSheet(
                MenuSong(
                    id,
                    state.title.orEmpty(),
                    state.artist.orEmpty().split(", ").filter { it.isNotBlank() },
                    cover?.toUri(),
                ),
                onDismiss = { direct = null },
                directAction = directAction,
            )
            downloadState.message?.let {
                Text(it, color = MaterialTheme.colorScheme.tertiary, textAlign = TextAlign.Center)
            }
            notice?.let { Text(it, color = MaterialTheme.colorScheme.tertiary, textAlign = TextAlign.Center) }

            if (showLyrics) {
                when (val shown = lyrics) {
                    LyricsState.Hidden ->
                        if (radio) Text(stringResource(R.string.player_lyrics_unavailable))

                    LyricsState.Loading -> Text(stringResource(R.string.player_lyrics_loading))
                    LyricsState.None -> Text(stringResource(R.string.player_lyrics_none))
                    is LyricsState.Failed -> Text(
                        stringResource(R.string.player_lyrics_failed, shown.reason.orEmpty()),
                        color = MaterialTheme.colorScheme.error,
                    )

                    is LyricsState.Timed -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        var offset by remember(id) { mutableStateOf(lyricsSettings.offsetFor(id)) }
                        val now = (dragging ?: position.toFloat()).toLong() - offset
                        val lines = shown.lyrics.lines.sortedBy { it.start }
                        // The line sung now is the last main line that has started
                        val active = lines.indexOfLast { !it.background && it.start.inWholeMilliseconds <= now }
                        val from = (active - 1).coerceAtLeast(0)
                        val size = lyricsSettings.sizeSp
                        lines.subList(from, (active + 5).coerceIn(from, lines.size)).forEachIndexed { offset, line ->
                            val current = from + offset == active
                            val dim = MaterialTheme.colorScheme.onSurfaceVariant
                            val lit = MaterialTheme.colorScheme.secondary
                            val sung = line.words.isNotEmpty() && current
                            Text(
                                if (sung) buildAnnotatedString {
                                    line.words.forEach { word ->
                                        withStyle(SpanStyle(color = if (word.start.inWholeMilliseconds <= now) lit else dim)) {
                                            append(word.text)
                                        }
                                    }
                                } else if (current && line.text.isNotBlank()) {
                                    // Only the line is timed: the words are spread over it by their length
                                    val startMs = line.start.inWholeMilliseconds
                                    val endMs = (line.end?.inWholeMilliseconds ?: lines.getOrNull(active + 1)?.start?.inWholeMilliseconds
                                        ?: (startMs + 4_000)).coerceIn(startMs + 500, startMs + 10_000)
                                    val done = ((now - startMs).toFloat() / (endMs - startMs)).coerceIn(0f, 1f)
                                    val parts = Regex("\\S+\\s*").findAll(line.text).map { it.value }.toList()
                                    val total = parts.sumOf { it.trim().length }.coerceAtLeast(1)
                                    var before = 0
                                    buildAnnotatedString {
                                        parts.forEach { part ->
                                            withStyle(SpanStyle(color = if (before.toFloat() / total <= done) lit else dim)) { append(part) }
                                            before += part.trim().length
                                        }
                                    }
                                } else AnnotatedString(line.text.ifBlank { "♪" }),
                                modifier = Modifier.padding(vertical = 2.dp),
                                textAlign = TextAlign.Center,
                                fontSize = (if (current) size + 4 else if (line.background) size - 3 else size).sp,
                                fontFamily = lyricsSettings.font?.let { de.entenmusic.ui.AppFont.fromName(it).family },
                                fontStyle = if (line.background) FontStyle.Italic else null,
                                color = if (current) lit else dim,
                            )
                        }
                        var fullscreen by remember(id) { mutableStateOf(false) }
                        TextButton(onClick = { fullscreen = true }) { Text(stringResource(R.string.lyrics_full)) }
                        if (fullscreen) LyricsFullscreen(shown.lyrics, now, size, onClose = { fullscreen = false })
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { offset -= 250; lyricsSettings.setOffsetFor(id, offset) }) {
                                Text(stringResource(R.string.lyrics_earlier))
                            }
                            Text(
                                "%+.2f s".format(offset / 1000f),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(onClick = { offset += 250; lyricsSettings.setOffsetFor(id, offset) }) {
                                Text(stringResource(R.string.lyrics_later))
                            }
                        }
                        LyricsFooter(shown.credit, shown.provider, importLyrics, id) {
                            scope.launch {
                                lyricsRepo.remove(it)
                                lyricsVersion++
                            }
                        }
                    }

                    is LyricsState.Found -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            shown.text,
                            textAlign = TextAlign.Center,
                            fontSize = lyricsSettings.sizeSp.sp,
                            fontFamily = lyricsSettings.font?.let { de.entenmusic.ui.AppFont.fromName(it).family },
                        )
                        LyricsFooter(shown.credit, shown.provider, importLyrics, id) {
                            scope.launch {
                                lyricsRepo.remove(it)
                                lyricsVersion++
                            }
                        }
                    }
                }
            }

            if (look.upNext) UpNext(state.queue, state.queueIndex, player::skipTo, player::moveToNext)

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Switch(checked = openOnPlay, onCheckedChange = {
                    openOnPlay = it
                    settings.openOnPlay = it
                })
                Text(stringResource(R.string.player_open_on_play), style = MaterialTheme.typography.bodyMedium)
            }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF0E0E10)) {
      Box(modifier = Modifier.fillMaxSize()) {
        // The cover, blurred and darkened, fills the screen behind the player (the blur shows from Android 12)
        if (cover != null && look.blurredBackground) AsyncImage(
            model = cover,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .blur(48.dp),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.62f)),
        )
        CompositionLocalProvider(LocalContentColor provides Color.White) {
        Column(
            modifier = Modifier
                .safeDrawingPadding()
                // On a television the two columns scroll on their own
                .then(if (wide) Modifier else Modifier.verticalScroll(rememberScrollState()))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(PlayerIcons.Collapse, stringResource(R.string.action_back)) }
                Spacer(Modifier.weight(1f))
                if (state.hasMedia) TempoControl(state)
                if (state.hasMedia) IconButton(onClick = onOpenQueue) {
                    Icon(PlayerIcons.Queue, stringResource(R.string.queue_open))
                }
                IconButton(onClick = { castOpen = true }) {
                    Icon(PlayerIcons.Cast, stringResource(R.string.cast_title))
                }
                if (castOpen) CastDialog(onDismiss = { castOpen = false })
                if (state.hasMedia && id != null && !radio) IconButton(onClick = { headerMenuOpen = true }) {
                    Icon(PlayerIcons.More, stringResource(R.string.menu_more))
                }
                if (headerMenuOpen && id != null) SongMenuSheet(
                    MenuSong(
                        id,
                        state.title.orEmpty(),
                        state.artist.orEmpty().split(", ").filter { it.isNotBlank() },
                        cover?.toUri(),
                    ),
                    onDismiss = { headerMenuOpen = false },
                )
            }

            if (!state.hasMedia) {
                Text(stringResource(R.string.player_nothing))
            } else if (wide) {
                // Cover on the left, everything else on the right, as the screen is wide
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        coverImage()
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        content = details,
                    )
                }
            } else {
                coverImage()
                details()
            }
        }
        }
      }
    }


    similar?.let { shown ->
        AlertDialog(
            onDismissRequest = { similar = null },
            title = { Text(stringResource(R.string.player_similar)) },
            text = {
                when (shown) {
                    SimilarState.Loading -> Text(stringResource(R.string.player_similar_loading))
                    is SimilarState.Failed -> Text(
                        stringResource(R.string.player_similar_failed, shown.reason.orEmpty()),
                        color = MaterialTheme.colorScheme.error,
                    )
                    is SimilarState.Found ->
                        if (shown.songs.isEmpty()) Text(stringResource(R.string.player_similar_none))
                        else LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                            itemsIndexed(shown.songs, key = { _, track -> track.id }) { index, track ->
                                val remote = candidates.remoteSong(track.id)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            playSimilar(shown.songs, index)
                                            similar = null
                                        }
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    AsyncImage(
                                        model = remote?.song?.thumbnail ?: remote?.album?.thumbnail,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .padding(end = 12.dp)
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(6.dp)),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(track.title, maxLines = 1, style = MaterialTheme.typography.bodyLarge)
                                        Text(
                                            track.artists.joinToString(),
                                            maxLines = 1,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    track.durationSeconds?.takeIf { it > 0 }?.let {
                                        Text(
                                            "%d:%02d".format(it / 60, it % 60),
                                            modifier = Modifier.padding(start = 8.dp),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                }
            },
            confirmButton = {
                if (shown is SimilarState.Found && shown.songs.isNotEmpty()) {
                    TextButton(onClick = {
                        playSimilar(shown.songs, 0)
                        similar = null
                    }) { Text(stringResource(R.string.player_similar_play_all)) }
                }
            },
            dismissButton = {
                TextButton(onClick = { similar = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    if (adding) AlertDialog(
        onDismissRequest = { adding = false },
        title = { Text(stringResource(R.string.playlist_add_title)) },
        text = {
            Column {
                if (playlists.isEmpty()) Text(stringResource(R.string.player_no_playlists))
                playlists.forEach { playlist ->
                    TextButton(onClick = {
                        adding = false
                        val songId = id ?: return@TextButton
                        scope.launch {
                            val song = try {
                                if (SongIds.isYouTube(songId)) provider.songDetails(songId) else KnownSongs.get(songId)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                null
                            }
                            notice = if (song == null) {
                                resources.getString(R.string.playlist_add_failed, songId)
                            } else when (val result = playlistsModel.add(playlist, song)) {
                                is AddResult.Added -> resources.getString(R.string.playlist_added, result.playlistName)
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
            TextButton(onClick = { adding = false }) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

private const val PROGRESS_MS = 150L
private const val SIMILAR_COUNT = 25
private const val SKIP_MS = 10_000L

private fun Track.toPlayable() = PlayableSong(id = id, title = title, artists = artists)

/** A round icon button. [tint] `null` takes the colour of the button, grey when it is off. */
@Composable
private fun PlayerIcon(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color? = null,
    iconSize: Dp = 24.dp,
) {
    IconButton(onClick = onClick, modifier = modifier.size(iconSize + 24.dp), enabled = enabled) {
        Icon(
            icon, description, Modifier.size(iconSize),
            tint = if (enabled) tint ?: LocalContentColor.current else LocalContentColor.current,
        )
    }
}

private fun clock(ms: Long): String {
    val seconds = ms / 1000
    return "%d:%02d".format(seconds / 60, seconds % 60)
}
