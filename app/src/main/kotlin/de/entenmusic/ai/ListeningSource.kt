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

import me.knighthat.kreate3.database.model.PlayPeriod
import me.knighthat.kreate3.database.repository.HistoryRepository
import me.knighthat.kreate3.database.repository.UserSongRepository
import me.knighthat.kreate3.model.Origin
import kotlin.time.Instant

/**
 * The listens of the active user, read from their own history. Radio is not in it: the app does not
 * record radio as a listen, so it never reaches the statistics or the recommendations.
 */
class ListeningSource(
    private val history: HistoryRepository,
    private val userSongs: UserSongRepository,
) {

    /** Listens from [from] until [until], the newest first. */
    suspend fun listens(from: Instant, until: Instant): List<Listen> {
        // Plays of songs without a library entry are not listed: earlier plays get theirs now
        try {
            userSongs.adoptPlayedSongs()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            // The plays are read as they are
        }
        return history.listPlays(
            periods = listOf(PlayPeriod(from, until)),
            origins = emptySet<Origin>(),
            newestFirst = true,
        ).mapNotNull { it.toListen() }
    }

    /** The active user's favorited songs (hearts), mapped to AI tracks. */
    suspend fun likedTracks(): List<Track> = try {
        userSongs.listLiked(emptySet()).mapNotNull { it.toTrack() }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }

    /** IDs of songs the active user disliked (thumbs down). */
    suspend fun dislikedIds(): Set<String> = try {
        userSongs.listDislikedIds()
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        emptySet()
    }
}
