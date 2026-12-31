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
package de.entenmusic.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.entenmusic.playback.PlayableSong
import de.entenmusic.playback.KnownSongs
import de.entenmusic.playback.SongIds
import de.entenmusic.playback.serverSongUri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import me.knighthat.kreate3.database.repository.RemoteSong
import me.knighthat.kreate3.preferences.Preferences
import me.knighthat.kreate3.provider.opensubsonic.OpenSubsonicProvider
import me.knighthat.kreate3.provider.youtube.YouTubeItem
import me.knighthat.kreate3.provider.youtube.YouTubeProvider
import me.knighthat.kreate3.provider.youtube.YouTubeSearchFilter

/** A song found by the search: what plays, what is stored when it does, and its cover. */
class SearchHit(val playable: PlayableSong, val remote: RemoteSong, val cover: String)

sealed interface SearchState {
    data object Idle : SearchState
    data object Loading : SearchState
    /** @property note what went wrong with one source while the other answered, `null` when nothing did */
    data class Done(val songs: List<SearchHit>, val note: String? = null) : SearchState
    data class Failed(val reason: String?) : SearchState
}

/** Where a search looks. */
enum class SearchSource { ALL, YOUTUBE, SERVER }

/**
 * The search of the home screen. It lives with the activity, not with the home screen: opening a
 * song shows the player instead of the home screen, and on the way back the result is still there.
 */
class SearchViewModel(
    private val provider: YouTubeProvider,
    private val server: OpenSubsonicProvider,
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _state = MutableStateFlow<SearchState>(SearchState.Idle)
    val state: StateFlow<SearchState> = _state.asStateFlow()

    private val _source = MutableStateFlow(SearchSource.ALL)

    /** Which sources are asked. Only [SearchSource.YOUTUBE] counts while the server is off. */
    val source: StateFlow<SearchSource> = _source.asStateFlow()

    private var job: Job? = null

    fun setSource(value: SearchSource) {
        if (_source.value == value) return
        _source.value = value
        if (_query.value.isNotBlank()) search()
    }

    fun setQuery(text: String) {
        _query.value = text
        // An emptied field brings the home offers back
        if (text.isBlank()) {
            job?.cancel()
            _state.value = SearchState.Idle
        }
    }

    fun search() {
        val text = _query.value.trim()
        if (text.isEmpty()) return
        job?.cancel()
        job = viewModelScope.launch {
            _state.value = SearchState.Loading
            _state.value = try {
                val serverOn = Preferences.OPEN_SUBSONIC_ENABLED.value
                val wantYouTube = !serverOn || _source.value != SearchSource.SERVER
                val wantServer = serverOn && _source.value != SearchSource.YOUTUBE
                coroutineScope {
                    val fromServer = async { if (wantServer) serverHits(text) else Result.success(emptyList()) }
                    val fromYouTube = async { if (wantYouTube) youTubeHits(text) else Result.success(emptyList()) }
                    val own = fromServer.await()
                    val web = fromYouTube.await()
                    // One source failing is told next to the other one's songs, both failing is a failure
                    if (own.isFailure && web.isFailure) {
                        SearchState.Failed((web.exceptionOrNull() ?: own.exceptionOrNull())?.message)
                    } else {
                        SearchState.Done(
                            // The person's own library first
                            own.getOrDefault(emptyList()) + web.getOrDefault(emptyList()),
                            own.exceptionOrNull()?.let { "Eigener Server: ${it.message ?: it.javaClass.simpleName}" },
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SearchState.Failed(e.message)
            }
        }
    }

    private suspend fun youTubeHits(text: String): Result<List<SearchHit>> = try {
        Result.success(
            provider.search(text, YouTubeSearchFilter.SONGS).items
                .filterIsInstance<YouTubeItem.SongItem>()
                .map { item ->
                    val song = item.song.song
                    SearchHit(
                        PlayableSong(
                            id = song.id,
                            title = song.name ?: song.id,
                            artists = item.song.artists.mapNotNull { it.name },
                        ),
                        item.song,
                        // The song's own cover, else the picture YouTube has of its video
                        song.thumbnail?.toString() ?: "https://i.ytimg.com/vi/${song.id}/hqdefault.jpg",
                    )
                },
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private suspend fun serverHits(text: String): Result<List<SearchHit>> = try {
        Result.success(
            server.searchLibrary(text, songs = SERVER_SONGS, albums = 0, artists = 0)?.songs.orEmpty().map { remote ->
                val song = remote.song
                // Its id carries the source, so it is never taken for a YouTube song
                val own = remote.copy(song = song.copy(id = SongIds.forServer(song.id)))
                KnownSongs.put(own)
                SearchHit(
                    PlayableSong(
                        id = own.song.id,
                        title = song.name ?: song.id,
                        artists = remote.artists.mapNotNull { it.name },
                        artwork = song.thumbnail,
                        uri = serverSongUri(song.id),
                    ),
                    own,
                    song.thumbnail?.toString().orEmpty(),
                )
            },
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private companion object {
        const val SERVER_SONGS = 25
    }
}
