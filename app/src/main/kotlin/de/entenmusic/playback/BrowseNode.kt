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

/**
 * The places of the library a car or another app can browse. The ids are what the browser sends
 * back when it opens or plays one, so [parse] must read what [id] wrote.
 *
 * A song in a list carries the list it was tapped in, so playing it queues the whole list from
 * there on. [RECENT] is the list of the songs played last.
 */
sealed interface BrowseNode {

    val id: String

    data object Root : BrowseNode {
        override val id = "root"
    }

    data object Playlists : BrowseNode {
        override val id = "playlists"
    }

    data object Recent : BrowseNode {
        override val id = "recent"
    }

    /** The songs the person gave a thumb up. */
    data object Liked : BrowseNode {
        override val id = "liked"
    }

    data class Playlist(val playlistId: Long) : BrowseNode {
        override val id = "playlist/$playlistId"
    }

    /** @property list the playlist the song is shown in, `null` for the recent songs */
    data class Song(val list: Long?, val songId: String) : BrowseNode {
        override val id = "song/${list ?: RECENT_LIST}/$songId"

        companion object {
            /** The list id of the liked songs, no playlist has a negative one. */
            const val LIKED_LIST = -1L
        }
    }

    companion object {
        private const val RECENT_LIST = "recent"

        /** `null` for an id that is none of these. */
        fun parse(id: String): BrowseNode? = when {
            id == Root.id -> Root
            id == Playlists.id -> Playlists
            id == Recent.id -> Recent
            id == Liked.id -> Liked
            id.startsWith("playlist/") ->
                id.removePrefix("playlist/").toLongOrNull()?.let(::Playlist)

            id.startsWith("song/") -> {
                val parts = id.removePrefix("song/").split('/', limit = 2)
                val list = parts.firstOrNull()
                val songId = parts.getOrNull(1)
                when {
                    songId.isNullOrEmpty() || list == null -> null
                    list == RECENT_LIST -> Song(null, songId)
                    else -> list.toLongOrNull()?.let { Song(it, songId) }
                }
            }

            else -> null
        }
    }
}
