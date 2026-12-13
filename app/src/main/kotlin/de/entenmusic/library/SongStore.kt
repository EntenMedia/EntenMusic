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
}
