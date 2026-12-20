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

import kotlinx.coroutines.flow.map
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
    private val userAlbums: me.knighthat.kreate3.database.repository.UserAlbumRepository,
    private val userArtists: me.knighthat.kreate3.database.repository.UserArtistRepository,
) {

    /** Whether the album is bookmarked in the app's own library, no YouTube sign-in needed. */
    fun albumKept(albumId: String): kotlinx.coroutines.flow.Flow<Boolean> =
        userAlbums.find(albumId).map { it?.bookmarkedAt != null }

    /** Whether the artist is followed in the app's own library. */
    fun artistKept(artistId: String): kotlinx.coroutines.flow.Flow<Boolean> =
        userArtists.find(artistId).map { it?.followSince != null }

    /** Puts a stored album into the library as a bookmark, or takes the bookmark away. */
    suspend fun keepAlbum(albumId: String, keep: Boolean) {
        if (keep) {
            val now = kotlin.time.Clock.System.now()
            userAlbums.update(albumId) { it.copy(bookmarkedAt = now) }
        } else {
            userAlbums.syncBookmark(albumId, false)
        }
    }

    /** Follows the artist in the app's own library, or stops following. */
    suspend fun keepArtist(artist: me.knighthat.kreate3.database.model.Artist, keep: Boolean) {
        if (keep) {
            artists.save(artist)
            val now = kotlin.time.Clock.System.now()
            userArtists.update(artist.id) { it.copy(followSince = now) }
        } else {
            userArtists.syncFollow(artist.id, false)
        }
    }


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
        // The album belongs to the library once its songs do
        userAlbums.update(albumId) { it }
        remotes.forEachIndexed { index, remote ->
            remote.artists.forEach { artists.save(it) }
            songs.save(remote.song.copy(albumId = albumId, albumPosition = remote.song.albumPosition ?: (index + 1)))
            remote.artists.forEach { songs.linkArtist(remote.song.id, it.id) }
            userSongs.update(remote.song.id) { it }
        }
    }
}
