package de.entenmedia.entenmusic

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaMetadata
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.google.common.util.concurrent.SettableFuture
import de.entenmedia.entenmusic.data.LibraryTrack
import de.entenmedia.entenmusic.diagnostics.DiagnosticLog
import de.entenmedia.entenmusic.data.TrackDatabase
import de.entenmedia.entenmusic.data.RadioDatabase
import de.entenmedia.entenmusic.data.RadioMediaId
import de.entenmedia.entenmusic.data.RadioStation
import de.entenmedia.entenmusic.data.RadioStationGenreCatalog
import de.entenmedia.entenmusic.profile.LocalProfileStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Media-library session for background playback and Android Auto browsing.
 * All catalogue reads run on Dispatchers.IO; there is no polling or network scan.
 */
class PlaybackService : MediaLibraryService() {
    private var mediaLibrarySession: MediaLibrarySession? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var cachedDatabase: TrackDatabase? = null
    private var cachedProfileId: String? = null
    private var cachedRadioDatabase: RadioDatabase? = null
    private var cachedRadioProfileId: String? = null
    private val databaseMutex = Mutex()

    override fun onCreate() {
        super.onCreate()
        DiagnosticLog.record("PLAYBACK_SERVICE_CREATE")
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(AudioAttributes.DEFAULT, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
        val callback = object : MediaLibrarySession.Callback {
            override fun onGetLibraryRoot(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<MediaItem>> = asyncResult {
                LibraryResult.ofItem(
                    MediaItem.Builder()
                        .setMediaId(ROOT_ID)
                        .setMediaMetadata(
                            MediaMetadata.Builder()
                                .setTitle("EntenMusic")
                                .setIsBrowsable(true)
                                .setIsPlayable(false)
                                .build()
                        )
                        .build(),
                    params
                )
            }

            override fun onGetChildren(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                parentId: String,
                page: Int,
                pageSize: Int,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = asyncResult {
                // Keep the database lock for the complete read. A profile switch must
                // not close this helper between acquiring it and finishing the query.
                val children = if (
                    parentId == RADIO_ID ||
                    parentId == RADIO_FAVORITES_ID ||
                    parentId == RADIO_STATIONS_ID ||
                    parentId == RADIO_GENRES_ID ||
                    parentId.startsWith(RADIO_GENRE_PREFIX) ||
                    parentId.startsWith(RADIO_LIST_PREFIX)
                ) {
                    withActiveRadioDatabase { database ->
                        when (parentId) {
                            RADIO_ID -> listOf(
                                folderItem(RADIO_FAVORITES_ID, "Favoriten"),
                                folderItem(RADIO_STATIONS_ID, "Alle Sender"),
                                folderItem(RADIO_GENRES_ID, "Genres")
                            ) + database.getStationLists().map { list ->
                                folderItem("$RADIO_LIST_PREFIX${list.id}", list.name)
                            }
                            RADIO_FAVORITES_ID -> database.getStations().filter { it.isFavorite }.map(::radioItem)
                            RADIO_STATIONS_ID -> database.getStations().map(::radioItem)
                            RADIO_GENRES_ID -> RadioStationGenreCatalog.genres(database.getStations()).map { genre ->
                                folderItem("$RADIO_GENRE_PREFIX${Uri.encode(genre)}", genre)
                            }
                            else -> if (parentId.startsWith(RADIO_GENRE_PREFIX)) {
                                val genre = Uri.decode(parentId.removePrefix(RADIO_GENRE_PREFIX))
                                RadioStationGenreCatalog.filter(database.getStations(), genre).map(::radioItem)
                            } else {
                                val listId = parentId.removePrefix(RADIO_LIST_PREFIX).toLongOrNull()
                                val stationIds = listId?.let { id ->
                                    database.getStationLists().firstOrNull { it.id == id }?.stationIds
                                }.orEmpty()
                                database.getStations().filter { it.id in stationIds }.map(::radioItem)
                            }
                        }
                    }
                } else withActiveDatabase { database ->
                    when (parentId) {
                        ROOT_ID -> listOf(
                            folderItem(LIBRARY_ID, "Musikbibliothek"),
                            folderItem(PLAYLISTS_ID, "Playlists"),
                            folderItem(RADIO_ID, "Radio")
                        )
                        LIBRARY_ID -> database.getTracks().map(::trackItem)
                        PLAYLISTS_ID -> database.getPlaylists().map { playlist ->
                            folderItem(
                                MediaLibraryIds.playlistParentId(playlist.id),
                                playlist.name,
                                playlist.coverUri?.let(Uri::parse)
                            )
                        }
                        else -> MediaLibraryIds.playlistIdFromParent(parentId)
                            ?.let { id -> database.getTracksForPlaylist(id).map(::trackItem) }
                            ?: emptyList()
                    }
                }

                // Android Auto and Android Automotive OS do not support browse pagination.
                // Return the complete child list instead of slicing it by page/pageSize.
                LibraryResult.ofItemList(ImmutableList.copyOf(children), params)
            }
        }
        mediaLibrarySession = MediaLibrarySession.Builder(this, player, callback).build()
    }

    private suspend fun <T> withActiveDatabase(block: (TrackDatabase) -> T): T =
        withContext(Dispatchers.IO) {
            databaseMutex.withLock {
                val store = LocalProfileStore(this@PlaybackService)
                val profiles = store.getProfiles()
                val active = store.getActiveProfile()
                if (cachedProfileId != active.id) {
                    cachedDatabase?.close()
                    cachedDatabase = TrackDatabase(
                        this@PlaybackService,
                        active.id,
                        profiles.firstOrNull()?.id == active.id
                    )
                    cachedProfileId = active.id
                }
                block(requireNotNull(cachedDatabase))
            }
        }

    private suspend fun <T> withActiveRadioDatabase(block: (RadioDatabase) -> T): T =
        withContext(Dispatchers.IO) {
            databaseMutex.withLock {
                val store = LocalProfileStore(this@PlaybackService)
                val active = store.getActiveProfile()
                if (cachedRadioProfileId != active.id) {
                    cachedRadioDatabase?.close()
                    cachedRadioDatabase = RadioDatabase(this@PlaybackService, active.id)
                    cachedRadioProfileId = active.id
                }
                block(requireNotNull(cachedRadioDatabase))
            }
        }

    private fun radioItem(station: RadioStation): MediaItem =
        MediaItem.Builder()
            .setMediaId(RadioMediaId.forStation(station.id))
            .setUri(Uri.parse(station.streamUrl))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(station.name)
                    .setGenre(station.genre)
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .build()
            )
            .build()

    private fun folderItem(id: String, title: String, artworkUri: Uri? = null): MediaItem =
        MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtworkUri(artworkUri)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .build()
            )
            .build()

    private fun trackItem(track: LibraryTrack): MediaItem =
        MediaItem.Builder()
            .setMediaId("track:${Uri.encode(track.uri)}")
            .setUri(Uri.parse(track.uri))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .build()
            )
            .build()

    private fun <T> asyncResult(block: suspend () -> T): ListenableFuture<T> {
        val future = SettableFuture.create<T>()
        val job = serviceScope.launch {
            try {
                future.set(block())
            } catch (cancelled: CancellationException) {
                future.cancel(false)
                throw cancelled
            } catch (error: Exception) {
                DiagnosticLog.record("MEDIA_LIBRARY_REQUEST_FAILED", error.javaClass.simpleName)
                future.setException(error)
            }
        }
        // If a browser/controller no longer needs the result, stop its database work too.
        future.addListener({
            if (future.isCancelled) job.cancel()
        }, MoreExecutors.directExecutor())
        return future
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        mediaLibrarySession

    override fun onDestroy() {
        DiagnosticLog.record("PLAYBACK_SERVICE_DESTROY")
        serviceScope.cancel()
        // Wait for any synchronous catalogue read holding the mutex to finish
        // before closing its SQLiteOpenHelper. The cleanup job is intentionally
        // independent of serviceScope, which has just been cancelled.
        val cleanupJob = SupervisorJob()
        val cleanupScope = CoroutineScope(cleanupJob + Dispatchers.IO)
        cleanupScope.launch {
            try {
                databaseMutex.withLock {
                    cachedDatabase?.close()
                    cachedDatabase = null
                    cachedProfileId = null
                    cachedRadioDatabase?.close()
                    cachedRadioDatabase = null
                    cachedRadioProfileId = null
                }
            } finally {
                cleanupJob.cancel()
            }
        }
        mediaLibrarySession?.let { session ->
            session.player.release()
            session.release()
        }
        mediaLibrarySession = null
        super.onDestroy()
    }

    private companion object {
        const val ROOT_ID = "entenmusic-root"
        const val LIBRARY_ID = "entenmusic-library"
        const val PLAYLISTS_ID = "entenmusic-playlists"
        const val RADIO_ID = "entenmusic-radio"
        const val RADIO_FAVORITES_ID = "entenmusic-radio-favorites"
        const val RADIO_STATIONS_ID = "entenmusic-radio-stations"
        const val RADIO_GENRES_ID = "entenmusic-radio-genres"
        const val RADIO_GENRE_PREFIX = "entenmusic-radio-genre:"
        const val RADIO_LIST_PREFIX = "entenmusic-radio-list:"
    }
}
