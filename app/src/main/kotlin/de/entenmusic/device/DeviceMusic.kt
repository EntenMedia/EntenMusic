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

import android.content.ContentResolver
import android.content.ContentUris
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import de.entenmusic.playback.PlayableSong
import de.entenmusic.playback.SongIds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A song file of the device, found by the system's media scan. */
data class DeviceSong(
    val mediaId: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val uri: Uri,
) {
    /** What the player is given: the id carries the source (`file:`), the address is the system's own `content://`. */
    fun playable() = PlayableSong(
        id = SongIds.FILE_PREFIX + "ms" + mediaId,
        title = title,
        artists = if (artist.isEmpty()) emptyList() else listOf(artist),
        uri = uri,
    )

    /** Whether [query] is part of title, artist or album, whatever the case. */
    fun matches(query: String): Boolean {
        val q = query.trim()
        return q.isEmpty() || title.contains(q, ignoreCase = true) ||
            artist.contains(q, ignoreCase = true) || album.contains(q, ignoreCase = true)
    }
}

/** Reads the music the system knows of from the media store; needs the permission to read audio. */
object DeviceMusic {

    /** Shorter files are sounds (ringtones, voice notes), not music. */
    private const val MIN_DURATION_MS = 30_000L

    /** The permission that lets the app list audio files, it depends on the Android version. */
    val permission: String
        get() = if (Build.VERSION.SDK_INT >= 33) android.Manifest.permission.READ_MEDIA_AUDIO
        else android.Manifest.permission.READ_EXTERNAL_STORAGE

    private val collection: Uri
        get() = if (Build.VERSION.SDK_INT >= 29) MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

    /** The address of the file of a song id [SongIds.FILE_PREFIX]ms<n>, `null` for any other id. */
    fun uriOf(songId: String): Uri? {
        val number = songId.removePrefix(SongIds.FILE_PREFIX + "ms").takeIf { songId.startsWith(SongIds.FILE_PREFIX + "ms") }
            ?.toLongOrNull() ?: return null
        return ContentUris.withAppendedId(collection, number)
    }

    suspend fun list(resolver: ContentResolver): List<DeviceSong> = withContext(Dispatchers.IO) {
        val collection = if (Build.VERSION.SDK_INT >= 29) MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= ?"
        val found = ArrayList<DeviceSong>()
        resolver.query(
            collection, projection, selection, arrayOf(MIN_DURATION_MS.toString()),
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC",
        )?.use { cursor ->
            val id = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val title = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artist = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val album = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val duration = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            while (cursor.moveToNext()) {
                val mediaId = cursor.getLong(id)
                found += DeviceSong(
                    mediaId = mediaId,
                    title = cursor.getString(title).orEmpty().ifBlank { "?" },
                    // The store writes "<unknown>" where a file has no tag
                    artist = cursor.getString(artist).orEmpty().takeUnless { it == MediaStore.UNKNOWN_STRING }.orEmpty(),
                    album = cursor.getString(album).orEmpty().takeUnless { it == MediaStore.UNKNOWN_STRING }.orEmpty(),
                    durationMs = cursor.getLong(duration),
                    uri = ContentUris.withAppendedId(collection, mediaId),
                )
            }
        }
        found
    }
}
