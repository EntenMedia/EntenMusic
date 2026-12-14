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

import me.knighthat.kreate3.database.repository.ArtistRepository
import me.knighthat.kreate3.database.repository.RemoteSong
import me.knighthat.kreate3.database.repository.SongRepository

/**
 * Puts a song from YouTube Music into the database, so a playlist can hold it, and into the
 * user's library. A playlist only links to stored songs.
 */
class SongStore(
    private val songs: SongRepository,
    private val artists: ArtistRepository,
    private val userSongs: me.knighthat.kreate3.database.repository.UserSongRepository,
    private val albums: me.knighthat.kreate3.database.repository.AlbumRepository,
) {

    /**
     * Stores the song with its artists. Its album is not stored here, the song is kept without
     * one until the album is.
     */
    suspend fun store(remote: RemoteSong) {
        remote.artists.forEach { artists.save(it) }
        songs.save(remote.song.copy(albumId = null, albumPosition = null))
        remote.artists.forEach { songs.linkArtist(remote.song.id, it.id) }
        // The library lists the user's own entries, without one a stored song stays out of it
        // until it is played; left as it is when there is one
        userSongs.update(remote.song.id) { it }
    }

    /**
     * Stores the songs of one album with the album itself, so the library can list them as an album.
     * The album is stored first, a song links only to a stored album.
     */
    suspend fun storeAlbum(remotes: List<RemoteSong>, albumId: String, name: String, thumbnail: String?) {
        albums.save(
            me.knighthat.kreate3.database.model.Album(
                id = albumId,
                origin = me.knighthat.kreate3.model.Origin.YOUTUBE,
                name = name.ifBlank { null },
                thumbnail = thumbnail?.let(android.net.Uri::parse),
                artists = remotes.firstOrNull()?.artists?.mapNotNull { it.name }?.takeIf { it.isNotEmpty() },
            ),
        )
        remotes.forEachIndexed { index, remote ->
            remote.artists.forEach { artists.save(it) }
            songs.save(remote.song.copy(albumId = albumId, albumPosition = remote.song.albumPosition ?: (index + 1)))
            remote.artists.forEach { songs.linkArtist(remote.song.id, it.id) }
            userSongs.update(remote.song.id) { it }
        }
    }
}
