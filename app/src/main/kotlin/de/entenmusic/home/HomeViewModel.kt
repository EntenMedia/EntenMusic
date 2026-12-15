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
package de.entenmusic.home

import de.entenmusic.debuglog.DebugLog // DEBUGLOG-TEMP
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.entenmusic.library.SongStore
import de.entenmusic.ai.WantedTrack
import de.entenmusic.playback.PlayableSong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import me.knighthat.kreate3.database.repository.RemoteSong
import me.knighthat.kreate3.provider.youtube.YouTubeItem
import me.knighthat.kreate3.provider.youtube.YouTubeProvider
import me.knighthat.kreate3.provider.youtube.YouTubeSearchFilter
import java.util.Calendar

/** What a tap on a card of the home screen plays. */
sealed interface HomeAction {
    data class Song(val remote: RemoteSong) : HomeAction
    data class Album(val id: String) : HomeAction
    data class Playlist(val remoteId: String) : HomeAction
}

data class HomeCard(
    val key: String,
    val title: String,
    val subtitle: String?,
    val image: Uri?,
    val action: HomeAction,
)

data class HomeRow(val title: String, val cards: List<HomeCard>)

/**
 * @property seasonal playlists of the time of the year
 * @property rows the rows of YouTube Music's home page: quick picks, new releases and the like
 */
data class HomeState(
    val seasonal: List<HomeRow> = emptyList(),
    /** New albums and the songs of the moment in the country that is set, `null` until they are there. */
    val newAlbums: HomeRow? = null,
    val trending: HomeRow? = null,
    val rows: List<HomeRow> = emptyList(),
    val loading: Boolean = true,
    /** Offline mode is on: nothing is asked of YouTube Music. */
    val offline: Boolean = false,
    val error: String? = null,
    val notice: String? = null,
    /** The genre picked, `null` when none is. */
    val genre: HomeGenre? = null,
    /** The playlists of [genre], `null` while they load. */
    val genreRow: HomeRow? = null,
    /** The top songs of [genre], `null` while they load. */
    val genreCharts: HomeRow? = null,
    /** Whether [genreCharts] is Apple's chart of the genre (else the search ranking of YouTube Music). */
    val genreChartsFromFeed: Boolean = false,
)

/**
 * The home screen's offers: the rows of YouTube Music's home page (they depend on the country,
 * nobody is signed in there) and playlists for the season, found by searching. Nothing here is
 * made up, when YouTube has no rows the screen says so.
 */
class HomeViewModel(
    private val youTube: YouTubeProvider,
    private val store: SongStore,
    private val genreFeed: de.entenmusic.charts.GenreChartFeed,
    private val resolver: de.entenmusic.importing.TrackResolver,
    private val userSongs: me.knighthat.kreate3.database.repository.UserSongRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state.asStateFlow()

    init {
        load()
        // A new country brings the other rows of YouTube Music at once
        viewModelScope.launch {
            me.knighthat.kreate3.preferences.Preferences.YOUTUBE_REGION.state.drop(1).collect { load() }
        }
        viewModelScope.launch {
            me.knighthat.kreate3.preferences.Preferences.OFFLINE_MODE.state.drop(1).collect { load() }
        }
    }

    fun load() {
        if (me.knighthat.kreate3.preferences.Preferences.OFFLINE_MODE.value) {
            _state.value = HomeState(loading = false, offline = true)
            return
        }
        _state.value = HomeState()
        // Every source stands alone: its own time limit, its row shows as soon as it is there, and
        // the "loading" ends at the latest after SHOW_LIMIT_MS whatever hangs
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val started = System.currentTimeMillis()
            fun took() = (System.currentTimeMillis() - started).toString() + " ms"
            val watchdog = launch {
                kotlinx.coroutines.delay(SHOW_LIMIT_MS)
                if (_state.value.loading) {
                    de.entenmusic.debuglog.DebugLog.i("Home", "loading ended by the time limit") // DEBUGLOG-TEMP
                    _state.value = _state.value.copy(loading = false)
                }
            }
            try {
                coroutineScope {
                    val jobs = listOf(
                        // The two short pages go first: the many searches of the season would hold them back
                        launch {
                            val row = limited("newAlbums") { newAlbums() }
                            if (row != null) _state.value = _state.value.copy(newAlbums = row)
                        },
                        launch {
                            val row = limited("trending") { trending() }
                            if (row != null) _state.value = _state.value.copy(trending = clean(row))
                        },
                        launch {
                            val row = limited("seasonal") { seasonal() }
                            if (row != null) _state.value = _state.value.copy(seasonal = row)
                        },
                        launch {
                            val list = limited("home") { rows() }
                            de.entenmusic.debuglog.DebugLog.i("Home", "home rows: ${list?.size} after ${took()}") // DEBUGLOG-TEMP
                            if (list != null) _state.value = _state.value.copy(rows = list.map { clean(it) })
                        },
                    )
                    jobs.forEach { it.join() }
                }
                _state.value = _state.value.copy(loading = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(loading = false, error = e.message ?: e.javaClass.simpleName)
            } finally {
                watchdog.cancel()
            }
        }
    }

    private var loadJob: Job? = null

    /** The row without the songs that are disliked, they are not offered again. */
    private suspend fun clean(row: HomeRow): HomeRow {
        val disliked = try {
            userSongs.listDislikedIds()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return row
        }
        if (disliked.isEmpty()) return row
        return row.copy(cards = row.cards.filter { !it.key.startsWith("song:") || it.key.removePrefix("song:") !in disliked })
    }

    /** [block] or `null` when it fails or takes longer than [SOURCE_LIMIT_MS]. */
    private suspend fun <T> limited(name: String, block: suspend () -> T): T? = try {
        kotlinx.coroutines.withTimeoutOrNull(SOURCE_LIMIT_MS) { block() }
            ?: run {
                de.entenmusic.debuglog.DebugLog.i("Home", "$name: no answer in time") // DEBUGLOG-TEMP
                null
            }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        de.entenmusic.debuglog.DebugLog.i("Home", "$name failed: ${e.javaClass.simpleName} ${e.message}") // DEBUGLOG-TEMP
        null
    }

    private var genreJob: Job? = null
    private var chartsJob: Job? = null

    /** Plays the songs of the chart row from the card [index] on. */
    fun playChart(row: HomeRow, index: Int, onReady: (List<PlayableSong>, Int) -> Unit) {
        viewModelScope.launch {
            val remote = row.cards.mapNotNull { (it.action as? HomeAction.Song)?.remote }
            if (remote.isEmpty()) return@launch
            remote.forEach { runCatching { store.store(it) } }
            onReady(remote.map { it.toPlayable() }, index.coerceIn(0, remote.lastIndex))
        }
    }

    /** Picks a genre and looks its playlists up, picking it again lets go of it. */
    fun selectGenre(genre: HomeGenre) {
        genreJob?.cancel()
        if (_state.value.genre == genre) {
            _state.value = _state.value.copy(genre = null, genreRow = null, genreCharts = null, genreChartsFromFeed = false)
            return
        }
        _state.value = _state.value.copy(genre = genre, genreRow = null, genreCharts = null, genreChartsFromFeed = false)
        // First the chart of the genre from the feed, its songs looked up on YouTube Music. Without a
        // usable chart (genre without a number, feed gone, old or empty) the songs YouTube Music's
        // search ranks first for the genre are shown, and the note says which of the two it is
        chartsJob?.cancel()
        chartsJob = viewModelScope.launch {
            val fromFeed = try {
                genreFeed.top(genre.label)?.let { chart ->
                    coroutineScope {
                        chart.entries.map { entry ->
                            async {
                                try {
                                    resolver.resolve(WantedTrack(entry.title, listOf(entry.artist)))
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    null
                                }
                            }
                        }.map { it.await() }
                    }.filterNotNull().map { song ->
                        HomeCard(
                            key = "song:${song.song.id}",
                            title = song.song.name ?: song.song.id,
                            subtitle = song.artists.mapNotNull { it.name }.joinToString(", ").ifBlank { null },
                            image = song.song.thumbnail ?: song.album?.thumbnail,
                            action = HomeAction.Song(song),
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (!fromFeed.isNullOrEmpty()) {
                if (_state.value.genre == genre) {
                    _state.value = _state.value.copy(genreCharts = HomeRow(genre.label, fromFeed), genreChartsFromFeed = true)
                }
                return@launch
            }
            val cards = try {
                youTube.search(genre.query.removeSuffix(" Playlist"), YouTubeSearchFilter.SONGS).items
                    .filterIsInstance<YouTubeItem.SongItem>()
                    .mapNotNull { it.toCard() }
                    .take(CHART_SIZE)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            if (_state.value.genre == genre) {
                _state.value = _state.value.copy(genreCharts = HomeRow(genre.label, cards), genreChartsFromFeed = false)
            }
        }
        genreJob = viewModelScope.launch {
            val started = System.nanoTime() // DEBUGLOG-TEMP
            val cards = try {
                familiarPlaylists(genre)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                DebugLog.e("Genre", "${genre.label} failed: ${e.javaClass.simpleName}: ${e.message}") // DEBUGLOG-TEMP
                emptyList()
            }
            DebugLog.i("Genre", "${genre.label} query='${genre.query}': ${cards.size} playlists in ${(System.nanoTime() - started) / 1_000_000} ms") // DEBUGLOG-TEMP
            _state.value = _state.value.copy(genreRow = HomeRow(genre.label, cards))
        }
    }

    /**
     * The playlists of a genre or mood, the ones from Germany first. A plain search ranks by
     * reach worldwide, "series sound" then finds mostly Indian and Asian series. So the search is
     * asked for Germany too, its hits come first, and in both lists the playlists in Latin script
     * and without a regional marker come before the others. The others stay, after the rest.
     */
    private suspend fun familiarPlaylists(genre: HomeGenre): List<HomeCard> = coroutineScope {
        suspend fun search(query: String): List<HomeCard> = try {
            youTube.search(query, YouTubeSearchFilter.FEATURED_PLAYLISTS).items.mapNotNull { it.toCard() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }

        val local = async { search("${genre.query} Deutschland") }
        val plain = async { search(genre.query) }
        val unfamiliarAllowed = genre.label in REGIONAL_STYLES
        (local.await() + plain.await())
            .distinctBy { it.key }
            .sortedBy { if (unfamiliarAllowed || isFamiliar(it.title)) 0 else 1 }
            .take(MAX_CARDS)
    }

    private fun isFamiliar(title: String): Boolean {
        val latin = title.codePoints().toArray().all { cp ->
            !Character.isLetter(cp) || Character.UnicodeScript.of(cp) == Character.UnicodeScript.LATIN
        }
        return latin && REGIONAL_MARKERS.none { title.contains(it, ignoreCase = true) }
    }

    fun noticeShown() {
        _state.value = _state.value.copy(notice = null)
    }

    /**
     * Plays [action] at once and puts the [following] songs of its row in the queue, so the player
     * has a next song and the user can go on swiping.
     */
    fun playSong(action: HomeAction.Song, following: List<HomeAction.Song>, player: de.entenmusic.playback.PlayerConnection) {
        play(action) { songs ->
            player.play(songs, 0)
            viewModelScope.launch {
                following.take(FOLLOWING_MAX).forEach { next ->
                    runCatching { store.store(next.remote) }
                        .onSuccess { player.addToQueue(next.remote.toPlayable()) }
                }
            }
        }
    }

    /** Looks up the songs of the card and gives them to [onReady] to play. */
    fun play(action: HomeAction, onReady: (List<PlayableSong>) -> Unit) {
        viewModelScope.launch {
            try {
                val remote = when (action) {
                    is HomeAction.Song -> listOf(action.remote)
                    is HomeAction.Album -> youTube.albumPage(action.id)?.songs.orEmpty()
                    is HomeAction.Playlist -> youTube.allPlaylistSongs(action.remoteId).orEmpty()
                }
                if (remote.isEmpty()) {
                    _state.value = _state.value.copy(notice = "Dazu hat YouTube Music keine abspielbaren Songs geliefert.")
                    return@launch
                }
                // The history links to stored songs, so they are stored before they play
                remote.forEach { runCatching { store.store(it) } }
                onReady(remote.map { it.toPlayable() })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(notice = e.message ?: e.javaClass.simpleName)
            }
        }
    }

    private suspend fun seasonal(): List<HomeRow> = coroutineScope {
        val month = Calendar.getInstance().get(Calendar.MONTH) + 1
        SeasonalThemes.of(month).map { theme ->
            async {
                try {
                    val cards = youTube.search(theme.query, YouTubeSearchFilter.FEATURED_PLAYLISTS).items
                        .mapNotNull { it.toCard() }
                        .take(MAX_CARDS)
                    HomeRow(theme.title, cards)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    HomeRow(theme.title, emptyList())
                }
            }
        }.map { it.await() }.filter { it.cards.isNotEmpty() }
    }

    /** The new albums of the week for the country, from YouTube Music's page of new releases. */
    private suspend fun newAlbums(): HomeRow? = try {
        val items = youTube.newReleases().flatMap { it.items }
        de.entenmusic.debuglog.DebugLog.i("Home", "new releases items: " + items.groupingBy { it::class.simpleName }.eachCount()) // DEBUGLOG-TEMP
        // Albums first; when the page shows its releases as something else, those are shown as they are
        val cards = (items.filterIsInstance<YouTubeItem.AlbumItem>().ifEmpty { items.filter { it !is YouTubeItem.ArtistItem } })
            .mapNotNull { it.toCard() }
            .distinctBy { it.key }
            .take(MAX_NEW)
        if (cards.isEmpty()) null else HomeRow("Neue Alben", cards)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        de.entenmusic.debuglog.DebugLog.i("Home", "newAlbums failed: ${e.javaClass.simpleName} ${e.message}") // DEBUGLOG-TEMP
        null
    }

    /** The songs of the moment for the country: the song rows of the charts page, in the order YouTube gives them. */
    private suspend fun trending(): HomeRow? = try {
        val items = youTube.charts().flatMap { it.items }
        de.entenmusic.debuglog.DebugLog.i("Home", "charts items: " + items.groupingBy { it::class.simpleName }.eachCount()) // DEBUGLOG-TEMP
        val songs = items.filterIsInstance<YouTubeItem.SongItem>().mapNotNull { it.toCard() }.distinctBy { it.key }.take(MAX_NEW)
        if (songs.isNotEmpty()) HomeRow("Angesagte Songs", songs)
        else {
            // The charts page names its charts as playlists: the songs of the first one are the songs of the moment
            val chart = items.filterIsInstance<YouTubeItem.PlaylistItem>().firstNotNullOfOrNull { it.playlist.remoteId }
            val fromChart = chart?.let {
                try {
                    youTube.playlistPage(it)?.entries.orEmpty()
                        .mapNotNull { e -> YouTubeItem.SongItem(e.song).toCard() }.take(MAX_NEW)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyList()
                }
            }.orEmpty()
            if (fromChart.isNotEmpty()) return HomeRow("Angesagte Songs", fromChart)
            // The page shows its charts as lists to open, not as songs
            val lists = items.mapNotNull { it.toCard() }.distinctBy { it.key }.take(MAX_NEW)
            if (lists.isEmpty()) null else HomeRow("Charts", lists)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        de.entenmusic.debuglog.DebugLog.i("Home", "trending failed: ${e.javaClass.simpleName} ${e.message}") // DEBUGLOG-TEMP
        null
    }

    /** The first rows of the home page and up to two more parts of it, each part asked once. */
    private suspend fun homeSections(): List<me.knighthat.kreate3.provider.youtube.YouTubeSection> {
        var page = youTube.home()
        val all = page.items.toMutableList()
        repeat(MORE_PARTS) {
            val next = page.continuation ?: return all
            page = try {
                youTube.home(next)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return all
            }
            all += page.items
        }
        return all
    }

    private suspend fun rows(): List<HomeRow> =
        homeSections()
            .mapNotNull { section ->
                val title = section.title?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val cards = section.items.mapNotNull { it.toCard() }.take(MAX_CARDS)
                if (cards.isEmpty()) null else HomeRow(title, cards)
            }
            .take(MAX_ROWS)

    private fun YouTubeItem.toCard(): HomeCard? = when (this) {
        is YouTubeItem.SongItem -> HomeCard(
            key = "song:${song.song.id}",
            title = song.song.name ?: song.song.id,
            subtitle = song.artists.mapNotNull { it.name }.joinToString(", ").ifBlank { null },
            image = song.song.thumbnail ?: song.album?.thumbnail,
            action = HomeAction.Song(song),
        )

        is YouTubeItem.AlbumItem -> HomeCard(
            key = "album:${album.id}",
            title = album.name ?: album.id,
            subtitle = album.artists?.joinToString(", ")?.ifBlank { null },
            image = album.thumbnail,
            action = HomeAction.Album(album.id),
        )

        is YouTubeItem.PlaylistItem -> playlist.remoteId?.let {
            HomeCard(
                key = "playlist:$it",
                title = playlist.name,
                subtitle = null,
                image = playlist.thumbnail,
                action = HomeAction.Playlist(it),
            )
        }

        is YouTubeItem.ArtistItem -> null
    }

    private fun RemoteSong.toPlayable() = PlayableSong(
        id = song.id,
        title = song.name ?: song.id,
        artists = artists.mapNotNull { it.name },
        artwork = song.thumbnail ?: album?.thumbnail,
    )

    private companion object {
        const val MAX_CARDS = 12
        const val FOLLOWING_MAX = 20
        const val CHART_SIZE = 20
        const val MAX_ROWS = 8
        const val MAX_NEW = 25
        const val MORE_PARTS = 2
        const val SOURCE_LIMIT_MS = 30_000L
        const val SHOW_LIMIT_MS = 18_000L

        /** Styles that come from another country by nature, their playlists are not pushed back. */
        val REGIONAL_STYLES = setOf("K-Pop", "Latin", "Anime", "Reggae", "Dancehall")

        /** Words of playlists from regions that the user rarely means with a mood or a theme. */
        val REGIONAL_MARKERS = listOf(
            "bollywood", "hindi", "punjabi", "tamil", "telugu", "bhojpuri", "k-drama", "kdrama",
            "korean drama", "c-drama", "j-drama", "turkish drama", "arabic",
        )
    }
}
