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

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** What an import came to, for the screen to word. */
sealed interface RadioMessage {
    data class Added(val count: Int) : RadioMessage
    data object NothingFound : RadioMessage
    data object NotAnAddress : RadioMessage
    data object TooBig : RadioMessage
    data class Failed(val reason: String?) : RadioMessage
}

/** The radio stations: adding them from a list, an address or a file, and removing them. */
class RadioViewModel(
    private val store: RadioStore,
    private val http: OkHttpClient,
    private val directory: RadioBrowserClient,
) : ViewModel() {

    /** What the search of the directory came to. */
    data class Search(
        val searching: Boolean = false,
        val found: List<FoundStation>? = null,
        val error: String? = null,
    )

    private val _search = MutableStateFlow(Search())
    val search: StateFlow<Search> = _search.asStateFlow()

    init {
        // The stations are there when the screen opens, nobody has to search first
        find("", null, null)
    }

    /** Looks stations up in the directory, German speaking ones of Germany, Austria and Switzerland, A to Z. */
    fun find(query: String, country: RadioCountry?, tag: String?) {
        _search.value = Search(searching = true)
        viewModelScope.launch {
            _search.value = try {
                Search(found = directory.find(query, country, tag))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Search(error = e.message ?: e.javaClass.simpleName)
            }
        }
    }

    /** Saves a station of the search. */
    fun save(station: FoundStation) {
        _message.value = RadioMessage.Added(store.add(listOf(ParsedStation(station.name, station.url, station.favicon))))
    }

    /** Saves a station of the search and makes it a favorite. */
    fun saveFavorite(station: FoundStation) = store.addFavorite(ParsedStation(station.name, station.url, station.favicon))

    fun toggleFavorite(station: RadioStation) = store.setFavorite(station.id, !station.favorite)

    val stations: StateFlow<List<RadioStation>> = store.stations

    private val _message = MutableStateFlow<RadioMessage?>(null)
    val message: StateFlow<RadioMessage?> = _message.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    fun messageShown() {
        _message.value = null
    }

    fun remove(id: String) = store.remove(id)

    /** Adds one station by hand. */
    fun add(name: String, url: String) {
        val address = url.trim()
        _message.value = if (!StationListParser.isWebAddress(address))
            RadioMessage.NotAnAddress
        else
            RadioMessage.Added(store.add(listOf(ParsedStation(name.trim().ifEmpty { address }, address))))
    }

    /** The text of a list file the user picked. */
    fun importText(text: String) {
        // A file that is an HLS playlist has no address of its own to add
        if (StationListParser.isHlsPlaylist(text)) {
            _message.value = RadioMessage.NothingFound
            return
        }
        val stations = StationListParser.parse(text)
        _message.value = if (stations.isEmpty())
            RadioMessage.NothingFound
        else
            RadioMessage.Added(store.add(stations))
    }

    /**
     * Fetches the list at [url]. An address that is a stream itself (the answer is audio) is added
     * as one station. A list is read up to [MAX_BYTES], more is refused.
     */
    fun importUrl(url: String) {
        val address = url.trim()
        if (!StationListParser.isWebAddress(address)) {
            _message.value = RadioMessage.NotAnAddress
            return
        }

        _busy.value = true
        viewModelScope.launch {
            _message.value = try {
                withContext(Dispatchers.IO) { fetch(address) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                RadioMessage.Failed(e.message)
            } finally {
                _busy.value = false
            }
        }
    }

    private fun fetch(address: String): RadioMessage =
        http.newCall(Request.Builder().url(address).build()).execute().use { response ->
            if (!response.isSuccessful) return RadioMessage.Failed("HTTP ${response.code}")

            val type = response.header("Content-Type").orEmpty().lowercase()
            // A list in audio clothing (audio/mpegurl) is read, any other audio is a stream itself
            if ((type.startsWith("audio/") && !type.contains("mpegurl")) || type.startsWith("application/ogg"))
                return RadioMessage.Added(store.add(listOf(ParsedStation(address, address))))

            val source = response.body.source()
            source.request(MAX_BYTES + 1)
            if (source.buffer.size > MAX_BYTES) return RadioMessage.TooBig

            val text = source.readUtf8()
            // An HLS playlist is a stream, the address is the station
            if (StationListParser.isHlsPlaylist(text))
                return RadioMessage.Added(store.add(listOf(ParsedStation(address, address))))

            val stations = StationListParser.parse(text)
            if (stations.isEmpty()) RadioMessage.NothingFound
            else RadioMessage.Added(store.add(stations))
        }

    private companion object {
        const val MAX_BYTES = 1_000_000L
    }
}
