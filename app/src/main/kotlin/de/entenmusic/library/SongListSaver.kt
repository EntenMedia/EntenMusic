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

import de.entenmusic.device.DeviceSong
import me.knighthat.kreate3.database.model.Artist
import me.knighthat.kreate3.database.model.Song
import me.knighthat.kreate3.database.model.UserPlaylist
import me.knighthat.kreate3.database.repository.ArtistRepository
import me.knighthat.kreate3.database.repository.PlaylistRepository
import me.knighthat.kreate3.database.repository.SongRepository
import me.knighthat.kreate3.database.repository.UserSongRepository
import me.knighthat.kreate3.model.Origin
import kotlin.time.Duration.Companion.milliseconds

/**
 * Makes playlists out of lists of songs: of the library, of a smart list, of the music on the
 * device. A playlist only links to stored songs, so a song of the device is stored first (with a
 * library entry) and plays afterwards from the playlist like it does from the device page.
 */
class SongListSaver(
    private val songs: SongRepository,
    private val artists: ArtistRepository,
    private val userSongs: UserSongRepository,
    private val playlists: PlaylistRepository,
) {

    /** Stores the files in the database and the user's library, left as they are when they are there already. */
    suspend fun adopt(files: List<DeviceSong>): AdoptResult {
        var stored = 0
        var firstError: String? = null
        for (file in files) {
            try {
                val id = file.playable().id
                songs.save(Song(id = id, origin = Origin.LOCAL, name = file.title, duration = file.durationMs.milliseconds))
                if (file.artist.isNotEmpty()) {
                    val artist = Artist(id = "file-artist:" + file.artist.lowercase(), origin = Origin.LOCAL, name = file.artist)
                    artists.save(artist)
                    songs.linkArtist(id, artist.id)
                }
                userSongs.update(id) { it }
                stored++
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // One file that doesn't go in must not keep the others out
                if (firstError == null) firstError = e.message ?: e.javaClass.simpleName
                de.entenmusic.debuglog.DebugLog.w("Device", "adopt failed for ${file.title}: $e") // DEBUGLOG-TEMP
            }
        }
        return AdoptResult(stored, firstError)
    }

    /** How many files went into the library, and what the first one that didn't go in complained about. */
    data class AdoptResult(val stored: Int, val firstError: String?)

    /** A new playlist [name] with [songIds] in this order, returns how many went in. */
    suspend fun save(name: String, songIds: List<String>): Int {
        val id = playlists.save(UserPlaylist(origin = Origin.YOUTUBE, name = name))
        return songIds.distinct().count { playlists.addSong(id, it) }
    }

    /** A new playlist of the music files [files], stored first. */
    suspend fun saveFiles(name: String, files: List<DeviceSong>): Int {
        adopt(files)
        return save(name, files.map { it.playable().id })
    }
}
