package de.entenmedia.entenmusic

import android.app.Activity
import android.app.SearchManager
import android.content.ComponentName
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.content.Intent
import android.net.Uri
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.RevokeAccessRequest
import com.google.android.gms.common.api.Scope
import de.entenmedia.entenmusic.diagnostics.DiagnosticLog
import de.entenmedia.entenmusic.youtube.YouTubeAuthorization
import de.entenmedia.entenmusic.youtube.YouTubeDataApi
import de.entenmedia.entenmusic.youtube.YouTubeApiException
import de.entenmedia.entenmusic.youtube.YouTubeApiErrorMessage
import de.entenmedia.entenmusic.youtube.YouTubeVideo
import de.entenmedia.entenmusic.youtube.YouTubePlaylist
import de.entenmedia.entenmusic.youtube.YouTubePlaylistEntry
import de.entenmedia.entenmusic.youtube.YouTubePlaybackLink
import android.os.Bundle
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import de.entenmedia.entenmusic.data.LibraryTrack
import de.entenmedia.entenmusic.data.ListeningSummary
import de.entenmedia.entenmusic.data.GenreListeningSummary
import de.entenmedia.entenmusic.data.MetadataListeningSummary
import de.entenmedia.entenmusic.data.PlaylistSummary
import de.entenmedia.entenmusic.data.TrackDatabase
import de.entenmedia.entenmusic.data.TrackImport
import de.entenmedia.entenmusic.data.ListeningTrackingPolicy
import de.entenmedia.entenmusic.data.PlaybackMediaKey
import de.entenmedia.entenmusic.data.PlaybackDeviceIdentity
import de.entenmedia.entenmusic.data.StoredPlaybackPosition
import de.entenmedia.entenmusic.data.TrackPlaybackMetadata
import de.entenmedia.entenmusic.data.RadioDatabase
import de.entenmedia.entenmusic.data.RadioMediaId
import de.entenmedia.entenmusic.data.RadioPlaybackRetryPolicy
import de.entenmedia.entenmusic.data.RadioSleepTimerPolicy
import de.entenmedia.entenmusic.data.RadioSessionTrackingPolicy
import de.entenmedia.entenmusic.data.RadioPlaylistRefreshPolicy
import de.entenmedia.entenmusic.data.RadioStationRanking
import de.entenmedia.entenmusic.data.RadioStation
import de.entenmedia.entenmusic.data.RadioRecentStation
import de.entenmedia.entenmusic.data.RadioRecentStationTime
import de.entenmedia.entenmusic.data.RadioSongRanking
import de.entenmedia.entenmusic.data.RadioStationFilter
import de.entenmedia.entenmusic.data.RadioStationSortOrder
import de.entenmedia.entenmusic.data.RadioStationSorter
import de.entenmedia.entenmusic.data.RadioStationPaging
import de.entenmedia.entenmusic.data.RadioPlaylistSource
import de.entenmedia.entenmusic.data.RadioStationList
import de.entenmedia.entenmusic.data.RadioM3uExporter
import de.entenmedia.entenmusic.data.RadioM3uErrorMessage
import de.entenmedia.entenmusic.data.RadioStationBackupCodec
import de.entenmedia.entenmusic.data.RadioStationBackupFileReader
import de.entenmedia.entenmusic.data.RadioStationBackupImportSummary
import de.entenmedia.entenmusic.data.RadioStationBackupRestorePlan
import de.entenmedia.entenmusic.data.RadioStationBackupPreviewSummary
import de.entenmedia.entenmusic.data.AnnualRecap
import de.entenmedia.entenmusic.data.AnnualRecapGenerator
import de.entenmedia.entenmusic.profile.LocalProfile
import de.entenmedia.entenmusic.profile.LocalProfileStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.coroutineContext

private enum class RepeatSelection(val label: String) {
    PLAYLIST_ONCE("Playlist einmal"),
    PLAYLIST_LOOP("Playlist endlos"),
    TRACK_ONCE("Titel einmal"),
    TRACK_LOOP("Titel endlos")
}

private enum class GenrePeriod(val label: String) {
    WEEK("Diese Woche"), MONTH("Dieser Monat"), YEAR("Dieses Jahr"), ALL("Gesamte Zeit")
}

private enum class AppTab(val label: String) {
    HOME("Start"),
    LIBRARY("Bibliothek"),
    PLAYLISTS("Playlists"),
    PROFILE("Profil"),
    RADIO("Radio"),
    YOUTUBE("YouTube")
}

class MainActivity : ComponentActivity() {
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var pendingAudioItems: List<Pair<Uri, String>> = emptyList()
    private var pendingSearchQuery: String? = null
    private var libraryLoadGeneration = 0
    private lateinit var trackDatabase: TrackDatabase
    private lateinit var radioDatabase: RadioDatabase
    private var radioStations by mutableStateOf<List<de.entenmedia.entenmusic.data.RadioStation>>(emptyList())
    private var radioStationLists by mutableStateOf<List<RadioStationList>>(emptyList())
    private var blockM3uRefreshOnMobileData by mutableStateOf(true)
    private var radioPlaylistStatus by mutableStateOf("Noch keine M3U-Playlist importiert.")
    private var radioPlaylistSources by mutableStateOf<List<RadioPlaylistSource>>(emptyList())
    private var radioPlaylistBusy by mutableStateOf(false)
    private var radioPeriod by mutableStateOf(GenrePeriod.WEEK)
    private var radioStationRankings by mutableStateOf<List<RadioStationRanking>>(emptyList())
    private var recentlyHeardRadioStations by mutableStateOf<List<RadioRecentStation>>(emptyList())
    private var radioSongRankings by mutableStateOf<List<RadioSongRanking>>(emptyList())
    private var databaseProfileId: String? = null
    private lateinit var profileStore: LocalProfileStore
    private var profiles by mutableStateOf<List<LocalProfile>>(emptyList())
    private var activeProfileId by mutableStateOf("")
    private var profileName by mutableStateOf("Mein Profil")
    private var maxAgeRating by mutableStateOf(18)
    private var recordListeningHistory by mutableStateOf(true)
    private var pendingCoverPlaylistId: Long? = null
    private var pendingRadioExportContent: String? = null
    private var diagnosticsExportStatus by mutableStateOf("Noch kein Diagnoseexport erstellt.")
    private var pendingRadioStationListsBackupContent: String? = null
    private var pendingRadioStationListsBackupPreview by mutableStateOf<RadioStationBackupRestorePlan?>(null)
    private var libraryTracks by mutableStateOf<List<LibraryTrack>>(emptyList())
    private var playlists by mutableStateOf<List<PlaylistSummary>>(emptyList())
    private var weeklyTopTracks by mutableStateOf<List<ListeningSummary>>(emptyList())
    private var monthlyTopTracks by mutableStateOf<List<ListeningSummary>>(emptyList())
    private var yearlyTopTracks by mutableStateOf<List<ListeningSummary>>(emptyList())
    private var totalListeningDurationMs by mutableStateOf(0L)
    private var annualRecaps by mutableStateOf<List<AnnualRecap>>(emptyList())
    private var genrePeriod by mutableStateOf(GenrePeriod.YEAR)
    private var genreSummaries by mutableStateOf<List<GenreListeningSummary>>(emptyList())
    private var selectedGenre by mutableStateOf<String?>(null)
    private var genreTopTracks by mutableStateOf<List<ListeningSummary>>(emptyList())
    private var topArtists by mutableStateOf<List<MetadataListeningSummary>>(emptyList())
    private var topAlbums by mutableStateOf<List<MetadataListeningSummary>>(emptyList())
    private var selectedTitle by mutableStateOf("Noch kein Titel ausgewählt")
    private var isPlaying by mutableStateOf(false)
    private var shuffleEnabled by mutableStateOf(false)
    private var repeatSelection by mutableStateOf(RepeatSelection.PLAYLIST_ONCE)
    private var oneTimeRepeatPending = false
    private var selectedTab by mutableStateOf(AppTab.HOME)
    private var youtubeAccessToken: String? = null
    private var youtubeGoogleAccount: android.accounts.Account? = null
    private var pendingYouTubeAuthorizationProfileId: String? = null
    private var youtubeConnectionStatus by mutableStateOf("Nicht verbunden")
    private var youtubeBrowseStatus by mutableStateOf("Verbinde dein YouTube-Konto, um Suche und eigene Playlists zu verwenden.")
    private var youtubeVideos by mutableStateOf<List<YouTubeVideo>>(emptyList())
    private var youtubePlaylists by mutableStateOf<List<YouTubePlaylist>>(emptyList())
    private var youtubePlaylistEntries by mutableStateOf<List<YouTubePlaylistEntry>>(emptyList())
    private var youtubeLoading by mutableStateOf(false)
    private var youtubeBrowseJob: Job? = null
    private var youtubeBrowseRequestId = 0L
    private var youtubeSearchQuery = ""
    private var youtubeVideoNextPageToken: String? = null
    private var youtubePlaylistNextPageToken: String? = null
    private var youtubePlaylistEntryNextPageToken: String? = null
    private var youtubeSelectedPlaylist: YouTubePlaylist? = null

    private var lastRecordedPlaybackMediaId: String? = null
    private var lastPlaybackRestoreRequestId: String? = null
    private var pendingPlaybackMediaId: String? = null
    private var pendingPlaybackRecordJob: Job? = null
    private var listeningDurationJob: Job? = null
    private var radioListeningJob: Job? = null
    private var radioListeningKey: String? = null
    private var lastRecordedRadioAirplayKey: String? = null
    private var lastAirplayStatisticsRefreshAt = 0L
    private var radioRetryJob: Job? = null
    private var radioStablePlaybackJob: Job? = null
    private var radioRetryAttempt = 0
    private var radioSleepTimerJob: Job? = null
    private var radioSleepTimerEndElapsedMs: Long? = null
    private var radioSleepTimerRemainingMs by mutableStateOf<Long?>(null)

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) {
            isPlaying = playing
            if (playing) {
                scheduleCurrentTrackPlaybackRecord()
                scheduleListeningDurationTracking()
                updateRadioListeningTracking()
                val currentItem = mediaController?.currentMediaItem
                if (currentItem != null && RadioMediaId.isRadio(currentItem.mediaId)) {
                    val stableMediaId = currentItem.mediaId
                    radioStablePlaybackJob?.cancel()
                    radioStablePlaybackJob = lifecycleScope.launch {
                        delay(30_000)
                        if (
                            mediaController?.isPlaying == true &&
                            mediaController?.currentMediaItem?.mediaId == stableMediaId
                        ) {
                            radioRetryAttempt = 0
                        }
                    }
                }
            } else {
                persistCurrentPlaybackPosition()
                radioStablePlaybackJob?.cancel()
                radioStablePlaybackJob = null
                pendingPlaybackRecordJob?.cancel()
                pendingPlaybackRecordJob = null
                pendingPlaybackMediaId = null
                listeningDurationJob?.cancel()
                listeningDurationJob = null
                stopRadioListeningTracking()
            }
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            recordCurrentRadioAirplay(mediaMetadata)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) {
                val item = mediaController?.currentMediaItem
                if (item != null && RadioMediaId.isRadio(item.mediaId)) {
                    radioRetryJob?.cancel()
                    radioRetryJob = null
                    selectedTitle = item.mediaMetadata.title?.toString() ?: selectedTitle
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            DiagnosticLog.record("PLAYER_ERROR", "code_${error.errorCode}")
            scheduleRadioStreamRetry()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            shuffleEnabled = shuffleModeEnabled
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            selectedTitle = mediaItem?.mediaMetadata?.title?.toString()
                ?: "Unbekannter Titel"
            pendingPlaybackRecordJob?.cancel()
            pendingPlaybackRecordJob = null
            pendingPlaybackMediaId = null
            lastRecordedPlaybackMediaId = null
            lastPlaybackRestoreRequestId = null
            lastRecordedRadioAirplayKey = null
            radioRetryJob?.cancel()
            radioRetryJob = null
            radioStablePlaybackJob?.cancel()
            radioStablePlaybackJob = null
            radioRetryAttempt = 0
            listeningDurationJob?.cancel()
            listeningDurationJob = null
            stopRadioListeningTracking()
            if (
                repeatSelection == RepeatSelection.TRACK_ONCE &&
                oneTimeRepeatPending &&
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
            ) {
                oneTimeRepeatPending = false
                mediaController?.repeatMode = Player.REPEAT_MODE_OFF
            }
            restorePlaybackPosition(mediaItem)
            scheduleCurrentTrackPlaybackRecord()
            if (mediaController?.isPlaying == true) {
                scheduleListeningDurationTracking()
                updateRadioListeningTracking()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleMediaSearchIntent(intent)
    }

    private fun handleMediaSearchIntent(intent: Intent?) {
        if (intent?.action != "android.media.action.MEDIA_PLAY_FROM_SEARCH") return
        val query = intent.getStringExtra(SearchManager.QUERY)?.trim().orEmpty()
        if (query.isBlank()) return
        val controller = mediaController
        if (controller == null) {
            pendingSearchQuery = query
        } else {
            playLibrarySearch(query, controller)
        }
    }

    private fun playLibrarySearch(query: String, controller: MediaController) {
        if (!::trackDatabase.isInitialized) return
        val database = trackDatabase
        lifecycleScope.launch {
            val matches = withContext(Dispatchers.IO) {
                database.searchTracksByTitle(query)
            }
            if (database !== trackDatabase || matches.isEmpty()) return@launch
            val mediaItems = matches.map { track ->
                MediaItem.Builder()
                    .setMediaId("track:${Uri.encode(track.uri)}")
                    .setUri(Uri.parse(track.uri))
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(track.title).build())
                    .build()
            }
            selectedTitle = matches.first().title
            controller.setMediaItems(mediaItems, 0, 0L)
            controller.prepare()
            controller.play()
        }
    }

    private fun scheduleCurrentTrackPlaybackRecord() {
        val controller = mediaController ?: return
        if (!controller.isPlaying) return
        val mediaItem = controller.currentMediaItem ?: return
        val uri = mediaItem.localConfiguration?.uri ?: return
        val mediaId = mediaItem.mediaId.ifBlank { uri.toString() }
        if (RadioMediaId.isRadio(mediaId)) return
        val recordingProfileId = activeProfileId
        if (lastRecordedPlaybackMediaId == mediaId || pendingPlaybackMediaId == mediaId) return

        pendingPlaybackMediaId = mediaId
        pendingPlaybackRecordJob?.cancel()
        pendingPlaybackRecordJob = lifecycleScope.launch {
            delay(5_000)
            val currentController = mediaController
            val currentItem = currentController?.currentMediaItem
            val currentMediaId = currentItem?.mediaId
                ?.ifBlank { currentItem.localConfiguration?.uri?.toString().orEmpty() }
            if (
                recordListeningHistory &&
                activeProfileId == recordingProfileId &&
                currentController?.isPlaying == true &&
                currentMediaId == mediaId &&
                pendingPlaybackMediaId == mediaId
            ) {
                lastRecordedPlaybackMediaId = mediaId
                val currentUri = currentItem?.localConfiguration?.uri
                if (currentUri != null) recordTrackPlayback(currentUri.toString())
            }
            if (pendingPlaybackMediaId == mediaId) {
                pendingPlaybackMediaId = null
                pendingPlaybackRecordJob = null
            }
        }
    }

    /**
     * Adds playback time in short intervals, only while the same local music item
     * is actively playing for the same profile. Radio streams are not in this queue.
     */
    /**
     * Persists local resume progress every 10 seconds even when listening-history recording
     * is disabled. Cross-device export is restricted to metadata-fingerprinted entries.
     */
    private fun scheduleListeningDurationTracking() {
        val controller = mediaController ?: return
        if (!controller.isPlaying || !::trackDatabase.isInitialized) return
        val mediaItem = controller.currentMediaItem ?: return
        val uri = mediaItem.localConfiguration?.uri ?: return
        val mediaId = mediaItem.mediaId.ifBlank { uri.toString() }
        if (RadioMediaId.isRadio(mediaId)) return
        val recordingProfileId = activeProfileId
        listeningDurationJob?.cancel()
        listeningDurationJob = lifecycleScope.launch {
            var lastStatisticsRefreshAt = android.os.SystemClock.elapsedRealtime()
            while (true) {
                delay(10_000)
                val currentController = mediaController
                val currentItem = currentController?.currentMediaItem
                val currentUri = currentItem?.localConfiguration?.uri
                val currentMediaId = currentItem?.mediaId
                    ?.ifBlank { currentUri?.toString().orEmpty() }
                if (
                    activeProfileId != recordingProfileId ||
                    currentController?.isPlaying != true ||
                    currentMediaId != mediaId ||
                    currentUri?.toString() != uri.toString()
                ) break

                val activeController = currentController ?: break
                persistPlaybackPosition(currentItem, activeController.currentPosition)
                val nowElapsed = android.os.SystemClock.elapsedRealtime()
                if (recordListeningHistory) {
                    val database = trackDatabase
                    withContext(Dispatchers.IO) {
                        database.addListeningDuration(uri.toString(), 10_000L)
                    }
                    if (database !== trackDatabase) break
                    if (nowElapsed - lastStatisticsRefreshAt >= ListeningTrackingPolicy.STATS_REFRESH_INTERVAL_MS) {
                        refreshListeningStats()
                        lastStatisticsRefreshAt = nowElapsed
                    }
                }
            }
            listeningDurationJob = null
        }
    }

    private fun persistCurrentPlaybackPosition() {
        val controller = mediaController ?: return
        persistPlaybackPosition(controller.currentMediaItem, controller.currentPosition)
    }

    private fun persistPlaybackPosition(mediaItem: MediaItem?, positionMs: Long) {
        val item = mediaItem ?: return
        val uri = item.localConfiguration?.uri ?: return
        val mediaId = item.mediaId.ifBlank { uri.toString() }
        if (RadioMediaId.isRadio(mediaId) || !::trackDatabase.isInitialized) return
        val database = trackDatabase
        val profileId = activeProfileId
        lifecycleScope.launch {
            persistPlaybackPositionToDatabase(database, item, positionMs)
            if (database !== trackDatabase || profileId != activeProfileId) return@launch
        }
    }

    private suspend fun persistPlaybackPositionToDatabase(
        database: TrackDatabase,
        item: MediaItem,
        positionMs: Long
    ) {
        val uri = item.localConfiguration?.uri ?: return
        val mediaId = item.mediaId.ifBlank { uri.toString() }
        if (RadioMediaId.isRadio(mediaId)) return
        val fallbackTitle = item.mediaMetadata.title?.toString()?.takeIf { it.isNotBlank() }
            ?: "Unbekannter Titel"
        withContext(Dispatchers.IO) {
            val storedMetadata = database.getTrackPlaybackMetadata(uri.toString())
            val metadata = TrackPlaybackMetadata(
                title = storedMetadata?.title?.takeIf { it.isNotBlank() } ?: fallbackTitle,
                artist = storedMetadata?.artist
                    ?: item.mediaMetadata.artist?.toString()?.takeIf { it.isNotBlank() },
                album = storedMetadata?.album
                    ?: item.mediaMetadata.albumTitle?.toString()?.takeIf { it.isNotBlank() },
                durationMs = storedMetadata?.durationMs
            )
            val portableKey = PlaybackMediaKey.fromMetadata(metadata)
            val key = portableKey ?: PlaybackMediaKey.localOnly(uri.toString())
            database.savePlaybackPosition(
                StoredPlaybackPosition(
                    mediaKey = key,
                    title = metadata.title,
                    artist = metadata.artist,
                    album = metadata.album,
                    durationMs = metadata.durationMs,
                    positionMs = positionMs,
                    updatedAt = System.currentTimeMillis(),
                    deviceId = PlaybackDeviceIdentity.get(this@MainActivity),
                    syncable = portableKey != null
                )
            )
        }
    }

    private fun restorePlaybackPosition(mediaItem: MediaItem?) {
        val item = mediaItem ?: return
        val uri = item.localConfiguration?.uri ?: return
        val mediaId = item.mediaId.ifBlank { uri.toString() }
        if (RadioMediaId.isRadio(mediaId) || lastPlaybackRestoreRequestId == mediaId) return
        lastPlaybackRestoreRequestId = mediaId
        if (!::trackDatabase.isInitialized) return
        val database = trackDatabase
        val profileId = activeProfileId
        val controller = mediaController ?: return
        val fallbackTitle = item.mediaMetadata.title?.toString()?.takeIf { it.isNotBlank() }
            ?: "Unbekannter Titel"
        lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) {
                val storedMetadata = database.getTrackPlaybackMetadata(uri.toString())
                val metadata = TrackPlaybackMetadata(
                    title = storedMetadata?.title?.takeIf { it.isNotBlank() } ?: fallbackTitle,
                    artist = storedMetadata?.artist
                        ?: item.mediaMetadata.artist?.toString()?.takeIf { it.isNotBlank() },
                    album = storedMetadata?.album
                        ?: item.mediaMetadata.albumTitle?.toString()?.takeIf { it.isNotBlank() },
                    durationMs = storedMetadata?.durationMs
                )
                val key = PlaybackMediaKey.fromMetadata(metadata)
                    ?: PlaybackMediaKey.localOnly(uri.toString())
                database.getPlaybackPosition(key)
            }
            if (
                database !== trackDatabase ||
                profileId != activeProfileId ||
                controller.currentMediaItem?.mediaId != mediaId
            ) return@launch
            val resumeAt = saved?.positionMs ?: return@launch
            val duration = saved.durationMs
            if (resumeAt < 5_000L || (duration != null && resumeAt >= duration - 10_000L)) return@launch
            controller.seekTo(resumeAt)
        }
    }

    private val youtubeAuthorizationLauncher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val requestingProfileId = pendingYouTubeAuthorizationProfileId
        pendingYouTubeAuthorizationProfileId = null
        if (requestingProfileId == null || requestingProfileId != activeProfileId) {
            youtubeConnectionStatus = "YouTube-Anmeldung verworfen, da das aktive Profil gewechselt wurde."
        } else if (result.resultCode == Activity.RESULT_OK) {
            runCatching {
                Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(result.data)
            }.onSuccess { authorizationResult ->
                acceptYouTubeAuthorization(authorizationResult)
            }.onFailure {
                youtubeAccessToken = null
                youtubeGoogleAccount = null
                youtubeConnectionStatus = "YouTube-Anmeldung fehlgeschlagen: ${it.message ?: "Unbekannter Fehler"}"
            }
        } else {
            youtubeConnectionStatus = "YouTube-Anmeldung abgebrochen."
        }
    }

    private val createDiagnosticsExport = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri: Uri? ->
        if (uri != null) {
            lifecycleScope.launch {
                val exported = withContext(Dispatchers.IO) { DiagnosticLog.export(this@MainActivity, uri) }
                diagnosticsExportStatus = if (exported) "Diagnoseprotokoll wurde exportiert." else "Diagnoseexport fehlgeschlagen."
            }
        }
    }

    private fun connectYouTube() {
        val requestingProfileId = activeProfileId
        pendingYouTubeAuthorizationProfileId = requestingProfileId
        youtubeConnectionStatus = "YouTube-Anmeldung wird vorbereitet …"
        Identity.getAuthorizationClient(this)
            .authorize(YouTubeAuthorization.createRequest())
            .addOnSuccessListener { authorizationResult ->
                if (requestingProfileId != activeProfileId || pendingYouTubeAuthorizationProfileId != requestingProfileId) return@addOnSuccessListener
                if (authorizationResult.hasResolution()) {
                    val pendingIntent = authorizationResult.pendingIntent
                    if (pendingIntent != null) {
                        youtubeAuthorizationLauncher.launch(
                            IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                        )
                    } else {
                        youtubeConnectionStatus = "Google hat keine Anmeldebestätigung bereitgestellt."
                    }
                } else {
                    acceptYouTubeAuthorization(authorizationResult)
                }
            }
            .addOnFailureListener { error ->
                if (requestingProfileId == activeProfileId) {
                    pendingYouTubeAuthorizationProfileId = null
                    youtubeAccessToken = null
                    youtubeConnectionStatus = "YouTube-Anmeldung fehlgeschlagen: ${error.message ?: "Unbekannter Fehler"}"
                }
            }
    }

    @Suppress("DEPRECATION")
    private fun acceptYouTubeAuthorization(result: AuthorizationResult) {
        youtubeAccessToken = result.accessToken
        youtubeGoogleAccount = result.toGoogleSignInAccount()?.account
        youtubeConnectionStatus = if (youtubeAccessToken.isNullOrBlank()) {
            "Autorisierung abgeschlossen, aber kein Zugriffstoken erhalten."
        } else {
            "YouTube-Konto verbunden."
        }
        if (!youtubeAccessToken.isNullOrBlank()) loadYouTubePlaylists()
    }

    private fun disconnectYouTube() {
        val tokenToClear = youtubeAccessToken
        val accountToRevoke = youtubeGoogleAccount
        youtubeBrowseJob?.cancel()
        youtubeBrowseRequestId++
        youtubeBrowseJob = null
        youtubeLoading = false
        pendingYouTubeAuthorizationProfileId = null
        youtubeAccessToken = null
        youtubeGoogleAccount = null
        youtubeVideos = emptyList()
        youtubePlaylists = emptyList()
        youtubePlaylistEntries = emptyList()
        youtubeVideoNextPageToken = null
        youtubePlaylistNextPageToken = null
        youtubePlaylistEntryNextPageToken = null
        youtubeSelectedPlaylist = null
        youtubeBrowseStatus = "YouTube-Zugriff getrennt."
        youtubeConnectionStatus = "YouTube-Zugriff wird getrennt …"
        val authorizationClient = Identity.getAuthorizationClient(this)
        if (accountToRevoke != null) {
            val revokeRequest = RevokeAccessRequest.builder()
                .setAccount(accountToRevoke)
                .setScopes(listOf(Scope(YouTubeAuthorization.READ_ONLY_SCOPE)))
                .build()
            authorizationClient.revokeAccess(revokeRequest)
                .addOnSuccessListener {
                    if (youtubeAccessToken == null) youtubeConnectionStatus = "Google-Zugriff für EntenMusic widerrufen."
                }
                .addOnFailureListener {
                    if (youtubeAccessToken == null) youtubeConnectionStatus = "Lokal getrennt; die Google-Freigabe konnte nicht widerrufen werden."
                }
        } else if (!tokenToClear.isNullOrBlank()) {
            authorizationClient.clearToken(ClearTokenRequest.builder().setToken(tokenToClear).build())
                .addOnSuccessListener {
                    if (youtubeAccessToken == null) youtubeConnectionStatus = "YouTube-Zugriff auf diesem Gerät getrennt."
                }
                .addOnFailureListener {
                    if (youtubeAccessToken == null) youtubeConnectionStatus = "YouTube lokal getrennt; der Token-Cache konnte nicht bereinigt werden."
                }
        } else {
            youtubeConnectionStatus = "YouTube-Zugriff auf diesem Gerät getrennt."
        }
    }

    private fun youtubeApi(): YouTubeDataApi = YouTubeDataApi(apiKey = null) { youtubeAccessToken }

    private fun youtubeErrorMessage(error: Exception, fallback: String): String {
        if (error is CancellationException) throw error
        if (error is YouTubeApiException && error.httpCode == 401) {
            val invalidToken = youtubeAccessToken
            youtubeAccessToken = null
            if (!invalidToken.isNullOrBlank()) {
                Identity.getAuthorizationClient(this)
                    .clearToken(ClearTokenRequest.builder().setToken(invalidToken).build())
            }
            youtubeConnectionStatus = "YouTube-Anmeldung abgelaufen. Bitte erneut verbinden."
            return "Bitte verbinde dein YouTube-Konto erneut."
        }
        if (error is YouTubeApiException) return YouTubeApiErrorMessage.from(error, fallback)
        return fallback + (error.message ?: "Unbekannter Fehler")
    }

    private fun loadYouTubePlaylists() {
        if (youtubeAccessToken.isNullOrBlank()) {
            youtubeBrowseStatus = "Bitte verbinde zuerst dein YouTube-Konto."
            return
        }
        youtubeBrowseJob?.cancel()
        val requestId = ++youtubeBrowseRequestId
        youtubeBrowseJob = lifecycleScope.launch {
            youtubeLoading = true
            youtubeBrowseStatus = "Eigene Playlists werden geladen …"
            try {
                val page = youtubeApi().listMyPlaylists()
                if (requestId != youtubeBrowseRequestId) return@launch
                youtubePlaylists = page.items
                youtubePlaylistNextPageToken = page.nextPageToken
                youtubeSelectedPlaylist = null
                youtubePlaylistEntries = emptyList()
                youtubePlaylistEntryNextPageToken = null
                youtubeBrowseStatus = if (page.items.isEmpty()) "Keine eigenen Playlists über die offizielle Schnittstelle gefunden." else page.items.size.toString() + " eigene Playlists geladen."
            } catch (error: Exception) {
                if (requestId != youtubeBrowseRequestId) return@launch
                youtubeBrowseStatus = youtubeErrorMessage(error, "Playlists konnten nicht geladen werden: ")
            } finally {
                if (requestId == youtubeBrowseRequestId) youtubeLoading = false
            }
        }
    }

    private fun searchYouTube(query: String) {
        if (youtubeAccessToken.isNullOrBlank()) {
            youtubeBrowseStatus = "Bitte verbinde zuerst dein YouTube-Konto."
            return
        }
        if (query.isBlank()) return
        youtubeBrowseJob?.cancel()
        val requestId = ++youtubeBrowseRequestId
        youtubeVideoNextPageToken = null
        youtubeSearchQuery = query.trim()
        youtubeBrowseJob = lifecycleScope.launch {
            youtubeLoading = true
            youtubeBrowseStatus = "YouTube-Suche läuft …"
            try {
                val page = youtubeApi().searchVideos(query)
                if (requestId != youtubeBrowseRequestId) return@launch
                youtubeVideos = page.items
                youtubeVideoNextPageToken = page.nextPageToken
                youtubeBrowseStatus = if (page.items.isEmpty()) "Keine passenden Treffer gefunden." else page.items.size.toString() + " Suchtreffer."
            } catch (error: Exception) {
                if (requestId != youtubeBrowseRequestId) return@launch
                youtubeBrowseStatus = youtubeErrorMessage(error, "Suche fehlgeschlagen: ")
            } finally {
                if (requestId == youtubeBrowseRequestId) youtubeLoading = false
            }
        }
    }

    private fun loadYouTubePlaylistItems(playlist: YouTubePlaylist) {
        if (youtubeAccessToken.isNullOrBlank()) return
        youtubeBrowseJob?.cancel()
        val requestId = ++youtubeBrowseRequestId
        youtubeSelectedPlaylist = playlist
        youtubePlaylistEntries = emptyList()
        youtubePlaylistEntryNextPageToken = null
        youtubeBrowseJob = lifecycleScope.launch {
            youtubeLoading = true
            youtubeBrowseStatus = "Playlist wird geladen …"
            try {
                val page = youtubeApi().listPlaylistItems(playlist.playlistId)
                if (requestId != youtubeBrowseRequestId) return@launch
                youtubePlaylistEntries = page.items
                youtubePlaylistEntryNextPageToken = page.nextPageToken
                youtubeBrowseStatus = page.items.size.toString() + " Playlist-Titel geladen."
            } catch (error: Exception) {
                if (requestId != youtubeBrowseRequestId) return@launch
                youtubeBrowseStatus = youtubeErrorMessage(error, "Playlist konnte nicht geladen werden: ")
            } finally {
                if (requestId == youtubeBrowseRequestId) youtubeLoading = false
            }
        }
    }

    private fun loadMoreYouTubeSearchResults() {
        val token = youtubeVideoNextPageToken ?: return
        if (youtubeLoading || youtubeSearchQuery.isBlank()) return
        youtubeBrowseJob?.cancel()
        val requestId = ++youtubeBrowseRequestId
        youtubeBrowseJob = lifecycleScope.launch {
            youtubeLoading = true
            try {
                val page = youtubeApi().searchVideos(youtubeSearchQuery, token)
                if (requestId != youtubeBrowseRequestId) return@launch
                youtubeVideos = youtubeVideos + page.items
                youtubeVideoNextPageToken = page.nextPageToken
                youtubeBrowseStatus = youtubeVideos.size.toString() + " Suchtreffer geladen."
            } catch (error: Exception) {
                if (requestId != youtubeBrowseRequestId) return@launch
                youtubeBrowseStatus = youtubeErrorMessage(error, "Weitere Suchtreffer konnten nicht geladen werden: ")
            } finally {
                if (requestId == youtubeBrowseRequestId) youtubeLoading = false
            }
        }
    }

    private fun loadMoreYouTubePlaylists() {
        val token = youtubePlaylistNextPageToken ?: return
        if (youtubeLoading) return
        youtubeBrowseJob?.cancel()
        val requestId = ++youtubeBrowseRequestId
        youtubeBrowseJob = lifecycleScope.launch {
            youtubeLoading = true
            try {
                val page = youtubeApi().listMyPlaylists(token)
                if (requestId != youtubeBrowseRequestId) return@launch
                youtubePlaylists = youtubePlaylists + page.items
                youtubePlaylistNextPageToken = page.nextPageToken
                youtubeBrowseStatus = youtubePlaylists.size.toString() + " eigene Playlists geladen."
            } catch (error: Exception) {
                if (requestId != youtubeBrowseRequestId) return@launch
                youtubeBrowseStatus = youtubeErrorMessage(error, "Weitere Playlists konnten nicht geladen werden: ")
            } finally {
                if (requestId == youtubeBrowseRequestId) youtubeLoading = false
            }
        }
    }

    private fun loadMoreYouTubePlaylistEntries() {
        val token = youtubePlaylistEntryNextPageToken ?: return
        val playlist = youtubeSelectedPlaylist ?: return
        if (youtubeLoading) return
        youtubeBrowseJob?.cancel()
        val requestId = ++youtubeBrowseRequestId
        youtubeBrowseJob = lifecycleScope.launch {
            youtubeLoading = true
            try {
                val page = youtubeApi().listPlaylistItems(playlist.playlistId, token)
                if (requestId != youtubeBrowseRequestId) return@launch
                youtubePlaylistEntries = youtubePlaylistEntries + page.items
                youtubePlaylistEntryNextPageToken = page.nextPageToken
                youtubeBrowseStatus = youtubePlaylistEntries.size.toString() + " Playlist-Titel geladen."
            } catch (error: Exception) {
                if (requestId != youtubeBrowseRequestId) return@launch
                youtubeBrowseStatus = youtubeErrorMessage(error, "Weitere Playlist-Titel konnten nicht geladen werden: ")
            } finally {
                if (requestId == youtubeBrowseRequestId) youtubeLoading = false
            }
        }
    }

    private fun playYouTubeVideo(videoId: String) {
        runCatching { startActivity(YouTubePlaybackLink.createIntent(this, videoId)) }
            .onFailure { youtubeBrowseStatus = "YouTube konnte nicht geöffnet werden: " + (it.message ?: "Unbekannter Fehler") }
    }

    private fun openYouTubeWatchLater() {
        runCatching { startActivity(YouTubePlaybackLink.createWatchLaterIntent(this)) }
            .onFailure { youtubeBrowseStatus = "YouTube konnte nicht geöffnet werden: " + (it.message ?: "Unbekannter Fehler") }
    }

    private fun exportDiagnostics() {
        createDiagnosticsExport.launch("entenmusic-diagnose-${System.currentTimeMillis()}.log")
    }

    private val openAudioPicker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isNotEmpty()) playSelectedAudios(uris)
    }

    private val openPlaylistCoverPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        val playlistId = pendingCoverPlaylistId
        pendingCoverPlaylistId = null
        if (uri != null && playlistId != null) savePlaylistCover(playlistId, uri)
    }

    private val openRadioM3uBackup = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) importRadioM3uBackup(uri)
    }

    private val createRadioM3uBackup = registerForActivityResult(ActivityResultContracts.CreateDocument("audio/x-mpegurl")) { uri: Uri? ->
        val content = pendingRadioExportContent
        pendingRadioExportContent = null
        if (uri != null && content != null) {
            lifecycleScope.launch {
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { writer ->
                            writer.write(content)
                        } ?: error("Die Sicherungsdatei konnte nicht geöffnet werden.")
                    }
                }
                radioPlaylistStatus = result.fold(
                    { "M3U-Sicherung wurde gespeichert." },
                    { "M3U-Sicherung fehlgeschlagen: ${it.message ?: "Unbekannter Fehler"}" }
                )
            }
        }
    }

    private val createRadioStationListsBackup = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        val content = pendingRadioStationListsBackupContent
        pendingRadioStationListsBackupContent = null
        if (uri != null && content != null) {
            lifecycleScope.launch {
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                            it.write(content)
                        } ?: error("Die Sicherungsdatei konnte nicht gespeichert werden.")
                    }
                }
                radioPlaylistStatus = result.fold(
                    { "Senderlisten-Sicherung wurde gespeichert." },
                    { "Senderlisten-Sicherung fehlgeschlagen: ${it.message ?: "Unbekannter Fehler"}" }
                )
            }
        }
    }

    private val openRadioStationListsBackup = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) importRadioStationListsBackup(uri)
    }

    private fun chooseRadioM3uBackup() {
        if (radioPlaylistBusy) return
        openRadioM3uBackup.launch(arrayOf(
            "audio/x-mpegurl",
            "audio/mpegurl",
            "application/vnd.apple.mpegurl",
            "text/plain",
            "application/octet-stream"
        ))
    }

    private fun importRadioM3uBackup(uri: Uri) {
        if (!::radioDatabase.isInitialized || radioPlaylistBusy) return
        val database = radioDatabase
        radioPlaylistBusy = true
        radioPlaylistStatus = "Lokale M3U-Sicherung wird eingelesen …"
        lifecycleScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val text = contentResolver.openInputStream(uri)?.use {
                        de.entenmedia.entenmusic.data.RadioM3uFileReader.read(it)
                    } ?: error("Die ausgewählte Datei konnte nicht geöffnet werden.")
                    val parsed = de.entenmedia.entenmusic.data.RadioM3uParser.parse(
                        text,
                        "https://local-backup.invalid/backup.m3u",
                        "Lokale Sicherung",
                        allowRelativeUrls = false
                    )
                    database.importStationsWithReport(parsed.stations)
                }
            }
            if (database === radioDatabase) {
                radioPlaylistStatus = result.fold(
                    { "Wiederherstellung abgeschlossen: ${de.entenmedia.entenmusic.data.RadioStationImportSummary.format(it)}. Favoriten und Hörstatistiken bleiben erhalten." },
                    { "Wiederherstellung fehlgeschlagen: ${de.entenmedia.entenmusic.data.RadioM3uErrorMessage.format(it)}" }
                )
                refreshRadioStations()
            }
            radioPlaylistBusy = false
        }
    }

    private fun chooseRadioStationListsBackup() {
        if (radioPlaylistBusy) return
        openRadioStationListsBackup.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
    }

    private fun importRadioStationListsBackup(uri: Uri) {
        if (!::radioDatabase.isInitialized || radioPlaylistBusy) return
        val database = radioDatabase
        radioPlaylistBusy = true
        radioPlaylistStatus = "Senderlisten-Sicherung wird geprüft …"
        lifecycleScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val text = contentResolver.openInputStream(uri)?.use {
                        RadioStationBackupFileReader.read(it)
                    } ?: error("Die ausgewählte Datei konnte nicht geöffnet werden.")
                    val backup = RadioStationBackupCodec.parse(text)
                    database.previewStationBackup(backup)
                }
            }
            if (database === radioDatabase) {
                result.fold(
                    onSuccess = {
                        pendingRadioStationListsBackupPreview = it
                        radioPlaylistStatus = "Sicherung geprüft. Bitte kontrolliere die Vorschau vor dem Übernehmen."
                    },
                    onFailure = {
                        radioPlaylistStatus = "Sicherung konnte nicht geprüft werden: ${RadioM3uErrorMessage.format(it)}"
                    }
                )
            }
            radioPlaylistBusy = false
        }
    }

    private fun confirmRadioStationListsBackupRestore(targetListName: String?) {
        val plan = pendingRadioStationListsBackupPreview ?: return
        if (!::radioDatabase.isInitialized || radioPlaylistBusy) return
        val database = radioDatabase
        pendingRadioStationListsBackupPreview = null
        radioPlaylistBusy = true
        radioPlaylistStatus = "Senderlisten werden wiederhergestellt …"
        lifecycleScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { database.importStationBackup(plan.backup, targetListName) }
            }
            if (database === radioDatabase) {
                radioPlaylistStatus = result.fold(
                    { "Wiederherstellung abgeschlossen: ${RadioStationBackupImportSummary.format(it)}. Bestehende Hörstatistiken bleiben erhalten." },
                    { "Wiederherstellung fehlgeschlagen: ${RadioM3uErrorMessage.format(it)}" }
                )
                refreshRadioStations()
            }
            radioPlaylistBusy = false
        }
    }

    private fun cancelRadioStationListsBackupRestore() {
        pendingRadioStationListsBackupPreview = null
        radioPlaylistStatus = "Wiederherstellung abgebrochen. Es wurden keine Daten geändert."
    }

    private fun exportRadioStationListsBackup() {
        if (!::radioDatabase.isInitialized || radioPlaylistBusy) return
        val database = radioDatabase
        radioPlaylistBusy = true
        radioPlaylistStatus = "Senderlisten-Sicherung wird vorbereitet …"
        lifecycleScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    RadioStationBackupCodec.encode(database.createStationBackup())
                }
            }
            if (database === radioDatabase) {
                result.fold(
                    onSuccess = { content ->
                        pendingRadioStationListsBackupContent = content
                        radioPlaylistStatus = "Speicherort für die Senderlisten-Sicherung auswählen."
                        createRadioStationListsBackup.launch("entenmusic-radio-senderlisten.json")
                    },
                    onFailure = {
                        radioPlaylistStatus = "Sicherung fehlgeschlagen: ${RadioM3uErrorMessage.format(it)}"
                    }
                )
            }
            radioPlaylistBusy = false
        }
    }

    private fun exportRadioStationListBackup(listId: Long, listName: String) {
        if (!::radioDatabase.isInitialized || radioPlaylistBusy) return
        val database = radioDatabase
        radioPlaylistBusy = true
        radioPlaylistStatus = "Sicherung der Liste wird vorbereitet …"
        lifecycleScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    RadioStationBackupCodec.encode(database.createStationListBackup(listId))
                }
            }
            if (database === radioDatabase) {
                result.fold(
                    onSuccess = { content ->
                        pendingRadioStationListsBackupContent = content
                        radioPlaylistStatus = "Speicherort für „$listName“ auswählen."
                        val safeName = listName.lowercase()
                            .replace(Regex("[^a-z0-9äöüß]+"), "-")
                            .trim('-')
                            .take(40)
                            .ifBlank { "senderliste" }
                        createRadioStationListsBackup.launch("entenmusic-$safeName.json")
                    },
                    onFailure = {
                        radioPlaylistStatus = "Sicherung fehlgeschlagen: ${RadioM3uErrorMessage.format(it)}"
                    }
                )
            }
            radioPlaylistBusy = false
        }
    }

    private fun exportRadioStations(favoritesOnly: Boolean) {
        if (radioStations.isEmpty()) {
            radioPlaylistStatus = "Es sind keine Radiosender zum Exportieren vorhanden."
            return
        }
        runCatching { RadioM3uExporter.export(radioStations, favoritesOnly) }.fold(
            onSuccess = {
                pendingRadioExportContent = it
                val fileName = if (favoritesOnly) "entenmusic-radio-favoriten.m3u" else "entenmusic-radio-sender.m3u"
                createRadioM3uBackup.launch(fileName)
            },
            onFailure = { radioPlaylistStatus = it.message ?: "M3U-Export fehlgeschlagen." }
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DiagnosticLog.record("MAIN_ACTIVITY_CREATE")
        profileStore = LocalProfileStore(this)
        blockM3uRefreshOnMobileData = getSharedPreferences("radio_settings", MODE_PRIVATE)
            .getBoolean("block_m3u_refresh_on_mobile_data", true)
        refreshActiveProfile()
        handleMediaSearchIntent(intent)

        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        controllerFuture = MediaController.Builder(this, token).buildAsync()
        controllerFuture?.addListener({
            val controller = runCatching { controllerFuture?.get() }.getOrNull()
            if (controller != null) {
                mediaController = controller
                controller.addListener(playerListener)
                controller.currentMediaItem?.let {
                    selectedTitle = it.mediaMetadata.title?.toString() ?: "Unbekannter Titel"
                }
                isPlaying = controller.isPlaying
                shuffleEnabled = controller.shuffleModeEnabled
                repeatSelection = RepeatSelection.PLAYLIST_ONCE
                oneTimeRepeatPending = false
                controller.repeatMode = Player.REPEAT_MODE_OFF
                val queuedItems = pendingAudioItems
                if (queuedItems.isNotEmpty()) {
                    pendingAudioItems = emptyList()
                    startPlaybackQueue(queuedItems, controller)
                }
                pendingSearchQuery?.let { query ->
                    pendingSearchQuery = null
                    playLibrarySearch(query, controller)
                }
            }
        }, ContextCompat.getMainExecutor(this))

        setContent {
            EntenMusicApp(
                selectedTab = selectedTab,
                onTabSelected = { selectedTab = it },
                selectedTitle = selectedTitle,
                isPlaying = isPlaying,
                shuffleEnabled = shuffleEnabled,
                repeatSelection = repeatSelection,
                onPrevious = { mediaController?.seekToPreviousMediaItem() },
                onNext = { mediaController?.seekToNextMediaItem() },
                onToggleShuffle = {
                    mediaController?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled }
                },
                onCycleRepeat = {
                    val nextSelection = when (repeatSelection) {
                        RepeatSelection.PLAYLIST_ONCE -> RepeatSelection.PLAYLIST_LOOP
                        RepeatSelection.PLAYLIST_LOOP -> RepeatSelection.TRACK_ONCE
                        RepeatSelection.TRACK_ONCE -> RepeatSelection.TRACK_LOOP
                        RepeatSelection.TRACK_LOOP -> RepeatSelection.PLAYLIST_ONCE
                    }
                    repeatSelection = nextSelection
                    oneTimeRepeatPending = nextSelection == RepeatSelection.TRACK_ONCE
                    mediaController?.repeatMode = when (nextSelection) {
                        RepeatSelection.PLAYLIST_ONCE -> Player.REPEAT_MODE_OFF
                        RepeatSelection.PLAYLIST_LOOP -> Player.REPEAT_MODE_ALL
                        RepeatSelection.TRACK_ONCE, RepeatSelection.TRACK_LOOP -> Player.REPEAT_MODE_ONE
                    }
                },
                libraryTracks = libraryTracks,
                radioStations = radioStations,
                radioStationLists = radioStationLists,
                recentlyHeardRadioStations = recentlyHeardRadioStations,
                blockM3uRefreshOnMobileData = blockM3uRefreshOnMobileData,
                radioPlaylistStatus = radioPlaylistStatus,
                radioPlaylistSources = radioPlaylistSources,
                radioPlaylistBusy = radioPlaylistBusy,
                onImportM3uPlaylist = ::importM3uPlaylist,
                onRefreshM3uPlaylists = ::refreshM3uPlaylists,
                onExportRadioStations = ::exportRadioStations,
                onImportRadioM3uBackup = ::chooseRadioM3uBackup,
                onExportRadioStationListsBackup = ::exportRadioStationListsBackup,
                onExportRadioStationListBackup = ::exportRadioStationListBackup,
                onImportRadioStationListsBackup = ::chooseRadioStationListsBackup,
                radioStationListsBackupPreview = pendingRadioStationListsBackupPreview,
                onConfirmRadioStationListsBackupRestore = ::confirmRadioStationListsBackupRestore,
                onCancelRadioStationListsBackupRestore = ::cancelRadioStationListsBackupRestore,
                onRefreshM3uPlaylistSource = ::refreshM3uPlaylistSource,
                onRenameM3uPlaylistSource = ::renameM3uPlaylistSource,
                onDeleteM3uPlaylistSource = ::deleteM3uPlaylistSource,
                onBlockM3uRefreshOnMobileDataChanged = ::updateM3uRefreshMobileDataSetting,
                onRefreshRadio = ::refreshRadioStations,
                onAddRadioStation = ::addRadioStation,
                onEditRadioStation = ::editRadioStation,
                onToggleRadioFavorite = ::toggleRadioFavorite,
                onDeleteRadioStation = ::deleteRadioStation,
                onCreateRadioStationList = ::createRadioStationList,
                onRenameRadioStationList = ::renameRadioStationList,
                onDeleteRadioStationList = ::deleteRadioStationList,
                onSetRadioStationListMembership = ::setRadioStationListMembership,
                onPlayRadioStation = ::playRadioStation,
                radioSleepTimerRemainingMs = radioSleepTimerRemainingMs,
                onSetRadioSleepTimer = ::setRadioSleepTimer,
                radioPeriod = radioPeriod,
                radioStationRankings = radioStationRankings,
                radioSongRankings = radioSongRankings,
                onRadioPeriodSelected = ::selectRadioPeriod,
                onOpenRadio = { selectedTab = AppTab.RADIO },
                weeklyTopTracks = weeklyTopTracks,
                monthlyTopTracks = monthlyTopTracks,
                yearlyTopTracks = yearlyTopTracks,
                totalListeningDurationMs = totalListeningDurationMs,
                annualRecaps = annualRecaps,
                genrePeriod = genrePeriod,
                genreSummaries = genreSummaries,
                selectedGenre = selectedGenre,
                genreTopTracks = genreTopTracks,
                topArtists = topArtists,
                topAlbums = topAlbums,
                onGenrePeriodSelected = ::selectGenrePeriod,
                onGenreSelected = ::selectGenre,
                playlists = playlists,
                onCreatePlaylist = ::createPlaylist,
                onAddTrackToPlaylist = ::addTrackToPlaylist,
                onRemoveTrackFromPlaylist = ::removeTrackFromPlaylist,
                onRejectPlaylistSuggestion = ::rejectPlaylistSuggestion,
                onChoosePlaylistCover = ::choosePlaylistCover,
                onRenamePlaylist = ::renamePlaylist,
                onDeletePlaylist = ::deletePlaylist,
                onPlayPlaylist = ::playPlaylist,
                profiles = profiles,
                activeProfileId = activeProfileId,
                profileName = profileName,
                maxAgeRating = maxAgeRating,
                recordListeningHistory = recordListeningHistory,
                onListeningHistoryChanged = ::saveListeningHistory,
                onClearListeningHistory = ::clearListeningHistory,
                youtubeConnectionStatus = youtubeConnectionStatus,
                youtubeBrowseStatus = youtubeBrowseStatus,
                youtubeVideos = youtubeVideos,
                youtubePlaylists = youtubePlaylists,
                youtubePlaylistEntries = youtubePlaylistEntries,
                youtubeLoading = youtubeLoading,
                youtubeHasMoreVideos = youtubeVideoNextPageToken != null,
                youtubeHasMorePlaylists = youtubePlaylistNextPageToken != null,
                youtubeHasMorePlaylistEntries = youtubePlaylistEntryNextPageToken != null,
                onSearchYouTube = ::searchYouTube,
                onLoadMoreYouTubeSearchResults = ::loadMoreYouTubeSearchResults,
                onLoadYouTubePlaylists = ::loadYouTubePlaylists,
                onLoadMoreYouTubePlaylists = ::loadMoreYouTubePlaylists,
                onSelectYouTubePlaylist = ::loadYouTubePlaylistItems,
                onLoadMoreYouTubePlaylistEntries = ::loadMoreYouTubePlaylistEntries,
                onPlayYouTubeVideo = ::playYouTubeVideo,
                onOpenYouTubeWatchLater = ::openYouTubeWatchLater,
                onConnectYouTube = ::connectYouTube,
                onDisconnectYouTube = ::disconnectYouTube,
                onSelectProfile = ::selectProfile,
                onCreateProfile = ::createProfile,
                onSaveProfileName = ::saveProfileName,
                onAgeRatingSelected = ::saveAgeRating,
                onChooseAudio = { openAudioPicker.launch(arrayOf("audio/*")) },
                onPlayTrack = { track -> playSelectedAudios(listOf(Uri.parse(track.uri))) },
                onDeleteTrack = ::deleteTrack,
                diagnosticsExportStatus = diagnosticsExportStatus,
                diagnosticsAvailable = BuildConfig.DEBUG,
                onExportDiagnostics = ::exportDiagnostics,
                onPlayPause = {
                    val controller = mediaController
                    if (controller == null) {
                        openAudioPicker.launch(arrayOf("audio/*"))
                    } else if (controller.isPlaying) {
                        controller.pause()
                    } else if (controller.mediaItemCount > 0) {
                        controller.play()
                    } else {
                        openAudioPicker.launch(arrayOf("audio/*"))
                    }
                }
            )
        }
    }


    private fun refreshRadioStatistics() {
        if (!::radioDatabase.isInitialized) return
        val database = radioDatabase
        val period = radioPeriod
        val now = java.util.Calendar.getInstance()
        val since = when (period) {
            GenrePeriod.WEEK -> (now.clone() as java.util.Calendar).apply {
                set(java.util.Calendar.DAY_OF_WEEK, firstDayOfWeek)
                set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
            GenrePeriod.MONTH -> (now.clone() as java.util.Calendar).apply {
                set(java.util.Calendar.DAY_OF_MONTH, 1)
                set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
            GenrePeriod.YEAR -> (now.clone() as java.util.Calendar).apply {
                set(java.util.Calendar.DAY_OF_YEAR, 1)
                set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
            GenrePeriod.ALL -> 0L
        }
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                Triple(
                    database.getStationRankingsSince(since, 20),
                    database.getTopRadioSongsSince(since, 20),
                    database.getRecentlyHeardStations(5)
                )
            }
            if (database === radioDatabase && radioPeriod == period) {
                radioStationRankings = result.first
                radioSongRankings = result.second
                recentlyHeardRadioStations = result.third
            }
        }
    }

    private fun selectRadioPeriod(period: GenrePeriod) {
        radioPeriod = period
        refreshRadioStatistics()
    }

    private fun updateM3uRefreshMobileDataSetting(block: Boolean) {
        blockM3uRefreshOnMobileData = block
        getSharedPreferences("radio_settings", MODE_PRIVATE).edit()
            .putBoolean("block_m3u_refresh_on_mobile_data", block)
            .apply()
    }

    /** Returns false for M3U network refreshes on cellular data when the user enabled protection. */
    private fun mayRefreshM3uPlaylistsNow(): Boolean {
        val manager = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val capabilities = manager.getNetworkCapabilities(manager.activeNetwork)
        val isCellular = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        return RadioPlaylistRefreshPolicy.shouldRefresh(isCellular, blockM3uRefreshOnMobileData)
    }

    private fun importM3uPlaylist(name: String, url: String) {
        if (!::radioDatabase.isInitialized || radioPlaylistBusy) return
        if (!mayRefreshM3uPlaylistsNow()) {
            radioPlaylistStatus = "Import pausiert: Über mobile Daten sind M3U-Aktualisierungen deaktiviert."
            return
        }
        val database = radioDatabase
        radioPlaylistBusy = true
        radioPlaylistStatus = "M3U-Playlist wird geladen …"
        lifecycleScope.launch {
            val result = runCatching {
                check(mayRefreshM3uPlaylistsNow()) { "Import pausiert: Über mobile Daten sind M3U-Aktualisierungen deaktiviert." }
                withContext(Dispatchers.IO) {
                    val text = de.entenmedia.entenmusic.data.RadioM3uDownloader.download(url)
                    val parsed = de.entenmedia.entenmusic.data.RadioM3uParser.parse(text, url, name)
                    database.importStations(parsed.stations)
                    database.savePlaylistSource(name.ifBlank { parsed.name }, url)
                    parsed.stations.size
                }
            }
            if (database === radioDatabase) {
                radioPlaylistStatus = result.fold(
                    { "Playlist importiert: ${it} Sender verarbeitet." },
                    { "M3U-Import fehlgeschlagen: ${de.entenmedia.entenmusic.data.RadioM3uErrorMessage.format(it)}" }
                )
                refreshRadioStations()
            }
            radioPlaylistBusy = false
        }
    }

    private fun refreshM3uPlaylistSource(source: RadioPlaylistSource) {
        if (!::radioDatabase.isInitialized || radioPlaylistBusy) return
        if (!mayRefreshM3uPlaylistsNow()) {
            radioPlaylistStatus = "Aktualisierung gesperrt: M3U-Listen werden über mobile Daten nicht geladen."
            return
        }
        val database = radioDatabase
        radioPlaylistBusy = true
        radioPlaylistStatus = "Quelle „${source.name}“ wird aktualisiert …"
        lifecycleScope.launch {
            val result = runCatching {
                check(mayRefreshM3uPlaylistsNow()) {
                    "Aktualisierung pausiert: Über mobile Daten sind M3U-Aktualisierungen deaktiviert."
                }
                withContext(Dispatchers.IO) {
                    val text = de.entenmedia.entenmusic.data.RadioM3uDownloader.download(source.url)
                    val parsed = de.entenmedia.entenmusic.data.RadioM3uParser.parse(text, source.url, source.name)
                    val count = database.importStations(parsed.stations)
                    database.markPlaylistSourceUpdated(source.url)
                    count
                }
            }
            if (database === radioDatabase) {
                val safeName = source.name.replace(Regex("""[\r\n\t]+"""), " ").take(60)
                    .ifBlank { "Unbenannte Quelle" }
                radioPlaylistStatus = result.fold(
                    { "Quelle „$safeName“ aktualisiert: $it Sender verarbeitet." },
                    { "Quelle „$safeName“ fehlgeschlagen: ${de.entenmedia.entenmusic.data.RadioM3uErrorMessage.format(it)}" }
                )
                refreshRadioStations()
            }
            radioPlaylistBusy = false
        }
    }

    private fun refreshM3uPlaylists() {
        if (!::radioDatabase.isInitialized || radioPlaylistBusy) return
        if (!mayRefreshM3uPlaylistsNow()) {
            radioPlaylistStatus = "Aktualisierung gesperrt: M3U-Listen werden über mobile Daten nicht geladen."
            return
        }
        val database = radioDatabase
        radioPlaylistBusy = true
        lifecycleScope.launch {
            val sources = withContext(Dispatchers.IO) { database.getPlaylistSources() }
            if (sources.isEmpty()) {
                radioPlaylistStatus = "Noch keine M3U-Playlist gespeichert. Bitte zuerst eine Playlist importieren."
                radioPlaylistBusy = false
                return@launch
            }
            var processed = 0
            var successfulSources = 0
            var failures = 0
            var pausedForMobileData = false
            val details = mutableListOf<String>()
            for (source in sources) {
                // Re-check immediately before every network request in case the active network changed.
                if (!mayRefreshM3uPlaylistsNow()) {
                    pausedForMobileData = true
                    break
                }
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        val text = de.entenmedia.entenmusic.data.RadioM3uDownloader.download(source.url)
                        val parsed = de.entenmedia.entenmusic.data.RadioM3uParser.parse(text, source.url, source.name)
                        database.importStations(parsed.stations)
                        database.markPlaylistSourceUpdated(source.url)
                        parsed.stations.size
                    }
                }
                val safeName = source.name.replace(Regex("""[\r\n\t]+"""), " ").take(60)
                    .ifBlank { "Unbenannte Quelle" }
                result.fold(
                    onSuccess = { count ->
                        processed += count
                        successfulSources++
                        details += "✓ $safeName – $count Sender"
                    },
                    onFailure = { error ->
                        failures++
                        details += "✕ $safeName – ${de.entenmedia.entenmusic.data.RadioM3uErrorMessage.format(error)}"
                    }
                )
            }
            if (database === radioDatabase) {
                val summary = if (pausedForMobileData) {
                    "Aktualisierung pausiert: Mobilfunk-Datenschutz aktiv. $processed Sender aus $successfulSources Quelle(n) verarbeitet."
                } else {
                    "Aktualisierung abgeschlossen: $processed Sender aus $successfulSources Quelle(n), $failures Fehler."
                }
                val visibleDetails = details.take(8)
                val remaining = details.size - visibleDetails.size
                radioPlaylistStatus = buildString {
                    append(summary)
                    if (visibleDetails.isNotEmpty()) {
                        append("\n")
                        append(visibleDetails.joinToString("\n"))
                    }
                    if (remaining > 0) append("\n… und $remaining weitere Quelle(n)")
                    if (pausedForMobileData) append("\nNicht gestartete Quellen wurden wegen der Mobilfunk-Einstellung übersprungen.")
                }
                refreshRadioStations()
            }
            radioPlaylistBusy = false
        }
    }

    private fun renameM3uPlaylistSource(sourceId: Long, name: String) {
        if (!::radioDatabase.isInitialized || radioPlaylistBusy) return
        val database = radioDatabase
        lifecycleScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { database.renamePlaylistSource(sourceId, name) }
            }
            if (database === radioDatabase) {
                radioPlaylistStatus = result.fold(
                    { "M3U-Quelle umbenannt." },
                    { "Umbenennen fehlgeschlagen: ${it.message ?: "Unbekannter Fehler"}" }
                )
                refreshRadioStations()
            }
        }
    }

    private fun deleteM3uPlaylistSource(sourceId: Long) {
        if (!::radioDatabase.isInitialized || radioPlaylistBusy) return
        val database = radioDatabase
        lifecycleScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { database.deletePlaylistSource(sourceId) }
            }
            if (database === radioDatabase) {
                radioPlaylistStatus = result.fold(
                    { "M3U-Quelle entfernt. Bereits importierte Sender und Statistiken bleiben erhalten." },
                    { "Quelle konnte nicht entfernt werden: ${it.message ?: "Unbekannter Fehler"}" }
                )
                refreshRadioStations()
            }
        }
    }

    private fun refreshRadioStations() {
        if (!::radioDatabase.isInitialized) return
        val database = radioDatabase
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                listOf(
                    database.getStations(),
                    database.getPlaylistSources(),
                    database.getRecentlyHeardStations(),
                    database.getStationLists()
                )
            }
            if (database === radioDatabase) {
                radioStations = result[0] as List<RadioStation>
                radioPlaylistSources = result[1] as List<RadioPlaylistSource>
                recentlyHeardRadioStations = result[2] as List<RadioRecentStation>
                radioStationLists = result[3] as List<RadioStationList>
            }
        }
    }

    private fun addRadioStation(name: String, url: String, genre: String?) {
        if (!::radioDatabase.isInitialized) return
        val database = radioDatabase
        lifecycleScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { database.addOrUpdateStation(name, url, genre) }
            }
            if (result.isSuccess && database === radioDatabase) refreshRadioStations()
        }
    }

    private fun editRadioStation(stationId: Long, name: String, url: String, genre: String?) {
        if (!::radioDatabase.isInitialized) return
        val database = radioDatabase
        lifecycleScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { database.updateStation(stationId, name, url, genre) }
            }
            if (database === radioDatabase) {
                radioPlaylistStatus = result.fold(
                    { "Senderdaten gespeichert. Favoriten und Hörstatistiken bleiben erhalten." },
                    { "Sender konnte nicht gespeichert werden: ${it.message ?: "Unbekannter Fehler"}" }
                )
                refreshRadioStations()
            }
        }
    }

    private fun toggleRadioFavorite(stationId: Long, favorite: Boolean) {
        if (!::radioDatabase.isInitialized) return
        val database = radioDatabase
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { database.setFavorite(stationId, favorite) }
            if (database === radioDatabase) refreshRadioStations()
        }
    }

    private fun deleteRadioStation(stationId: Long) {
        if (!::radioDatabase.isInitialized) return
        val database = radioDatabase
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { database.deleteStation(stationId) }
            if (database === radioDatabase) refreshRadioStations()
        }
    }

    private fun createRadioStationList(name: String) {
        if (!::radioDatabase.isInitialized) return
        val database = radioDatabase
        lifecycleScope.launch {
            val result = runCatching { withContext(Dispatchers.IO) { database.createStationList(name) } }
            if (database === radioDatabase) {
                radioPlaylistStatus = result.fold({ "Eigene Senderliste angelegt." }, { "Senderliste konnte nicht angelegt werden: ${it.message ?: "Unbekannter Fehler"}" })
                refreshRadioStations()
            }
        }
    }

    private fun renameRadioStationList(listId: Long, name: String) {
        if (!::radioDatabase.isInitialized) return
        val database = radioDatabase
        lifecycleScope.launch {
            val result = runCatching { withContext(Dispatchers.IO) { database.renameStationList(listId, name) } }
            if (database === radioDatabase) {
                radioPlaylistStatus = result.fold({ "Senderliste umbenannt." }, { "Senderliste konnte nicht umbenannt werden: ${it.message ?: "Unbekannter Fehler"}" })
                refreshRadioStations()
            }
        }
    }

    private fun deleteRadioStationList(listId: Long) {
        if (!::radioDatabase.isInitialized) return
        val database = radioDatabase
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { database.deleteStationList(listId) }
            if (database === radioDatabase) refreshRadioStations()
        }
    }

    private fun setRadioStationListMembership(listId: Long, stationId: Long, included: Boolean) {
        if (!::radioDatabase.isInitialized) return
        val database = radioDatabase
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { database.setStationInList(listId, stationId, included) }
            if (database === radioDatabase) refreshRadioStations()
        }
    }

    private fun stopRadioListeningTracking() {
        val job = radioListeningJob
        radioListeningJob = null
        radioListeningKey = null
        job?.cancel()
    }

    private fun updateRadioListeningTracking() {
        val controller = mediaController ?: run {
            stopRadioListeningTracking()
            return
        }
        val item = controller.currentMediaItem
        val mediaId = item?.mediaId.orEmpty()
        val stationId = if (RadioMediaId.isRadio(mediaId)) {
            mediaId.removePrefix("radio:").toLongOrNull()
        } else null
        if (!controller.isPlaying || stationId == null || !::radioDatabase.isInitialized) {
            stopRadioListeningTracking()
            return
        }

        val database = radioDatabase
        val profileId = activeProfileId
        val trackingKey = "$profileId:$stationId"
        if (radioListeningKey == trackingKey && radioListeningJob?.isActive == true) return

        stopRadioListeningTracking()
        radioListeningKey = trackingKey
        lateinit var trackingJob: Job
        trackingJob = lifecycleScope.launch {
            var sessionId: Long? = null
            try {
                sessionId = withContext(Dispatchers.IO) {
                    database.startListeningSession(stationId)
                }
                if (database === radioDatabase && profileId == activeProfileId) {
                    refreshRadioStatistics()
                }
                var lastStatisticsRefreshAt = System.currentTimeMillis()
                while (isActive) {
                    // Playback callbacks handle normal state changes; this slow fallback
                    // check avoids waking the activity every second during radio playback.
                    delay(RadioSessionTrackingPolicy.FALLBACK_CHECK_INTERVAL_MS)
                    val currentItem = mediaController?.currentMediaItem
                    if (
                        activeProfileId != profileId ||
                        radioDatabase !== database ||
                        mediaController?.isPlaying != true ||
                        currentItem?.mediaId != mediaId
                    ) break

                    val now = System.currentTimeMillis()
                    if (now - lastStatisticsRefreshAt >= RadioSessionTrackingPolicy.STATS_REFRESH_INTERVAL_MS) {
                        if (database === radioDatabase && profileId == activeProfileId) {
                            refreshRadioStatistics()
                        }
                        lastStatisticsRefreshAt = now
                    }
                }
            } finally {
                sessionId?.let { id ->
                    withContext(NonCancellable + Dispatchers.IO) {
                        database.finishListeningSession(id)
                    }
                    if (database === radioDatabase && profileId == activeProfileId) {
                        refreshRadioStatistics()
                    }
                }
                if (radioListeningJob === coroutineContext[Job]) {
                    radioListeningJob = null
                    radioListeningKey = null
                }
            }
        }
        radioListeningJob = trackingJob
    }

    private fun recordCurrentRadioAirplay(metadata: MediaMetadata) {
        val controller = mediaController ?: return
        val item = controller.currentMediaItem ?: return
        val mediaId = item.mediaId
        if (!RadioMediaId.isRadio(mediaId) || !::radioDatabase.isInitialized) return
        val stationId = mediaId.removePrefix("radio:").toLongOrNull() ?: return
        val title = metadata.title?.toString()
        val artist = metadata.artist?.toString()
        val stationName = radioStations.firstOrNull { it.id == stationId }?.name
        val displayTitle = de.entenmedia.entenmusic.data.RadioNowPlaying.format(title, artist, stationName)
            ?: return
        selectedTitle = displayTitle
        val cleanTitle = title?.trim().orEmpty()
        val cleanArtist = artist?.trim()?.takeIf(String::isNotEmpty)

        val airplayKey = "$stationId|${cleanTitle.lowercase()}|${cleanArtist.orEmpty().lowercase()}"
        if (airplayKey == lastRecordedRadioAirplayKey) return
        lastRecordedRadioAirplayKey = airplayKey
        val database = radioDatabase
        val profileId = activeProfileId
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                database.recordAirplay(stationId, cleanTitle, cleanArtist)
            }
            if (database !== radioDatabase || profileId != activeProfileId) return@launch
            val nowElapsed = android.os.SystemClock.elapsedRealtime()
            if (nowElapsed - lastAirplayStatisticsRefreshAt >= RadioSessionTrackingPolicy.STATS_REFRESH_INTERVAL_MS) {
                refreshRadioStatistics()
                lastAirplayStatisticsRefreshAt = nowElapsed
            }
        }
    }

    private fun setRadioSleepTimer(minutes: Int?) {
        radioSleepTimerJob?.cancel()
        radioSleepTimerJob = null
        radioSleepTimerEndElapsedMs = null
        radioSleepTimerRemainingMs = null
        if (minutes == null) return

        val durationMs = minutes.coerceIn(1, 180) * 60_000L
        val endAt = android.os.SystemClock.elapsedRealtime() + durationMs
        radioSleepTimerEndElapsedMs = endAt
        radioSleepTimerRemainingMs = durationMs
        radioSleepTimerJob = lifecycleScope.launch {
            while (true) {
                val remaining = RadioSleepTimerPolicy.remainingMillis(endAt, android.os.SystemClock.elapsedRealtime())
                radioSleepTimerRemainingMs = remaining
                if (remaining == 0L) break
                delay(minOf(RadioSleepTimerPolicy.UI_UPDATE_INTERVAL_MS, remaining))
            }
            val current = mediaController?.currentMediaItem
            if (RadioSleepTimerPolicy.shouldStopRadio(current?.let { RadioMediaId.isRadio(it.mediaId) } == true, 0L)) {
                mediaController?.pause()
                selectedTitle = "Radio-Einschlaftimer beendet"
            }
            radioSleepTimerJob = null
            radioSleepTimerEndElapsedMs = null
            radioSleepTimerRemainingMs = null
        }
    }

    private fun playRadioStation(station: de.entenmedia.entenmusic.data.RadioStation) {
        val controller = mediaController ?: return
        DiagnosticLog.record("RADIO_STATION_PLAY_REQUESTED")
        radioRetryJob?.cancel()
        radioRetryJob = null
        radioStablePlaybackJob?.cancel()
        radioStablePlaybackJob = null
        radioRetryAttempt = 0
        val item = MediaItem.Builder()
            .setMediaId(RadioMediaId.forStation(station.id))
            .setUri(Uri.parse(station.streamUrl))
            .setMediaMetadata(MediaMetadata.Builder().setTitle(station.name).build())
            .build()
        controller.setMediaItem(item)
        controller.prepare()
        controller.play()
        selectedTitle = station.name
    }

    private fun scheduleRadioStreamRetry() {
        val controller = mediaController ?: return
        val item = controller.currentMediaItem ?: return
        val mediaId = item.mediaId
        if (!RadioMediaId.isRadio(mediaId) || !controller.playWhenReady) return

        radioRetryJob?.cancel()
        val nextAttempt = radioRetryAttempt + 1
        val waitMillis = RadioPlaybackRetryPolicy.delayMillis(nextAttempt)
        if (waitMillis == null) {
            selectedTitle = "Sender nicht erreichbar – bitte später erneut versuchen"
            return
        }

        radioRetryAttempt = nextAttempt
        selectedTitle = "Verbindung unterbrochen – neuer Versuch ${nextAttempt}/${RadioPlaybackRetryPolicy.MAX_ATTEMPTS}"
        radioRetryJob = lifecycleScope.launch {
            delay(waitMillis)
            val currentController = mediaController
            if (
                currentController != null &&
                currentController.currentMediaItem?.mediaId == mediaId &&
                currentController.playWhenReady
            ) {
                currentController.prepare()
                currentController.play()
            }
        }
    }

    private fun refreshLibrary() {
        if (!::trackDatabase.isInitialized) return
        val generation = ++libraryLoadGeneration
        val database = trackDatabase
        lifecycleScope.launch {
            val tracks = withContext(Dispatchers.IO) { database.getTracks() }
            if (generation == libraryLoadGeneration) libraryTracks = tracks
        }
    }

    private fun refreshListeningStats() {
        if (!::trackDatabase.isInitialized) return
        val database = trackDatabase
        lifecycleScope.launch {
            val now = System.currentTimeMillis()
            val stats = withContext(Dispatchers.IO) {
                val rankings = database.getListeningSummaries(
                    weekSince = now - 7L * 24 * 60 * 60 * 1000,
                    monthSince = now - 30L * 24 * 60 * 60 * 1000,
                    yearSince = now - 365L * 24 * 60 * 60 * 1000
                )
                rankings to database.getTotalListeningDurationSince(0L)
            }
            if (database === trackDatabase) {
                weeklyTopTracks = stats.first.first
                monthlyTopTracks = stats.first.second
                yearlyTopTracks = stats.first.third
                totalListeningDurationMs = stats.second
            }
        }
    }

    private fun refreshGenreStats() {
        if (!::trackDatabase.isInitialized) return
        val database = trackDatabase
        val period = genrePeriod
        val genre = selectedGenre
        val now = java.util.Calendar.getInstance()
        val since = when (period) {
            GenrePeriod.WEEK -> (now.clone() as java.util.Calendar).apply {
                set(java.util.Calendar.DAY_OF_WEEK, firstDayOfWeek)
                set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
            GenrePeriod.MONTH -> (now.clone() as java.util.Calendar).apply {
                set(java.util.Calendar.DAY_OF_MONTH, 1)
                set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
            GenrePeriod.YEAR -> (now.clone() as java.util.Calendar).apply {
                set(java.util.Calendar.DAY_OF_YEAR, 1)
                set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
            GenrePeriod.ALL -> 0L
        }
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                Triple(
                    database.getGenreListeningSummaries(since),
                    if (genre.isNullOrBlank()) emptyList() else database.getTopTracksForGenre(genre, since, 10),
                    database.getTopArtistsSince(since) to database.getTopAlbumsSince(since)
                )
            }
            if (database === trackDatabase && genrePeriod == period && selectedGenre == genre) {
                genreSummaries = result.first
                genreTopTracks = result.second
                topArtists = result.third.first
                topAlbums = result.third.second
            }
        }
    }

    private fun selectGenrePeriod(period: GenrePeriod) {
        genrePeriod = period
        refreshGenreStats()
    }

    private fun selectGenre(genre: String) {
        selectedGenre = genre.takeIf { it.isNotBlank() }
        refreshGenreStats()
    }

    private fun refreshPlaylists() {
        if (!::trackDatabase.isInitialized) return
        val database = trackDatabase
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { database.getPlaylists() }
            if (database === trackDatabase) playlists = result
        }
    }

    private fun createPlaylist(name: String) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        val database = trackDatabase
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { database.createPlaylist(cleanName) }
            if (database === trackDatabase) refreshPlaylists()
        }
    }

    private fun addTrackToPlaylist(playlistId: Long, track: LibraryTrack) {
        val database = trackDatabase
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { database.addTrackToPlaylist(playlistId, track.id) }
            if (database === trackDatabase) refreshPlaylists()
        }
    }

    private fun deleteTrack(trackId: Long) {
        val database = trackDatabase
        lifecycleScope.launch {
            val tracks = withContext(Dispatchers.IO) {
                database.deleteTrack(trackId)
                database.getTracks()
            }
            if (database === trackDatabase) {
                libraryTracks = tracks
                refreshPlaylists()
                refreshListeningStats()
            }
        }
    }

    private fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) {
        val database = trackDatabase
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { database.removeTrackFromPlaylist(playlistId, trackId) }
            if (database === trackDatabase) refreshPlaylists()
        }
    }

    private fun rejectPlaylistSuggestion(playlistId: Long, trackId: Long) {
        val database = trackDatabase
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { database.rejectPlaylistSuggestion(playlistId, trackId) }
            if (database === trackDatabase) refreshPlaylists()
        }
    }

    private fun renamePlaylist(playlistId: Long, name: String) {
        val cleanName = name.trim().take(60)
        if (cleanName.isEmpty()) return
        val database = trackDatabase
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { database.renamePlaylist(playlistId, cleanName) }
            if (database === trackDatabase) refreshPlaylists()
        }
    }

    private fun deletePlaylist(playlistId: Long) {
        val database = trackDatabase
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { database.deletePlaylist(playlistId) }
            if (database === trackDatabase) refreshPlaylists()
        }
    }

    private fun choosePlaylistCover(playlistId: Long) {
        pendingCoverPlaylistId = playlistId
        openPlaylistCoverPicker.launch(arrayOf("image/*"))
    }

    private fun savePlaylistCover(playlistId: Long, uri: Uri) {
        try {
            contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            // Some document providers only grant temporary access.
        }
        val database = trackDatabase
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                database.updatePlaylistCover(playlistId, uri.toString())
            }
            if (database === trackDatabase) refreshPlaylists()
        }
    }

    private fun refreshActiveProfile() {
        profiles = profileStore.getProfiles()
        val active = profileStore.getActiveProfile()
        val profileChanged = databaseProfileId != null && databaseProfileId != active.id
        if (profileChanged) {
            val previousTrackDatabase = if (::trackDatabase.isInitialized) trackDatabase else null
            val previousRadioDatabase = if (::radioDatabase.isInitialized) radioDatabase else null
            val previousRadioJob = radioListeningJob
            val previousListeningJob = listeningDurationJob
            listeningDurationJob?.cancel()
            listeningDurationJob = null
            stopRadioListeningTracking()
            if (previousTrackDatabase != null || previousRadioDatabase != null) {
                lifecycleScope.launch(Dispatchers.IO) {
                    // Finish pending writes before releasing the previous profile's databases.
                    previousRadioJob?.join()
                    previousListeningJob?.join()
                    previousRadioDatabase?.close()
                    previousTrackDatabase?.close()
                }
            }
            // A five-second playback threshold must belong entirely to one profile.
            pendingPlaybackRecordJob?.cancel()
            pendingPlaybackRecordJob = null
            pendingPlaybackMediaId = null
            lastRecordedPlaybackMediaId = null
        }
        activeProfileId = active.id
        profileName = active.name
        maxAgeRating = active.maxAgeRating
        recordListeningHistory = active.recordListeningHistory
        if (!::trackDatabase.isInitialized || activeProfileId != databaseProfileId) {
            databaseProfileId = active.id
            annualRecaps = emptyList()
            recentlyHeardRadioStations = emptyList()
            trackDatabase = TrackDatabase(this, active.id, profiles.firstOrNull()?.id == active.id)
            radioDatabase = RadioDatabase(this, active.id)
            refreshRadioStations()
            refreshRadioStatistics()
            refreshLibrary()
            refreshPlaylists()
            refreshListeningStats()
            refreshGenreStats()
            val recapMusicDatabase = trackDatabase
            val recapRadioDatabase = RadioDatabase(this, active.id)
            lifecycleScope.launch {
                withContext(Dispatchers.IO) {
                    try {
                        AnnualRecapGenerator.generatePreviousYearIfMissing(
                            recapMusicDatabase,
                            recapRadioDatabase
                        )
                        val savedRecaps = recapMusicDatabase.getAnnualRecaps()
                        withContext(Dispatchers.Main) {
                            if (recapMusicDatabase === trackDatabase) annualRecaps = savedRecaps
                        }
                    } finally {
                        recapRadioDatabase.close()
                    }
                }
            }
        }
        if (profileChanged && mediaController?.isPlaying == true) {
            lastPlaybackRestoreRequestId = null
            restorePlaybackPosition(mediaController?.currentMediaItem)
            scheduleCurrentTrackPlaybackRecord()
            scheduleListeningDurationTracking()
            updateRadioListeningTracking()
        }
    }

    private fun selectProfile(profileId: String) {
        if (profileId == activeProfileId) return
        youtubeBrowseJob?.cancel()
        youtubeBrowseRequestId++
        youtubeBrowseJob = null
        youtubeLoading = false
        pendingYouTubeAuthorizationProfileId = null
        youtubeAccessToken = null
        youtubeGoogleAccount = null
        youtubeConnectionStatus = "Nicht verbunden – bitte für dieses Profil erneut anmelden."
        youtubeVideos = emptyList()
        youtubePlaylists = emptyList()
        youtubePlaylistEntries = emptyList()
        youtubeVideoNextPageToken = null
        youtubePlaylistNextPageToken = null
        youtubePlaylistEntryNextPageToken = null
        youtubeSelectedPlaylist = null
        youtubeBrowseStatus = "Verbinde dein YouTube-Konto, um Suche und eigene Playlists zu verwenden."
        val previousDatabase = if (::trackDatabase.isInitialized) trackDatabase else null
        val previousProfileId = activeProfileId
        val currentItem = mediaController?.currentMediaItem
        val currentPosition = mediaController?.currentPosition ?: 0L
        lifecycleScope.launch {
            if (previousDatabase != null && currentItem != null) {
                persistPlaybackPositionToDatabase(previousDatabase, currentItem, currentPosition)
            }
            if (previousProfileId == activeProfileId && profileStore.setActiveProfile(profileId)) {
                refreshActiveProfile()
            }
        }
    }

    private fun createProfile(name: String) {
        val cleanName = name.trim().take(40)
        if (cleanName.isEmpty()) return
        profileStore.createProfile(cleanName)
        refreshActiveProfile()
    }

    private fun saveProfileName(name: String) {
        val cleanName = name.trim().take(40).ifBlank { "Mein Profil" }
        profileStore.updateActiveProfile(name = cleanName)
        refreshActiveProfile()
    }

    private fun saveAgeRating(rating: Int) {
        if (rating !in listOf(0, 6, 12, 16, 18)) return
        profileStore.updateActiveProfile(maxAgeRating = rating)
        refreshActiveProfile()
    }

    private fun saveListeningHistory(enabled: Boolean) {
        profileStore.updateActiveProfile(recordListeningHistory = enabled)
        refreshActiveProfile()
        if (enabled) {
            scheduleCurrentTrackPlaybackRecord()
        } else {
            pendingPlaybackRecordJob?.cancel()
            pendingPlaybackRecordJob = null
            pendingPlaybackMediaId = null
            // Resume-position tracking continues even when listening-history recording is off.
        }
    }

    private fun clearListeningHistory() {
        val database = trackDatabase
        // Clearing history starts a fresh listening period, even if the same track
        // continues playing after the operation has completed.
        pendingPlaybackRecordJob?.cancel()
        pendingPlaybackRecordJob = null
        pendingPlaybackMediaId = null
        lastRecordedPlaybackMediaId = null
        lifecycleScope.launch {
            val tracks = withContext(Dispatchers.IO) {
                database.clearListeningHistory()
                database.getTracks()
            }
            if (database === trackDatabase) {
                libraryTracks = tracks
                weeklyTopTracks = emptyList()
                monthlyTopTracks = emptyList()
                yearlyTopTracks = emptyList()
                genreSummaries = emptyList()
                genreTopTracks = emptyList()
                topArtists = emptyList()
                topAlbums = emptyList()
                selectedGenre = null
                if (recordListeningHistory && mediaController?.isPlaying == true) {
                    scheduleCurrentTrackPlaybackRecord()
                }
            }
        }
    }

    private fun playSelectedAudios(uris: List<Uri>) {
        if (uris.isEmpty()) return
        uris.forEach { uri ->
            try {
                contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
                // Some document providers grant temporary access only.
            }
        }

        val database = trackDatabase
        lifecycleScope.launch {
            val (queuedItems, tracks) = withContext(Dispatchers.IO) {
                val imports = uris.map { uri ->
                    val fallbackTitle = queryDisplayName(uri)
                    val metadata = readAudioMetadata(uri)
                    TrackImport(
                        uri = uri.toString(),
                        title = metadata.title?.takeIf { it.isNotBlank() } ?: fallbackTitle,
                        mimeType = contentResolver.getType(uri),
                        artist = metadata.artist,
                        album = metadata.album,
                        genre = metadata.genre,
                        durationMs = metadata.durationMs
                    )
                }
                database.addTracks(imports)
                val items = imports.mapIndexed { index, track -> uris[index] to track.title }
                items to database.getTracks()
            }
            if (database !== trackDatabase) return@launch
            libraryTracks = tracks
            selectedTitle = queuedItems.firstOrNull()?.second ?: selectedTitle

            val controller = mediaController
            if (controller == null) {
                pendingAudioItems = queuedItems
            } else {
                startPlaybackQueue(queuedItems, controller)
            }
        }
    }

    private fun startPlaybackQueue(items: List<Pair<Uri, String>>, controller: MediaController) {
        if (items.isEmpty()) return
        val mediaItems = items.map { (uri, title) ->
            MediaItem.Builder()
                .setUri(uri)
                .setMediaMetadata(MediaMetadata.Builder().setTitle(title).build())
                .build()
        }
        controller.setMediaItems(mediaItems, 0, 0L)
        controller.prepare()
        controller.play()
    }

    private fun recordTrackPlayback(uri: String) {
        if (!recordListeningHistory || !::trackDatabase.isInitialized) return
        val database = trackDatabase
        lifecycleScope.launch {
            val tracks = withContext(Dispatchers.IO) {
                database.markPlayed(uri)
                database.getTracks()
            }
            if (database === trackDatabase) {
                libraryTracks = tracks
                refreshListeningStats()
            }
        }
    }

    private fun playPlaylist(playlistId: Long) {
        val database = trackDatabase
        val controller = mediaController ?: return
        lifecycleScope.launch {
            val tracks = withContext(Dispatchers.IO) { database.getTracksForPlaylist(playlistId) }
            if (database !== trackDatabase || tracks.isEmpty()) return@launch
            val mediaItems = tracks.map { track ->
                MediaItem.Builder()
                    .setUri(Uri.parse(track.uri))
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(track.title).build())
                    .build()
            }
            controller.setMediaItems(mediaItems, 0, 0L)
            controller.prepare()
            controller.play()
        }
    }

    private data class AudioMetadata(
        val title: String?,
        val artist: String?,
        val album: String?,
        val genre: String?,
        val durationMs: Long?
    )

    private fun readAudioMetadata(uri: Uri): AudioMetadata {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(this, uri)
            AudioMetadata(
                title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE),
                artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST),
                album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM),
                genre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE),
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()?.takeIf { it > 0L }
            )
        } catch (_: RuntimeException) {
            AudioMetadata(null, null, null, null, null)
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun queryDisplayName(uri: Uri): String {
        val projection = arrayOf(android.provider.OpenableColumns.DISPLAY_NAME)
        contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (index >= 0) return cursor.getString(index)
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')
            ?.takeIf { it.isNotBlank() } ?: "Ausgewählte Audiodatei"
    }

    override fun onStop() {
        persistCurrentPlaybackPosition()
        super.onStop()
    }

    override fun onDestroy() {
        DiagnosticLog.record("MAIN_ACTIVITY_DESTROY")
        radioRetryJob?.cancel()
        radioRetryJob = null
        radioStablePlaybackJob?.cancel()
        radioStablePlaybackJob = null
        radioSleepTimerJob?.cancel()
        radioSleepTimerJob = null
        val radioDatabaseToClose = if (::radioDatabase.isInitialized) radioDatabase else null
        val trackDatabaseToClose = if (::trackDatabase.isInitialized) trackDatabase else null
        val activeRadioJob = radioListeningJob
        val activeListeningJob = listeningDurationJob
        listeningDurationJob?.cancel()
        listeningDurationJob = null
        stopRadioListeningTracking()
        if (radioDatabaseToClose != null) {
            if (activeRadioJob != null) activeRadioJob.invokeOnCompletion { radioDatabaseToClose.close() }
            else radioDatabaseToClose.close()
        }
        if (trackDatabaseToClose != null) {
            if (activeListeningJob != null) activeListeningJob.invokeOnCompletion { trackDatabaseToClose.close() }
            else trackDatabaseToClose.close()
        }
        mediaController?.removeListener(playerListener)
        controllerFuture?.let(MediaController::releaseFuture)
        mediaController = null
        controllerFuture = null
        super.onDestroy()
    }
}

@Composable
private fun EntenMusicApp(
    selectedTab: AppTab,
    onTabSelected: (AppTab) -> Unit,
    selectedTitle: String,
    isPlaying: Boolean,
    shuffleEnabled: Boolean,
    repeatSelection: RepeatSelection,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    libraryTracks: List<LibraryTrack>,
    radioStations: List<de.entenmedia.entenmusic.data.RadioStation>,
    radioStationLists: List<RadioStationList>,
    recentlyHeardRadioStations: List<RadioRecentStation>,
    blockM3uRefreshOnMobileData: Boolean,
    onBlockM3uRefreshOnMobileDataChanged: (Boolean) -> Unit,
    radioPlaylistStatus: String,
    radioPlaylistSources: List<RadioPlaylistSource>,
    radioPlaylistBusy: Boolean,
    onImportM3uPlaylist: (String, String) -> Unit,
    onRefreshM3uPlaylists: () -> Unit,
    onExportRadioStations: (Boolean) -> Unit,
    onImportRadioM3uBackup: () -> Unit,
    onExportRadioStationListsBackup: () -> Unit,
    onExportRadioStationListBackup: (Long, String) -> Unit,
    onImportRadioStationListsBackup: () -> Unit,
    radioStationListsBackupPreview: RadioStationBackupRestorePlan?,
    onConfirmRadioStationListsBackupRestore: (String?) -> Unit,
    onCancelRadioStationListsBackupRestore: () -> Unit,
    onRefreshM3uPlaylistSource: (RadioPlaylistSource) -> Unit,
    onRenameM3uPlaylistSource: (Long, String) -> Unit,
    onDeleteM3uPlaylistSource: (Long) -> Unit,
    onRefreshRadio: () -> Unit,
    onAddRadioStation: (String, String, String?) -> Unit,
    onEditRadioStation: (Long, String, String, String?) -> Unit,
    onToggleRadioFavorite: (Long, Boolean) -> Unit,
    onDeleteRadioStation: (Long) -> Unit,
    onCreateRadioStationList: (String) -> Unit,
    onRenameRadioStationList: (Long, String) -> Unit,
    onDeleteRadioStationList: (Long) -> Unit,
    onSetRadioStationListMembership: (Long, Long, Boolean) -> Unit,
    onPlayRadioStation: (de.entenmedia.entenmusic.data.RadioStation) -> Unit,
    radioSleepTimerRemainingMs: Long?,
    onSetRadioSleepTimer: (Int?) -> Unit,
    radioPeriod: GenrePeriod,
    radioStationRankings: List<RadioStationRanking>,
    radioSongRankings: List<RadioSongRanking>,
    onRadioPeriodSelected: (GenrePeriod) -> Unit,
    onOpenRadio: () -> Unit,
    weeklyTopTracks: List<ListeningSummary>,
    monthlyTopTracks: List<ListeningSummary>,
    yearlyTopTracks: List<ListeningSummary>,
    totalListeningDurationMs: Long,
    annualRecaps: List<AnnualRecap>,
    genrePeriod: GenrePeriod,
    genreSummaries: List<GenreListeningSummary>,
    selectedGenre: String?,
    genreTopTracks: List<ListeningSummary>,
    topArtists: List<MetadataListeningSummary>,
    topAlbums: List<MetadataListeningSummary>,
    onGenrePeriodSelected: (GenrePeriod) -> Unit,
    onGenreSelected: (String) -> Unit,
    playlists: List<PlaylistSummary>,
    onCreatePlaylist: (String) -> Unit,
    onAddTrackToPlaylist: (Long, LibraryTrack) -> Unit,
    onRemoveTrackFromPlaylist: (Long, Long) -> Unit,
    onRejectPlaylistSuggestion: (Long, Long) -> Unit,
    onChoosePlaylistCover: (Long) -> Unit,
    onRenamePlaylist: (Long, String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onPlayPlaylist: (Long) -> Unit,
    profiles: List<LocalProfile>,
    activeProfileId: String,
    profileName: String,
    maxAgeRating: Int,
    recordListeningHistory: Boolean,
    onListeningHistoryChanged: (Boolean) -> Unit,
    onClearListeningHistory: () -> Unit,
    youtubeConnectionStatus: String,
    youtubeBrowseStatus: String,
    youtubeVideos: List<YouTubeVideo>,
    youtubePlaylists: List<YouTubePlaylist>,
    youtubePlaylistEntries: List<YouTubePlaylistEntry>,
    youtubeLoading: Boolean,
    youtubeHasMoreVideos: Boolean,
    youtubeHasMorePlaylists: Boolean,
    youtubeHasMorePlaylistEntries: Boolean,
    onSearchYouTube: (String) -> Unit,
    onLoadMoreYouTubeSearchResults: () -> Unit,
    onLoadYouTubePlaylists: () -> Unit,
    onLoadMoreYouTubePlaylists: () -> Unit,
    onSelectYouTubePlaylist: (YouTubePlaylist) -> Unit,
    onLoadMoreYouTubePlaylistEntries: () -> Unit,
    onPlayYouTubeVideo: (String) -> Unit,
    onOpenYouTubeWatchLater: () -> Unit,
    onConnectYouTube: () -> Unit,
    onDisconnectYouTube: () -> Unit,
    onSelectProfile: (String) -> Unit,
    onCreateProfile: (String) -> Unit,
    onSaveProfileName: (String) -> Unit,
    onAgeRatingSelected: (Int) -> Unit,
    onChooseAudio: () -> Unit,
    onPlayTrack: (LibraryTrack) -> Unit,
    onDeleteTrack: (Long) -> Unit,
    onPlayPause: () -> Unit,
    diagnosticsExportStatus: String,
    diagnosticsAvailable: Boolean,
    onExportDiagnostics: () -> Unit
) {
    MaterialTheme(colorScheme = darkColorScheme()) {
        Scaffold(
            bottomBar = {
                NavigationBar {
                    AppTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = selectedTab == tab,
                            onClick = { onTabSelected(tab) },
                            icon = { Text(tab.label.take(1)) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        ) { innerPadding ->
            Surface(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                color = MaterialTheme.colorScheme.background
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Text(
                        "EntenMusic",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text("Deine Musik. Deine Welt.", style = MaterialTheme.typography.titleMedium)

                    when (selectedTab) {
                        AppTab.HOME -> HomeContent(
                            selectedTitle = selectedTitle,
                            isPlaying = isPlaying,
                            shuffleEnabled = shuffleEnabled,
                            repeatSelection = repeatSelection,
                            onPrevious = onPrevious,
                            onNext = onNext,
                            onToggleShuffle = onToggleShuffle,
                            onCycleRepeat = onCycleRepeat,
                            weeklyTopTracks = weeklyTopTracks,
                            monthlyTopTracks = monthlyTopTracks,
                            yearlyTopTracks = yearlyTopTracks,
                            onChooseAudio = onChooseAudio,
                            onPlayPause = onPlayPause,
                            onPlayTrack = { uri -> libraryTracks.firstOrNull { it.uri == uri }?.let(onPlayTrack) }
                        )
                        AppTab.LIBRARY -> LibraryContent(
                            tracks = libraryTracks,
                            onChooseAudio = onChooseAudio,
                            onPlayTrack = onPlayTrack,
                            onDeleteTrack = onDeleteTrack
                        )
                        AppTab.PLAYLISTS -> PlaylistsContent(
                            playlists = playlists,
                            tracks = libraryTracks,
                            onCreatePlaylist = onCreatePlaylist,
                            onAddTrack = onAddTrackToPlaylist,
                            onRemoveTrack = onRemoveTrackFromPlaylist,
                            onRejectSuggestion = onRejectPlaylistSuggestion,
                            onChooseCover = onChoosePlaylistCover,
                            onRenamePlaylist = onRenamePlaylist,
                            onDeletePlaylist = onDeletePlaylist,
                            onPlayPlaylist = onPlayPlaylist
                        )
                        AppTab.RADIO -> RadioContent(
                            stations = radioStations,
                            stationLists = radioStationLists,
                            recentlyHeardRadioStations = recentlyHeardRadioStations,
                            blockM3uRefreshOnMobileData = blockM3uRefreshOnMobileData,
                            radioPlaylistStatus = radioPlaylistStatus,
                            radioPlaylistSources = radioPlaylistSources,
                            radioPlaylistBusy = radioPlaylistBusy,
                            onImportM3uPlaylist = onImportM3uPlaylist,
                            onRefreshM3uPlaylists = onRefreshM3uPlaylists,
                            onExportRadioStations = onExportRadioStations,
                            onImportRadioM3uBackup = onImportRadioM3uBackup,
                            onExportRadioStationListsBackup = onExportRadioStationListsBackup,
                            onExportRadioStationListBackup = onExportRadioStationListBackup,
                            onImportRadioStationListsBackup = onImportRadioStationListsBackup,
                            radioStationListsBackupPreview = radioStationListsBackupPreview,
                            onConfirmRadioStationListsBackupRestore = onConfirmRadioStationListsBackupRestore,
                            onCancelRadioStationListsBackupRestore = onCancelRadioStationListsBackupRestore,
                            onRefreshM3uPlaylistSource = onRefreshM3uPlaylistSource,
                            onRenameM3uPlaylistSource = onRenameM3uPlaylistSource,
                            onDeleteM3uPlaylistSource = onDeleteM3uPlaylistSource,
                            onBlockM3uRefreshOnMobileDataChanged = onBlockM3uRefreshOnMobileDataChanged,
                            onRefresh = onRefreshRadio,
                            onAddStation = onAddRadioStation,
                            onEditStation = onEditRadioStation,
                            onToggleFavorite = onToggleRadioFavorite,
                            onDeleteStation = onDeleteRadioStation,
                            onCreateStationList = onCreateRadioStationList,
                            onRenameStationList = onRenameRadioStationList,
                            onDeleteStationList = onDeleteRadioStationList,
                            onSetStationListMembership = onSetRadioStationListMembership,
                            onPlayStation = onPlayRadioStation,
                            radioSleepTimerRemainingMs = radioSleepTimerRemainingMs,
                            onSetRadioSleepTimer = onSetRadioSleepTimer,
                            period = radioPeriod,
                            stationRankings = radioStationRankings,
                            songRankings = radioSongRankings,
                            onPeriodSelected = onRadioPeriodSelected,
                            isPlaying = isPlaying,
                            selectedTitle = selectedTitle
                        )
                        AppTab.YOUTUBE -> YouTubeContent(
                            connectionStatus = youtubeConnectionStatus,
                            browseStatus = youtubeBrowseStatus,
                            videos = youtubeVideos,
                            playlists = youtubePlaylists,
                            playlistEntries = youtubePlaylistEntries,
                            loading = youtubeLoading,
                            hasMoreVideos = youtubeHasMoreVideos,
                            hasMorePlaylists = youtubeHasMorePlaylists,
                            hasMorePlaylistEntries = youtubeHasMorePlaylistEntries,
                            onConnect = onConnectYouTube,
                            onSearch = onSearchYouTube,
                            onLoadMoreSearchResults = onLoadMoreYouTubeSearchResults,
                            onLoadPlaylists = onLoadYouTubePlaylists,
                            onLoadMorePlaylists = onLoadMoreYouTubePlaylists,
                            onSelectPlaylist = onSelectYouTubePlaylist,
                            onLoadMorePlaylistEntries = onLoadMoreYouTubePlaylistEntries,
                            onPlayVideo = onPlayYouTubeVideo,
                            onOpenWatchLater = onOpenYouTubeWatchLater
                        )
                        AppTab.PROFILE -> ProfileContent(
                            profiles = profiles,
                            activeProfileId = activeProfileId,
                            profileName = profileName,
                            maxAgeRating = maxAgeRating,
                            recordListeningHistory = recordListeningHistory,
                            onListeningHistoryChanged = onListeningHistoryChanged,
                            onClearListeningHistory = onClearListeningHistory,
                            youtubeConnectionStatus = youtubeConnectionStatus,
                            onConnectYouTube = onConnectYouTube,
                            onDisconnectYouTube = onDisconnectYouTube,
                            onSelectProfile = onSelectProfile,
                            onCreateProfile = onCreateProfile,
                            onSaveProfileName = onSaveProfileName,
                            onAgeRatingSelected = onAgeRatingSelected,
                            totalListeningDurationMs = totalListeningDurationMs,
                            radioPeriod = radioPeriod,
                            radioStationRankings = radioStationRankings,
                            onOpenRadio = onOpenRadio,
                            annualRecaps = annualRecaps,
                            genrePeriod = genrePeriod,
                            genreSummaries = genreSummaries,
                            selectedGenre = selectedGenre,
                            genreTopTracks = genreTopTracks,
                            topArtists = topArtists,
                            topAlbums = topAlbums,
                            onGenrePeriodSelected = onGenrePeriodSelected,
                            onGenreSelected = onGenreSelected,
                            diagnosticsExportStatus = diagnosticsExportStatus,
                            diagnosticsAvailable = diagnosticsAvailable,
                            onExportDiagnostics = onExportDiagnostics
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun YouTubeContent(
    connectionStatus: String,
    browseStatus: String,
    videos: List<YouTubeVideo>,
    playlists: List<YouTubePlaylist>,
    playlistEntries: List<YouTubePlaylistEntry>,
    loading: Boolean,
    hasMoreVideos: Boolean,
    hasMorePlaylists: Boolean,
    hasMorePlaylistEntries: Boolean,
    onConnect: () -> Unit,
    onSearch: (String) -> Unit,
    onLoadMoreSearchResults: () -> Unit,
    onLoadPlaylists: () -> Unit,
    onLoadMorePlaylists: () -> Unit,
    onSelectPlaylist: (YouTubePlaylist) -> Unit,
    onLoadMorePlaylistEntries: () -> Unit,
    onPlayVideo: (String) -> Unit,
    onOpenWatchLater: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("YouTube Music & YouTube", style = MaterialTheme.typography.headlineMedium)
        Text("Suche Titel und öffne sie anschließend in der offiziellen YouTube-Music- oder YouTube-App. Deine eigenen Playlists kannst du hier durchsuchen.", style = MaterialTheme.typography.bodyMedium)
        Text(connectionStatus, style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onConnect) { Text("Konto verbinden") }
            OutlinedButton(onClick = onLoadPlaylists, enabled = connectionStatus == "YouTube-Konto verbunden.") { Text("Playlists laden") }
        }
        OutlinedButton(onClick = onOpenWatchLater) { Text("Später ansehen in YouTube öffnen") }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Song, Interpret oder Album suchen") },
            singleLine = true
        )
        Button(onClick = { onSearch(query) }, enabled = query.isNotBlank() && !loading && connectionStatus == "YouTube-Konto verbunden.") {
            Text("Auf YouTube suchen")
        }
        Text(browseStatus, style = MaterialTheme.typography.bodySmall)
        if (loading) Text("Lädt …", style = MaterialTheme.typography.bodySmall)
        if (videos.isNotEmpty()) {
            Text("Suchergebnisse", style = MaterialTheme.typography.titleLarge)
            videos.forEach { video ->
                Card {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(video.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                            Text(video.channelTitle, style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { onPlayVideo(video.videoId) }) { Text("Öffnen") }
                    }
                }
            }
            if (hasMoreVideos) {
                OutlinedButton(onClick = onLoadMoreSearchResults, enabled = !loading, modifier = Modifier.fillMaxWidth()) {
                    Text("Weitere Suchtreffer laden")
                }
            }
        }
        if (playlists.isNotEmpty()) {
            Divider()
            Text("Deine Playlists", style = MaterialTheme.typography.titleLarge)
            playlists.forEach { playlist ->
                Card {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(playlist.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                            Text(playlist.itemCount.toString() + " Titel · " + playlist.channelTitle, style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { onSelectPlaylist(playlist) }) { Text("Ansehen") }
                    }
                }
            }
            if (hasMorePlaylists) {
                OutlinedButton(onClick = onLoadMorePlaylists, enabled = !loading, modifier = Modifier.fillMaxWidth()) {
                    Text("Weitere Playlists laden")
                }
            }
        }
        if (playlistEntries.isNotEmpty()) {
            Divider()
            Text("Playlist-Titel", style = MaterialTheme.typography.titleLarge)
            playlistEntries.forEach { entry ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(entry.title, style = MaterialTheme.typography.bodyMedium)
                        Text(entry.channelTitle, style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { onPlayVideo(entry.videoId) }) { Text("Öffnen") }
                }
            }
            if (hasMorePlaylistEntries) {
                OutlinedButton(onClick = onLoadMorePlaylistEntries, enabled = !loading, modifier = Modifier.fillMaxWidth()) {
                    Text("Weitere Playlist-Titel laden")
                }
            }
        }
        Text("Hinweis: EntenMusic nutzt die offizielle YouTube-Schnittstelle für Suche und Playlist-Metadaten. Die Wiedergabe erfolgt in der offiziellen App. Die Inhalte von „Später ansehen“ kann die Schnittstelle nicht auslesen; der Button öffnet deshalb die Liste direkt bei YouTube.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ProfileContent(
    profiles: List<LocalProfile>,
    activeProfileId: String,
    profileName: String,
    maxAgeRating: Int,
    recordListeningHistory: Boolean,
    onListeningHistoryChanged: (Boolean) -> Unit,
    onClearListeningHistory: () -> Unit,
    youtubeConnectionStatus: String,
    onConnectYouTube: () -> Unit,
    onDisconnectYouTube: () -> Unit,
    onSelectProfile: (String) -> Unit,
    onCreateProfile: (String) -> Unit,
    onSaveProfileName: (String) -> Unit,
    onAgeRatingSelected: (Int) -> Unit,
    totalListeningDurationMs: Long,
    radioPeriod: GenrePeriod,
    radioStationRankings: List<RadioStationRanking>,
    onOpenRadio: () -> Unit,
    annualRecaps: List<AnnualRecap>,
    genrePeriod: GenrePeriod,
    genreSummaries: List<GenreListeningSummary>,
    selectedGenre: String?,
    genreTopTracks: List<ListeningSummary>,
    topArtists: List<MetadataListeningSummary>,
    topAlbums: List<MetadataListeningSummary>,
    onGenrePeriodSelected: (GenrePeriod) -> Unit,
    onGenreSelected: (String) -> Unit,
    diagnosticsExportStatus: String,
    diagnosticsAvailable: Boolean,
    onExportDiagnostics: () -> Unit
) {
    var editedName by remember(profileName) { mutableStateOf(profileName) }
    var newProfileName by remember { mutableStateOf("") }
    var showClearHistoryConfirmation by remember { mutableStateOf(false) }
    var selectedRecapYear by remember(annualRecaps) { mutableStateOf<Int?>(annualRecaps.firstOrNull()?.year) }
    var selectedRecapGenre by remember(selectedRecapYear) { mutableStateOf<String?>(null) }
    var showRecapStory by remember(selectedRecapYear) { mutableStateOf(false) }
    var recapStoryPage by remember(selectedRecapYear) { mutableStateOf(0) }
    val selectedRecap = annualRecaps.firstOrNull { it.year == selectedRecapYear }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("YouTube und YouTube Music", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Verbinde dein Google-Konto, um später deine eigenen YouTube-Playlists und Suchergebnisse in EntenMusic einzubinden. Es wird nur der offizielle schreibgeschützte YouTube-Zugriff angefragt.",
            style = MaterialTheme.typography.bodyMedium
        )
        Text(youtubeConnectionStatus, style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onConnectYouTube) { Text("YouTube verbinden") }
            OutlinedButton(onClick = onDisconnectYouTube) { Text("Trennen") }
        }
        Divider()
        Text("Benutzerprofile auf diesem Gerät", style = MaterialTheme.typography.headlineMedium)
        Text("Jede Person erhält ein eigenes lokales Profil mit eigenem Altersfilter. Das sind noch keine Online-Konten mit Passwort oder geräteübergreifender Anmeldung.", style = MaterialTheme.typography.bodyMedium)
        if (diagnosticsAvailable) {
            Divider()
            Text("Diagnose für Testversionen", style = MaterialTheme.typography.titleMedium)
            Text("Exportiere technische Fehler- und Absturzmeldungen, damit sie bei der Fehlersuche ausgewertet werden können. Der Export enthält keine Musiktitel, Stream-URLs oder Profilnamen.", style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick = onExportDiagnostics, modifier = Modifier.fillMaxWidth()) { Text("Diagnoseprotokoll exportieren") }
            Text(diagnosticsExportStatus, style = MaterialTheme.typography.bodySmall)
        }
        profiles.forEach { profile ->
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.RadioButton(
                    selected = profile.id == activeProfileId,
                    onClick = { onSelectProfile(profile.id) }
                )
                Column {
                    Text(profile.name, style = MaterialTheme.typography.bodyLarge)
                    Text("FSK ${profile.maxAgeRating}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        OutlinedTextField(
            value = newProfileName,
            onValueChange = { newProfileName = it.take(40) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Neues Profil anlegen") },
            singleLine = true
        )
        Button(
            onClick = { onCreateProfile(newProfileName); newProfileName = "" },
            enabled = newProfileName.trim().isNotEmpty() && profiles.size < 10,
            modifier = Modifier.fillMaxWidth()
        ) { Text("Profil hinzufügen") }
        Text("Profilname", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = editedName,
            onValueChange = { editedName = it.take(40) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Name") },
            singleLine = true
        )
        Button(
            onClick = { onSaveProfileName(editedName) },
            enabled = editedName.trim().isNotEmpty() && editedName.trim() != profileName
        ) { Text("Profilnamen speichern") }

        Text("Altersprofil", style = MaterialTheme.typography.titleMedium)
        Text(
            "Standard ist FSK 18. Ein niedrigeres Profil ist eine appseitige Filtervorgabe und ersetzt keine Altersprüfung des jeweiligen Anbieters.",
            style = MaterialTheme.typography.bodyMedium
        )
        listOf(0, 6, 12, 16, 18).forEach { rating ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                androidx.compose.material3.RadioButton(
                    selected = maxAgeRating == rating,
                    onClick = { onAgeRatingSelected(rating) }
                )
                Text("FSK $rating", style = MaterialTheme.typography.bodyLarge)
            }
        }
        Divider()
        Text("Statistik", style = MaterialTheme.typography.headlineMedium)
        Text("Deine Musik-Auswertung basiert auf tatsächlich registrierten Wiedergaben. Webradio wird separat ausgewertet.", style = MaterialTheme.typography.bodyMedium)
        Text(
            "Gesamte Musik-Hörzeit: ${totalListeningDurationMs / 3_600_000} Std. ${(totalListeningDurationMs % 3_600_000) / 60_000} Min.",
            style = MaterialTheme.typography.titleMedium
        )
        Card {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Deine Radio-Favoriten", style = MaterialTheme.typography.titleMedium)
                Text("${radioPeriod.label} · nach tatsächlicher Hörzeit", style = MaterialTheme.typography.bodySmall)
                val topRadioStations = radioStationRankings.filter { it.listeningTimeMs > 0L }.take(3)
                if (topRadioStations.isEmpty()) {
                    Text("Noch keine Radio-Hörzeiten vorhanden.", style = MaterialTheme.typography.bodySmall)
                } else {
                    topRadioStations.forEachIndexed { index, station ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${index + 1}. ${station.name}", modifier = Modifier.weight(1f))
                            Text(formatRadioDuration(station.listeningTimeMs), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                TextButton(onClick = onOpenRadio) { Text("Alle Radio-Statistiken öffnen") }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GenrePeriod.entries.forEach { period ->
                FilterChip(
                    selected = genrePeriod == period,
                    onClick = { onGenrePeriodSelected(period) },
                    label = { Text(period.label) }
                )
            }
        }
        Text("Top-Künstler", style = MaterialTheme.typography.titleMedium)
        if (topArtists.isEmpty()) Text("Noch keine Künstler-Metadaten für diesen Zeitraum.", style = MaterialTheme.typography.bodySmall)
        topArtists.forEachIndexed { index, item ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${index + 1}. ${item.name}")
                Text("${item.playCount} Wiedergaben", style = MaterialTheme.typography.bodySmall)
            }
        }
        Text("Top-Alben", style = MaterialTheme.typography.titleMedium)
        if (topAlbums.isEmpty()) Text("Noch keine Album-Metadaten für diesen Zeitraum.", style = MaterialTheme.typography.bodySmall)
        topAlbums.forEachIndexed { index, item ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${index + 1}. ${item.name}")
                Text("${item.playCount} Wiedergaben", style = MaterialTheme.typography.bodySmall)
            }
        }
        Text("Gehörte Genres", style = MaterialTheme.typography.titleMedium)
        if (genreSummaries.isEmpty()) {
            Text("Noch keine Genre-Daten für diesen Zeitraum. Prüfe, ob deine Audiodateien Genre-Metadaten enthalten.", style = MaterialTheme.typography.bodySmall)
        } else {
            genreSummaries.forEach { genre ->
                Card(onClick = { onGenreSelected(genre.genre) }) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (selectedGenre == genre.genre) "♫ ${genre.genre}  ✓" else genre.genre)
                        Text("${genre.playCount} Wiedergaben", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        if (selectedGenre != null) {
            Text("Top 10: $selectedGenre", style = MaterialTheme.typography.titleMedium)
            if (genreTopTracks.isEmpty()) Text("Für dieses Genre gibt es in diesem Zeitraum noch keine Wiedergaben.")
            genreTopTracks.forEachIndexed { index, track ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${index + 1}.", fontWeight = FontWeight.Bold)
                    Text(track.title, modifier = Modifier.weight(1f))
                    Text("${track.playCount}×", style = MaterialTheme.typography.bodySmall)
                }
            }
            TextButton(onClick = { onGenreSelected("") }) { Text("Genre-Auswahl schließen") }
        }
        Divider()
        Text("Jahresrecap-Archiv", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Automatisch gespeicherte Rückblicke abgeschlossener Kalenderjahre. Musik und Radio bleiben getrennt.",
            style = MaterialTheme.typography.bodyMedium
        )
        if (annualRecaps.isEmpty()) {
            Text("Noch kein Jahresrecap vorhanden. Der erste Rückblick wird nach Abschluss eines Kalenderjahres erstellt.")
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                annualRecaps.forEach { recap ->
                    FilterChip(
                        selected = selectedRecapYear == recap.year,
                        onClick = { selectedRecapYear = recap.year },
                        label = { Text(recap.year.toString()) }
                    )
                }
            }
            selectedRecap?.let { recap ->
                Card {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Dein Musikjahr ${recap.year}", style = MaterialTheme.typography.titleLarge)
                        Text("Musik-Hörzeit: ${recap.totalMusicListeningMs / 3_600_000} Std. ${(recap.totalMusicListeningMs % 3_600_000) / 60_000} Min.")
                        recap.mostActiveMonth?.let { month ->
                            val monthName = java.text.DateFormatSymbols.getInstance().months.getOrNull(month - 1)
                            Text("Aktivster Monat: ${monthName ?: month}")
                        }
                        val monthlyListening = remember(recap.year, recap.monthlyListeningJson) {
                            runCatching { JSONArray(recap.monthlyListeningJson) }.getOrNull()
                        }
                        if (monthlyListening != null && monthlyListening.length() > 0) {
                            Text("Dein Musikjahr im Monatsvergleich", style = MaterialTheme.typography.titleMedium)
                            val monthNames = java.text.DateFormatSymbols.getInstance().shortMonths
                            (0 until monthlyListening.length()).forEach { index ->
                                val month = monthlyListening.optJSONObject(index) ?: return@forEach
                                val monthNumber = month.optInt("month")
                                val duration = month.optLong("listeningTimeMs").coerceAtLeast(0L)
                                val hours = duration / 3_600_000
                                val minutes = (duration % 3_600_000) / 60_000
                                val label = monthNames.getOrNull(monthNumber - 1)?.takeIf { it.isNotBlank() } ?: monthNumber.toString()
                                Text("$label · ${hours} Std. ${minutes} Min.", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        recap.topTrackTitle?.let { Text("Top-Song: $it") }
                        recap.topArtist?.let { Text("Top-Künstler: $it") }
                        recap.topAlbum?.let { Text("Top-Album: $it") }
                        recap.topGenre?.let { Text("Top-Genre: $it") }
                        val recapGenres = remember(recap.year, recap.genreTopTracksJson) {
                            runCatching { JSONObject(recap.genreTopTracksJson) }.getOrNull()
                        }
                        val recapGenreNames = remember(recap.year, recap.genreTopTracksJson) {
                            recapGenres?.keys()?.asSequence()?.toList().orEmpty().sorted()
                        }
                        if (recapGenreNames.isNotEmpty()) {
                            Text("Genre-Rückblicke", style = MaterialTheme.typography.titleMedium)
                            Text("Wähle ein Genre, um dessen persönliche Top 10 des Jahres zu sehen.", style = MaterialTheme.typography.bodySmall)
                            recapGenreNames.forEach { genreName ->
                                FilterChip(
                                    selected = selectedRecapGenre == genreName,
                                    onClick = { selectedRecapGenre = if (selectedRecapGenre == genreName) null else genreName },
                                    label = { Text(genreName) }
                                )
                            }
                            selectedRecapGenre?.let { genreName ->
                                val genreTracks = recapGenres?.optJSONArray(genreName)
                                Text("Jahres-Top-10: $genreName", style = MaterialTheme.typography.titleSmall)
                                if (genreTracks == null || genreTracks.length() == 0) {
                                    Text("Für dieses Genre wurden keine Titel gespeichert.", style = MaterialTheme.typography.bodySmall)
                                } else {
                                    (0 until genreTracks.length()).forEach { index ->
                                        val track = genreTracks.optJSONObject(index)
                                        if (track != null) {
                                            Text("${index + 1}. ${track.optString("title")} · ${track.optInt("playCount")} Wiedergaben")
                                        }
                                    }
                                }
                            }
                        }
                        val recapTracks = remember(recap.year, recap.topTracksJson) {
                            runCatching { JSONArray(recap.topTracksJson) }.getOrNull()
                        }
                        if (recapTracks != null && recapTracks.length() > 0) {
                            Text("Top 10 Songs", style = MaterialTheme.typography.titleMedium)
                            (0 until recapTracks.length()).forEach { index ->
                                val track = recapTracks.optJSONObject(index)
                                if (track != null) {
                                    Text("${index + 1}. ${track.optString("title")} · ${track.optInt("playCount")} Wiedergaben")
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                showRecapStory = !showRecapStory
                                recapStoryPage = 0
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (showRecapStory) "Story schließen" else "Jahresrecap als Story ansehen") }
                        if (showRecapStory) {
                            val storyPages = listOf("Dein Jahr", "Deine Top-Songs", "Deine Genres", "Dein Radiojahr")
                            Card {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text("Jahresstory ${recap.year}", style = MaterialTheme.typography.titleLarge)
                                    Text("${recapStoryPage + 1} / ${storyPages.size} · ${storyPages[recapStoryPage]}", style = MaterialTheme.typography.titleMedium)
                                    when (recapStoryPage) {
                                        0 -> {
                                            Text("Du hast ${recap.totalMusicListeningMs / 3_600_000} Stunden und ${(recap.totalMusicListeningMs % 3_600_000) / 60_000} Minuten Musik gehört.")
                                            recap.mostActiveMonth?.let { Text("Dein aktivster Monat war ${java.text.DateFormatSymbols.getInstance().months.getOrNull(it - 1) ?: it}.") }
                                            recap.topGenre?.let { Text("Dein meistgehörtes Genre: $it") }
                                            val monthly = runCatching { JSONArray(recap.monthlyListeningJson) }.getOrNull()
                                            val monthNames = java.text.DateFormatSymbols.getInstance().shortMonths
                                            val busiest = (0 until (monthly?.length() ?: 0)).mapNotNull { index ->
                                                monthly?.optJSONObject(index)?.let { it.optInt("month") to it.optLong("listeningTimeMs") }
                                            }.maxByOrNull { it.second }
                                            busiest?.let { (month, _) -> Text("Dein aktivster Musikmonat: ${monthNames.getOrNull(month - 1) ?: month}") }
                                        }
                                        1 -> {
                                            if (recapTracks == null || recapTracks.length() == 0) Text("Für dieses Jahr gibt es noch keine Song-Rangliste.")
                                            else (0 until minOf(recapTracks.length(), 10)).forEach { index ->
                                                val track = recapTracks.optJSONObject(index)
                                                if (track != null) Text("${index + 1}. ${track.optString("title")} · ${track.optInt("playCount")}×")
                                            }
                                        }
                                        2 -> {
                                            if (recapGenreNames.isEmpty()) Text("Es wurden keine Genre-Metadaten erfasst.")
                                            else recapGenreNames.forEach { genreName ->
                                                val songs = recapGenres?.optJSONArray(genreName)
                                                Text("$genreName · ${songs?.length() ?: 0} Titel in der Genre-Top-10")
                                            }
                                        }
                                        else -> {
                                            val storyRadio = runCatching { JSONObject(recap.radioSummaryJson) }.getOrNull()
                                            val stations = storyRadio?.optJSONArray("stations")
                                            val songs = storyRadio?.optJSONArray("songs")
                                            Text("Radio-Sender: ${stations?.length() ?: 0} · erfasste Radio-Songs: ${songs?.length() ?: 0}")
                                            if (stations != null && stations.length() > 0) {
                                                Text("Deine meistgehörten Sender", style = MaterialTheme.typography.titleSmall)
                                                (0 until minOf(stations.length(), 5)).forEach { index ->
                                                    val station = stations.optJSONObject(index)
                                                    if (station != null) {
                                                        val duration = station.optLong("listeningTimeMs").coerceAtLeast(0L)
                                                        val hours = duration / 3_600_000
                                                        val minutes = (duration % 3_600_000) / 60_000
                                                        Text("${index + 1}. ${station.optString("name")} · ${hours} Std. ${minutes} Min.")
                                                    }
                                                }
                                            } else {
                                                Text("Für dieses Jahr wurden keine Radio-Hörzeiten erfasst.")
                                            }
                                            if (songs != null && songs.length() > 0) {
                                                Text("Radio-Songs nach Airplays", style = MaterialTheme.typography.titleSmall)
                                                (0 until minOf(songs.length(), 5)).forEach { index ->
                                                    val song = songs.optJSONObject(index)
                                                    if (song != null) {
                                                        val artist = song.optString("artist").takeUnless { it.isBlank() || it == "null" }
                                                        val label = listOfNotNull(song.optString("title"), artist).joinToString(" · ")
                                                        Text("${index + 1}. $label · ${song.optInt("airplayCount")} Airplays")
                                                    }
                                                }
                                            } else {
                                                Text("Es wurden keine auswertbaren Radio-Song-Metadaten empfangen.")
                                            }
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        TextButton(
                                            onClick = { recapStoryPage = (recapStoryPage - 1).coerceAtLeast(0) },
                                            enabled = recapStoryPage > 0
                                        ) { Text("Zurück") }
                                        TextButton(
                                            onClick = { recapStoryPage = (recapStoryPage + 1).coerceAtMost(storyPages.lastIndex) },
                                            enabled = recapStoryPage < storyPages.lastIndex
                                        ) { Text("Weiter") }
                                    }
                                }
                            }
                        }
                        val radio = remember(recap.year, recap.radioSummaryJson) {
                            runCatching { JSONObject(recap.radioSummaryJson) }.getOrNull()
                        }
                        val radioSongs = radio?.optJSONArray("songs")
                        val radioStations = radio?.optJSONArray("stations")
                        Text("Radio-Rückblick", style = MaterialTheme.typography.titleMedium)
                        if ((radioSongs?.length() ?: 0) == 0 && (radioStations?.length() ?: 0) == 0) {
                            Text("Für dieses Jahr liegen noch keine Radio-Daten vor.", style = MaterialTheme.typography.bodySmall)
                        }
                        if (radioStations != null && radioStations.length() > 0) {
                            Text("Meistgehörte Sender", style = MaterialTheme.typography.titleSmall)
                            (0 until minOf(radioStations.length(), 5)).forEach { index ->
                                val station = radioStations.optJSONObject(index)
                                if (station != null) {
                                    val hours = station.optLong("listeningTimeMs") / 3_600_000.0
                                    val hoursText = "%.1f".format(java.util.Locale.GERMANY, hours)
                                    Text("${index + 1}. ${station.optString("name")} · $hoursText Std.")
                                }
                            }
                        }
                        if (radioSongs != null && radioSongs.length() > 0) {
                            Text("Häufigste Radio-Airplays", style = MaterialTheme.typography.titleSmall)
                            (0 until minOf(radioSongs.length(), 5)).forEach { index ->
                                val song = radioSongs.optJSONObject(index)
                                if (song != null) {
                                    val artist = song.optString("artist").takeUnless { it == "null" || it.isBlank() }
                                    val artistSuffix = artist?.let { " – $it" } ?: ""
                                    Text("${index + 1}. ${song.optString("title")}$artistSuffix · ${song.optInt("airplayCount")}×")
                                }
                            }
                        }
                    }
                }
            }
        }
        Text("Persönliche Daten", style = MaterialTheme.typography.titleMedium)
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Hörverlauf speichern", style = MaterialTheme.typography.bodyLarge)
                Text("Speichert Wiedergabezeitpunkt und Abspielzähler nur in diesem Profil. Bereits gespeicherte Daten bleiben beim Ausschalten erhalten.", style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = recordListeningHistory, onCheckedChange = onListeningHistoryChanged)
        }
        Button(onClick = { showClearHistoryConfirmation = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Hörverlauf dieses Profils löschen")
        }
        if (showClearHistoryConfirmation) {
            AlertDialog(
                onDismissRequest = { showClearHistoryConfirmation = false },
                title = { Text("Hörverlauf löschen?") },
                text = { Text("Wiedergabezeitpunkte und Abspielzähler dieses Profils werden dauerhaft zurückgesetzt. Deine Titel und Playlists bleiben erhalten.") },
                confirmButton = {
                    TextButton(onClick = {
                        showClearHistoryConfirmation = false
                        onClearListeningHistory()
                    }) { Text("Löschen") }
                },
                dismissButton = {
                    TextButton(onClick = { showClearHistoryConfirmation = false }) { Text("Abbrechen") }
                }
            )
        }
        Text(
            "Die Auswahl wird lokal auf diesem Gerät gespeichert. Eine kontenübergreifende Anmeldung und Synchronisierung wird separat ergänzt.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun LibraryContent(
    tracks: List<LibraryTrack>,
    onChooseAudio: () -> Unit,
    onPlayTrack: (LibraryTrack) -> Unit,
    onDeleteTrack: (Long) -> Unit
) {
    var trackToDelete by remember { mutableStateOf<LibraryTrack?>(null) }
    Text("Deine Bibliothek", style = MaterialTheme.typography.headlineMedium)
    var searchQuery by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf(0) }
    val visibleTracks = remember(tracks, searchQuery, sortMode) {
        tracks.asSequence()
            .filter { it.title.contains(searchQuery.trim(), ignoreCase = true) }
            .let { filtered ->
                when (sortMode) {
                    1 -> filtered.sortedByDescending { it.addedAt }
                    2 -> filtered.sortedWith(
                        compareByDescending<LibraryTrack> { it.playCount }
                            .thenBy { it.title.lowercase() }
                    )
                    3 -> filtered.sortedWith(
                        compareByDescending<LibraryTrack> { it.lastPlayedAt ?: Long.MIN_VALUE }
                            .thenBy { it.title.lowercase() }
                    )
                    else -> filtered.sortedBy { it.title.lowercase() }
                }
            }
            .toList()
    }
    OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Titel suchen") },
        singleLine = true
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TextButton(onClick = { sortMode = 0 }) {
            Text(if (sortMode == 0) "✓ Titel A–Z" else "Titel A–Z")
        }
        TextButton(onClick = { sortMode = 1 }) {
            Text(if (sortMode == 1) "✓ Neueste zuerst" else "Neueste zuerst")
        }
        TextButton(onClick = { sortMode = 2 }) {
            Text(if (sortMode == 2) "✓ Meistgespielt" else "Meistgespielt")
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TextButton(onClick = { sortMode = 3 }) {
            Text(if (sortMode == 3) "✓ Zuletzt gespielt" else "Zuletzt gespielt")
        }
    }
    Text(
        "Ausgewählte Audiodateien werden lokal als Medieninformationen gespeichert. Die Audiodateien bleiben an ihrem ursprünglichen Speicherort.",
        style = MaterialTheme.typography.bodyMedium
    )
    Button(onClick = onChooseAudio) { Text("Audiodatei hinzufügen") }
    if (tracks.isEmpty()) {
        Text("Noch keine Titel hinzugefügt.", style = MaterialTheme.typography.bodyMedium)
    } else {
        Text("${visibleTracks.size} von ${tracks.size} Titeln", style = MaterialTheme.typography.titleMedium)
        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(items = visibleTracks, key = { it.id }) { track ->
                Card(onClick = { onPlayTrack(track) }) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(track.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("Abgespielt: ${track.playCount} Mal", style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { trackToDelete = track }) { Text("Aus Bibliothek entfernen") }
                    }
                }
            }
        }
    }
    trackToDelete?.let { track ->
        AlertDialog(
            onDismissRequest = { trackToDelete = null },
            title = { Text("Titel entfernen?") },
            text = { Text("„${track.title}“ wird aus deiner Bibliothek, aus Playlist-Zuordnungen und aus dem Hörverlauf entfernt. Die Audiodatei selbst bleibt unverändert am Speicherort.") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteTrack(track.id)
                    trackToDelete = null
                }) { Text("Entfernen") }
            },
            dismissButton = {
                TextButton(onClick = { trackToDelete = null }) { Text("Abbrechen") }
            }
        )
    }
}

@Composable
private fun PlaylistCover(coverUri: String?, playlistName: String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val bitmap by produceState<Bitmap?>(initialValue = null, coverUri) {
        value = if (coverUri.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    val uri = Uri.parse(coverUri)
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, bounds)
                    }
                    var sampleSize = 1
                    while (maxOf(bounds.outWidth, bounds.outHeight) / sampleSize > 512) {
                        sampleSize *= 2
                    }
                    val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, options)
                    }
                }.getOrNull()
            }
        }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap!!.asImageBitmap(),
            contentDescription = "Cover von $playlistName",
            modifier = Modifier.fillMaxWidth().height(150.dp),
            contentScale = ContentScale.Crop
        )
    } else {
        Card(
            modifier = Modifier.fillMaxWidth().height(110.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("♫", style = MaterialTheme.typography.headlineLarge)
                Text(playlistName, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun PlaylistsContent(
    playlists: List<PlaylistSummary>,
    tracks: List<LibraryTrack>,
    onCreatePlaylist: (String) -> Unit,
    onAddTrack: (Long, LibraryTrack) -> Unit,
    onRemoveTrack: (Long, Long) -> Unit,
    onRejectSuggestion: (Long, Long) -> Unit,
    onChooseCover: (Long) -> Unit,
    onRenamePlaylist: (Long, String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onPlayPlaylist: (Long) -> Unit
) {
    var playlistName by remember { mutableStateOf("") }
    var editingPlaylist by remember { mutableStateOf<PlaylistSummary?>(null) }
    var editedPlaylistName by remember { mutableStateOf("") }
    var deletingPlaylist by remember { mutableStateOf<PlaylistSummary?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Deine Playlists", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Playlists werden lokal auf diesem Gerät gespeichert. Es laufen keine Hintergrund-Scans.",
            style = MaterialTheme.typography.bodyMedium
        )
        OutlinedTextField(
            value = playlistName,
            onValueChange = { playlistName = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Name der neuen Playlist") },
            singleLine = true
        )
        Button(
            onClick = { onCreatePlaylist(playlistName); playlistName = "" },
            enabled = playlistName.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) { Text("Playlist erstellen") }

        if (playlists.isEmpty()) {
            Text("Du hast noch keine Playlists erstellt.")
        } else {
            playlists.forEach { playlist ->
                var trackSearchQuery by remember(playlist.id) { mutableStateOf("") }
                var playlistTrackFilter by remember(playlist.id) { mutableStateOf("Alle") }
                val playlistSuggestionTracks = remember(tracks, playlist.trackIds, playlist.rejectedSuggestionIds) {
                    val playlistWords = tracks.asSequence()
                        .filter { it.id in playlist.trackIds }
                        .flatMap { it.title.lowercase().split(Regex("[^a-z0-9äöüß]+")).asSequence() }
                        .filter { it.length >= 3 }
                        .toSet()
                    tracks.asSequence()
                        .filter { it.id !in playlist.trackIds && it.id !in playlist.rejectedSuggestionIds }
                        .map { candidate ->
                            val candidateWords = candidate.title.lowercase()
                                .split(Regex("[^a-z0-9äöüß]+"))
                                .filter { it.length >= 3 }
                                .toSet()
                            candidate to candidateWords.count { it in playlistWords }
                        }
                        .sortedWith(
                            compareByDescending<Pair<LibraryTrack, Int>> { it.second }
                                .thenByDescending { it.first.playCount }
                                .thenBy { it.first.title.lowercase() }
                        )
                        .take(8)
                        .map { it.first }
                        .toList()
                }
                val filteredPlaylistTracks = remember(tracks, trackSearchQuery, playlist.trackIds, playlistTrackFilter) {
                    val query = trackSearchQuery.trim()
                    tracks.filter { track ->
                        val matchesQuery = query.isEmpty() || track.title.contains(query, ignoreCase = true)
                        val matchesPlaylistFilter = when (playlistTrackFilter) {
                            "Enthalten" -> track.id in playlist.trackIds
                            "Nicht enthalten" -> track.id !in playlist.trackIds
                            else -> true
                        }
                        matchesQuery && matchesPlaylistFilter
                    }
                }
                Card {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PlaylistCover(coverUri = playlist.coverUri, playlistName = playlist.name)
                        Text(playlist.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = {
                                editingPlaylist = playlist
                                editedPlaylistName = playlist.name
                            }) { Text("Umbenennen") }
                            TextButton(onClick = { deletingPlaylist = playlist }) { Text("Löschen") }
                        }
                        Button(onClick = { onChooseCover(playlist.id) }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (playlist.coverUri == null) "Eigenes Cover auswählen" else "Cover ändern")
                        }
                        Text("${playlist.trackCount} Titel", style = MaterialTheme.typography.bodySmall)
                        Button(
                            onClick = { onPlayPlaylist(playlist.id) },
                            enabled = playlist.trackCount > 0,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Playlist abspielen") }
                        if (tracks.isEmpty()) {
                            Text("Füge zuerst Titel zu deiner Bibliothek hinzu.")
                        } else {
                            OutlinedTextField(
                                value = trackSearchQuery,
                                onValueChange = { trackSearchQuery = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Titel in der Bibliothek suchen") },
                                singleLine = true
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("Alle", "Enthalten", "Nicht enthalten").forEach { filter ->
                                    FilterChip(
                                        selected = playlistTrackFilter == filter,
                                        onClick = { playlistTrackFilter = filter },
                                        label = { Text(filter) }
                                    )
                                }
                            }
                            if (filteredPlaylistTracks.isEmpty()) {
                                Text(
                                    if (trackSearchQuery.isBlank()) "Keine Titel für diesen Filter vorhanden."
                                    else "Keine passenden Titel gefunden."
                                )
                            }
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                items(items = filteredPlaylistTracks, key = { it.id }) { track ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            track.title,
                                            modifier = Modifier.weight(1f),
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        if (track.id in playlist.trackIds) {
                                            TextButton(onClick = { onRemoveTrack(playlist.id, track.id) }) {
                                                Text("Entfernen")
                                            }
                                        } else {
                                            Button(onClick = { onAddTrack(playlist.id, track) }) {
                                                Text("Hinzufügen")
                                            }
                                        }
                                    }
                                }
                            }
                            if (playlist.trackIds.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Passende Songvorschläge", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "Bis zu 8 Ideen aus deiner Bibliothek, passend zu den Titeln dieser Playlist. Die Vorschläge werden anhand ähnlicher Titel und deiner Wiedergaben sortiert.",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    if (playlistSuggestionTracks.isEmpty()) {
                                        Text("Aktuell gibt es keine weiteren passenden Titel in deiner Bibliothek.")
                                    } else {
                                        playlistSuggestionTracks.forEach { suggestion ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    suggestion.title,
                                                    modifier = Modifier.weight(1f),
                                                    style = MaterialTheme.typography.bodyMedium
                                                )
                                                TextButton(onClick = {
                                                    onRejectSuggestion(playlist.id, suggestion.id)
                                                }) { Text("Ablehnen") }
                                                Button(onClick = { onAddTrack(playlist.id, suggestion) }) {
                                                    Text("Hinzufügen")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    editingPlaylist?.let { playlist ->
        AlertDialog(
            onDismissRequest = { editingPlaylist = null },
            title = { Text("Playlist umbenennen") },
            text = {
                OutlinedTextField(
                    value = editedPlaylistName,
                    onValueChange = { editedPlaylistName = it.take(60) },
                    label = { Text("Neuer Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRenamePlaylist(playlist.id, editedPlaylistName)
                        editingPlaylist = null
                    },
                    enabled = editedPlaylistName.trim().isNotEmpty()
                ) { Text("Speichern") }
            },
            dismissButton = {
                TextButton(onClick = { editingPlaylist = null }) { Text("Abbrechen") }
            }
        )
    }
    deletingPlaylist?.let { playlist ->
        AlertDialog(
            onDismissRequest = { deletingPlaylist = null },
            title = { Text("Playlist löschen?") },
            text = { Text("„${playlist.name}“ und ihre Zuordnungen werden gelöscht. Die Audiodateien in deiner Bibliothek bleiben erhalten.") },
            confirmButton = {
                TextButton(onClick = {
                    onDeletePlaylist(playlist.id)
                    deletingPlaylist = null
                }) { Text("Löschen") }
            },
            dismissButton = {
                TextButton(onClick = { deletingPlaylist = null }) { Text("Abbrechen") }
            }
        )
    }
}


private fun formatRadioDuration(durationMs: Long): String {
    val totalMinutes = durationMs.coerceAtLeast(0L) / 60_000L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return if (hours > 0) "${hours} Std. ${minutes} Min." else "${minutes} Min."
}

@Composable
private fun RadioContent(
    stations: List<de.entenmedia.entenmusic.data.RadioStation>,
    stationLists: List<RadioStationList>,
    recentlyHeardRadioStations: List<RadioRecentStation>,
    blockM3uRefreshOnMobileData: Boolean,
    onBlockM3uRefreshOnMobileDataChanged: (Boolean) -> Unit,
    radioPlaylistStatus: String,
    radioPlaylistSources: List<RadioPlaylistSource>,
    radioPlaylistBusy: Boolean,
    onImportM3uPlaylist: (String, String) -> Unit,
    onRefreshM3uPlaylists: () -> Unit,
    onExportRadioStations: (Boolean) -> Unit,
    onImportRadioM3uBackup: () -> Unit,
    onExportRadioStationListsBackup: () -> Unit,
    onExportRadioStationListBackup: (Long, String) -> Unit,
    onImportRadioStationListsBackup: () -> Unit,
    radioStationListsBackupPreview: RadioStationBackupRestorePlan?,
    onConfirmRadioStationListsBackupRestore: (String?) -> Unit,
    onCancelRadioStationListsBackupRestore: () -> Unit,
    onRefreshM3uPlaylistSource: (RadioPlaylistSource) -> Unit,
    onRenameM3uPlaylistSource: (Long, String) -> Unit,
    onDeleteM3uPlaylistSource: (Long) -> Unit,
    onRefresh: () -> Unit,
    onAddStation: (String, String, String?) -> Unit,
    onEditStation: (Long, String, String, String?) -> Unit,
    onToggleFavorite: (Long, Boolean) -> Unit,
    onDeleteStation: (Long) -> Unit,
    onCreateStationList: (String) -> Unit,
    onRenameStationList: (Long, String) -> Unit,
    onDeleteStationList: (Long) -> Unit,
    onSetStationListMembership: (Long, Long, Boolean) -> Unit,
    onPlayStation: (de.entenmedia.entenmusic.data.RadioStation) -> Unit,
    radioSleepTimerRemainingMs: Long?,
    onSetRadioSleepTimer: (Int?) -> Unit,
    period: GenrePeriod,
    stationRankings: List<RadioStationRanking>,
    songRankings: List<RadioSongRanking>,
    onPeriodSelected: (GenrePeriod) -> Unit,
    isPlaying: Boolean,
    selectedTitle: String
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Einschlaftimer", style = MaterialTheme.typography.titleMedium)
            Text(
                radioSleepTimerRemainingMs?.let { remaining ->
                    val seconds = (remaining + 999L) / 1_000L
                    "Radio stoppt in " + (seconds / 60) + ":" + (seconds % 60).toString().padStart(2, '0')
                } ?: "Radio-Wiedergabe zeitgesteuert beenden",
                style = MaterialTheme.typography.bodyMedium
            )
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 30, 45, 60, 90).forEach { minutes ->
                    FilterChip(
                        selected = false,
                        onClick = { onSetRadioSleepTimer(minutes) },
                        label = { Text("$minutes Min.") }
                    )
                }
                if (radioSleepTimerRemainingMs != null) {
                    TextButton(onClick = { onSetRadioSleepTimer(null) }) { Text("Abbrechen") }
                }
            }
        }
    }
    var search by remember { mutableStateOf("") }
    var selectedGenre by remember { mutableStateOf("Alle") }
    var favoritesOnly by remember { mutableStateOf(false) }
    var sortOrder by remember { mutableStateOf(RadioStationSortOrder.NAME) }
    var stationDisplayLimit by remember { mutableStateOf(RadioStationPaging.DEFAULT_PAGE_SIZE) }
    var selectedStationListId by remember { mutableStateOf<Long?>(null) }
    var showCreateStationList by remember { mutableStateOf(false) }
    var stationToOrganize by remember { mutableStateOf<RadioStation?>(null) }
    var stationListToRename by remember { mutableStateOf<RadioStationList?>(null) }
    var stationListToDelete by remember { mutableStateOf<RadioStationList?>(null) }
    var newStationListName by remember { mutableStateOf("") }
    var editedStationListName by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var stationToEdit by remember { mutableStateOf<RadioStation?>(null) }
    var stationToDelete by remember { mutableStateOf<RadioStation?>(null) }
    var showM3uDialog by remember { mutableStateOf(false) }
    var sourceToRename by remember { mutableStateOf<RadioPlaylistSource?>(null) }
    var sourceToDelete by remember { mutableStateOf<RadioPlaylistSource?>(null) }
    val builtInGenres = listOf("Pop", "Rock", "Schlager", "Oldies", "Dance", "Klassik", "News")
    val customGenres = stations.mapNotNull { it.genre?.trim()?.takeIf(String::isNotEmpty) }
        .distinctBy { it.lowercase() }
        .filterNot { custom -> builtInGenres.any { it.equals(custom, ignoreCase = true) } }
        .sortedBy { it.lowercase() }
    val genres = listOf("Alle") + builtInGenres + customGenres + "Sonstiges"
    val listFilteredStations = selectedStationListId?.let { listId ->
        val ids = stationLists.firstOrNull { it.id == listId }?.stationIds.orEmpty()
        stations.filter { it.id in ids }
    } ?: stations
    val filteredStations = RadioStationFilter.filter(listFilteredStations, search, selectedGenre, favoritesOnly)
    val visibleStations = RadioStationSorter.sort(filteredStations, sortOrder, recentlyHeardRadioStations)
    val pagedStations = RadioStationPaging.visible(visibleStations, stationDisplayLimit)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Webradio", style = MaterialTheme.typography.headlineMedium)
        Text("Deine Internetradiosender – getrennt von deiner persönlichen Musikstatistik.")
        Card {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Meine Senderlisten", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = { showCreateStationList = true }) { Text("+ Neue Liste") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = onExportRadioStationListsBackup,
                        enabled = !radioPlaylistBusy && (stations.isNotEmpty() || stationLists.isNotEmpty())
                    ) { Text("Senderlisten sichern") }
                    TextButton(
                        onClick = onImportRadioStationListsBackup,
                        enabled = !radioPlaylistBusy
                    ) { Text("Sicherung wiederherstellen") }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = selectedStationListId == null, onClick = { selectedStationListId = null; stationDisplayLimit = RadioStationPaging.DEFAULT_PAGE_SIZE }, label = { Text("Alle Sender") })
                    stationLists.forEach { list ->
                        FilterChip(selected = selectedStationListId == list.id, onClick = { selectedStationListId = list.id; stationDisplayLimit = RadioStationPaging.DEFAULT_PAGE_SIZE }, label = { Text("${list.name} (${list.stationIds.size})") })
                    }
                }
                stationLists.forEach { list ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(list.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        TextButton(
                            onClick = { onExportRadioStationListBackup(list.id, list.name) },
                            enabled = !radioPlaylistBusy
                        ) { Text("Sichern") }
                        TextButton(onClick = { stationListToRename = list; editedStationListName = list.name }) { Text("Umbenennen") }
                        TextButton(onClick = { stationListToDelete = list }) { Text("Löschen") }
                    }
                }
            }
        }
        Card {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Datenvolumen sparen", style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("M3U-Listen über mobile Daten nicht aktualisieren")
                        Text("Bei WLAN bleiben Aktualisierungen möglich. Die Einstellung gilt auch für automatische Aktualisierungen.", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(
                        checked = blockM3uRefreshOnMobileData,
                        onCheckedChange = onBlockM3uRefreshOnMobileDataChanged
                    )
                }
            }
        }
        Card {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("RADIO-PLAYER", style = MaterialTheme.typography.labelMedium)
                Text(
                    when {
                        selectedTitle.startsWith("Verbindung unterbrochen") ||
                            selectedTitle.startsWith("Sender nicht erreichbar") -> selectedTitle
                        isPlaying && selectedTitle.isNotBlank() -> selectedTitle
                        else -> "Kein Radiosender aktiv"
                    },
                    style = MaterialTheme.typography.titleLarge
                )
                Text("Radio-Airplays werden separat erfasst und nicht als eigene Musikwiedergaben gezählt.",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
        OutlinedTextField(
            value = search,
            onValueChange = {
                search = it
                stationDisplayLimit = RadioStationPaging.DEFAULT_PAGE_SIZE
            },
            label = { Text("Sender, Genre oder Streamadresse suchen") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Card {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("M3U-Playlist-Verwaltung", style = MaterialTheme.typography.titleMedium)
                Text(radioPlaylistStatus, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { onExportRadioStations(false) }, enabled = stations.isNotEmpty()) {
                        Text("Alle Sender sichern")
                    }
                    TextButton(onClick = { onExportRadioStations(true) }, enabled = stations.any { it.isFavorite }) {
                        Text("Favoriten sichern")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onImportRadioM3uBackup, enabled = !radioPlaylistBusy) {
                        Text("M3U-Datei wiederherstellen")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { showM3uDialog = true }, enabled = !radioPlaylistBusy) { Text("M3U importieren") }
                    TextButton(onClick = onRefreshM3uPlaylists, enabled = !radioPlaylistBusy) { Text("M3U aktualisieren") }
                }
                if (radioPlaylistBusy) Text("Bitte warten …", style = MaterialTheme.typography.bodySmall)
                if (radioPlaylistSources.isNotEmpty()) {
                    Divider()
                    Text("Gespeicherte Quellen", style = MaterialTheme.typography.titleSmall)
                    radioPlaylistSources.forEach { source ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(source.name, style = MaterialTheme.typography.bodyMedium)
                            Text(source.url, style = MaterialTheme.typography.bodySmall)
                            Text(
                                source.lastUpdatedAt?.let { "Zuletzt aktualisiert: " + java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it)) }
                                    ?: "Noch nicht aktualisiert",
                                style = MaterialTheme.typography.labelSmall
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = { onRefreshM3uPlaylistSource(source) },
                                    enabled = !radioPlaylistBusy
                                ) { Text("Jetzt aktualisieren") }
                                TextButton(onClick = { sourceToRename = source }, enabled = !radioPlaylistBusy) {
                                    Text("Umbenennen")
                                }
                                TextButton(onClick = { sourceToDelete = source }, enabled = !radioPlaylistBusy) {
                                    Text("Quelle entfernen")
                                }
                            }
                        }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { showAddDialog = true }) { Text("Sender hinzufügen") }
            TextButton(onClick = onRefresh) { Text("Senderliste aktualisieren") }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = favoritesOnly,
                onClick = {
                    favoritesOnly = !favoritesOnly
                    stationDisplayLimit = RadioStationPaging.DEFAULT_PAGE_SIZE
                },
                label = { Text("★ Nur Favoriten") }
            )
            Text("Genres", style = MaterialTheme.typography.titleMedium)
        }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            genres.forEach { genre ->
                FilterChip(
                    selected = selectedGenre == genre,
                    onClick = {
                        selectedGenre = genre
                        stationDisplayLimit = RadioStationPaging.DEFAULT_PAGE_SIZE
                    },
                    label = { Text(genre) }
                )
            }
        }
        Text("Radio-Statistik", style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GenrePeriod.entries.forEach { option ->
                FilterChip(
                    selected = period == option,
                    onClick = { onPeriodSelected(option) },
                    label = { Text(option.label) }
                )
            }
        }
        Text("Deine meistgehörten Sender", style = MaterialTheme.typography.titleMedium)
        if (stationRankings.none { it.listeningTimeMs > 0L }) {
            Text("Für diesen Zeitraum liegen noch keine Radio-Hörzeiten vor.", style = MaterialTheme.typography.bodySmall)
        } else {
            stationRankings.filter { it.listeningTimeMs > 0L }.take(10).forEachIndexed { index, ranking ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("${index + 1}. ${ranking.name}", style = MaterialTheme.typography.bodyMedium)
                        Text("${ranking.sessionCount} Hörsitzungen", style = MaterialTheme.typography.bodySmall)
                    }
                    Text(formatRadioDuration(ranking.listeningTimeMs), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Text("Meistgespielte Radiotitel", style = MaterialTheme.typography.titleMedium)
        if (songRankings.isEmpty()) {
            Text("Noch keine auswertbaren Titel-Metadaten für diesen Zeitraum.", style = MaterialTheme.typography.bodySmall)
        } else {
            songRankings.take(10).forEachIndexed { index, song ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("${index + 1}. ${song.title}", style = MaterialTheme.typography.bodyMedium)
                    Text("${song.artist ?: "Künstler unbekannt"} · ${song.airplayCount} Airplays", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (recentlyHeardRadioStations.isNotEmpty()) {
            Card {
                Column(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Zuletzt gehört", style = MaterialTheme.typography.titleLarge)
                    recentlyHeardRadioStations.forEach { recent ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(recent.station.name, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${recent.station.genre ?: "Genre nicht festgelegt"} · ${RadioRecentStationTime.label(recent.lastHeardAt, System.currentTimeMillis())}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            OutlinedButton(onClick = { onPlayStation(recent.station) }) {
                                Text("Abspielen")
                            }
                        }
                    }
                }
            }
        }
        Text("Sortieren", style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            RadioStationSortOrder.entries.forEach { option ->
                FilterChip(
                    selected = sortOrder == option,
                    onClick = {
                        sortOrder = option
                        stationDisplayLimit = RadioStationPaging.DEFAULT_PAGE_SIZE
                    },
                    label = { Text(option.label) }
                )
            }
        }
        Text(
            "Sender ${pagedStations.size} von ${visibleStations.size}",
            style = MaterialTheme.typography.titleLarge
        )
        if (visibleStations.isEmpty()) {
            Text(
                if (stations.isEmpty()) "Noch keine Sender gespeichert. Füge eine Streamadresse hinzu, um loszulegen."
                else "Keine Sender für diese Suche oder dieses Genre gefunden."
            )
        } else {
            pagedStations.forEach { station ->
                Card {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(station.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(station.genre ?: "Genre nicht festgelegt", style = MaterialTheme.typography.bodySmall)
                            }
                            TextButton(onClick = { onToggleFavorite(station.id, !station.isFavorite) }) {
                                Text(if (station.isFavorite) "★ Favorit" else "☆ Favorit")
                            }
                        }
                        Text(station.streamUrl, style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onPlayStation(station) }) { Text("Abspielen") }
                            TextButton(onClick = { stationToOrganize = station }) { Text("Zu Liste") }
                            TextButton(onClick = { stationToEdit = station }) { Text("Bearbeiten") }
                            TextButton(onClick = { stationToDelete = station }) { Text("Entfernen") }
                        }
                    }
                }
            }
            if (pagedStations.size < visibleStations.size) {
                OutlinedButton(
                    onClick = {
                        stationDisplayLimit = RadioStationPaging.nextLimit(
                            stationDisplayLimit, visibleStations.size
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Weitere ${minOf(RadioStationPaging.DEFAULT_PAGE_SIZE, visibleStations.size - pagedStations.size)} Sender anzeigen")
                }
            }
        }
    }
    if (showCreateStationList) {
        AlertDialog(
            onDismissRequest = { showCreateStationList = false; newStationListName = "" },
            title = { Text("Eigene Senderliste erstellen") },
            text = { OutlinedTextField(value = newStationListName, onValueChange = { newStationListName = it }, label = { Text("Listenname") }, singleLine = true) },
            confirmButton = { TextButton(enabled = newStationListName.isNotBlank(), onClick = { onCreateStationList(newStationListName); showCreateStationList = false; newStationListName = "" }) { Text("Erstellen") } },
            dismissButton = { TextButton(onClick = { showCreateStationList = false }) { Text("Abbrechen") } }
        )
    }
    stationListToRename?.let { list ->
        AlertDialog(
            onDismissRequest = { stationListToRename = null },
            title = { Text("Senderliste umbenennen") },
            text = { OutlinedTextField(value = editedStationListName, onValueChange = { editedStationListName = it }, label = { Text("Listenname") }, singleLine = true) },
            confirmButton = { TextButton(enabled = editedStationListName.isNotBlank(), onClick = { onRenameStationList(list.id, editedStationListName); stationListToRename = null }) { Text("Speichern") } },
            dismissButton = { TextButton(onClick = { stationListToRename = null }) { Text("Abbrechen") } }
        )
    }
    stationListToDelete?.let { list ->
        AlertDialog(
            onDismissRequest = { stationListToDelete = null },
            title = { Text("Senderliste löschen?") },
            text = { Text("Die Liste „${list.name}“ wird gelöscht. Radiosender, Favoriten und Hörstatistiken bleiben erhalten.") },
            confirmButton = { TextButton(onClick = { onDeleteStationList(list.id); if (selectedStationListId == list.id) selectedStationListId = null; stationListToDelete = null }) { Text("Löschen") } },
            dismissButton = { TextButton(onClick = { stationListToDelete = null }) { Text("Abbrechen") } }
        )
    }
    stationToOrganize?.let { station ->
        AlertDialog(
            onDismissRequest = { stationToOrganize = null },
            title = { Text("„${station.name}“ zu Senderlisten hinzufügen") },
            text = {
                if (stationLists.isEmpty()) Text("Lege zuerst eine eigene Senderliste an.")
                else Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    stationLists.forEach { list ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(list.name, modifier = Modifier.weight(1f))
                            FilterChip(selected = station.id in list.stationIds, onClick = { onSetStationListMembership(list.id, station.id, station.id !in list.stationIds) }, label = { Text(if (station.id in list.stationIds) "Enthalten" else "Hinzufügen") })
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { stationToOrganize = null }) { Text("Fertig") } }
        )
    }
    stationToDelete?.let { station ->
        AlertDialog(
            onDismissRequest = { stationToDelete = null },
            title = { Text("Sender aus der Liste entfernen?") },
            text = {
                Text(
                    "${station.name} wird aus deiner Senderliste ausgeblendet. " +
                        "Favorit und Sender-Eintrag werden nicht mehr angezeigt; bisherige Hörstatistiken bleiben erhalten. " +
                        "Ein späterer Import derselben Stream-Adresse kann den Sender wiederherstellen."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteStation(station.id)
                        stationToDelete = null
                    }
                ) { Text("Entfernen") }
            },
            dismissButton = { TextButton(onClick = { stationToDelete = null }) { Text("Abbrechen") } }
        )
    }
    stationToEdit?.let { station ->
        var editedName by remember(station.id) { mutableStateOf(station.name) }
        var editedUrl by remember(station.id) { mutableStateOf(station.streamUrl) }
        var editedGenre by remember(station.id) { mutableStateOf(station.genre.orEmpty()) }
        AlertDialog(
            onDismissRequest = { stationToEdit = null },
            title = { Text("Webradiosender bearbeiten") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editedName,
                        onValueChange = { editedName = it.take(100) },
                        label = { Text("Sendername") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = editedGenre,
                        onValueChange = { editedGenre = it.take(60) },
                        label = { Text("Genre (optional)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = editedUrl,
                        onValueChange = { editedUrl = it.take(500) },
                        label = { Text("Stream-URL (HTTP/HTTPS)") },
                        singleLine = true
                    )
                    Text(
                        "Beim Ändern bleiben Favorit und bisherige Hörstatistiken erhalten.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onEditStation(station.id, editedName, editedUrl, editedGenre)
                        stationToEdit = null
                    },
                    enabled = editedName.trim().isNotEmpty() &&
                        de.entenmedia.entenmusic.data.RadioStreamUrl.isSupported(editedUrl) &&
                        (editedName.trim() != station.name ||
                            editedUrl.trim() != station.streamUrl ||
                            editedGenre.trim() != station.genre.orEmpty())
                ) { Text("Speichern") }
            },
            dismissButton = { TextButton(onClick = { stationToEdit = null }) { Text("Abbrechen") } }
        )
    }
    radioStationListsBackupPreview?.let { restorePlan ->
        var selectedRestoreTarget by remember(restorePlan) {
            mutableStateOf(restorePlan.backup.lists.singleOrNull()?.name)
        }
        val preview = restorePlan.targetOptions.firstOrNull {
            it.name.equals(selectedRestoreTarget, ignoreCase = true)
        }?.preview ?: restorePlan.preview
        AlertDialog(
            onDismissRequest = onCancelRadioStationListsBackupRestore,
            title = { Text("Senderlisten-Sicherung übernehmen?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (restorePlan.targetOptions.isNotEmpty()) {
                        Text("Ziel der wiederhergestellten Senderliste:")
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            restorePlan.targetOptions.forEach { option ->
                                FilterChip(
                                    selected = selectedRestoreTarget.equals(option.name, ignoreCase = true),
                                    onClick = { selectedRestoreTarget = option.name },
                                    label = { Text(option.name) }
                                )
                            }
                        }
                    }
                    Text("Vorschau: ${RadioStationBackupPreviewSummary.format(preview)}")
                    Text(
                        "Vorhandene Sender werden mit Name, Genre und Favoritenstatus aus der Sicherung aktualisiert. " +
                            "Hörstatistiken bleiben erhalten."
                    )
                    Text(
                        "Vorhandene Senderlisten werden ergänzt; bestehende Zuordnungen werden nicht entfernt. " +
                            "Listen und Sender, die nicht in der Sicherung stehen, bleiben unverändert."
                    )
                    if (preview.membershipsWithoutStation > 0) {
                        Text(
                            "${preview.membershipsWithoutStation} Listen-Zuordnungen haben keinen passenden Sender in der Sicherung und werden ausgelassen.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Text("Es wurden bisher noch keine Daten geändert.", fontWeight = FontWeight.SemiBold)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { onConfirmRadioStationListsBackupRestore(selectedRestoreTarget) },
                    enabled = !radioPlaylistBusy
                ) { Text("Jetzt übernehmen") }
            },
            dismissButton = {
                TextButton(
                    onClick = onCancelRadioStationListsBackupRestore,
                    enabled = !radioPlaylistBusy
                ) { Text("Abbrechen") }
            }
        )
    }
    sourceToRename?.let { source ->
        var editedName by remember(source.id) { mutableStateOf(source.name) }
        AlertDialog(
            onDismissRequest = { sourceToRename = null },
            title = { Text("M3U-Quelle umbenennen") },
            text = {
                OutlinedTextField(
                    value = editedName,
                    onValueChange = { editedName = it.take(100) },
                    label = { Text("Listenname") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRenameM3uPlaylistSource(source.id, editedName)
                        sourceToRename = null
                    },
                    enabled = editedName.trim().isNotEmpty() && editedName.trim() != source.name && !radioPlaylistBusy
                ) { Text("Speichern") }
            },
            dismissButton = { TextButton(onClick = { sourceToRename = null }) { Text("Abbrechen") } }
        )
    }
    sourceToDelete?.let { source ->
        AlertDialog(
            onDismissRequest = { sourceToDelete = null },
            title = { Text("M3U-Quelle entfernen?") },
            text = {
                Text("„${source.name}“ wird aus der Quellenliste entfernt. Bereits importierte Sender, Favoriten und Hörstatistiken bleiben erhalten.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteM3uPlaylistSource(source.id)
                        sourceToDelete = null
                    },
                    enabled = !radioPlaylistBusy
                ) { Text("Quelle entfernen") }
            },
            dismissButton = { TextButton(onClick = { sourceToDelete = null }) { Text("Abbrechen") } }
        )
    }
    if (showM3uDialog) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showM3uDialog = false },
            title = { Text("M3U-Radioliste importieren") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it.take(100) }, label = { Text("Listenname (optional)") }, singleLine = true)
                    OutlinedTextField(value = url, onValueChange = { url = it.take(500) }, label = { Text("M3U-URL (HTTP/HTTPS)") }, singleLine = true)
                    Text("Unterstützt werden Extended-M3U-Radiolisten bis 5 MB. HLS-Videoplaylists werden nicht importiert.", style = MaterialTheme.typography.bodySmall)
                    Text("Der Mobilfunk-Datenschutz wird vor jedem Download geprüft.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onImportM3uPlaylist(name, url)
                        showM3uDialog = false
                    },
                    enabled = de.entenmedia.entenmusic.data.RadioStreamUrl.isSupported(url) && !radioPlaylistBusy
                ) { Text("Importieren") }
            },
            dismissButton = { TextButton(onClick = { showM3uDialog = false }) { Text("Abbrechen") } }
        )
    }
    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("") }
        var genre by remember { mutableStateOf("Pop") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Webradiosender hinzufügen") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it.take(100) }, label = { Text("Sendername") }, singleLine = true)
                    OutlinedTextField(value = url, onValueChange = { url = it.take(500) }, label = { Text("Stream-URL (HTTP/HTTPS)") }, singleLine = true)
                    OutlinedTextField(value = genre, onValueChange = { genre = it.take(60) }, label = { Text("Genre") }, singleLine = true)
                    Text("Es werden nur gültige HTTP- oder HTTPS-Streamadressen akzeptiert.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onAddStation(name, url, genre)
                        showAddDialog = false
                    },
                    enabled = name.trim().isNotEmpty() && de.entenmedia.entenmusic.data.RadioStreamUrl.isSupported(url)
                ) { Text("Speichern") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Abbrechen") } }
        )
    }
}

@Composable
private fun HomeContent(
    selectedTitle: String,
    isPlaying: Boolean,
    shuffleEnabled: Boolean,
    repeatSelection: RepeatSelection,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    weeklyTopTracks: List<ListeningSummary>,
    monthlyTopTracks: List<ListeningSummary>,
    yearlyTopTracks: List<ListeningSummary>,
    onChooseAudio: () -> Unit,
    onPlayPause: () -> Unit,
    onPlayTrack: (String) -> Unit
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("JETZT IM PLAYER", style = MaterialTheme.typography.labelMedium)
            Text(selectedTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onPrevious) { Text("⏮") }
                Button(onClick = onPlayPause) {
                    Text(if (isPlaying) "Pause" else "Abspielen")
                }
                TextButton(onClick = onNext) { Text("⏭") }
                Button(onClick = onChooseAudio) { Text("Titel wählen") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onToggleShuffle) {
                    Text(if (shuffleEnabled) "Zufall: Ein" else "Zufall: Aus")
                }
                TextButton(onClick = onCycleRepeat) {
                    Text("Wiederholung: ${repeatSelection.label}")
                }
            }
            Text(
                if (isPlaying) "Wiedergabe läuft" else "Wähle eine Audiodatei, um loszulegen.",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }

    Text("Dein Musikbereich", style = MaterialTheme.typography.titleLarge)
    ListeningPlaylistSection("Playlist der Woche", "Meistgehörte Titel der letzten 7 Tage", weeklyTopTracks, onPlayTrack)
    ListeningPlaylistSection("Playlist des Monats", "Meistgehörte Titel der letzten 30 Tage", monthlyTopTracks, onPlayTrack)
    ListeningPlaylistSection("Playlist des Jahres", "Meistgehörte Titel der letzten 365 Tage", yearlyTopTracks, onPlayTrack)
    FeatureCard("Musikbibliothek", "Deine gespeicherten Titel an einem Ort.")
    FeatureCard("Playlists", "Eigene Sammlungen und intelligente Mixe.")
    FeatureCard("Musik entdecken", "Künstler, Stimmungen und neue Musik an einem Ort.")
}

@Composable
private fun ListeningPlaylistSection(
    title: String,
    subtitle: String,
    tracks: List<ListeningSummary>,
    onPlayTrack: (String) -> Unit
) {
    Card {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
            if (tracks.isEmpty()) {
                Text("Noch keine Wiedergaben in diesem Zeitraum.", style = MaterialTheme.typography.bodyMedium)
            } else {
                tracks.forEach { track ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(track.title, style = MaterialTheme.typography.bodyMedium)
                            Text("${track.playCount} Wiedergaben", style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = {
                            onPlayTrack(track.uri)
                        }) { Text("Abspielen") }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoContent(
    title: String,
    description: String,
    actionLabel: String?,
    onAction: (() -> Unit)?
) {
    Text(title, style = MaterialTheme.typography.headlineMedium)
    Text(description, style = MaterialTheme.typography.bodyLarge)
    if (actionLabel != null && onAction != null) {
        Button(onClick = onAction) { Text(actionLabel) }
    }
}

@Composable
private fun FeatureCard(title: String, description: String) {
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(description, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
