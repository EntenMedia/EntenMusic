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

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * Lyrics from LRCLIB, a free database that needs no account and no key.
 *
 * @property plain the text without times, `null` when there is none
 * @property synced the text in LRC format, `null` when there are no times
 */
data class LrcLibLyrics(val plain: String?, val synced: String?)

class LrcLibClient(private val http: OkHttpClient) {

    /**
     * The lyrics of the song, `null` when LRCLIB has none. The exact match is tried first (with the
     * length when known, LRCLIB takes a few seconds of difference), then the search, whose first
     * answer with lyrics is taken only if its length is close to [durationSeconds].
     *
     * @throws IOException when LRCLIB can't be reached
     */
    suspend fun find(title: String, artist: String, durationSeconds: Int?): LrcLibLyrics? =
        withContext(Dispatchers.IO) {
            val exact = request("get") {
                addQueryParameter("track_name", title)
                addQueryParameter("artist_name", artist)
                durationSeconds?.let { addQueryParameter("duration", it.toString()) }
            }
            if (exact != null) {
                parseOne(exact)?.let { return@withContext it }
            }

            val found = request("search") {
                addQueryParameter("track_name", title)
                addQueryParameter("artist_name", artist)
            } ?: return@withContext null
            parseSearch(found, durationSeconds)
        }

    /** @return the body, `null` for 404 */
    private fun request(path: String, query: okhttp3.HttpUrl.Builder.() -> Unit): String? {
        val url = "https://lrclib.net/api/$path".toHttpUrl().newBuilder().apply(query).build()
        val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        return http.newCall(request).execute().use { response ->
            if (response.code == 404) return null
            if (!response.isSuccessful) throw IOException("LRCLIB: HTTP ${response.code}")
            response.body.string()
        }
    }

    internal companion object {
        const val USER_AGENT = "EntenMusic (https://github.com/EntenMedia/EntenMusic)"
        private val json = Json { ignoreUnknownKeys = true }

        /** One answer of `get`; `null` for an instrumental or when it has no lyrics at all. */
        fun parseOne(body: String): LrcLibLyrics? = try {
            toLyrics(json.parseToJsonElement(body).jsonObject)
        } catch (_: Exception) {
            null
        }

        /** The first answer of `search` with lyrics and, when the length is known, within 5 seconds of it. */
        fun parseSearch(body: String, durationSeconds: Int?): LrcLibLyrics? {
            val list = try {
                json.parseToJsonElement(body) as? JsonArray
            } catch (_: Exception) {
                null
            } ?: return null
            return list.asSequence()
                .mapNotNull { it as? JsonObject }
                .filter { item ->
                    val length = item["duration"]?.jsonPrimitive?.doubleOrNull
                    durationSeconds == null || length == null || kotlin.math.abs(length - durationSeconds) <= 5
                }
                .mapNotNull(::toLyrics)
                .firstOrNull()
        }

        private fun toLyrics(item: JsonObject): LrcLibLyrics? {
            if (item["instrumental"]?.jsonPrimitive?.contentOrNull == "true") return null
            val plain = item["plainLyrics"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            val synced = item["syncedLyrics"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            return if (plain == null && synced == null) null else LrcLibLyrics(plain, synced)
        }
    }
}
