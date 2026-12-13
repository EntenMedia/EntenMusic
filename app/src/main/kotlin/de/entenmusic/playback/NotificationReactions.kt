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

import android.os.Bundle
import androidx.media3.session.CommandButton
import androidx.media3.session.SessionCommand
import com.google.common.collect.ImmutableList
import de.entenmusic.library.SongStore
import kotlinx.coroutines.flow.first
import me.knighthat.kreate3.database.model.UserSong
import me.knighthat.kreate3.database.model.UserSongView
import me.knighthat.kreate3.database.repository.UserSongRepository
import me.knighthat.kreate3.provider.youtube.YouTubeProvider
import kotlin.time.Clock
import kotlin.time.Instant

/** The command of the heart in the notification and on the lock screen. */
internal const val COMMAND_LIKE = "de.entenmusic.LIKE"

/** The command of the "not this one" button next to it. */
internal const val COMMAND_DISLIKE = "de.entenmusic.DISLIKE"

/**
 * The buttons that mark the song that plays as a favorite or as not liked, shown in the media
 * notification, and what they do. Same marks as the heart of the player: a like is the time it was
 * given, a dislike the same time with a minus.
 */
internal class NotificationReactions(
    private val songs: UserSongRepository,
    private val store: SongStore,
    private val youTube: YouTubeProvider,
) {

    /** The two buttons for [song], none for a song without an id or with none stored yet shown as unmarked. */
    fun buttons(song: UserSongView?, likeName: String, dislikeName: String): ImmutableList<CommandButton> {
        val liked = song?.likedAt
        val favorite = liked != null && liked.toEpochMilliseconds() >= 0
        val disliked = liked != null && liked.toEpochMilliseconds() < 0
        return ImmutableList.of(
            CommandButton.Builder(if (favorite) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED)
                .setDisplayName(likeName)
                .setSessionCommand(SessionCommand(COMMAND_LIKE, Bundle.EMPTY))
                .build(),
            CommandButton.Builder(if (disliked) CommandButton.ICON_THUMB_DOWN_FILLED else CommandButton.ICON_THUMB_DOWN_UNFILLED)
                .setDisplayName(dislikeName)
                .setSessionCommand(SessionCommand(COMMAND_DISLIKE, Bundle.EMPTY))
                .build(),
        )
    }

    /** Marks or unmarks [songId]; the second press of the same button takes the mark away. */
    suspend fun toggle(songId: String, like: Boolean) {
        val liked = songs.find(songId).first()?.likedAt
        val favorite = liked != null && liked.toEpochMilliseconds() >= 0
        val disliked = liked != null && liked.toEpochMilliseconds() < 0
        val now = Clock.System.now()
        val target: Instant? = if (like) {
            if (favorite) null else now
        } else {
            if (disliked) null else Instant.fromEpochMilliseconds(-now.toEpochMilliseconds())
        }
        val mark = { it: UserSong -> it.copy(likedAt = target) }
        songs.update(songId, mark)
        // A song of a search or a chart may not be stored yet, then it is stored and marked again
        if (target != null && songs.find(songId).first()?.likedAt == null && SongIds.isYouTube(songId)) {
            val remote = youTube.songDetails(songId) ?: return
            store.store(remote)
            songs.update(songId, mark)
        }
    }
}
