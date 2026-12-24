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

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.entenmusic.ai.AutoPeriod
import kotlinx.coroutines.withTimeout
import de.entenmusic.ai.TasteProfile
import de.entenmusic.ai.HomeMix
import de.entenmusic.ai.HomeMixResult
import de.entenmusic.ai.Recommender
import de.entenmusic.ai.EntePrompts
import de.entenmusic.ai.Candidate
import de.entenmusic.ai.AutoPlaylist
import de.entenmusic.ai.AiTask
import de.entenmusic.ai.AutoPlaylistBuilder
import de.entenmusic.ai.AutoVariant
import de.entenmusic.ai.Discoverer
import de.entenmusic.ai.Listen
import de.entenmusic.ai.ListeningSource
import de.entenmusic.ai.ListeningRecap
import de.entenmusic.ai.ListeningStats
import de.entenmusic.ai.SimilarityLevel
import de.entenmusic.ai.Track
import de.entenmusic.ai.YouTubeCandidateSource
import de.entenmusic.library.SongStore
import de.entenmusic.playback.PlayableSong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import me.knighthat.kreate3.database.model.UserPlaylist
import me.knighthat.kreate3.database.repository.PlaylistRepository
import me.knighthat.kreate3.model.Origin
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

/** What the AI Ente screen shows. */
data class EnteState(
    val level: SimilarityLevel = SimilarityLevel.DEFAULT,
    val stats: ListeningStats? = null,
    /** Songs of the last 30 days that seeded nothing: no history at all. */
    val hasHistory: Boolean = true,
    val recommendations: List<Track> = emptyList(),
    val recommendationShortfall: Int = 0,
    val recommendationFailures: Int = 0,
    /** The mix of the home screen, `null` until it is made. */
    val homeMix: HomeMixResult? = null,
    /** The best-of lists of the last weeks and months by what was played, empty without history. */
    val bestOf: List<BestOf> = emptyList(),
    val loading: Boolean = false,
    val working: String? = null,
    val notice: EnteNotice? = null,
    val model: ModelStatus = ModelStatus.UNAVAILABLE,
    /** The recap on show, `null` when none is. */
    val recap: ListeningRecap? = null,
    val wishWorking: Boolean = false,
    /** What the Ente said to the last wish, and the songs she found. */
    val wishReply: String? = null,
    val wishTracks: List<Track> = emptyList(),
    /** `true` when the last wish was answered without the model, because it failed. */
    val wishWithoutModel: Boolean = false,
    /** Why Gemini failed on the last wish, `null` when it did not (or failed in a way with no advice). */
    val wishModelError: AiErrorKind? = null,
)

/** A best-of list of the last [days] days, [tracks] the most played first. */
data class BestOf(val title: String, val days: Int, val tracks: List<Track>)

sealed interface EnteNotice {
    /** A playlist was made, [shortfall] songs fewer than its minimum are there. */
    data class Made(
        val name: String, val count: Int, val shortfall: Int, val minimum: Int, val period: AutoPeriod,
    ) : EnteNotice
    data class Failed(val reason: String?) : EnteNotice
    data object NoHistory : EnteNotice
    data object GoneFromCache : EnteNotice
}

/**
 * AI Ente, stage 1: rules on the user's own listening, no language model. It shows the personal
 * statistics, recommends songs by the similarity level of the account, and makes the automatic
 * playlists of the week, the month and the year (their own favourites, or songs that fit them and
 * that the user never heard).
 */
class EnteViewModel(
    private val settings: EnteSettings,
    private val listening: ListeningSource,
    private val candidates: YouTubeCandidateSource,
    private val store: SongStore,
    private val playlists: PlaylistRepository,
    private val model: EnteLanguageModel,
    private val context: android.content.Context,
) : ViewModel() {

    private val _state = MutableStateFlow(EnteState())
    val state: StateFlow<EnteState> = _state.asStateFlow()

    private val rejected = HashSet<String>()

    /** Recommendations already seen and asked to be replaced. */
    private val shown = HashSet<String>()

    private companion object {
        const val CACHE_MS = 60_000L
        const val BEST_OF_MIN = 5
        const val MIN_FRESH = 5
        val BEST_OF_SPANS = listOf(
            Triple("Best-of der Woche", 7, AutoPeriod.WEEK),
            Triple("Best-of der letzten 3 Wochen", 21, AutoPeriod.WEEK),
            Triple("Best-of des Monats", 30, AutoPeriod.MONTH),
            Triple("Best-of der letzten 3 Monate", 90, AutoPeriod.MONTH),
        )
        const val MODEL_TIMEOUT_MS = 30_000L
        const val WISH_PER_TERM = 30
        const val WISH_RESULTS = 50
        const val WISH_TERMS = 3
        val WISH_ENDINGS = listOf("", " songs", " best of", " hits", " live", " mix")
    }

    init {
        viewModelScope.launch {
            _state.value = _state.value.copy(level = settings.level(), model = model.status())
            refresh()
        }
    }

    /** Asks again which model there is, the settings may have changed since. */
    fun refreshModel() {
        viewModelScope.launch {
            _state.value = _state.value.copy(model = model.status())
        }
    }

    /** Shows the slideshow of what was listened to in the span, counted from the history. */
    fun showRecap(period: AutoPeriod) {
        viewModelScope.launch {
            guarded {
                val history = history()
                val recap = withContext(Dispatchers.Default) {
                    ListeningRecap.of(period, history, now(), java.time.ZoneId.systemDefault())
                }
                _state.value = _state.value.copy(recap = recap)
            }
        }
    }

    fun closeRecap() {
        _state.value = _state.value.copy(recap = null)
    }

    fun noticeShown() {
        _state.value = _state.value.copy(notice = null)
    }

    fun setLevel(level: SimilarityLevel) {
        _state.value = _state.value.copy(level = level)
        viewModelScope.launch {
            settings.setLevel(level)
            recommend()
        }
    }

    /** Reads the history again, then the statistics and the recommendations. */
    fun refresh() {
        viewModelScope.launch {
            guarded {
                val history = history(forceFresh = true)
                // Counting years of listens is no work for the main thread
                val stats = withContext(Dispatchers.Default) {
                    ListeningStats.of(history.filter { it.atMillis >= now() - 30.days.inWholeMilliseconds })
                }
                _state.value = _state.value.copy(hasHistory = history.isNotEmpty(), stats = stats)
                recommend()
            }
        }
    }

    /**
     * A wish in the user's own words. The model turns it into search terms, the songs found are
     * ranked by the same rules as every recommendation, and the model words the reply. When the
     * model fails, the wish is searched as it was written and the reply comes from a template.
     */
    fun wish(text: String) {
        val wish = text.trim().take(EntePrompts.MAX_WISH_CHARS)
        if (wish.isEmpty() || _state.value.wishWorking) return
        _state.value = _state.value.copy(wishWorking = true, wishReply = null, wishTracks = emptyList(), wishModelError = null)
        viewModelScope.launch {
            guarded {
                var modelFailed = false
                var modelError: AiErrorKind? = null
                val terms = try {
                    EntePrompts.queries(withTimeout(MODEL_TIMEOUT_MS) { model.generate(EntePrompts.wishPrompt(wish), AiTask.NATURAL_LANGUAGE_SEARCH) })
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    modelFailed = true
                    modelError = (e as? GeminiException)?.kind
                    emptyList()
                }.ifEmpty { listOf(wish) }

                // One search brings 10 to 25 songs. Until there are enough, the terms are asked again
                // with other endings, the searches run side by side
                val found = ArrayList<Candidate>()
                val asked = terms.take(WISH_TERMS).flatMap { term -> WISH_ENDINGS.map { term + it } }
                val results = kotlinx.coroutines.coroutineScope {
                    asked.map { query ->
                        async {
                            try {
                                candidates.searchSongs(query, WISH_PER_TERM)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                emptyList()
                            }
                        }
                    }.awaitAll()
                }
                results.forEach { tracks ->
                    tracks.forEachIndexed { i, t -> found += Candidate(t, 1.0 - i.toDouble() / WISH_PER_TERM) }
                }
                // A song found by several searches counts once, with its best place
                val best = found.groupBy { it.track.id }.values.map { same -> same.maxBy { it.relevance } }
                found.clear()
                found.addAll(best)
                de.entenmusic.debuglog.DebugLog.i("Ente", "wish: ${asked.size} searches, ${found.map { it.track.id }.distinct().size} songs") // DEBUGLOG-TEMP
                val history = history()
                val ranked = withContext(Dispatchers.Default) {
                    Recommender().recommend(
                        profile = TasteProfile.from(history, now()),
                        level = _state.value.level,
                        candidates = found,
                        count = WISH_RESULTS,
                        allowHeard = true,
                        // A wish asks for what it names, one artist may fill the list
                        maxPerArtist = WISH_RESULTS,
                    ).tracks
                }

                val said = if (ranked.isEmpty() || modelFailed) null else try {
                    EntePrompts.reply(withTimeout(MODEL_TIMEOUT_MS) { model.generate(EntePrompts.replyPrompt(wish, ranked), AiTask.SHORT_SUMMARY) })
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    modelFailed = true
                    modelError = (e as? GeminiException)?.kind
                    null
                }
                _state.value = _state.value.copy(
                    wishReply = said ?: EntePrompts.fallbackReply(wish, ranked),
                    wishTracks = ranked,
                    wishWithoutModel = modelFailed,
                    wishModelError = modelError,
                )
            }
            _state.value = _state.value.copy(wishWorking = false)
        }
    }

    fun recommendAgain() {
        // The same history gives the same ranking, so what was shown is left out to get other songs
        shown += _state.value.recommendations.map { it.id }
        viewModelScope.launch { recommend() }
    }

    /** Turns a recommendation down for good, it is replaced by the next one on the next ask. */
    fun reject(track: Track) {
        rejected += track.id
        _state.value = _state.value.copy(
            recommendations = _state.value.recommendations.filter { it.id != track.id },
            homeMix = _state.value.homeMix?.let { mix ->
                val kept = mix.tracks.filter { it.id != track.id }
                mix.copy(tracks = kept, familiarCount = mix.familiarCount.coerceAtMost(kept.size))
            },
        )
    }

    /** The song of a recommendation to play, stored first. `null` when it left the cache. */
    /** The ids of the songs of the wish, stored on the way, for a playlist made of them. */
    suspend fun wishSongIds(): List<String> = _state.value.wishTracks.mapNotNull { playable(it)?.id }

    suspend fun playable(track: Track): PlayableSong? {
        val remote = candidates.remoteSong(track.id)
        if (remote == null) {
            _state.value = _state.value.copy(notice = EnteNotice.GoneFromCache)
            return null
        }
        return try {
            store.store(remote)
            PlayableSong(track.id, track.title, track.artists)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.value = _state.value.copy(notice = EnteNotice.Failed(e.message))
            null
        }
    }

    /**
     * Plays the song at [index] of [tracks] at once and puts the songs after it in the queue as
     * they are found, so the player shows them as the next ones. Songs that left the cache are skipped.
     */
    fun playFrom(tracks: List<Track>, index: Int, player: de.entenmusic.playback.PlayerConnection) {
        val first = tracks.getOrNull(index) ?: return
        viewModelScope.launch {
            val song = playable(first) ?: return@launch
            player.play(listOf(song), 0)
            var queued = 0 // DEBUGLOG-TEMP
            tracks.drop(index + 1).forEach { track -> playable(track)?.let { player.addToQueue(it); queued++ } }
            de.entenmusic.debuglog.DebugLog.i("Ente", "playFrom: ${tracks.size - index - 1} follow-ups, $queued queued") // DEBUGLOG-TEMP
        }
    }

    /** Once a week, when it is switched on, the playlist of the week is made when the Ente is opened. */
    fun weeklyIfDue() {
        if (!me.knighthat.kreate3.preferences.Preferences.ENTE_WEEKLY.value) return
        val today = java.time.LocalDate.now()
        val week = today.get(java.time.temporal.IsoFields.WEEK_BASED_YEAR).toString() + "-" +
            today.get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR)
        if (me.knighthat.kreate3.preferences.Preferences.ENTE_WEEKLY_LAST.value == week) return
        me.knighthat.kreate3.preferences.Preferences.ENTE_WEEKLY_LAST.update(week)
        makePlaylist(AutoPeriod.WEEK, AutoVariant.OWN)
    }

    /** Makes the automatic playlist of [period] and keeps it as a new playlist. */
    fun makePlaylist(period: AutoPeriod, variant: AutoVariant) {
        if (_state.value.working != null) return
        viewModelScope.launch {
            _state.value = _state.value.copy(working = periodLabel(period, variant))
            guarded {
                val history = history()
                val builder = AutoPlaylistBuilder(candidates)
                val span = history.filter { it.atMillis >= now() - period.days.days.inWholeMilliseconds }
                val list: AutoPlaylist = withContext(Dispatchers.Default) {
                    when (variant) {
                        AutoVariant.OWN -> builder.own(period, span)
                        AutoVariant.ALTERNATIVE ->
                            builder.alternative(period, span, history, now(), _state.value.level).first
                    }
                }
                if (list.tracks.isEmpty()) {
                    _state.value = _state.value.copy(notice = EnteNotice.NoHistory)
                    return@guarded
                }
                // A cover of its own: the week, month or year drawn on it
                val alternative = variant == AutoVariant.ALTERNATIVE
                val coverText = PeriodCover.textFor(period, java.time.LocalDate.now(), alternative)
                val cover = PeriodCover.save(context, coverText)
                val id = playlists.save(
                    UserPlaylist(
                        origin = Origin.YOUTUBE,
                        name = PeriodCover.nameFor(coverText, alternative),
                        thumbnail = cover,
                    )
                )
                var added = 0
                list.tracks.forEach { track ->
                    // Their own songs are in the database already, new ones are stored first. A new
                    // one that left the cache can't be stored and is left out, not guessed
                    val remote = candidates.remoteSong(track.id)
                    val stored = if (remote != null) runCatching { store.store(remote) }.isSuccess
                    else variant == AutoVariant.OWN
                    if (stored && playlists.addSong(id, track.id)) added++
                }
                _state.value = _state.value.copy(
                    notice = EnteNotice.Made(
                        periodLabel(period, variant), added, (period.minTracks - added).coerceAtLeast(0), period.minTracks, period
                    )
                )
            }
            _state.value = _state.value.copy(working = null)
        }
    }

    private suspend fun recommend() {
        _state.value = _state.value.copy(loading = true)
        guarded {
            val history = history()
            var result = withContext(Dispatchers.Default) {
                Discoverer(candidates).discover(history, now(), _state.value.level, rejectedIds = rejected + shown)
            }
            // Once nearly everything was shown, it starts over
            if (shown.isNotEmpty() && result.tracks.size < MIN_FRESH) {
                shown.clear()
                result = withContext(Dispatchers.Default) {
                    Discoverer(candidates).discover(history, now(), _state.value.level, rejectedIds = rejected.toSet())
                }
            }
            // The home screen's mix: mostly new songs by what is played, see HomeMix
            val mix = withContext(Dispatchers.Default) {
                HomeMix(candidates).build(history, now(), rejectedIds = rejected.toSet())
            }
            val bestOf = withContext(Dispatchers.Default) { bestOfLists(history) }
            _state.value = _state.value.copy(
                homeMix = mix,
                bestOf = bestOf,
                recommendations = result.tracks,
                recommendationShortfall = if (result.basedOnHistory) result.shortfall else 0,
                recommendationFailures = result.failedSources,
                hasHistory = history.isNotEmpty(),
            )
        }
        _state.value = _state.value.copy(loading = false)
    }

    /** The most played songs of the last 1 and 3 weeks and of the last 1 and 3 months. */
    private fun bestOfLists(history: List<Listen>): List<BestOf> {
        val builder = AutoPlaylistBuilder(candidates)
        return BEST_OF_SPANS.mapNotNull { (title, days, period) ->
            val span = history.filter { it.atMillis >= now() - days.days.inWholeMilliseconds }
            val tracks = builder.own(period, span).tracks
            if (tracks.size >= BEST_OF_MIN) BestOf(title, days, tracks) else null
        }
    }

    // The history can be years of listens. It is read once and reused for a minute, so changing the
    // level or making several playlists in a row doesn't read it all again
    private var cached: List<Listen> = emptyList()
    private var cachedAt = Long.MIN_VALUE

    private suspend fun history(forceFresh: Boolean = false): List<Listen> {
        if (!forceFresh && now() - cachedAt < CACHE_MS) return cached
        val read = listening.listens(Clock.System.now() - 3650.days, Clock.System.now())
        cached = read
        cachedAt = now()
        return read
    }

    private fun now() = Clock.System.now().toEpochMilliseconds()

    private suspend fun guarded(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.value = _state.value.copy(notice = EnteNotice.Failed(e.message ?: e.javaClass.simpleName))
        }
    }

    private fun periodLabel(period: AutoPeriod, variant: AutoVariant): String {
        val span = when (period) {
            AutoPeriod.WEEK -> "Woche"
            AutoPeriod.MONTH -> "Monat"
            AutoPeriod.YEAR -> "Jahr"
        }
        return if (variant == AutoVariant.OWN) "Ente: Mein $span" else "Ente: $span, Alternative"
    }

    private val AutoPeriod.days: Int
        get() = when (this) {
            AutoPeriod.WEEK -> 7
            AutoPeriod.MONTH -> 30
            AutoPeriod.YEAR -> 365
        }
}
