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

import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import kotlinx.coroutines.flow.first
import me.knighthat.kreate3.database.model.Song
import me.knighthat.kreate3.database.repository.HistoryRepository
import me.knighthat.kreate3.database.repository.PlaylistRepository
import me.knighthat.kreate3.database.repository.SongRepository

/**
 * What a car (Android Auto) or another app sees of the library: the playlists and the songs played
 * last, from the database. Only stored songs are in it, songs of the search that were never played
 * or added are not.
 */
class BrowseLibrary(
    private val playlists: PlaylistRepository,
    private val history: HistoryRepository,
    private val songs: SongRepository,
    private val userSongs: me.knighthat.kreate3.database.repository.UserSongRepository,
    private val strings: BrowseStrings,
) {

    /** The texts of the folders. */
    class BrowseStrings(val playlists: String, val recent: String, val liked: String)

    fun root(): MediaItem = folder(BrowseNode.Root, "EntenMusic")

    /** The item of [id], `null` when there is none. */
    suspend fun item(id: String): MediaItem? = when (val node = BrowseNode.parse(id)) {
        BrowseNode.Root -> root()
        BrowseNode.Playlists -> folder(node, strings.playlists)
        BrowseNode.Recent -> folder(node, strings.recent)
        BrowseNode.Liked -> folder(node, strings.liked)
        is BrowseNode.Playlist -> playlists.find(node.playlistId).first()?.let { folder(node, it.name) }
        is BrowseNode.Song -> songs.find(node.songId).first()?.let { browseItem(node.list, it) }
        null -> null
    }

    /** What is in the folder [id], `null` when it is none that holds items. */
    suspend fun children(id: String): List<MediaItem>? = when (val node = BrowseNode.parse(id)) {
        BrowseNode.Root -> listOf(
            folder(BrowseNode.Playlists, strings.playlists),
            folder(BrowseNode.Recent, strings.recent),
            folder(BrowseNode.Liked, strings.liked),
        )

        BrowseNode.Playlists ->
            playlists.list().map { folder(BrowseNode.Playlist(it.id), it.name) }

        BrowseNode.Recent -> recentSongs().map { browseItem(null, it) }
        BrowseNode.Liked -> likedSongs().map { browseItem(BrowseNode.Song.LIKED_LIST, it) }
        is BrowseNode.Playlist ->
            playlists.songsInOrder(node.playlistId).first().map { browseItem(node.playlistId, it) }

        is BrowseNode.Song, null -> null
    }

    /**
     * The queue to play when the song [id] is tapped: its whole list, starting at it.
     *
     * @return the songs and the position of the tapped one, `null` when [id] is no song
     */
    suspend fun queue(id: String): Pair<List<MediaItem>, Int>? {
        val node = BrowseNode.parse(id) as? BrowseNode.Song ?: return null
        val list = when (node.list) {
            null -> recentSongs()
            BrowseNode.Song.LIKED_LIST -> likedSongs()
            else -> playlists.songsInOrder(node.list).first()
        }

        val items = list.map { queued(it) }
        val index = items.indexOfFirst { it.mediaId == node.songId }
        // The song left the list since it was shown: it plays alone
        if (index < 0) return songs.find(node.songId).first()?.let { listOf(queued(it)) to 0 }
        return items to index
    }

    /** The songs of a playlist as a queue, for the alarm. Empty when the playlist is gone or empty. */
    suspend fun playlistQueue(playlistId: Long): List<MediaItem> =
        playlists.songsInOrder(playlistId).first().map { queued(it) }

    private suspend fun likedSongs(): List<Song> =
        userSongs.listLiked(emptySet()).mapNotNull { songs.find(it.songId).first() }

    private suspend fun recentSongs(): List<Song> =
        history.recentPlays(RECENT_LIMIT).first()
            .map { it.songId }
            .distinct()
            .mapNotNull { songs.find(it).first() }

    private fun folder(node: BrowseNode, title: String) = MediaItem.Builder()
        .setMediaId(node.id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                .build()
        )
        .build()

    private suspend fun browseItem(list: Long?, song: Song) = MediaItem.Builder()
        .setMediaId(BrowseNode.Song(list, song.id).id)
        .setMediaMetadata(metadata(song, artistsOf(song)))
        .build()

    /** A song of the queue: its id is the song's, which is what the player plays by. */
    private suspend fun queued(song: Song) = MediaItem.Builder()
        .setMediaId(song.id)
        .setUri(songUri(song.id))
        .setMediaMetadata(metadata(song, artistsOf(song)))
        .build()

    private suspend fun artistsOf(song: Song): String =
        songs.artistsOf(song.id).first().mapNotNull { it.name }.joinToString(", ")

    private fun metadata(song: Song, artist: String) = MediaMetadata.Builder()
        .setTitle(song.name ?: song.id)
        .setArtist(artist)
        .setIsBrowsable(false)
        .setIsPlayable(true)
        .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
        .build()

    private companion object {
        const val RECENT_LIMIT = 50
    }
}
