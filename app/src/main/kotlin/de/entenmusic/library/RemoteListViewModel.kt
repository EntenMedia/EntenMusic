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
import de.entenmusic.playback.PlayableSong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.knighthat.kreate3.database.model.Album
import me.knighthat.kreate3.provider.youtube.YouTubeItem
import me.knighthat.kreate3.database.repository.RemoteSong
import me.knighthat.kreate3.provider.youtube.PlaylistPrivacy
import me.knighthat.kreate3.provider.youtube.YouTubeProvider

/** One place of the list: the song and, in a playlist of YouTube, the id that names the place. */
data class RemoteEntry(val remote: RemoteSong, val setVideoId: String? = null)

/**
 * The songs of a playlist, album or artist of YouTube Music, shown before anything plays.
 *
 * @property editable the signed in user owns the playlist and may change it
 * @property saved whether it is in the user's library, `null` when that is not known or not asked
 */
data class RemoteListState(
    val loading: Boolean = true,
    val entries: List<RemoteEntry> = emptyList(),
    val error: String? = null,
    val description: String? = null,
    val summary: String? = null,
    val editable: Boolean = false,
    val saved: Boolean? = null,
    val privacy: PlaylistPrivacy? = null,
    val name: String? = null,
    val message: String? = null,
    /** How many songs show, `null` for all; an artist's page starts with the top five. */
    val songLimit: Int? = null,
    /** Whether the artist has more songs than are loaded. */
    val moreSongs: Boolean = false,
    /** The albums, singles and EPs of an artist, the top ones first. */
    val albums: List<Album> = emptyList(),
    val albumLimit: Int? = null,
    val moreAlbums: Boolean = false,
    val loadingMore: Boolean = false,
    /** The picture of the artist, when the page knows one. */
    val image: String? = null,
    /** Whether it is in the app's own library, without any YouTube sign-in. */
    val kept: Boolean = false,
) {
    val songs: List<RemoteSong> get() = entries.map { it.remote }
}

class RemoteListViewModel(
    private val youTube: YouTubeProvider,
    private val store: SongStore,
) : ViewModel() {

    private val _state = MutableStateFlow(RemoteListState())
    val state: StateFlow<RemoteListState> = _state.asStateFlow()

    private var loaded: String? = null
    private var kind: RemoteKind = RemoteKind.PLAYLIST
    private var id: String = ""

    // The id of the album's playlist, which is what saving an album needs
    private var albumPlaylistId: String? = null

    // The playlist of all the songs of the artist, for "show more"
    private var artistSongsPlaylist: String? = null

    private var title: String = ""
    private var image: String? = null
    private var artistModel: me.knighthat.kreate3.database.model.Artist? = null
    private var keptJob: kotlinx.coroutines.Job? = null

    /** Stores the songs, those of an album with the album. */
    private suspend fun storeAll(songs: List<RemoteSong>) {
        if (kind == RemoteKind.ALBUM) {
            try {
                store.storeAlbum(songs, id, title, image)
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Falls back to the songs alone
                de.entenmusic.debuglog.DebugLog.w("Album", "storing the album failed: $e") // DEBUGLOG-TEMP
            }
        }
        songs.forEach {
            try {
                store.store(it)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                de.entenmusic.debuglog.DebugLog.w("Album", "storing ${it.song.id} failed: $e") // DEBUGLOG-TEMP
            }
        }
    }

    fun load(kind: RemoteKind, id: String, title: String = "", image: String? = null) {
        this.title = title
        this.image = image
        val key = kind.name + ":" + id
        if (loaded == key) return
        loaded = key
        this.kind = kind
        this.id = id
        _state.value = RemoteListState()
        keptJob?.cancel()
        val keptFlow = when (kind) {
            RemoteKind.ALBUM -> store.albumKept(id)
            RemoteKind.ARTIST -> store.artistKept(id)
            else -> null
        }
        keptJob = keptFlow?.let { flow ->
            viewModelScope.launch {
                flow.collect { kept -> _state.update { it.copy(kept = kept) } }
            }
        }
        viewModelScope.launch {
            try {
                _state.value = when (kind) {
                    RemoteKind.ALBUM -> {
                        val page = youTube.albumPage(id)
                        albumPlaylistId = page?.playlistId
                        RemoteListState(
                            loading = false,
                            entries = page?.songs.orEmpty().map { RemoteEntry(it) },
                            description = page?.description,
                            saved = if (page?.playlistId != null) page.saved else null,
                        )
                    }
                    RemoteKind.ARTIST -> {
                        val page = youTube.artistPage(id)
                        artistSongsPlaylist = page?.songsPlaylistId
                        artistModel = page?.artist
                        val albums = page?.sections.orEmpty().flatMap { it.items }
                            .filterIsInstance<YouTubeItem.AlbumItem>().map { it.album }.distinctBy { it.id }
                        RemoteListState(
                            loading = false,
                            entries = page?.topSongs.orEmpty().map { RemoteEntry(it) },
                            description = page?.description,
                            image = (page?.artist?.thumbnail ?: page?.topSongs?.firstOrNull()?.song?.thumbnail)?.toString(),
                            songLimit = TOP_SHOWN,
                            moreSongs = page?.songsPlaylistId != null,
                            albums = albums,
                            albumLimit = TOP_SHOWN,
                            // An artist's row of albums is often cut short, the whole discography is asked for
                            moreAlbums = albums.isNotEmpty(),
                        )
                    }
                    RemoteKind.PLAYLIST -> loadPlaylist(id)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                loaded = null
                _state.value = RemoteListState(loading = false, error = e.message ?: e.javaClass.simpleName)
            }
        }
    }

    /** Shows all songs of the artist: the whole list of songs is loaded the first time. */
    fun showMoreSongs() {
        val playlistId = artistSongsPlaylist
        if (playlistId == null || _state.value.loadingMore) return
        _state.value = _state.value.copy(loadingMore = true)
        viewModelScope.launch {
            try {
                val all = loadPlaylist(playlistId).entries
                _state.value = _state.value.copy(
                    entries = all.ifEmpty { _state.value.entries },
                    songLimit = null,
                    moreSongs = false,
                    loadingMore = false,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(loadingMore = false, error = e.message ?: e.javaClass.simpleName)
            }
        }
    }

    /** Shows the whole discography: albums, singles and EPs. */
    fun showMoreAlbums() {
        if (_state.value.loadingMore) return
        _state.value = _state.value.copy(loadingMore = true)
        viewModelScope.launch {
            try {
                val all = youTube.albumsOf(id)
                _state.value = _state.value.copy(
                    albums = all.ifEmpty { _state.value.albums },
                    albumLimit = null,
                    moreAlbums = false,
                    loadingMore = false,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(loadingMore = false, error = e.message ?: e.javaClass.simpleName)
            }
        }
    }

    private suspend fun loadPlaylist(id: String): RemoteListState {
        val page = youTube.playlistPage(id) ?: return RemoteListState(loading = false)
        val entries = page.entries.toMutableList()
        var continuation = page.continuation
        var pages = 1
        while (continuation != null && pages < MAX_PAGES) {
            val next = youTube.playlistEntries(continuation)
            entries += next.items
            continuation = next.continuation
            pages++
        }
        return RemoteListState(
            loading = false,
            entries = entries.map { RemoteEntry(it.song, it.setVideoId) },
            description = page.description,
            summary = page.summary,
            editable = page.editable,
            saved = page.saved,
            privacy = page.privacy,
            name = page.playlist.name,
        )
    }

    /** Stores the songs, the history links to stored songs, then gives them to play. */
    fun playable(shuffled: Boolean = false, onReady: (List<PlayableSong>) -> Unit) {
        val songs = _state.value.songs.let { if (shuffled) it.shuffled() else it }
        viewModelScope.launch {
            storeAll(songs)
            onReady(songs.map { it.toPlayable() })
        }
    }

    /** The ids of every song, after storing them, for the downloads. */
    fun songIds(onReady: (List<String>) -> Unit) {
        val songs = _state.value.songs
        viewModelScope.launch {
            storeAll(songs)
            onReady(songs.map { it.song.id })
        }
    }

    /** Turns the order around, only what is shown, YouTube's order is not touched. */
    fun reverse() = _state.update { it.copy(entries = it.entries.reversed()) }

    fun messageShown() = _state.update { it.copy(message = null) }

    /** Keeps the album, or follows the artist, in the app's own library, with or without YouTube. */
    fun toggleKept() {
        val keep = !_state.value.kept
        viewModelScope.launch {
            try {
                when (kind) {
                    RemoteKind.ALBUM -> {
                        if (keep) storeAll(_state.value.songs)
                        store.keepAlbum(id, keep)
                    }
                    RemoteKind.ARTIST -> {
                        val artist = artistModel ?: return@launch
                        store.keepArtist(artist, keep)
                    }
                    RemoteKind.PLAYLIST -> return@launch
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(e)
            }
        }
    }

    /** Puts the album or playlist into the library of the user, or takes it out. */
    fun toggleSaved() {
        val now = _state.value.saved ?: return
        viewModelScope.launch {
            try {
                when (kind) {
                    RemoteKind.ALBUM -> youTube.saveAlbum(albumPlaylistId ?: return@launch, !now)
                    RemoteKind.PLAYLIST -> youTube.savePlaylist(id, !now)
                    RemoteKind.ARTIST -> return@launch
                }
                // Saved to the library: every song of it comes into the app's library, not only the first
                if (!now) storeAll(_state.value.songs)
                if (kind == RemoteKind.ALBUM) store.keepAlbum(id, !now)
                _state.update { it.copy(saved = !now) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(e)
            }
        }
    }

    /** Changes name, description and privacy of the playlist of the user. */
    fun update(name: String, description: String, privacy: PlaylistPrivacy) {
        if (!_state.value.editable) return
        val current = _state.value
        viewModelScope.launch {
            try {
                youTube.updatePlaylist(
                    id,
                    name = name.trim().takeIf { it.isNotEmpty() && it != current.name },
                    description = description.takeIf { it != (current.description ?: "") },
                    privacy = privacy.takeIf { it != current.privacy },
                )
                _state.update {
                    it.copy(
                        name = name.trim().ifEmpty { it.name },
                        description = description.ifEmpty { null },
                        privacy = privacy,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(e)
            }
        }
    }

    fun remove(index: Int) {
        val entry = _state.value.entries.getOrNull(index) ?: return
        val place = entry.setVideoId ?: return
        if (!_state.value.editable) return
        viewModelScope.launch {
            try {
                youTube.removeFromPlaylist(id, listOf(place to entry.remote.song.id))
                _state.update { s -> s.copy(entries = s.entries.filter { it.setVideoId != place }) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(e)
            }
        }
    }

    /** Moves the place one step up or down, in YouTube and in the list. */
    fun move(index: Int, up: Boolean) {
        val s = _state.value
        if (!s.editable) return
        val entry = s.entries.getOrNull(index) ?: return
        val place = entry.setVideoId ?: return
        val target = if (up) index - 1 else index + 1
        if (target !in s.entries.indices) return
        // YouTube takes the place the moved one goes before, the end is `null`
        val before = if (up) s.entries[target].setVideoId else s.entries.getOrNull(target + 1)?.setVideoId
        viewModelScope.launch {
            try {
                youTube.moveInPlaylist(id, place, before)
                _state.update { cur ->
                    val list = cur.entries.toMutableList()
                    val from = list.indexOfFirst { it.setVideoId == place }
                    if (from >= 0 && target in list.indices) {
                        val moved = list.removeAt(from)
                        list.add(target, moved)
                    }
                    cur.copy(entries = list)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(e)
            }
        }
    }

    private fun fail(e: Exception) {
        _state.update { it.copy(message = e.message ?: e.javaClass.simpleName) }
    }

    private fun RemoteSong.toPlayable() = PlayableSong(
        id = song.id,
        title = song.name ?: song.id,
        artists = artists.mapNotNull { it.name },
        artwork = song.thumbnail ?: album?.thumbnail,
    )

    private companion object {
        const val TOP_SHOWN = 5
        const val MAX_PAGES = 50
    }
}
