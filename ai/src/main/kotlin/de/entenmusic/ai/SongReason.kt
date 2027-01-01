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
package de.entenmusic.ai

/**
 * What the user's own listening says about a song. [plays] counts the earlier plays of this song,
 * [artistPlays] those of its artists in the last 30 days, this song included.
 */
data class SongReason(
    val favorite: Boolean,
    val liked: Boolean,
    val plays: Int,
    /** Days since the last earlier play, `null` when there is none. */
    val daysSinceLast: Int?,
    val artistPlays: Int,
) {

    val isNew: Boolean
        get() = plays == 0

    companion object {

        private const val DAY_MILLIS = 86_400_000L

        /** The play that runs now is already in the history, so the youngest minutes don't count. */
        private const val RUNNING_MILLIS = 15 * 60_000L

        fun of(
            track: Track,
            listens: List<Listen>,
            nowMillis: Long,
            favorites: List<Track>,
            likedIds: Set<String>,
        ): SongReason {
            val earlier = listens.filter {
                it.playedSeconds >= TasteProfile.MIN_PLAY_SECONDS && nowMillis - it.atMillis > RUNNING_MILLIS
            }
            val same = earlier.filter { it.track.id == track.id || it.track.key == track.key }
            val artists = track.artistKeys.toSet()
            return SongReason(
                favorite = favorites.any { it.id == track.id || it.key == track.key },
                liked = track.id in likedIds,
                plays = same.size,
                daysSinceLast = same.maxOfOrNull { it.atMillis }?.let { ((nowMillis - it) / DAY_MILLIS).toInt() },
                artistPlays = earlier.count {
                    nowMillis - it.atMillis <= 30 * DAY_MILLIS && it.track.artistKeys.any(artists::contains)
                },
            )
        }
    }
}
