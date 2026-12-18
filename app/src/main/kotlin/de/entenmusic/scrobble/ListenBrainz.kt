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
package de.entenmusic.scrobble

import android.content.Context
import androidx.core.content.edit
import de.entenmusic.debuglog.DebugLog // DEBUGLOG-TEMP
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import me.knighthat.kreate3.database.repository.UserSongRepository
import me.knighthat.kreate3.preferences.Preferences
import me.knighthat.kreate3.preferences.Secrets
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** What counts as a listen, and what a listen looks like for ListenBrainz. No Android types, so it is tested. */
object ListenRules {

    /** A song shorter than this is never counted. */
    const val MIN_SONG_SECONDS = 30

    /** Heard this long it counts whatever the length. */
    const val ENOUGH_SECONDS = 240

    /** The share of a song, or [ENOUGH_SECONDS], whichever is less, as ListenBrainz asks. */
    fun counts(playedSeconds: Long, durationSeconds: Long?): Boolean {
        if (durationSeconds == null || durationSeconds <= 0) return playedSeconds >= 60
        if (durationSeconds < MIN_SONG_SECONDS) return false
        return playedSeconds >= minOf(ENOUGH_SECONDS.toLong(), durationSeconds / 2)
    }

    /** One entry of the `payload` of ListenBrainz's `submit-listens`. */
    fun listen(title: String, artist: String, album: String?, listenedAt: Long, durationSeconds: Long?): JsonObject =
        buildJsonObject {
            put("listened_at", listenedAt)
            putJsonObject("track_metadata") {
                put("artist_name", artist)
                put("track_name", title)
                if (!album.isNullOrBlank()) put("release_name", album)
                putJsonObject("additional_info") {
                    put("submission_client", "EntenMusic")
                    put("media_player", "EntenMusic")
                    if (durationSeconds != null && durationSeconds > 0) put("duration_ms", durationSeconds * 1000)
                }
            }
        }

    /** The body of a submission: one listen is `single`, several (waiting ones) are an `import`. */
    fun body(listens: List<JsonObject>): String = buildJsonObject {
        put("listen_type", if (listens.size == 1) "single" else "import")
        putJsonArray("payload") { listens.forEach { add(it) } }
    }.toString()
}

/**
 * Sends the songs heard to ListenBrainz (the user's own token, from listenbrainz.org/settings).
 * Listens that can't be sent (no network) wait in a small file and go out with the next one.
 */
class ListenBrainzScrobbler(
    context: Context,
    private val client: OkHttpClient,
    private val userSongs: UserSongRepository,
    private val scope: CoroutineScope,
) {

    private val store = context.applicationContext.getSharedPreferences("scrobble", Context.MODE_PRIVATE)
    private val lock = Mutex()

    /** Whether listens are sent, and a token is there to send them with. */
    val active: Boolean
        get() = Preferences.SCROBBLE_LISTENBRAINZ.value && Secrets.LISTENBRAINZ_TOKEN.value.isNotBlank()

    /** Counts the play when it was long enough and sends it, with what waited. */
    fun scrobble(songId: String, playedMillis: Long): Job? {
        return scope.launch {
            try {
                // Right after the start the settings may not be read yet, which looked like "off"
                Preferences.awaitLoaded()
                if (!Preferences.SCROBBLE_LISTENBRAINZ.value) {
                    lastResult("Übersprungen: Scrobbling ist ausgeschaltet.")
                    return@launch
                }
                // The token is read from its file here: right after the start it is not there yet
                if (Secrets.LISTENBRAINZ_TOKEN.current().isBlank()) {
                    lastResult("Übersprungen: kein Token eingetragen.")
                    return@launch
                }
                val song = withTimeoutOrNull(3_000) { userSongs.find(songId).first() }
                if (song == null) {
                    lastResult("Übersprungen: Song $songId nicht in der Bibliothek gefunden.")
                    return@launch
                }
                val title = song.name
                val artist = song.artists.joinToString(", ")
                if (title.isNullOrBlank() || artist.isBlank()) {
                    lastResult("Übersprungen: Titel oder Künstler fehlen (${title ?: "?"}).")
                    return@launch
                }
                val duration = song.duration?.inWholeSeconds
                val played = playedMillis / 1000
                if (!ListenRules.counts(played, duration)) {
                    lastResult("Übersprungen: $title nur $played s gehört, zu kurz zum Zählen.")
                    return@launch
                }
                val at = System.currentTimeMillis() / 1000 - played
                enqueue(ListenRules.listen(title, artist, song.albumName, at, duration))
                flush()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                DebugLog.w("Scrobble", "${e.javaClass.simpleName}: ${e.message}") // DEBUGLOG-TEMP
                lastResult("Fehler beim Senden: ${e.javaClass.simpleName} ${e.message.orEmpty()}")
            }
        }
    }

    /** Sends a test listen that is no real song, tells the result in words. */
    suspend fun check(): String = withContext(Dispatchers.IO) {
        val token = Secrets.LISTENBRAINZ_TOKEN.current().trim()
        if (token.isEmpty()) return@withContext "Kein Token eingetragen."
        try {
            val request = Request.Builder()
                .url("https://api.listenbrainz.org/1/validate-token")
                .header("Authorization", "Token $token")
                .build()
            client.newCall(request).execute().use { response ->
                val text = response.body.string().orEmpty()
                if (!response.isSuccessful) return@use "ListenBrainz antwortet mit ${response.code}."
                val json = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull()
                val valid = json?.get("valid")?.toString() == "true"
                val name = json?.get("user_name")?.toString()?.trim('"')
                (if (valid) "Token gültig${name?.let { ", Konto $it" }.orEmpty()}." else "Der Token ist ungültig.") +
                    lastResult().let { if (it.isBlank()) "" else "\n$it" }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "Nicht erreichbar: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    private suspend fun enqueue(listen: JsonObject) = lock.withLock {
        val list = pending().toMutableList().apply { add(listen) }
        // Never grows without end while the service is unreachable
        save(list.takeLast(MAX_PENDING))
    }

    private suspend fun flush() = withContext(Dispatchers.IO) {
        lock.withLock {
            val waiting = pending()
            if (waiting.isEmpty()) return@withLock
            val token = Secrets.LISTENBRAINZ_TOKEN.current().trim()
            val request = Request.Builder()
                .url("https://api.listenbrainz.org/1/submit-listens")
                .header("Authorization", "Token $token")
                .post(ListenRules.body(waiting).toRequestBody("application/json".toMediaType()))
                .build()
            try {
                client.newCall(request).execute().use { response ->
                    when {
                        response.isSuccessful -> {
                            save(emptyList())
                            lastResult("Zuletzt gesendet: ${waiting.size} Titel, ok.")
                        }
                        // The token is wrong or the listens are refused: sending them again would not help
                        response.code in 400..499 && response.code != 429 -> {
                            val detail = response.body.string().orEmpty().take(200)
                            DebugLog.w("Scrobble", "refused ${response.code} $detail") // DEBUGLOG-TEMP
                            lastResult("Zuletzt abgelehnt: ${response.code} $detail")
                            save(emptyList())
                        }
                        else -> {
                            DebugLog.w("Scrobble", "will retry, ${response.code}") // DEBUGLOG-TEMP
                            lastResult("Zuletzt: Server meldet ${response.code}, es wird erneut versucht.")
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                DebugLog.w("Scrobble", "waiting: ${e.javaClass.simpleName}") // DEBUGLOG-TEMP
                lastResult("Zuletzt nicht erreichbar: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    private fun lastResult(text: String) = store.edit { putString("last", text) }

    /** What the last attempt to send listens ended in, empty when none was made. */
    fun lastResult(): String = store.getString("last", "").orEmpty()

    private fun pending(): List<JsonObject> =
        runCatching {
            Json.parseToJsonElement(store.getString("pending", "[]") ?: "[]").jsonArray.map { it.jsonObject }
        }.getOrDefault(emptyList())

    private fun save(list: List<JsonObject>) = store.edit { putString("pending", JsonArray(list).toString()) }

    private companion object {
        const val MAX_PENDING = 500
    }
}
