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

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import de.entenmusic.library.RemoteKind
import de.entenmusic.library.RemoteNavigator
import de.entenmusic.library.SongStore
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.knighthat.kreate3.provider.youtube.YouTubeProvider

/**
 * "Open with": audio files and links to YouTube Music that other apps hand to EntenMusic. What
 * arrives is untrusted, so a link goes through [MusicLinks] and a file is only played when it is a
 * `content://` address that the system itself granted, never a `file://` path.
 */
class OpenWith(
    private val context: Context,
    private val youTube: YouTubeProvider,
    private val store: SongStore,
    private val player: PlayerConnection,
    private val navigator: RemoteNavigator,
) {

    /** Handles [intent] when it is a VIEW of a file or a link, returns whether it was one. */
    suspend fun handle(intent: Intent?): Boolean {
        if (intent?.action != Intent.ACTION_VIEW) return false
        val data = intent.data ?: return false
        return when (data.scheme) {
            ContentResolver.SCHEME_CONTENT -> playFile(data)
            "https" -> openLink(MusicLinks.parseShared(data.toString()))
            else -> false
        }
    }

    /** Opens the YouTube Music link in [text], for example from the clipboard. Whether it was one. */
    suspend fun openText(text: String?): Boolean = openLink(MusicLinks.parseShared(text))

    private suspend fun openLink(link: MusicLink?): Boolean {
        when (link) {
            null -> return false
            is MusicLink.Playlist -> navigator.open(RemoteKind.PLAYLIST, link.id, "", null)
            is MusicLink.Album -> navigator.open(RemoteKind.ALBUM, link.browseId, "", null)
            is MusicLink.Song -> {
                val remote = try {
                    youTube.songDetails(link.id)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                val song = if (remote != null) {
                    try {
                        store.store(remote)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // It still plays, only the history misses it
                    }
                    PlayableSong(
                        id = remote.song.id,
                        title = remote.song.name ?: remote.song.id,
                        artists = remote.artists.mapNotNull { it.name },
                    )
                } else {
                    // The details are not reachable, the song itself still plays by its id
                    PlayableSong(id = link.id, title = link.id, artists = emptyList())
                }
                player.play(listOf(song), 0)
            }
        }
        return true
    }

    private suspend fun playFile(uri: Uri): Boolean {
        val type = context.contentResolver.getType(uri)
        if (type != null && !type.startsWith("audio/") && type != "application/ogg") return false

        val song = withContext(Dispatchers.IO) { describe(uri) }
        player.play(listOf(song), 0)
        return true
    }

    /** Title and artist from the file's tags, the file's name when it has none. */
    private fun describe(uri: Uri): PlayableSong {
        var title: String? = null
        var artist: String? = null
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
        } catch (_: Exception) {
            // Without tags the name is shown
        } finally {
            retriever.release()
        }
        val name = try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
        val shownTitle = title?.takeIf { it.isNotBlank() }
            ?: name?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }
            ?: "?"
        return PlayableSong(
            id = FILE_PREFIX + hash(uri.toString()),
            title = shownTitle.take(200),
            artists = listOfNotNull(artist?.takeIf { it.isNotBlank() }?.take(200)),
            uri = uri,
        )
    }

    private fun hash(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).take(12)
            .joinToString("") { "%02x".format(it) }

    companion object {
        /** Ids of local files start with this, they are no YouTube ids. */
        const val FILE_PREFIX = SongIds.FILE_PREFIX
    }
}
