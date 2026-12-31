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
import de.entenmusic.ai.DUPLICATE_MESSAGE
import de.entenmusic.ai.ListeningSource
import de.entenmusic.ai.PlaylistSuggester
import de.entenmusic.ai.SimilarityLevel
import de.entenmusic.ai.TasteProfile
import de.entenmusic.ai.Track
import de.entenmusic.ai.YouTubeCandidateSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.knighthat.kreate3.database.model.Song
import me.knighthat.kreate3.database.model.UserPlaylist
import me.knighthat.kreate3.database.repository.PlaylistRepository
import me.knighthat.kreate3.database.repository.SongRepository
import me.knighthat.kreate3.model.Origin
import me.knighthat.kreate3.provider.youtube.PlaylistPrivacy
import me.knighthat.kreate3.provider.youtube.YouTubeException
import me.knighthat.kreate3.provider.youtube.YouTubePlaylistEntry
import me.knighthat.kreate3.provider.youtube.YouTubePlaylistPage
import me.knighthat.kreate3.provider.youtube.YouTubeProvider
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

/** A song of the playlist with the names of its artists. */
data class PlaylistEntry(val song: Song, val artists: List<String>) {
    val track: Track
        get() = Track(
            id = song.id,
            title = song.name.orEmpty(),
            artists = artists,
            durationSeconds = song.duration?.inWholeSeconds?.toInt(),
        )
}

/** What the suggestions at the end of the playlist are. */
sealed interface SuggestionsState {
    data object Idle : SuggestionsState
    data object Loading : SuggestionsState

    /** @property shortfall how many fewer than wanted there are, nothing fills it up */
    data class Ready(val tracks: List<Track>, val shortfall: Int) : SuggestionsState
    data class Failed(val reason: String?) : SuggestionsState
}

/** One playlist: its songs in order, changing it, and the AI's suggestions for its end. */
class PlaylistDetailViewModel(
    private val playlistId: Long,
    private val playlists: PlaylistRepository,
    private val songs: SongRepository,
    private val store: SongStore,
    private val suggester: PlaylistSuggester,
    private val candidates: YouTubeCandidateSource,
    private val listening: ListeningSource,
    private val youTube: YouTubeProvider,
) : ViewModel() {

    val playlist: StateFlow<UserPlaylist?> = playlists.find(playlistId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_DELAY_MS), null)

    val entries: StateFlow<List<PlaylistEntry>> = playlists.songsInOrder(playlistId)
        .map { list ->
            // One query for the artists of all songs, not one per song
            val artists = songs.sourceValues(list.map { it.id })
                .associate { it.song.id to it.artists.mapNotNull { artist -> artist.name } }
            list.map { PlaylistEntry(it, artists[it.id].orEmpty()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_DELAY_MS), emptyList())

    private val _suggestions = MutableStateFlow<SuggestionsState>(SuggestionsState.Idle)
    val suggestions: StateFlow<SuggestionsState> = _suggestions.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _ytSaving = MutableStateFlow(false)
    val ytSaving: StateFlow<Boolean> = _ytSaving.asStateFlow()

    private val rejected = HashSet<String>()

    /** Until it can be set per account, the balanced level is used. */
    private val level = SimilarityLevel.DEFAULT

    fun messageShown() {
        _message.value = null
    }

    /** Takes out the songs that stand twice, by the same title and first artist; the first one stays. */
    fun removeDuplicates() {
        viewModelScope.launch {
            val seen = HashSet<String>()
            var removed = 0
            entries.value.forEach { entry ->
                val key = (entry.song.name ?: entry.song.id).lowercase().trim() + "|" +
                    entry.artists.firstOrNull().orEmpty().lowercase().trim()
                if (!seen.add(key)) {
                    playlists.removeSong(playlistId, entry.song.id)
                    removed++
                }
            }
            _message.value = if (removed == 0) "Keine doppelten Songs gefunden" else "$removed doppelte Songs entfernt"
        }
    }

    /** Makes the order shown (a sorted view) the order of the playlist. */
    fun applyOrder(ids: List<String>) {
        viewModelScope.launch {
            var previous: String? = null
            ids.forEach { id ->
                playlists.moveSong(playlistId, id, previous)
                previous = id
            }
            _message.value = "Reihenfolge übernommen"
        }
    }

    /** Adds the songs of this playlist to [targetId], the ones it has already stay as they are. */
    fun mergeInto(targetId: Long, targetName: String) {
        viewModelScope.launch {
            val added = entries.value.count { playlists.addSong(targetId, it.song.id) }
            _message.value = "$added Songs zu \"$targetName\" hinzugefügt"
        }
    }

    /** The other playlists of the library, to pick one to merge into. */
    suspend fun otherPlaylists(): List<UserPlaylist> = playlists.list().filter { it.id != playlistId }

    /** Moves the song one place up, `delta` -1, or down, `delta` 1. */
    fun move(songId: String, delta: Int) {
        val ids = entries.value.map { it.song.id }
        val from = ids.indexOf(songId)
        val to = from + delta
        if (from < 0 || to !in ids.indices) return

        val without = ids - songId
        // After the song that is before the target place, the start when there is none
        val after = without.getOrNull(to - 1)
        viewModelScope.launch { guarded { playlists.moveSong(playlistId, songId, after) } }
    }

    fun remove(songId: String) {
        viewModelScope.launch { guarded { playlists.removeSong(playlistId, songId) } }
    }

    /**
     * Saves this playlist to the signed-in YouTube Music account, or updates the existing YouTube
     * Music playlist instead of creating a duplicate (matched by saved [UserPlaylist.remoteId] or
     * by playlist name).
     */
    fun saveToYouTube(privacy: PlaylistPrivacy = PlaylistPrivacy.PRIVATE, songIdsInOrder: List<String>? = null) {
        if (_ytSaving.value) return
        val current = playlist.value ?: return
        val currentEntries = entries.value
        val orderedEntries = if (songIdsInOrder == null) {
            currentEntries
        } else {
            val byId = currentEntries.associateBy { it.song.id }
            songIdsInOrder.mapNotNull { byId[it] }
        }
        val youtubeIds = orderedEntries
            .filter { it.song.origin == Origin.YOUTUBE && it.song.id.isNotBlank() }
            .map { it.song.id }
            .distinct()
        val skippedLocal = orderedEntries.count { it.song.origin != Origin.YOUTUBE }
        val localName = current.name.trim().ifEmpty { "EntenMusic" }

        if (youtubeIds.isEmpty()) {
            _message.value = "Keine YouTube-Music-Songs in dieser Playlist zum Speichern."
            return
        }

        _ytSaving.value = true
        viewModelScope.launch {
            try {
                if (!youTube.isSignedIn()) {
                    _message.value = "Bitte melde dich zuerst unter Einstellungen › Konten bei YouTube Music an."
                    return@launch
                }

                val existing = findEditableRemotePlaylist(current.remoteId, localName)
                if (existing != null) {
                    val (remoteId, remotePage, remoteEntries) = existing
                    val plan = planPlaylistSync(
                        localSongIds = youtubeIds,
                        remotePlaces = remoteEntries.map { RemotePlaylistPlace(it.song.song.id, it.setVideoId) },
                    )
                    val renamed = remotePage.playlist.name.trim() != localName
                    if (renamed) {
                        youTube.updatePlaylist(remoteId, name = localName)
                    }
                    var removed = 0
                    if (plan.toRemove.isNotEmpty()) {
                        for (chunk in plan.toRemove.chunked(REMOVE_BATCH)) {
                            youTube.removeFromPlaylist(remoteId, chunk)
                            removed += chunk.size
                        }
                    }
                    var added = 0
                    var failed = 0
                    for (songId in plan.toAdd) {
                        try {
                            if (youTube.addToPlaylist(remoteId, songId)) added++
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: YouTubeException) {
                            if (e.signedOut) throw e
                            failed++
                        } catch (_: Exception) {
                            failed++
                        }
                    }
                    linkRemotePlaylist(current, remoteId)
                    _message.value = formatUploadMessage(
                        name = localName,
                        created = false,
                        added = added,
                        removed = removed,
                        renamed = renamed,
                        skippedLocal = skippedLocal,
                        failed = failed,
                    )
                } else {
                    val firstBatch = youtubeIds.take(CREATE_BATCH)
                    val createdId = youTube.createPlaylist(
                        title = localName,
                        description = "",
                        privacy = privacy,
                        songIds = firstBatch,
                    ) ?: run {
                        _message.value = "Bitte melde dich zuerst unter Einstellungen › Konten bei YouTube Music an."
                        return@launch
                    }
                    var added = firstBatch.size
                    var failed = 0
                    for (songId in youtubeIds.drop(CREATE_BATCH)) {
                        try {
                            if (youTube.addToPlaylist(createdId, songId)) added++
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: YouTubeException) {
                            if (e.signedOut) throw e
                            failed++
                        } catch (_: Exception) {
                            failed++
                        }
                    }
                    linkRemotePlaylist(current, createdId)
                    _message.value = formatUploadMessage(
                        name = localName,
                        created = true,
                        added = added,
                        removed = 0,
                        renamed = false,
                        skippedLocal = skippedLocal,
                        failed = failed,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: YouTubeException) {
                _message.value = if (e.signedOut) {
                    "YouTube-Sitzung abgelaufen. Bitte melde dich erneut an."
                } else {
                    "Speichern auf YouTube Music fehlgeschlagen: ${e.message ?: e.javaClass.simpleName}"
                }
            } catch (e: Exception) {
                _message.value = "Speichern auf YouTube Music fehlgeschlagen: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                _ytSaving.value = false
            }
        }
    }

    private suspend fun findEditableRemotePlaylist(
        linkedRemoteId: String?,
        localName: String,
    ): Triple<String, YouTubePlaylistPage, List<YouTubePlaylistEntry>>? {
        if (!linkedRemoteId.isNullOrBlank()) {
            val linked = loadRemotePlaylist(linkedRemoteId)
            if (linked != null && linked.first.editable) {
                return Triple(linkedRemoteId, linked.first, linked.second)
            }
        }
        val library = youTube.libraryPlaylists().orEmpty()
        val wanted = localName.trim()
        val candidates = library.mapNotNull { pl ->
            val id = pl.remoteId?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            if (pl.name.trim().equals(wanted, ignoreCase = true)) id else null
        }.distinct()
        for (candidateId in candidates) {
            if (candidateId == linkedRemoteId) continue
            val loaded = loadRemotePlaylist(candidateId)
            if (loaded != null && loaded.first.editable) {
                return Triple(candidateId, loaded.first, loaded.second)
            }
        }
        return null
    }

    private suspend fun loadRemotePlaylist(
        remoteId: String,
    ): Pair<YouTubePlaylistPage, List<YouTubePlaylistEntry>>? {
        val page = youTube.playlistPage(remoteId) ?: return null
        val allEntries = page.entries.toMutableList()
        var continuation = page.continuation
        var pages = 1
        while (continuation != null && pages < MAX_REMOTE_PAGES) {
            val next = youTube.playlistEntries(continuation)
            allEntries += next.items
            continuation = next.continuation
            pages++
        }
        return page to allEntries
    }

    private suspend fun linkRemotePlaylist(current: UserPlaylist, remoteId: String) {
        if (current.remoteId == remoteId) return
        val taken = playlists.list().any { it.id != current.id && it.remoteId == remoteId }
        if (!taken) {
            runCatching { playlists.save(current.copy(remoteId = remoteId)) }
        }
    }

    private fun formatUploadMessage(
        name: String,
        created: Boolean,
        added: Int,
        removed: Int,
        renamed: Boolean,
        skippedLocal: Int,
        failed: Int,
    ): String {
        val main = when {
            created -> "„$name“ auf YouTube Music gespeichert ($added Songs)."
            added == 0 && removed == 0 && !renamed -> "„$name“ auf YouTube Music ist bereits aktuell."
            else -> buildList {
                if (added > 0) add("+$added hinzu")
                if (removed > 0) add("-$removed entfernt")
                if (renamed) add("Name aktualisiert")
            }.joinToString(", ").let { "„$name“ auf YouTube Music aktualisiert ($it)." }
        }
        val notes = buildList {
            if (skippedLocal > 0) add("$skippedLocal lokale Songs übersprungen")
            if (failed > 0) add("$failed fehlgeschlagen")
        }
        return if (notes.isEmpty()) main else "$main (${notes.joinToString(", ")})"
    }

    /** Asks for 8 suggestions, from the user's own listening and the playlist. */
    fun suggest() {
        if (_suggestions.value is SuggestionsState.Loading) return
        _suggestions.value = SuggestionsState.Loading
        viewModelScope.launch {
            _suggestions.value = try {
                val result = suggester.suggest(
                    playlist = entries.value.map { it.track },
                    profile = profile(),
                    level = level,
                    rejected = rejected,
                )
                SuggestionsState.Ready(result.tracks, result.shortfall)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SuggestionsState.Failed(e.message)
            }
        }
    }

    /** Puts the suggestion at the end of the playlist and asks for another in its place. */
    fun accept(track: Track) {
        viewModelScope.launch {
            val remote = candidates.remoteSong(track.id)
            if (remote == null) {
                _message.value = "Der Song ist nicht mehr abrufbar, bitte neue Vorschläge laden."
                return@launch
            }
            guarded {
                store.store(remote)
                if (!playlists.addSong(playlistId, track.id)) _message.value = DUPLICATE_MESSAGE
            }
            replace(track)
        }
    }

    /** Turns the suggestion down, it does not come back, and asks for another in its place. */
    fun reject(track: Track) {
        rejected += track.id
        viewModelScope.launch { replace(track) }
    }

    private suspend fun replace(gone: Track) {
        val current = (_suggestions.value as? SuggestionsState.Ready) ?: return
        val remaining = current.tracks.filter { it.id != gone.id }
        _suggestions.value = current.copy(tracks = remaining)
        try {
            val next = suggester.suggest(
                playlist = entries.value.map { it.track } + gone,
                profile = profile(),
                level = level,
                shown = remaining,
                rejected = rejected,
                count = 1,
            ).tracks
            val latest = (_suggestions.value as? SuggestionsState.Ready) ?: return
            val all = latest.tracks + next
            _suggestions.value = SuggestionsState.Ready(
                all, (PlaylistSuggester.DEFAULT_COUNT - all.size).coerceAtLeast(0)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The rest stays, the shortfall shows
            val latest = (_suggestions.value as? SuggestionsState.Ready) ?: return
            _suggestions.value = latest.copy(
                shortfall = (PlaylistSuggester.DEFAULT_COUNT - latest.tracks.size).coerceAtLeast(0)
            )
        }
    }

    private suspend fun profile(): TasteProfile {
        val now = Clock.System.now()
        val listens = listening.listens(now - HISTORY_DAYS.days, now)
        val favorites = listening.likedTracks()
        val disliked = listening.dislikedIds()
        return TasteProfile.from(
            listens = listens,
            nowMillis = now.toEpochMilliseconds(),
            favoriteTracks = favorites,
            excludedIds = disliked,
        )
    }

    private suspend fun guarded(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _message.value = e.message ?: e.javaClass.simpleName
        }
    }

    private companion object {
        const val STOP_DELAY_MS = 5_000L
        const val HISTORY_DAYS = 365
        const val CREATE_BATCH = 50
        const val REMOVE_BATCH = 50
        const val MAX_REMOTE_PAGES = 50
    }
}
