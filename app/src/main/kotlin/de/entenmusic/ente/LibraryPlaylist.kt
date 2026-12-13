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

/*
 * AI architecture, playlists out of the user's own songs (see docs/AI_ARCHITECTURE.md).
 *
 * Anti-hallucination rule: when the model gets a list of songs, it may only name ids from that list.
 * The prompt says so, and [parse] enforces it again: an id that was not passed in is dropped, so
 * an invented song can never reach a playlist. Task: AiTask.PLAYLIST_GENERATION (JSON answer).
 */

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** One song the model may choose from. */
data class LibrarySong(val id: String, val title: String, val artist: String)

data class AiPlaylistEntry(val songId: String, val reason: String)

/** What the model proposed, [dropped] counts the ids it made up or repeated. */
data class AiPlaylist(
    val title: String,
    val description: String,
    val entries: List<AiPlaylistEntry>,
    val dropped: Int,
)

object LibraryPlaylist {

    const val MAX_SONGS_IN_PROMPT = 400
    private const val MAX_TITLE = 80
    private const val MAX_DESCRIPTION = 300
    private const val MAX_REASON = 160
    private val json = Json { ignoreUnknownKeys = true }

    fun prompt(wish: String, songs: List<LibrarySong>): String =
        "Du bist die Ente, eine Musik-Assistentin. Stelle aus der folgenden Liste eine Playlist für den Wunsch " +
                "zusammen. Du darfst NUR Songs aus dieser Liste nehmen und musst ihre id exakt übernehmen, " +
                "erfinde nichts. Antworte nur mit JSON der Form " +
                """{"title":"…","description":"…","songs":[{"id":"…","reason":"…"}]}""" +
                " auf Deutsch, Titel kurz, Begründung ein Satz.\n" +
                "Wunsch: ${line(wish, 200)}\n" +
                "Songs (id | Titel | Künstler):\n" +
                songs.take(MAX_SONGS_IN_PROMPT).joinToString("\n") { "${line(it.id, 80)} | ${line(it.title, 80)} | ${line(it.artist, 60)}" }

    /** The proposal out of the model's answer, only with ids from [allowed]; `null` when the answer is no usable JSON. */
    fun parse(answer: String?, allowed: Set<String>): AiPlaylist? {
        val text = answer?.trim()?.removePrefix("```json")?.removePrefix("```")?.removeSuffix("```")?.trim() ?: return null
        val root = try {
            json.parseToJsonElement(text) as? JsonObject
        } catch (_: Exception) {
            null
        } ?: return null
        val songs = root["songs"] as? JsonArray ?: return null
        val seen = HashSet<String>()
        val entries = ArrayList<AiPlaylistEntry>()
        var dropped = 0
        for (element in songs) {
            val obj = try {
                element.jsonObject
            } catch (_: Exception) {
                dropped++
                continue
            }
            val id = obj["id"]?.jsonPrimitive?.contentOrNull?.trim()
            if (id == null || id !in allowed || !seen.add(id)) {
                dropped++
                continue
            }
            entries += AiPlaylistEntry(id, obj["reason"]?.jsonPrimitive?.contentOrNull.orEmpty().trim().take(MAX_REASON))
        }
        if (entries.isEmpty()) return null
        return AiPlaylist(
            title = root["title"]?.jsonPrimitive?.contentOrNull.orEmpty().trim().take(MAX_TITLE),
            description = root["description"]?.jsonPrimitive?.contentOrNull.orEmpty().trim().take(MAX_DESCRIPTION),
            entries = entries,
            dropped = dropped,
        )
    }

    private fun line(text: String, max: Int): String =
        text.map { if (it.isISOControl()) ' ' else it }.joinToString("").replace(Regex("\\s+"), " ").trim().take(max)
}
