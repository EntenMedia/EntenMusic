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
package de.entenmusic.ente

import android.content.Context
import androidx.core.content.edit
import de.entenmusic.ai.SimilarityLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.knighthat.kreate3.database.ActiveUser

/**
 * The settings of AI Ente. The similarity level is kept per account: another signed in account has
 * its own, [SimilarityLevel.DEFAULT] until it is set.
 */
class EnteSettings(context: Context, private val activeUser: ActiveUser) {

    private val store = context.getSharedPreferences("ente", Context.MODE_PRIVATE)

    /** The level of the active account. */
    suspend fun level(): SimilarityLevel = withContext(Dispatchers.IO) {
        store.getString(keyOf(activeUser.id.value), null)
            ?.let { name -> SimilarityLevel.entries.firstOrNull { it.name == name } }
            ?: SimilarityLevel.DEFAULT
    }

    fun setLevel(level: SimilarityLevel) {
        store.edit { putString(keyOf(activeUser.id.value), level.name) }
    }

    /** Recommendation IDs the active account turned down ("Nicht dieser"). */
    suspend fun rejectedIds(): Set<String> = withContext(Dispatchers.IO) {
        store.getStringSet(rejectedKeyOf(activeUser.id.value), emptySet()).orEmpty().toSet()
    }

    /** Remembers a turned-down recommendation ID for the active account. */
    fun addRejected(songId: String) {
        val key = rejectedKeyOf(activeUser.id.value)
        val updated = store.getStringSet(key, emptySet()).orEmpty().toSet() + songId
        store.edit { putStringSet(key, updated) }
    }

    /** Clears all turned-down recommendation IDs for the active account. */
    fun clearRejected() {
        store.edit { remove(rejectedKeyOf(activeUser.id.value)) }
    }

    private fun keyOf(userId: String?) = "similarity_${userId ?: "none"}"

    private fun rejectedKeyOf(userId: String?) = "rejected_${userId ?: "none"}"
}
