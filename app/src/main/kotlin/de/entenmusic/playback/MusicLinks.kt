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

import java.net.URI
import java.net.URLDecoder

/** What a link to YouTube Music opened in the app points to. */
sealed interface MusicLink {
    data class Song(val id: String) : MusicLink
    data class Playlist(val id: String) : MusicLink
    data class Album(val browseId: String) : MusicLink
}

/**
 * Reads the address another app hands over. Links come from outside, so only what is known is
 * accepted: `https` on `music.youtube.com` itself (no other host, no user info, no port) and ids
 * of the shape YouTube uses. Everything else is `null`.
 */
object MusicLinks {

    private val SONG_ID = Regex("[A-Za-z0-9_-]{11}")
    private val PLAYLIST_ID = Regex("[A-Za-z0-9_-]{10,64}")
    private val ALBUM_ID = Regex("MPREb_[A-Za-z0-9_-]{4,40}")
    private const val HOST = "music.youtube.com"

    private val URL_IN_TEXT = Regex("https?://\\S+")
    private val YOUTUBE_HOSTS = setOf("youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com")

    /**
     * For a link the person pasted: the first address in the text, also from youtube.com and youtu.be, which
     * a shared link often is. The links that other apps hand to the app go through [parse] only.
     */
    fun parseShared(text: String?): MusicLink? {
        val found = URL_IN_TEXT.find(text.orEmpty())?.value?.trimEnd('.', ',', ')') ?: return null
        val uri = try {
            URI(found)
        } catch (_: Exception) {
            return null
        }
        val host = uri.host ?: return null
        val rebuilt = when {
            host == "youtu.be" -> uri.path.orEmpty().trim('/').takeIf { SONG_ID.matches(it) }
                ?.let { "https://$HOST/watch?v=$it" }
            host in YOUTUBE_HOSTS -> "https://$HOST${uri.rawPath.orEmpty()}" + (uri.rawQuery?.let { "?$it" } ?: "")
            else -> null
        } ?: return null
        return parse(rebuilt)
    }

    fun parse(address: String?): MusicLink? {
        if (address == null || address.length > 2000) return null
        val uri = try {
            URI(address)
        } catch (_: Exception) {
            return null
        }
        if (uri.scheme != "https" || uri.host != HOST || uri.userInfo != null) return null
        if (uri.port != -1 && uri.port != 443) return null

        val query = parseQuery(uri.rawQuery)
        val path = uri.path.orEmpty().trimEnd('/')
        return when {
            path == "/watch" -> query["v"]?.takeIf { SONG_ID.matches(it) }?.let { MusicLink.Song(it) }
            path == "/playlist" -> query["list"]?.takeIf { PLAYLIST_ID.matches(it) }?.let { MusicLink.Playlist(it) }
            path.startsWith("/browse/") ->
                path.removePrefix("/browse/").takeIf { ALBUM_ID.matches(it) }?.let { MusicLink.Album(it) }
            else -> null
        }
    }

    private fun parseQuery(raw: String?): Map<String, String> {
        if (raw.isNullOrEmpty()) return emptyMap()
        val result = HashMap<String, String>()
        for (pair in raw.split('&')) {
            val at = pair.indexOf('=')
            if (at <= 0) continue
            val key = pair.substring(0, at)
            val value = try {
                URLDecoder.decode(pair.substring(at + 1), "UTF-8")
            } catch (_: Exception) {
                continue
            }
            result.putIfAbsent(key, value)
        }
        return result
    }
}
