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

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The songs marked with the thumb up ("Mag ich"), kept in a small file of their own. The heart stays
 * for the favorites, the thumb down for the songs that are skipped.
 */
class LikedStore(context: Context) {

    private val store = context.applicationContext.getSharedPreferences("liked", Context.MODE_PRIVATE)

    private val _ids = MutableStateFlow(store.getStringSet(KEY, emptySet()).orEmpty().toSet())

    /** The ids of the songs liked. */
    val ids: StateFlow<Set<String>> = _ids.asStateFlow()

    fun isLiked(songId: String): Boolean = songId in _ids.value

    /** Marks the song, or takes the mark away when it is there. */
    fun toggle(songId: String) {
        val now = if (songId in _ids.value) _ids.value - songId else _ids.value + songId
        _ids.value = now
        store.edit { putStringSet(KEY, now) }
    }

    /** Takes the mark away, for a song that is disliked now. */
    fun remove(songId: String) {
        if (songId in _ids.value) toggle(songId)
    }

    private companion object {
        const val KEY = "ids"
    }
}
