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

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import me.knighthat.kreate3.database.model.PeriodPlay
import me.knighthat.kreate3.database.model.PlayPeriod
import me.knighthat.kreate3.database.repository.HistoryRepository
import me.knighthat.kreate3.database.repository.UserSongRepository
import me.knighthat.kreate3.model.Origin
import kotlin.time.Instant

/** What the listening history shows: [plays] the newest first, [failed] when it could not be read. */
data class HistoryState(
    val plays: List<PeriodPlay> = emptyList(),
    val loading: Boolean = true,
    val failed: String? = null,
)

/** The listening history of the device, the newest plays first. */
class HistoryViewModel(
    private val history: HistoryRepository,
    private val userSongs: UserSongRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(HistoryState())
    val state: StateFlow<HistoryState> = _state.asStateFlow()

    init {
        refresh()
    }

    /** Returns when a play was added or changed, or after the safety wait, whichever comes first. */
    suspend fun awaitChange() {
        kotlinx.coroutines.withTimeoutOrNull(30_000L) {
            history.recentPlays(1).drop(1).first()
            kotlinx.coroutines.delay(400L)
        }
    }

    fun refresh() {
        viewModelScope.launch {
            try {
                // Plays of songs without a library entry are not listed until they get theirs
                runCatching { userSongs.adoptPlayedSongs() }
                val plays = history.listPlays(
                    periods = listOf(PlayPeriod(Instant.fromEpochMilliseconds(0), Instant.fromEpochMilliseconds(System.currentTimeMillis()))),
                    origins = emptySet<Origin>(),
                    newestFirst = true,
                ).filter { !it.song.name.isNullOrBlank() }.take(MAX_PLAYS)
                _state.value = HistoryState(plays = plays, loading = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = HistoryState(loading = false, failed = e.message ?: e.javaClass.simpleName)
            }
        }
    }

    private companion object {
        /** Older plays are not shown, a long list is slow and nobody scrolls that far. */
        const val MAX_PLAYS = 1000
    }
}
