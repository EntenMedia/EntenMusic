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

package de.entenmusic.lyrics

import android.content.Context
import androidx.core.content.edit
import me.knighthat.kreate3.model.LyricsProvider

/** What the person chose for lyrics, in a small file of its own. */
class LyricsSettings(context: Context) {

    private val store = context.applicationContext.getSharedPreferences("lyrics", Context.MODE_PRIVATE)

    /** Size of the lyrics in sp, the line sung now is a little larger. */
    var sizeSp: Int
        get() = store.getInt("size_sp", DEFAULT_SIZE).coerceIn(MIN_SIZE, MAX_SIZE)
        set(value) = store.edit { putInt("size_sp", value.coerceIn(MIN_SIZE, MAX_SIZE)) }

    /** Shifts the lyrics against the song in milliseconds: positive shows them later, negative earlier. */
    var offsetMs: Int
        get() = store.getInt("offset_ms", 0).coerceIn(-OFFSET_MAX, OFFSET_MAX)
        set(value) = store.edit { putInt("offset_ms", value.coerceIn(-OFFSET_MAX, OFFSET_MAX)) }

    /** The shift kept for one song, the general one when the song has none. */
    fun offsetFor(songId: String?): Int =
        if (songId == null) offsetMs else store.getInt("offset_$songId", offsetMs).coerceIn(-OFFSET_MAX, OFFSET_MAX)

    fun setOffsetFor(songId: String?, value: Int) {
        if (songId == null) offsetMs = value
        else store.edit { putInt("offset_$songId", value.coerceIn(-OFFSET_MAX, OFFSET_MAX)) }
    }

    /** Ask the sources every time, a copy kept on the device is not used. */
    var alwaysLive: Boolean
        get() = store.getBoolean("always_live", false)
        set(value) = store.edit { putBoolean("always_live", value) }

    /** A downloaded song keeps its lyrics with it, so they show without a network. Off by default. */
    var saveWithDownload: Boolean
        get() = store.getBoolean("save_with_download", false)
        set(value) = store.edit { putBoolean("save_with_download", value) }

    /** The typeface of the lyrics, by the name of a `de.entenmusic.ui.AppFont`, `null` for the one of the app. */
    var font: String?
        get() = store.getString("font", null)
        set(value) = store.edit { if (value == null) remove("font") else putString("font", value) }

    /** The sources that are asked, in the order they are asked in. The others are never asked. */
    var sources: List<LyricsProvider>
        get() = decodeSources(store.getString("sources", null))
        set(value) = store.edit { putString("sources", value.joinToString(",") { it.name }) }

    companion object {
        const val DEFAULT_SIZE = 16
        const val MIN_SIZE = 12
        const val MAX_SIZE = 30
        const val OFFSET_MAX = 10_000

        /** The sources that can be chosen, [LyricsProvider.FILE] and YouTube are no sources to ask here. */
        val CHOOSABLE = listOf(LyricsProvider.BETTER_LYRICS, LyricsProvider.LYRICS_PLUS, LyricsProvider.LRCLIB)

        /** Unknown names are dropped, a saved empty list stays empty, nothing saved gives all of them. */
        fun decodeSources(saved: String?): List<LyricsProvider> {
            if (saved == null) return CHOOSABLE
            return saved.split(',')
                .mapNotNull { name -> CHOOSABLE.firstOrNull { it.name == name } }
                .distinct()
        }
    }
}
