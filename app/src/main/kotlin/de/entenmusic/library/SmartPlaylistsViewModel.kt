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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import de.entenmusic.R
import de.entenmusic.device.DeviceMusic
import me.knighthat.kreate3.database.model.UserSongView
import me.knighthat.kreate3.database.repository.HistoryRepository
import me.knighthat.kreate3.database.repository.PlaylistRepository
import me.knighthat.kreate3.database.repository.UserSongRepository
import me.knighthat.kreate3.model.Origin
import kotlin.time.Clock

/** The smart playlists: lists that follow what the user listens to, worked out each time they are opened. */
enum class SmartPreset { MOST_PLAYED, RECENT, FORGOTTEN, FAVORITES_MIX, DOWNLOADED, LIBRARY_MIX, DEVICE_MIX }

data class SmartState(
    val preset: SmartPreset? = null,
    val loading: Boolean = false,
    val songs: List<UserSongView> = emptyList(),
    val error: String? = null,
    /** The name of the playlist made from the list, shown once. */
    val saved: String? = null,
)

class SmartPlaylistsViewModel(
    private val history: HistoryRepository,
    private val songs: UserSongRepository,
    private val playlists: PlaylistRepository,
    private val saver: SongListSaver,
    private val downloads: de.entenmusic.download.SongDownloads,
    private val context: android.content.Context,
) : ViewModel() {

    private val _state = MutableStateFlow(SmartState())
    val state: StateFlow<SmartState> = _state.asStateFlow()

    fun open(preset: SmartPreset) {
        _state.value = SmartState(preset = preset, loading = true)
        viewModelScope.launch {
            _state.value = try {
                SmartState(preset = preset, songs = compute(preset))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SmartState(preset = preset, error = e.message ?: e.javaClass.simpleName)
            }
        }
    }

    fun close() {
        _state.value = SmartState()
    }

    /** Keeps the list as a playlist of the app, named like the preset and the day. */
    fun save(name: String) {
        val list = _state.value.songs
        if (list.isEmpty()) return
        viewModelScope.launch {
            try {
                saver.save(name, list.map { it.songId })
                _state.value = _state.value.copy(saved = name)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = e.message ?: e.javaClass.simpleName)
            }
        }
    }

    fun savedShown() {
        _state.value = _state.value.copy(saved = null)
    }

    private suspend fun compute(preset: SmartPreset): List<UserSongView> {
        val now = Clock.System.now().toEpochMilliseconds()
        val plays = history.recentPlays(PLAYS_READ).first().map { PlayEntry(it.songId, it.createdAt.toEpochMilliseconds()) }
        val ids: List<String> = when (preset) {
            SmartPreset.MOST_PLAYED -> SmartRules.mostPlayed(plays, now - 30 * DAY, LIMIT)
            SmartPreset.RECENT -> SmartRules.recent(plays, LIMIT)
            SmartPreset.FORGOTTEN -> SmartRules.forgotten(favorites().map { it.songId }, plays, now - 90 * DAY).take(LIMIT)
            SmartPreset.FAVORITES_MIX -> favorites().map { it.songId }.shuffled().take(LIMIT)
            // The files in the download folder are the truth: the library's own mark is not set by downloads
            SmartPreset.DOWNLOADED -> {
                downloads.reload()
                // The music files of the device count as songs on the device, as the downloads do
                val files = if (androidx.core.content.ContextCompat.checkSelfPermission(context, de.entenmusic.device.DeviceMusic.permission) ==
                    android.content.pm.PackageManager.PERMISSION_GRANTED
                ) de.entenmusic.device.DeviceMusic.list(context.contentResolver) else emptyList()
                val adopted = saver.adopt(files)
                if (files.isNotEmpty() && adopted.stored == 0) error("Musikdateien konnten nicht gespeichert werden: " + adopted.firstError)
                downloads.state.value.downloaded.toList().take(LIMIT * 4) + files.map { it.playable().id }
                    .also { held -> held.forEach { songs.update(it) { row -> row } } }
            }
            SmartPreset.LIBRARY_MIX -> songs.list().filter { it.isAvailable }.map { it.songId }.shuffled().take(LIMIT)
            SmartPreset.DEVICE_MIX -> emptyList()
        }
        if (preset == SmartPreset.DEVICE_MIX) return deviceMix()
        if (ids.isEmpty()) return emptyList()
        // Downloads are read as the downloads screen does, a song of it counts even without a mark
        if (preset == SmartPreset.DOWNLOADED) return ids.mapNotNull { runCatching { songs.find(it).first() }.getOrNull() }
        val found = songs.inAnyLibrary(ids).associateBy { it.songId }
        // The order of the rule stays, songs that are gone or disliked drop out
        return ids.mapNotNull { found[it] }
            .filter { it.isAvailable && it.likedAt?.let { liked -> liked.toEpochMilliseconds() >= 0 } != false }
    }

    /** A mix of the music files of the device, stored so the playlist can hold them; needs the permission to read audio. */
    private suspend fun deviceMix(): List<UserSongView> {
        if (androidx.core.content.ContextCompat.checkSelfPermission(context, DeviceMusic.permission) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) throw IllegalStateException(context.getString(R.string.smart_device_permission))
        val chosen = DeviceMusic.list(context.contentResolver).shuffled().take(LIMIT)
        saver.adopt(chosen)
        val found = songs.inAnyLibrary(chosen.map { it.playable().id }).associateBy { it.songId }
        return chosen.mapNotNull { found[it.playable().id] }
    }

    private suspend fun favorites(): List<UserSongView> = songs.listLiked(emptySet())

    private companion object {
        const val LIMIT = 50
        const val PLAYS_READ = 5_000
        const val DAY = 24L * 60 * 60 * 1000
    }
}
