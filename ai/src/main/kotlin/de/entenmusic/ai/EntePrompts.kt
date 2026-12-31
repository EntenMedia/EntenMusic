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
package de.entenmusic.ai

/**
 * The texts the language model gets and what is made of its answers. The model only words things:
 * it turns a wish into search terms and writes a short reply. Which songs come out is decided by
 * the [Recommender], the model's text never names a song to play.
 */
object EntePrompts {

    const val MAX_WISH_CHARS = 200
    const val MAX_RERANK_CANDIDATES = 30
    private const val MAX_QUERIES = 3
    private const val MAX_QUERY_CHARS = 60
    private const val MAX_PLAYLIST_NAME_CHARS = 60
    private const val MAX_REPLY_CHARS = 400
    private const val REPLY_TRACKS = 3
    private const val CONTEXT_ARTISTS = 3

    private val LEADING_PLAYLIST_PREFIX = Regex(
        """^(?:(?:kannst|könntest|würdest)\s+du\s+)?(?:(?:bitte|mal|doch)\s+)*(?:erstell(?:e|en)?|mach(?:e|en)?|bau(?:e|en)?|generier(?:e|en)?|leg(?:e|en)?|create|make|build|generate)(?:\s+(?:mir|uns|me|us))?(?:\s+(?:bitte|mal|doch))?(?:\s+(?:eine|ein|ne|einen|die|a|an|the))?\s+(?:playlist|wiedergabeliste)(?:\s+(?:an|mit|für|fuer|zum|zur|voller|über|ueber|von|with|for|of|about))?\s+""",
        RegexOption.IGNORE_CASE,
    )
    private val SIMPLE_PLAYLIST_PREFIX = Regex(
        """^(?:(?:kannst|könntest|würdest)\s+du\s+)?(?:(?:mir|uns|me|us)\s+)?(?:(?:bitte|mal|doch)\s+)*(?:(?:eine|ein|ne|die|a|an|the)\s+)?(?:playlist|wiedergabeliste)(?:\s+(?:mit|für|fuer|zum|zur|voller|über|ueber|von|with|for|of|about))?\s+""",
        RegexOption.IGNORE_CASE,
    )
    private val TRAILING_PLAYLIST_SUFFIX = Regex(
        """\s+(?:als\s+)?(?:playlist|wiedergabeliste)(?:\s+(?:erstellen|anlegen|machen|bauen|speichern|generieren))?(?:\s+(?:bitte|danke))?[.!?]*$""",
        RegexOption.IGNORE_CASE,
    )
    private val TRAILING_PLAYLIST_VERB = Regex(
        """\s+(?:erstellen|anlegen|machen|bauen|speichern|generieren)(?:\s+(?:bitte|danke))?[.!?]*$""",
        RegexOption.IGNORE_CASE,
    )
    private val LEADING_FILLER = Regex(
        """^(?:(?:ich\s+(?:möchte|moechte|will|hätte|haette|wünsche|wuensche)\s+(?:gerne?|mir)\s+)|(?:spiel(?:e)?|such(?:e)?|zeig(?:e)?)\s+(?:(?:mir|uns)\s+)?(?:bitte\s+)?)""",
        RegexOption.IGNORE_CASE,
    )
    private val TRAILING_FILLER = Regex(
        """[\s.!?,;]+(?:bitte|danke)?[\s.!?,;]*$""",
        RegexOption.IGNORE_CASE,
    )

    /** Result of analyzing the user's raw wish text without needing the language model. */
    data class WishIntent(
        val wantsPlaylist: Boolean,
        val cleanQuery: String,
        val playlistName: String?,
    )

    /** Structured plan extracted from Gemini's JSON response to [wishPrompt]. */
    data class WishPlan(
        val queries: List<String>,
        val playlistName: String? = null,
        val createPlaylist: Boolean = false,
    )

    /** System instruction for Gemini calls from the Ente assistant. */
    const val SYSTEM_INSTRUCTION =
        "Du bist die Ente, eine freundliche und knappe Musik-Assistentin auf Deutsch. " +
            "Erfinde niemals Songs oder IDs und halte dich exakt an das gewünschte Ausgabeformat."

    /**
     * Parses playlist-creation phrasing and removes conversational filler so fallback searches and
     * suggested playlist titles stay focused (e.g. "erstelle mir eine Playlist mit Sommer Hits"
     * becomes query "Sommer Hits", wantsPlaylist = true, playlistName = "Sommer Hits").
     */
    fun parseWishIntent(wish: String): WishIntent {
        val original = clean(wish)
        if (original.isEmpty()) return WishIntent(false, "", null)

        var text = original
        var wantsPlaylist = false

        val leadMatch = LEADING_PLAYLIST_PREFIX.find(text)
        if (leadMatch != null) {
            wantsPlaylist = true
            text = text.removeRange(leadMatch.range).trim()
            text = TRAILING_PLAYLIST_VERB.replace(text, "").trim()
        } else {
            val simpleMatch = SIMPLE_PLAYLIST_PREFIX.find(text)
            if (simpleMatch != null) {
                wantsPlaylist = true
                text = text.removeRange(simpleMatch.range).trim()
                text = TRAILING_PLAYLIST_VERB.replace(text, "").trim()
            } else {
                val trailMatch = TRAILING_PLAYLIST_SUFFIX.find(text)
                if (trailMatch != null) {
                    wantsPlaylist = true
                    text = text.removeRange(trailMatch.range).trim()
                }
            }
        }

        if (!wantsPlaylist) {
            text = LEADING_FILLER.replace(text, "").trim()
        }
        val stripped = TRAILING_FILLER.replace(text, "").trim()
        val topic = stripped.ifEmpty { original }
        val hasTopic = stripped.isNotEmpty()
        return WishIntent(
            wantsPlaylist = wantsPlaylist,
            cleanQuery = topic,
            playlistName = if (hasTopic) formatPlaylistName(topic) else null,
        )
    }

    /**
     * Asks for 1 to 3 short YouTube Music search terms for [wish].
     * When [json] is true, asks for `{"queries":[...],"createPlaylist":false,"playlistName":"..."}`
     * so structured Gemini output also provides intent and a clean playlist title.
     * Up to [CONTEXT_ARTISTS] from [topArtists] give gentle taste context without overriding the wish.
     */
    fun wishPrompt(
        wish: String,
        topArtists: List<String> = emptyList(),
        json: Boolean = false,
    ): String {
        val taste = topArtists.map(::clean).filter { it.isNotEmpty() }.take(CONTEXT_ARTISTS)
        val hint = if (taste.isEmpty()) "" else
            " Hörgeschmack (nur falls zum Wunsch passend, niemals den Wunsch überstimmen): ${taste.joinToString(", ")}."
        val format = if (json) {
            "Antworte NUR als JSON im Format " +
                "{\"queries\":[\"begriff 1\",\"begriff 2\"],\"createPlaylist\":false,\"playlistName\":\"Kurzer Titel\"} " +
                "mit 1 bis 3 kurzen Suchbegriffen für YouTube Music. Setze createPlaylist auf true, wenn der Nutzer eine Playlist erstellen lassen möchte."
        } else {
            "Antworte NUR mit 1 bis 3 kurzen Suchbegriffen für YouTube Music, durch Semikolon getrennt. " +
                "Keine Erklärung, keine Anführungszeichen, keine Nummerierung."
        }
        return "$format$hint\nWunsch: ${clean(wish)}"
    }

    /** Parses queries plus optional playlist intent and title from Gemini's JSON response. */
    fun parseWishPlan(modelText: String?): WishPlan {
        val queries = queries(modelText)
        val rawName = extractJsonString(modelText, field = "playlistName")
        return WishPlan(
            queries = queries,
            playlistName = rawName?.let(::formatPlaylistName),
            createPlaylist = extractJsonBoolean(modelText, field = "createPlaylist"),
        )
    }

    /** Asks Gemini to reorder existing candidate songs for [wish] using strictly their real IDs. */
    fun rerankPrompt(wish: String, candidates: List<Track>, limit: Int = candidates.size): String {
        val shown = candidates.take(MAX_RERANK_CANDIDATES)
        val maxIds = limit.coerceIn(1, shown.size.coerceAtLeast(1))
        val lines = shown.joinToString("\n") { track ->
            "${clean(track.id)} | ${clean(track.title)} | ${clean(track.artists.joinToString(", "))}"
        }
        return "Sortiere diese realen Kandidaten nach dem besten Treffer für den Wunsch. " +
            "Gib NUR JSON zurück: {\"ids\":[\"id1\",\"id2\"]}. " +
            "Verwende AUSSCHLIESSLICH IDs aus der Liste, keine Duplikate, maximal $maxIds IDs.\n" +
            "Wunsch: ${clean(wish)}\n" +
            "Kandidaten (ID | Titel | Künstler):\n$lines"
    }

    /**
     * Strictly validates reranked IDs returned by the model against [allowedIds]. Unknown and
     * duplicate IDs are discarded so the model can never invent or duplicate a song.
     */
    fun parseRerank(modelText: String?, allowedIds: Set<String>): List<String> {
        if (allowedIds.isEmpty()) return emptyList()
        val parsed = extractJsonArray(modelText, field = "ids") ?: return emptyList()
        return parsed.map { it.trim() }.filter { it in allowedIds }.distinct()
    }

    /** Asks for two short sentences in the Ente's voice explaining why the found songs fit. */
    fun replyPrompt(wish: String, tracks: List<Track>): String =
        "Du bist die Ente, eine freundliche Musik-Assistentin. Schreibe auf Deutsch höchstens zwei kurze " +
            "Sätze, die dem Nutzer erklären, warum diese Songs zu seinem Wunsch passen. Erfinde keine Songs, " +
            "nenne nur diese:\n" +
            tracks.take(REPLY_TRACKS).joinToString("\n") { "- ${clean(it.title)} von ${clean(it.artists.joinToString(", "))}" } +
            "\nWunsch: ${clean(wish)}"

    /**
     * Search terms out of the model's answer. Accepts JSON (`{"queries":[...]}` or `[...]`) as well
     * as the plain first-line format split at `;`.
     */
    fun queries(modelText: String?): List<String> {
        val raw = modelText.orEmpty().trim()
        if (raw.isEmpty()) return emptyList()

        val stripped = stripCodeFence(raw)
        if (stripped.startsWith('{') || stripped.startsWith('[')) {
            val fromJson = extractJsonArray(stripped, field = "queries")
                ?: return emptyList()
            return fromJson
                .map { clean(it) }
                .filter { it.length in 2..MAX_QUERY_CHARS }
                .distinct()
                .take(MAX_QUERIES)
        }

        val line = stripped.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: return emptyList()
        return line.split(';', '\n')
            .map { it.trim().trim('"', '\'', '„', '“', '*', '-', '•').replace(Regex("^\\d+[.)]\\s*"), "").trim() }
            .filter { it.length in 2..MAX_QUERY_CHARS }
            .distinct()
            .take(MAX_QUERIES)
    }

    /** The model's reply cleaned for the screen, `null` when there is nothing to show. */
    fun reply(modelText: String?): String? =
        modelText?.replace("*", "")?.replace("#", "")?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_REPLY_CHARS)

    /** The reply without a model, from the result only. */
    fun fallbackReply(wish: String, tracks: List<Track>): String {
        if (tracks.isEmpty()) return "Quak! Zu „${clean(wish)}“ habe ich nichts Passendes gefunden."
        val first = tracks.first()
        return "Quak! Zu „${clean(wish)}“ habe ich ${tracks.size} Songs gefunden, zum Beispiel " +
            "${first.title} von ${first.artists.joinToString(", ")}."
    }

    private fun stripCodeFence(text: String): String {
        val trimmed = text.trim()
        if (!trimmed.startsWith("```")) return trimmed
        val withoutStart = trimmed.substringAfter('\n', missingDelimiterValue = "")
        return withoutStart.substringBeforeLast("```").trim()
    }

    /** Pure-Kotlin extraction of a string array from JSON (no kotlinx.serialization in `:ai`). */
    private fun extractJsonArray(modelText: String?, field: String): List<String>? {
        val text = stripCodeFence(modelText.orEmpty())
        if (text.isEmpty()) return null

        val arrayStart = when {
            text.startsWith('[') -> 0
            text.startsWith('{') -> {
                val match = Regex(""""${Regex.escape(field)}"\s*:\s*\[""").find(text) ?: return null
                match.range.last
            }
            else -> return null
        }

        val items = ArrayList<String>()
        var i = arrayStart + 1
        while (i < text.length) {
            when (text[i]) {
                ']' -> return items
                '"' -> {
                    val parsed = readJsonString(text, i) ?: return null
                    items += parsed.first
                    i = parsed.second
                }
                ' ', '\t', '\r', '\n', ',' -> i++
                else -> return null
            }
        }
        return null
    }

    private fun readJsonString(text: String, startQuote: Int): Pair<String, Int>? {
        val out = StringBuilder()
        var i = startQuote + 1
        while (i < text.length) {
            val ch = text[i]
            when (ch) {
                '"' -> return out.toString() to (i + 1)
                '\\' -> {
                    if (i + 1 >= text.length) return null
                    when (val esc = text[i + 1]) {
                        '"', '\\', '/' -> { out.append(esc); i += 2 }
                        'n' -> { out.append('\n'); i += 2 }
                        'r' -> { out.append('\r'); i += 2 }
                        't' -> { out.append('\t'); i += 2 }
                        'b' -> { out.append('\b'); i += 2 }
                        'f' -> { out.append('\u000C'); i += 2 }
                        'u' -> {
                            if (i + 5 >= text.length) return null
                            val hex = text.substring(i + 2, i + 6).toIntOrNull(16) ?: return null
                            out.append(hex.toChar())
                            i += 6
                        }
                        else -> return null
                    }
                }
                else -> { out.append(ch); i++ }
            }
        }
        return null
    }

    private fun extractJsonString(modelText: String?, field: String): String? {
        val text = stripCodeFence(modelText.orEmpty())
        if (!text.startsWith('{')) return null
        val match = Regex(""""${Regex.escape(field)}"\s*:\s*"""").find(text) ?: return null
        return readJsonString(text, match.range.last)?.first
    }

    private fun extractJsonBoolean(modelText: String?, field: String): Boolean {
        val text = stripCodeFence(modelText.orEmpty())
        if (!text.startsWith('{')) return false
        val match = Regex(""""${Regex.escape(field)}"\s*:\s*(true|false)\b""", RegexOption.IGNORE_CASE).find(text)
            ?: return false
        return match.groupValues[1].equals("true", ignoreCase = true)
    }

    private fun formatPlaylistName(raw: String): String? {
        var cleaned = clean(raw)
            .trim('.', '!', '?', ',', ';', ':', '-', '•')
            .trim()
        if (cleaned.length >= 2 &&
            ((cleaned.startsWith('"') && cleaned.endsWith('"')) ||
                (cleaned.startsWith('\'') && cleaned.endsWith('\'')) ||
                (cleaned.startsWith('„') && cleaned.endsWith('“')))
        ) {
            cleaned = cleaned.substring(1, cleaned.length - 1).trim()
        }
        cleaned = cleaned.take(MAX_PLAYLIST_NAME_CHARS).trim()
        if (cleaned.length < 2) return null
        return cleaned.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase() else ch.toString()
        }
    }

    /** One line, no control characters, short: a song title can hold anything. */
    private fun clean(text: String): String =
        text.map { if (it.isISOControl()) ' ' else it }.joinToString("").replace(Regex("\\s+"), " ").trim().take(MAX_WISH_CHARS)
}
