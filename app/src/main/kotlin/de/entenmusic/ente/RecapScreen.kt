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

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.entenmusic.R
import de.entenmusic.ai.AutoPeriod
import de.entenmusic.ai.ListeningRecap
import de.entenmusic.ai.PartOfDay
import de.entenmusic.ai.Ranked
import de.entenmusic.scrobble.ListenBrainzStats
import de.entenmusic.scrobble.ListenRange
import de.entenmusic.scrobble.RecapExtras
import de.entenmusic.playback.PlayerIcons
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.random.Random

/** The pages of a recap, in the order they are shown. */
internal enum class RecapSlide { INTRO, TIME, TOP_SONG, TOP_SONGS, TOP_ARTISTS, ARTIST_COMPARE, NEW_ARTISTS, DISCOVERIES, DAYS, DAYPART, STREAK, LOYAL, ERAS, GENRES, SIMILAR, HITS, OUTRO }

/** The pages there is something to say on: a recap without listens has none, one without new artists skips that page. */
internal fun slidesOf(recap: ListeningRecap, extras: RecapExtras? = null): List<RecapSlide> {
    if (recap.isEmpty) return emptyList()
    return RecapSlide.entries.filter { slide ->
        when (slide) {
            RecapSlide.TOP_SONG -> recap.topSong != null
            RecapSlide.TOP_SONGS -> recap.topSongs.size > 1
            RecapSlide.TOP_ARTISTS -> recap.topArtists.isNotEmpty()
            RecapSlide.NEW_ARTISTS -> recap.newArtistCount > 0
            RecapSlide.DAYS -> recap.busiestDay != null
            RecapSlide.ARTIST_COMPARE -> recap.artistCompare != null
            RecapSlide.DISCOVERIES -> recap.newSongs > 0
            RecapSlide.DAYPART -> PartOfDay.of(recap.hourlyMinutes) != null
            RecapSlide.STREAK -> recap.longestStreak >= 2
            RecapSlide.LOYAL -> recap.loyalSong != null
            RecapSlide.ERAS -> extras?.eras != null
            RecapSlide.GENRES -> extras?.genres?.isNotEmpty() == true
            RecapSlide.SIMILAR -> extras?.similar?.isNotEmpty() == true
            RecapSlide.HITS -> extras?.hits?.isNotEmpty() == true
            else -> true
        }
    }
}


/** The colours of the pages: two per page, from the top left to the bottom right. */
private val PALETTES = listOf(
    Color(0xFF6A11CB) to Color(0xFF2575FC),
    Color(0xFFF12711) to Color(0xFFF5AF19),
    Color(0xFF11998E) to Color(0xFF38EF7D),
    Color(0xFFDA22FF) to Color(0xFF9114FF),
    Color(0xFFEB3349) to Color(0xFFF45C43),
    Color(0xFF0F2027) to Color(0xFF2C5364),
    Color(0xFFFF8008) to Color(0xFFFFC837),
    Color(0xFF41295A) to Color(0xFF2F0743),
)

/**
 * The look back at a week, a month or a year in the style of the year in review of a streaming
 * service: a full page of colour per topic, big numbers that count up, bars that grow, segments at
 * the top that fill while a page is shown. It goes on by itself, the user can pause it, turn the
 * pages by swiping or with the buttons. It counts only the user's own listening.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RecapScreen(recap: ListeningRecap, onClose: () -> Unit, onMusic: (Boolean) -> Unit = {}) {
    // What ListenBrainz adds, only with a token that it knows; no token or no answer shows nothing of it
    val token by me.knighthat.kreate3.preferences.Secrets.LISTENBRAINZ_TOKEN.state.collectAsStateWithLifecycle()
    val stats = org.koin.compose.koinInject<ListenBrainzStats>()
    var extras by remember { mutableStateOf<RecapExtras?>(null) }
    LaunchedEffect(recap.period, token) {
        extras = if (token.isBlank()) null else stats.recapExtras(
            when (recap.period) {
                AutoPeriod.WEEK -> ListenRange.WEEK
                AutoPeriod.MONTH -> ListenRange.MONTH
                AutoPeriod.YEAR -> ListenRange.YEAR
            },
            recap.topArtists.map { it.name to it.plays },
        ).takeUnless { it.isEmpty }
    }
    val slides = remember(recap, extras) { slidesOf(recap, extras) }
    val scope = rememberCoroutineScope()

    if (slides.isEmpty()) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier.safeDrawingPadding().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.recap_empty), modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Button(onClick = onClose) { Text(stringResource(R.string.recap_close)) }
            }
        }
        return
    }

    val pager = rememberPagerState(pageCount = { slides.size })
    var running by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    // The hits of the favorite artists as a playlist; it runs here so leaving the page does not stop it
    val resolver = org.koin.compose.koinInject<de.entenmusic.importing.TrackResolver>()
    val listSaver = org.koin.compose.koinInject<de.entenmusic.library.SongListSaver>()
    var hitsMessage by remember { mutableStateOf<String?>(null) }
    var hitsSaving by remember { mutableStateOf(false) }
    val hitsPlaylistName = stringResource(R.string.recap_hits_playlist)
    fun saveHits(found: RecapExtras) {
        val wanted = found.hits.flatMap { it.songs }.map { de.entenmusic.ai.WantedTrack(it.title, listOfNotNull(it.artist)) }
        scope.launch {
            hitsSaving = true
            hitsMessage = null
            try {
                val result = resolver.resolveAll(wanted) { done, total -> hitsMessage = "Suche Songs: $done von $total" }
                val name = hitsPlaylistName + " " + java.time.LocalDate.now()
                val count = if (result.songs.isEmpty()) 0 else listSaver.save(name, result.songs.map { it.song.id })
                hitsMessage = if (count == 0) "Nichts gefunden, keine Playlist angelegt"
                else "Playlist \"$name\" mit $count Songs gespeichert"
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                hitsMessage = "Fehler: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                hitsSaving = false
            }
        }
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    // The song of the recap plays behind it, and stops with the slideshow
    LaunchedEffect(running, saving) { onMusic(running || saving) }
    // One layer per page, to draw the pages into pictures
    val layers = slides.indices.map { androidx.compose.ui.graphics.rememberGraphicsLayer() }
    // The segment of the page on show fills in a few seconds, then the next page comes. The last one stays.
    // The settled page is the key: the current page changes halfway through a swipe, which would
    // cancel the scroll that is under way and leave two pages half on show
    val progress = remember { Animatable(0f) }
    LaunchedEffect(pager.settledPage) { progress.snapTo(0f) }
    LaunchedEffect(pager.settledPage, running, saving) {
        if (running && !saving && pager.settledPage < slides.lastIndex) {
            progress.animateTo(1f, tween(((1f - progress.value) * PAGE_MS).toInt().coerceAtLeast(1), easing = LinearEasing))
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                pager.animateScrollToPage(pager.settledPage + 1)
            }
        }
    }

    // Shares the page that is shown as a picture; the slideshow stops so the page stays
    fun shareCurrent() {
        running = false
        scope.launch {
            try {
                val bitmap = layers[pager.currentPage].toImageBitmap().asAndroidBitmap()
                val dir = java.io.File(context.cacheDir, "updates").apply { mkdirs() }
                val file = java.io.File(dir, "EntenMusic-Rueckblick.png")
                file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".updates", file)
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(android.content.Intent.EXTRA_STREAM, uri)
                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(
                    android.content.Intent.createChooser(send, resources.getString(R.string.recap_share))
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                android.widget.Toast.makeText(context, resources.getString(R.string.recap_share_failed), android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    // Saves every page as a picture in Pictures/EntenMusic, each one after its animations have run
    fun saveAll() {
        if (saving) return
        saving = true
        scope.launch {
            val stamp = System.currentTimeMillis()
            var saved = 0
            try {
                for (page in slides.indices) {
                    pager.scrollToPage(page)
                    kotlinx.coroutines.delay(SAVE_SETTLE_MS)
                    val bitmap = layers[page].toImageBitmap().asAndroidBitmap()
                    if (saveRecapPicture(context, bitmap, "EntenMusic-${recap.period.name.lowercase()}-$stamp-${page + 1}.png")) saved++
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                // Counted below
            } finally {
                saving = false
            }
            android.widget.Toast.makeText(
                context,
                if (saved == slides.size) resources.getQuantityString(R.plurals.recap_saved, saved, saved)
                else resources.getString(R.string.recap_save_failed, saved, slides.size),
                android.widget.Toast.LENGTH_LONG,
            ).show()
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
            val (from, to) = PALETTES[(page + recap.period.ordinal * 3) % PALETTES.size]
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        // Drawn into the layer of the page as well, to save it as a picture
                        layers[page].record { this@drawWithContent.drawContent() }
                        drawLayer(layers[page])
                    }
                    .background(Brush.linearGradient(listOf(from, to)))
                    .bubbles(seed = page * 31 + recap.period.ordinal),
                contentAlignment = Alignment.Center,
            ) {
                Page(slides[page], recap, extras, visible = pager.currentPage == page, hitsMessage = hitsMessage, hitsSaving = hitsSaving, onSaveHits = ::saveHits)
            }
        }

        Column(modifier = Modifier.safeDrawingPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
            // The segments, like the stories of a social app
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                slides.indices.forEach { index ->
                    LinearProgressIndicator(
                        progress = {
                            when {
                                index < pager.settledPage -> 1f
                                index == pager.settledPage -> if (pager.settledPage == slides.lastIndex) 1f else progress.value
                                else -> 0f
                            }
                        },
                        modifier = Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)),
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.3f),
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
                IconButton(enabled = !saving, onClick = ::shareCurrent) {
                    Icon(PlayerIcons.Share, stringResource(R.string.recap_share), tint = Color.White)
                }
                IconButton(enabled = !saving, onClick = ::saveAll) {
                    Icon(PlayerIcons.Download, stringResource(R.string.recap_save), tint = Color.White)
                }
                IconButton(onClick = onClose) {
                    Icon(PlayerIcons.Close, stringResource(R.string.recap_close), tint = Color.White)
                }
            }
            Box(modifier = Modifier.weight(1f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    enabled = pager.settledPage > 0 && !saving,
                    onClick = { scope.launch { pager.animateScrollToPage(pager.settledPage - 1) } },
                ) { Icon(PlayerIcons.Previous, stringResource(R.string.recap_back), tint = Color.White) }
                IconButton(onClick = { running = !running }) {
                    Icon(
                        if (running) PlayerIcons.Pause else PlayerIcons.Play,
                        stringResource(if (running) R.string.recap_pause else R.string.recap_resume),
                        tint = Color.White,
                    )
                }
                IconButton(
                    enabled = pager.settledPage < slides.lastIndex && !saving,
                    onClick = { scope.launch { pager.animateScrollToPage(pager.settledPage + 1) } },
                ) { Icon(PlayerIcons.Next, stringResource(R.string.recap_next), tint = Color.White) }
            }
        }
    }
}

/** Soft circles that drift slowly behind a page, a different set for every page. */
@Composable
private fun Modifier.bubbles(seed: Int): Modifier {
    val drift by rememberInfiniteTransition(label = "bubbles").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(14_000, easing = LinearEasing), RepeatMode.Reverse),
        label = "drift",
    )
    return drawBehind {
        val random = Random(seed)
        repeat(7) {
            val radius = size.minDimension * (0.12f + random.nextFloat() * 0.3f)
            val x = random.nextFloat() * size.width + (drift - 0.5f) * size.width * 0.1f * (if (it % 2 == 0) 1 else -1)
            val y = random.nextFloat() * size.height + (drift - 0.5f) * size.height * 0.08f
            drawCircle(Color.White.copy(alpha = 0.06f + random.nextFloat() * 0.08f), radius, Offset(x, y))
        }
    }
}

@Composable
private fun Page(
    slide: RecapSlide,
    recap: ListeningRecap,
    extras: RecapExtras?,
    visible: Boolean,
    hitsMessage: String?,
    hitsSaving: Boolean,
    onSaveHits: (RecapExtras) -> Unit,
) {
    Column(
        modifier = Modifier.padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        when (slide) {
            RecapSlide.INTRO -> {
                Huge(
                    stringResource(
                        when (recap.period) {
                            AutoPeriod.WEEK -> R.string.recap_intro_week
                            AutoPeriod.MONTH -> R.string.recap_intro_month
                            AutoPeriod.YEAR -> R.string.recap_intro_year
                        }
                    )
                )
                Small(stringResource(R.string.recap_intro_note))
            }

            RecapSlide.TIME -> {
                val minutes = countUp(recap.minutes, visible)
                Huge(minutes.toString())
                Big(pluralStringResource(R.plurals.recap_minutes, recap.minutes, recap.minutes).substringAfter(' '))
                Small(pluralStringResource(R.plurals.recap_plays, recap.plays, recap.plays))
                Small(stringResource(R.string.recap_songs_artists, recap.songs, recap.artists))
                if (recap.previousMinutes > 0) {
                    val change = (recap.minutes - recap.previousMinutes) * 100 / recap.previousMinutes
                    Chip(
                        if (change >= 0) stringResource(R.string.recap_more, change, recap.previousMinutes)
                        else stringResource(R.string.recap_less, -change, recap.previousMinutes)
                    )
                }
            }

            RecapSlide.TOP_SONG -> recap.topSong?.let {
                Small(stringResource(R.string.recap_top_song))
                Huge(it.name, size = 38)
                Chip(pluralStringResource(R.plurals.recap_times, it.plays, it.plays))
            }

            RecapSlide.TOP_SONGS -> {
                Small(stringResource(R.string.recap_top_songs))
                Ranking(recap.topSongs, visible)
            }

            RecapSlide.TOP_ARTISTS -> {
                Small(stringResource(R.string.recap_top_artists))
                Ranking(recap.topArtists, visible)
            }

            RecapSlide.ARTIST_COMPARE -> recap.artistCompare?.let { compare ->
                Small(stringResource(R.string.recap_compare_title))
                Huge(compare.artist, size = 40)
                Chip(
                    if (compare.previousPlays == 0) stringResource(R.string.recap_compare_new, compare.plays)
                    else stringResource(R.string.recap_compare_plays, compare.plays, compare.previousPlays)
                )
                val before = compare.previousTop
                Small(
                    if (before == null || before == compare.artist) stringResource(R.string.recap_compare_same)
                    else stringResource(R.string.recap_compare_before, before)
                )
            }

            RecapSlide.NEW_ARTISTS -> {
                Huge(countUp(recap.newArtistCount, visible).toString())
                Big(pluralStringResource(R.plurals.recap_new_artists, recap.newArtistCount, recap.newArtistCount).substringAfter(' '))
                recap.newArtists.forEach { Chip(it) }
                if (recap.newArtistCount > recap.newArtists.size) {
                    Small(stringResource(R.string.recap_and_more, recap.newArtistCount - recap.newArtists.size))
                }
                Small(stringResource(R.string.recap_new_note))
            }

            RecapSlide.DISCOVERIES -> {
                Small(stringResource(R.string.recap_discoveries_title))
                Huge(countUp(recap.newSongs, visible).toString())
                Big(pluralStringResource(R.plurals.recap_new_songs, recap.newSongs, recap.newSongs).substringAfter(' '))
                if (recap.newSongsAgain > 0) Chip(stringResource(R.string.recap_discoveries_again, recap.newSongsAgain))
                Small(stringResource(R.string.recap_new_note))
            }

            RecapSlide.DAYS -> {
                Huge(countUp(recap.activeDays, visible).toString())
                Big(pluralStringResource(R.plurals.recap_days, recap.activeDays, recap.activeDays).substringAfter(' '))
                if (recap.dailyMinutes.isNotEmpty()) DayBars(recap.dailyMinutes, visible)
                recap.busiestDay?.let {
                    Chip(
                        stringResource(
                            R.string.recap_busiest,
                            it.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)),
                            it.minutes,
                        )
                    )
                }
            }

            RecapSlide.DAYPART -> PartOfDay.of(recap.hourlyMinutes)?.let { part ->
                Small(stringResource(R.string.recap_daypart_title))
                Huge(
                    stringResource(
                        when (part) {
                            PartOfDay.MORNING -> R.string.recap_daypart_morning
                            PartOfDay.AFTERNOON -> R.string.recap_daypart_afternoon
                            PartOfDay.EVENING -> R.string.recap_daypart_evening
                            PartOfDay.NIGHT -> R.string.recap_daypart_night
                        }
                    ),
                    size = 44,
                )
                DayBars(recap.hourlyMinutes, visible, hourLabels = true)
                Small(stringResource(R.string.recap_daypart_axis))
                Small(
                    stringResource(
                        when (part) {
                            PartOfDay.MORNING -> R.string.recap_daypart_morning_note
                            PartOfDay.AFTERNOON -> R.string.recap_daypart_afternoon_note
                            PartOfDay.EVENING -> R.string.recap_daypart_evening_note
                            PartOfDay.NIGHT -> R.string.recap_daypart_night_note
                        }
                    )
                )
            }

            RecapSlide.STREAK -> {
                Small(stringResource(R.string.recap_streak_title))
                Huge(countUp(recap.longestStreak, visible).toString())
                Big(pluralStringResource(R.plurals.recap_days_in_a_row, recap.longestStreak, recap.longestStreak).substringAfter(' '))
                Small(stringResource(R.string.recap_streak_note))
            }

            RecapSlide.LOYAL -> recap.loyalSong?.let { song ->
                Small(stringResource(R.string.recap_loyal_title))
                Huge(song.name, size = 34)
                Chip(pluralStringResource(R.plurals.recap_loyal_days, song.days, song.days))
                Small(stringResource(R.string.recap_loyal_note))
            }

            RecapSlide.ERAS -> extras?.eras?.let { era ->
                Small(stringResource(R.string.recap_eras))
                Ranking(era.decades.map { Ranked("${it.from}er", it.listens) }, visible)
                era.topYear?.let { Chip(stringResource(R.string.recap_eras_year, it, era.topYearListens)) }
                Small(stringResource(R.string.recap_eras_note))
            }

            RecapSlide.GENRES -> extras?.let { found ->
                Small(stringResource(R.string.recap_genres))
                Ranking(found.genres.map { Ranked(it.genre, it.listens) }, visible)
                Small(stringResource(R.string.recap_genres_note))
            }

            RecapSlide.SIMILAR -> extras?.let { found ->
                Small(stringResource(R.string.recap_similar))
                found.similar.forEach { Chip("${it.name} · ${it.percent} %") }
                Small(stringResource(R.string.recap_similar_note))
            }

            RecapSlide.HITS -> extras?.let { found ->
                Small(stringResource(R.string.recap_hits))
                found.hits.forEach { artist ->
                    Big(artist.artist)
                    artist.songs.forEach { Small(it.title) }
                }
                Small(stringResource(R.string.recap_hits_note))
                Button(enabled = !hitsSaving, onClick = { onSaveHits(found) }) { Text(stringResource(R.string.recap_hits_save)) }
                hitsMessage?.let { Small(it) }
            }

            RecapSlide.OUTRO -> {
                Huge(stringResource(R.string.recap_outro))
                Small(stringResource(R.string.recap_outro_note))
            }
        }
    }
}

/** A number that counts up from 0 when its page comes on show. */
@Composable
private fun countUp(value: Int, visible: Boolean): Int =
    animateIntAsState(if (visible) value else 0, tween(1400, easing = FastOutSlowInEasing), label = "count").value

/** The first places as bars that grow to the length of their plays, the first one longest. */
@Composable
private fun Ranking(entries: List<Ranked>, visible: Boolean) {
    val most = entries.maxOfOrNull { it.plays }?.coerceAtLeast(1) ?: 1
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        entries.forEachIndexed { index, entry ->
            val fraction by animateFloatAsState(
                if (visible) entry.plays.toFloat() / most else 0f,
                tween(900, delayMillis = 150 * index, easing = FastOutSlowInEasing),
                label = "bar",
            )
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${index + 1}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black, color = Color.White)
                    Text(
                        entry.name,
                        modifier = Modifier.weight(1f).padding(start = 12.dp),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text("${entry.plays}×", style = MaterialTheme.typography.titleSmall, color = Color.White.copy(alpha = 0.85f))
                }
                Box(
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .fillMaxWidth(fraction.coerceAtLeast(0.02f))
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White.copy(alpha = if (index == 0) 0.95f else 0.6f)),
                )
            }
        }
    }
}

/**
 * The minutes of each day as bars that grow up from the bottom. A year has too many days for bars
 * that can be seen, there a bar is a stretch of about a month.
 */
@Composable
private fun DayBars(minutes: List<Int>, visible: Boolean, hourLabels: Boolean = false) {
    val bars = remember(minutes) { binned(minutes) }
    val most = bars.maxOrNull()?.coerceAtLeast(1) ?: 1
    Row(
        modifier = Modifier.fillMaxWidth().height(96.dp),
        horizontalArrangement = Arrangement.spacedBy(if (bars.size > 14) 2.dp else 4.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        bars.forEachIndexed { index, value ->
            val fraction by animateFloatAsState(
                if (visible) value.toFloat() / most else 0f,
                tween(700, delayMillis = 20 * index, easing = FastOutSlowInEasing),
                label = "day",
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(fraction.coerceAtLeast(0.03f))
                    .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                    .background(Color.White.copy(alpha = if (value == most) 0.95f else 0.55f)),
            )
        }
    }
    if (hourLabels) {
        // The hour under its bar: every third one, and the busiest, so the peak can be read off
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(if (bars.size > 14) 2.dp else 4.dp),
        ) {
            bars.forEachIndexed { index, value ->
                val shown = index % 3 == 0 || (value == most && value > 0)
                Text(
                    if (shown) index.toString() else "",
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    fontSize = 9.sp,
                    maxLines = 1,
                    softWrap = false,
                    fontWeight = if (value == most) FontWeight.Bold else FontWeight.Normal,
                    color = Color.White.copy(alpha = if (value == most) 0.95f else 0.6f),
                )
            }
        }
    }
}

/** The days as they are, or as 12 stretches when there are more than 31 of them. */
internal fun binned(minutes: List<Int>): List<Int> {
    if (minutes.size <= 31) return minutes
    val size = (minutes.size + 11) / 12
    return minutes.chunked(size).map { it.sum() }
}

@Composable
private fun Huge(text: String, size: Int = 64) =
    Text(
        text,
        style = MaterialTheme.typography.displayLarge,
        fontSize = size.sp,
        lineHeight = (size * 1.1f).sp,
        fontWeight = FontWeight.Black,
        color = Color.White,
        textAlign = TextAlign.Center,
    )

@Composable
private fun Big(text: String) =
    Text(text, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center)

@Composable
private fun Small(text: String) =
    Text(text, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.9f), textAlign = TextAlign.Center)

/** A line of text in a rounded, translucent pill. */
@Composable
private fun Chip(text: String) =
    Text(
        text,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.22f))
            .padding(horizontal = 16.dp, vertical = 8.dp),
        style = MaterialTheme.typography.titleSmall,
        color = Color.White,
        textAlign = TextAlign.Center,
    )

private const val PAGE_MS = 5_000L

/** Time a page gets to run its animations before it is saved. */
private const val SAVE_SETTLE_MS = 2200L

/** Puts the picture into the gallery (Pictures/EntenMusic); `false` when that failed. */
private fun saveRecapPicture(context: android.content.Context, bitmap: android.graphics.Bitmap, name: String): Boolean {
    // The gallery folders by name need Android 10; before that the pictures are not saved
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) return false
    val resolver = context.contentResolver
    val values = android.content.ContentValues().apply {
        put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name)
        put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/EntenMusic")
        put(android.provider.MediaStore.Images.Media.IS_PENDING, 1)
    }
    val uri = resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
    return try {
        val written = resolver.openOutputStream(uri)?.use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        if (written != true) throw java.io.IOException("not written")
        values.clear()
        values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        true
    } catch (_: Exception) {
        runCatching { resolver.delete(uri, null, null) }
        false
    }
}
