package de.entenmedia.entenmusic

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.LibraryResult
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import de.entenmedia.entenmusic.data.LibraryTrack
import de.entenmedia.entenmusic.data.TrackDatabase
import de.entenmedia.entenmusic.profile.LocalProfileStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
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

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this).build()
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
                val database = activeDatabase()
                val children = when (parentId) {
                    ROOT_ID -> buildList {
                        add(folderItem(LIBRARY_ID, "Musikbibliothek"))
                        database.getPlaylists().forEach { playlist ->
                            add(folderItem(playlistId(playlist.id), playlist.name))
                        }
                    }
                    LIBRARY_ID -> database.getTracks().map(::trackItem)
                    else -> parentId.removePrefix(PLAYLIST_PREFIX).toLongOrNull()
                        ?.let { id -> database.getTracksForPlaylist(id).map(::trackItem) }
                        ?: emptyList()
                }
                val start = (page.toLong() * pageSize).coerceAtMost(children.size.toLong()).toInt()
                val end = (start + pageSize).coerceAtMost(children.size)
                LibraryResult.ofItemList(
                    ImmutableList.copyOf(children.subList(start, end)),
                    params
                )
            }
        }
        mediaLibrarySession = MediaLibrarySession.Builder(this, player, callback).build()
    }

    private suspend fun activeDatabase(): TrackDatabase = withContext(Dispatchers.IO) {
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
        requireNotNull(cachedDatabase)
    }

    private fun folderItem(id: String, title: String): MediaItem =
        MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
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

    private fun playlistId(id: Long) = PLAYLIST_PREFIX + id

    private fun <T> asyncResult(block: suspend () -> T): ListenableFuture<T> {
        val future = SettableFuture.create<T>()
        serviceScope.launch {
            try {
                future.set(block())
            } catch (error: Throwable) {
                future.setException(error)
            }
        }
        return future
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        mediaLibrarySession

    override fun onDestroy() {
        serviceScope.cancel()
        cachedDatabase?.close()
        cachedDatabase = null
        cachedProfileId = null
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
        const val PLAYLIST_PREFIX = "playlist:"
    }
}
