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

import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.entenmusic.R
import de.entenmusic.playback.PlayableSong
import de.entenmusic.playback.PlayerConnection
import de.entenmusic.playback.PlayerIcons
import de.entenmusic.ui.rememberIsWide
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

/** The web radio stations: play, import from an address or a file, add by hand, remove. */
@Composable
fun RadioScreen(onBack: () -> Unit, viewModel: RadioViewModel = koinViewModel()) {
    val player = koinInject<PlayerConnection>()
    val stations by viewModel.stations.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val search by viewModel.search.collectAsStateWithLifecycle()
    var searchText by remember { mutableStateOf("") }
    var country by remember { mutableStateOf<RadioCountry?>(null) }
    var genre by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    var address by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = try {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { readCapped(it) }
        } catch (_: Exception) {
            null
        }
        if (text == null || text.length > MAX_FILE_BYTES) viewModel.importText("") else viewModel.importText(text)
    }

    // The stations in the order of the alphabet, narrowed by what is typed in the search field
    val filter = searchText.trim()
    fun matches(name: String) = filter.isEmpty() || name.contains(filter, ignoreCase = true)
    // A tap on a letter of the bar shows only the stations that start with it
    var letter by remember { mutableStateOf<Char?>(null) }
    fun inLetter(name: String) = letter == null || RadioBrowserClient.letterOf(name) == letter
    // The pick "Favorites" next to the countries: only the stations marked with the star
    var onlyFavorites by remember { mutableStateOf(false) }
    val mine = remember(stations, filter, letter, onlyFavorites) {
        RadioBrowserClient.sortedByName(
            stations.filter { (!onlyFavorites || it.favorite) && matches(it.name) && inLetter(it.name) },
            RadioStation::name,
        )
    }
    val savedAddresses = remember(stations) { stations.map { it.url }.toSet() }
    val directory = remember(search.found, savedAddresses, filter, letter, onlyFavorites) {
        if (onlyFavorites) emptyList()
        else search.found.orEmpty().filter { it.url !in savedAddresses && matches(it.name) && inLetter(it.name) }
    }
    // The letters there are stations for, before the letter narrows the list
    val availableLetters = remember(stations, search.found, savedAddresses, filter, onlyFavorites) {
        (stations.filter { (!onlyFavorites || it.favorite) && matches(it.name) }.map { it.name } +
            (if (onlyFavorites) emptyList() else search.found.orEmpty())
                .filter { it.url !in savedAddresses && matches(it.name) }.map { it.name })
            .map(RadioBrowserClient::letterOf).toSet()
    }
    // The station's own address is what plays, the player does not look it up. The queue is the
    // list as shown, so next and previous follow the alphabet
    val minePlayable = mine.map { PlayableSong(RadioIds.of(it.id), it.name, emptyList(), artwork = it.favicon?.toUri(), uri = it.url.toUri()) }
    val directoryPlayable = directory.map { PlayableSong(RadioIds.of(it.id), it.name, emptyList(), artwork = it.favicon?.toUri(), uri = it.url.toUri()) }

    val wide = rememberIsWide()

    val header: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(PlayerIcons.Back, stringResource(R.string.action_back)) }
            Text(
                stringResource(R.string.radio_title),
                modifier = Modifier.padding(start = 12.dp),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
    }
    val finding: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.radio_search_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
            OutlinedTextField(
                value = searchText,
                onValueChange = { searchText = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.radio_search_query)) },
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = onlyFavorites,
                    onClick = { onlyFavorites = !onlyFavorites },
                    label = { Text("★ " + stringResource(R.string.radio_favorites)) },
                )
                FilterChip(
                    selected = country == null,
                    onClick = {
                        country = null
                        viewModel.find(searchText, null, genre)
                    },
                    label = { Text(stringResource(R.string.radio_country_all)) },
                )
                RadioCountry.entries.forEach { each ->
                    FilterChip(
                        selected = country == each,
                        onClick = {
                            country = each
                            viewModel.find(searchText, each, genre)
                        },
                        label = { Text(each.code) },
                    )
                }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                GENRES.forEach { (label, tag) ->
                    FilterChip(
                        selected = genre == tag,
                        onClick = {
                            genre = if (genre == tag) null else tag
                            viewModel.find(searchText, country, genre)
                        },
                        label = { Text(label) },
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = !search.searching,
                    onClick = { viewModel.find(searchText, country, genre) },
                ) { Text(stringResource(R.string.radio_search_go)) }
                // Asks the directory again with the same filters, for stations that came or went
                OutlinedButton(
                    enabled = !search.searching,
                    onClick = { viewModel.find(searchText, country, genre) },
                ) { Text(stringResource(R.string.radio_refresh)) }
            }
            Text(
                stringResource(R.string.radio_search_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    val adding: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.radio_address)) },
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.radio_name_optional)) },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = !busy && address.isNotBlank(), onClick = {
                    viewModel.importUrl(address)
                }) { Text(stringResource(R.string.radio_import_list)) }
                OutlinedButton(enabled = address.isNotBlank(), onClick = {
                    viewModel.add(name, address)
                }) { Text(stringResource(R.string.radio_add_station)) }
                OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }) {
                    Text(stringResource(R.string.radio_import_file))
                }
            }
            message?.let { RadioMessageText(it, viewModel::messageShown) }
            Text(
                stringResource(R.string.radio_hls_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    val listBody: @Composable (Modifier) -> Unit = { modifier ->
        LazyColumn(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (search.searching) item(key = "searching") { Text(stringResource(R.string.radio_searching)) }
            search.error?.let { reason ->
                item(key = "error") {
                    Text(stringResource(R.string.radio_search_failed, reason), color = MaterialTheme.colorScheme.error)
                }
            }

            if (mine.isNotEmpty()) {
                item(key = "mine-title") { SectionTitle(stringResource(R.string.radio_saved_title)) }
                var last: Char? = null
                mine.forEachIndexed { index, station ->
                    val letter = RadioBrowserClient.letterOf(station.name)
                    if (letter != last) {
                        last = letter
                        item(key = "mine-letter:$letter") { LetterHeader(letter) }
                    }
                    item(key = "mine:" + station.id) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { player.play(minePlayable, index) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            StationLogo(station.favicon)
                            Text(
                                station.name,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 12.dp),
                                maxLines = 1,
                            )
                            TextButton(onClick = { viewModel.toggleFavorite(station) }) {
                                Text(if (station.favorite) "★" else "☆")
                            }
                            TextButton(onClick = { viewModel.remove(station.id) }) { Text("✕") }
                        }
                        HorizontalDivider()
                    }
                }
            }

            if (directory.isNotEmpty()) {
                item(key = "found-title") { SectionTitle(stringResource(R.string.radio_found_title)) }
                var last: Char? = null
                directory.forEachIndexed { index, station ->
                    val letter = RadioBrowserClient.letterOf(station.name)
                    if (letter != last) {
                        last = letter
                        item(key = "found-letter:$letter") { LetterHeader(letter) }
                    }
                    item(key = "found:" + station.id) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { player.play(directoryPlayable, index) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            StationLogo(station.favicon)
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 12.dp),
                            ) {
                                Text(station.name, maxLines = 1)
                                Text(
                                    listOfNotNull(
                                        station.countryCode,
                                        station.codec,
                                        station.bitrate.takeIf { it > 0 }?.let { "$it kbit/s" },
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = { viewModel.saveFavorite(station) }) { Text("☆") }
                            TextButton(onClick = { viewModel.save(station) }) {
                                Text(stringResource(R.string.radio_save))
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }

            if (!search.searching && mine.isEmpty() && directory.isEmpty()) {
                item(key = "empty") {
                    Text(
                        stringResource(
                            if (stations.isEmpty() && search.found.isNullOrEmpty()) R.string.radio_empty
                            else R.string.radio_search_empty,
                        ),
                    )
                }
            }
        }
    }

    val list: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier = modifier) {
            LetterBar(availableLetters, letter) { letter = if (letter == it) null else it }
            listBody(Modifier.weight(1f))
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        if (wide) {
            // Adding on the left, the stations on the right, each scrolls on its own
            Row(
                modifier = Modifier
                    .safeDrawingPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    header()
                    finding()
                    adding()
                }
                list(Modifier.weight(1f))
            }
        } else {
            Column(
                modifier = Modifier
                    .safeDrawingPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                header()
                finding()
                adding()
                list(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        modifier = Modifier.padding(top = 8.dp),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.secondary,
    )
}

/** The letter a run of stations starts with. */
@Composable
private fun LetterHeader(letter: Char) {
    Text(
        letter.toString(),
        modifier = Modifier.padding(top = 8.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.tertiary,
    )
}

@Composable
private fun RadioMessageText(message: RadioMessage, onShown: () -> Unit) {
    val text = when (message) {
        is RadioMessage.Added -> pluralStringResource(R.plurals.radio_added, message.count, message.count)
        RadioMessage.NothingFound -> stringResource(R.string.radio_nothing_found)
        RadioMessage.NotAnAddress -> stringResource(R.string.radio_not_an_address)
        RadioMessage.TooBig -> stringResource(R.string.radio_too_big)
        is RadioMessage.Failed -> stringResource(R.string.radio_failed, message.reason.orEmpty())
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text,
            modifier = Modifier.weight(1f),
            color = if (message is RadioMessage.Failed) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.tertiary,
        )
        TextButton(onClick = onShown) { Text(stringResource(R.string.action_ok)) }
    }
}

private const val MAX_FILE_BYTES = 1_000_000

/** The genres to pick from: what the user reads, and the tag the directory knows it by. */
private val GENRES = listOf(
    "Pop" to "pop", "Rock" to "rock", "Schlager" to "schlager", "Hits" to "hits", "Charts" to "charts",
    "Dance" to "dance", "Elektronik" to "electronic", "Oldies" to "oldies", "80er" to "80s", "90er" to "90s",
    "Jazz" to "jazz", "Klassik" to "classical", "Volksmusik" to "volksmusik", "Nachrichten" to "news",
)

/** Reads at most one character more than the limit, so a file over it is told from one at it. */
private fun readCapped(reader: java.io.Reader): String {
    val buffer = CharArray(MAX_FILE_BYTES + 1)
    var length = 0
    while (length < buffer.size) {
        val read = reader.read(buffer, length, buffer.size - length)
        if (read < 0) break
        length += read
    }
    return String(buffer, 0, length)
}


/** The logo of a station on a plain tile; the radio icon shows where there is none or it doesn't load. */
@Composable
private fun StationLogo(url: String?) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Icon(PlayerIcons.Radio, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        if (url != null) AsyncImage(
            model = url,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp),
        )
    }
}

/**
 * The letters A to Z and `#` (names that start with a digit or sign) as a bar to scroll sideways:
 * a tap shows only the stations of that letter, a second tap shows all again. Letters without a
 * station are dimmed and do nothing.
 */
@Composable
private fun LetterBar(available: Set<Char>, selected: Char?, onPick: (Char) -> Unit) {
    val letters = remember { listOf('#') + ('A'..'Z').toList() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        letters.forEach { char ->
            FilterChip(
                selected = char == selected,
                enabled = char in available || char == selected,
                onClick = { onPick(char) },
                label = { Text(char.toString()) },
            )
        }
    }
}
