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
package de.entenmusic.radio

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/** A station the directory found, not saved yet. [id] is the directory's own id of it. */
data class FoundStation(
    val id: String,
    val name: String,
    val url: String,
    val codec: String?,
    val bitrate: Int,
    val countryCode: String?,
    val language: String?,
    val clicks: Int,
    val favicon: String? = null,
)

/** The countries the directory is searched in: German speaking stations of Germany, Austria and Switzerland. */
enum class RadioCountry(val code: String) { DE("DE"), AT("AT"), CH("CH") }

/**
 * The station directory of radio-browser.info: a free, community kept list of web radio stations
 * that needs no account and no key. [find] searches it by name, country and genre.
 *
 * The directory runs on several servers; a request goes to the next one when a server does not
 * answer. The answers are the directory's, it checks the streams itself and hides the ones that
 * did not work ([hidebroken]), but a station can still be down when you tap it.
 */
class RadioBrowserClient(private val http: OkHttpClient) {

    /**
     * The stations for the search: the most listened to ones (up to [LIMIT] of each country), in the
     * order of the alphabet. Only stations of Germany, Austria
     * and Switzerland, and of those only the ones that are German speaking or do not say what
     * they speak (Switzerland has French and Italian stations too).
     *
     * @param query part of the name, blank for no filter on the name
     * @param country one of the three countries, `null` for all three
     * @param tag a genre or topic (`rock`), `null` for every one
     * @throws IOException when no server answers for any of the countries
     */
    suspend fun find(query: String, country: RadioCountry?, tag: String?): List<FoundStation> =
        withContext(Dispatchers.IO) {
            val countries = country?.let { listOf(it) } ?: RadioCountry.entries
            var failure: IOException? = null
            var answered = false
            val all = countries.flatMap { each ->
                try {
                    searchCountry(query, each.code, tag).also { answered = true }
                } catch (e: IOException) {
                    failure = e
                    emptyList()
                }
            }
            if (!answered) throw failure ?: IOException("No station server")
            // The most listened to of each country, then in the order of the alphabet
            val popular = all.filter { speaksGerman(it) }.distinctBy { it.url }
                .sortedByDescending { it.clicks }.take(MAX_ALL)
            alphabetical(popular)
        }

    private fun searchCountry(query: String, countryCode: String, tag: String?): List<FoundStation> {
        var failure: IOException? = null
        for (host in SERVERS) {
            try {
                return parse(fetch(searchUrl(host, query, countryCode, tag, LIMIT)))
            } catch (e: IOException) {
                failure = e
            }
        }
        throw failure ?: IOException("No station server")
    }

    private fun fetch(url: HttpUrl): String {
        val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        return http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            response.body.string()
        }
    }

    internal companion object {
        const val USER_AGENT = "EntenMusic/1.0 (https://github.com/EntenMedia/EntenMusic)"
        /** Stations asked of each country, the ones listened to most. */
        const val LIMIT = 500

        /** Stations shown at most, over the three countries. */
        const val MAX_ALL = 1_200

        /** The directory's servers, tried one after the other. */
        val SERVERS = listOf("de1.api.radio-browser.info", "de2.api.radio-browser.info", "fi1.api.radio-browser.info")

        private val json = Json { ignoreUnknownKeys = true }

        /** Names in the order of the German alphabet, an umlaut next to its vowel, case ignored. */
        private val NAMES = java.text.Collator.getInstance(java.util.Locale.GERMAN).apply {
            strength = java.text.Collator.SECONDARY
        }

        /** The stations A to Z by name. */
        fun alphabetical(stations: List<FoundStation>): List<FoundStation> = sortedByName(stations, FoundStation::name)

        /** [items] A to Z by the name [name] gives. */
        fun <T> sortedByName(items: List<T>, name: (T) -> String): List<T> =
            items.sortedWith { a, b -> NAMES.compare(name(a).trim(), name(b).trim()) }

        /** The letter a name is listed under, `#` for a name that starts with no letter. */
        fun letterOf(name: String): Char {
            val first = name.trim().firstOrNull() ?: return '#'
            val base = java.text.Normalizer.normalize(first.toString(), java.text.Normalizer.Form.NFD)
                .firstOrNull() ?: return '#'
            return if (base.isLetter()) base.uppercaseChar() else '#'
        }

        fun searchUrl(host: String, query: String, countryCode: String?, tag: String?, limit: Int): HttpUrl =
            "https://$host/json/stations/search".toHttpUrl().newBuilder().apply {
                if (query.isNotBlank()) addQueryParameter("name", query.trim())
                countryCode?.takeIf { it.isNotBlank() }?.let { addQueryParameter("countrycode", it.uppercase()) }
                tag?.takeIf { it.isNotBlank() }?.let { addQueryParameter("tag", it.trim().lowercase()) }
                addQueryParameter("hidebroken", "true")
                addQueryParameter("order", "clickcount")
                addQueryParameter("reverse", "true")
                addQueryParameter("limit", limit.toString())
            }.build()

        /** Whether the station is German speaking, or does not say what it speaks. */
        fun speaksGerman(station: FoundStation): Boolean {
            val language = station.language?.lowercase() ?: return true
            return GERMAN.any { it in language }
        }

        private val GERMAN = listOf("german", "deutsch", "alemannic", "bavarian", "austrian", "swiss")

        /**
         * The stations of an answer. The address the directory resolved is used (a playlist link
         * is already followed), a station without a name or without a web address is left out, a
         * stream that several entries share is listed once.
         */
        fun parse(body: String): List<FoundStation> {
            val list = try {
                json.parseToJsonElement(body) as? JsonArray
            } catch (_: Exception) {
                null
            } ?: return emptyList()

            val seen = HashSet<String>()
            return list.asSequence()
                .mapNotNull { it as? JsonObject }
                .mapNotNull { item ->
                    fun text(key: String) = item[key]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

                    val url = text("url_resolved") ?: text("url") ?: return@mapNotNull null
                    val name = text("name") ?: return@mapNotNull null
                    if (!StationListParser.isWebAddress(url)) return@mapNotNull null
                    FoundStation(
                        id = text("stationuuid") ?: url,
                        name = name,
                        url = url,
                        codec = text("codec")?.takeIf { !it.equals("unknown", ignoreCase = true) },
                        bitrate = item["bitrate"]?.jsonPrimitive?.intOrNull ?: 0,
                        countryCode = text("countrycode"),
                        language = text("language"),
                        clicks = item["clickcount"]?.jsonPrimitive?.intOrNull ?: 0,
                        favicon = text("favicon")?.takeIf { StationListParser.isWebAddress(it) },
                    )
                }
                .filter { seen.add(it.url) }
                .toList()
        }
    }
}
