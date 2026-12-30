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

/** One place inside a playlist on YouTube Music, used to plan updates without duplicates. */
data class RemotePlaylistPlace(val videoId: String, val setVideoId: String?)

/**
 * Difference between the local YouTube song ids and the songs currently in a YouTube Music
 * playlist.
 *
 * @property toAdd song ids to append, in the order of the local playlist
 * @property toRemove `(setVideoId, videoId)` pairs to remove from YouTube Music
 * @property unchanged number of songs already present once on YouTube Music
 */
data class PlaylistSyncPlan(
    val toAdd: List<String>,
    val toRemove: List<Pair<String, String>>,
    val unchanged: Int,
) {
    val hasChanges: Boolean get() = toAdd.isNotEmpty() || toRemove.isNotEmpty()
}

/** What happened when saving or updating a local playlist on YouTube Music. */
data class YouTubeUploadResult(
    val remoteId: String,
    val created: Boolean,
    val added: Int,
    val removed: Int,
    val skippedLocal: Int,
    val failed: Int,
    val renamed: Boolean = false,
)

/**
 * Plans how to update a YouTube Music playlist so it matches [localSongIds] without creating
 * duplicate playlists or duplicate entries:
 * - each distinct local YouTube song id is kept once if it is already on YouTube Music,
 * - songs that are no longer in the local playlist (or extra duplicate copies) are removed when
 *   YouTube provided a `setVideoId`,
 * - missing local songs are appended in local order.
 */
fun planPlaylistSync(
    localSongIds: List<String>,
    remotePlaces: List<RemotePlaylistPlace>,
): PlaylistSyncPlan {
    val desired = localSongIds.filter { it.isNotBlank() }.distinct()
    val desiredSet = desired.toSet()
    val kept = HashSet<String>()
    val toRemove = ArrayList<Pair<String, String>>()

    for (place in remotePlaces) {
        if (place.videoId in desiredSet && kept.add(place.videoId)) {
            continue
        }
        val setId = place.setVideoId
        if (!setId.isNullOrBlank()) {
            toRemove += setId to place.videoId
        }
    }

    val toAdd = desired.filter { it !in kept }
    return PlaylistSyncPlan(
        toAdd = toAdd,
        toRemove = toRemove,
        unchanged = kept.size,
    )
}

/**
 * Finds the matching playlist id among the user's YouTube Music library playlists by trimmed,
 * case-insensitive title. Used as a fallback when a local playlist has not been linked yet (or its
 * previous remote id no longer exists), so re-uploading the same playlist updates it instead of
 * creating a duplicate.
 */
fun findMatchingRemoteId(
    localName: String,
    candidates: List<Pair<String, String>>,
): String? {
    val wanted = localName.trim()
    if (wanted.isEmpty()) return null
    return candidates.firstOrNull { (id, name) ->
        id.isNotBlank() && name.trim().equals(wanted, ignoreCase = true)
    }?.first
}
