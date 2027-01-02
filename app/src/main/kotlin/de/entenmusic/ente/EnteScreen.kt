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

import de.entenmusic.ui.BackButton
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import de.entenmusic.ai.EntePrompts
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.entenmusic.R
import de.entenmusic.ai.AutoPeriod
import de.entenmusic.ai.AutoVariant
import de.entenmusic.playback.PlayerConnection
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

/**
 * AI Ente, stage 1. Everything here is made by rules from the user's own listening, there is no
 * language model behind it yet.
 */
@Composable
fun EnteScreen(onBack: () -> Unit, viewModel: EnteViewModel = koinViewModel()) {
    LaunchedEffect(Unit) {
        viewModel.refreshModel()
        viewModel.weeklyIfDue()
        // A wish typed on the home screen is asked here, once
        PendingWish.take()?.let { viewModel.wish(it) }
    }
    val player = koinInject<PlayerConnection>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.wishAutoPlay) {
        if (state.wishAutoPlay) viewModel.playWish(player)
    }

    // The slideshow takes the whole screen, back closes it
    state.recap?.let { recap ->
        BackHandler(onBack = viewModel::closeRecap)
        // The most played song of the span plays behind the slideshow and stops when it is closed
        // Kept outside the screen: when the music opens the player and back returns here, this screen is new
        // and must not start the song (and open the player) again
        androidx.compose.runtime.DisposableEffect(recap) {
            onDispose { if (RecapMusic.started === recap) player.pausePlayback() }
        }
        RecapScreen(recap, onClose = viewModel::closeRecap, onMusic = { on ->
            val track = recap.topTrack
            if (track != null) {
                if (on) {
                    if (RecapMusic.started !== recap) {
                        RecapMusic.started = recap
                        // The song starts behind the slideshow, the player must not come over it
                        RecapMusic.quietUntil = android.os.SystemClock.elapsedRealtime() + 5_000
                        player.play(listOf(de.entenmusic.playback.PlayableSong(track.id, track.title, track.artists)), 0)
                    } else player.resumePlayback()
                } else if (RecapMusic.started === recap) player.pausePlayback()
            }
        })
        return
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        LazyColumn(
            modifier = Modifier
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BackButton(onBack)
                    Image(
                        painter = painterResource(R.drawable.ente_avatar),
                        contentDescription = stringResource(R.string.ente_avatar_description),
                        modifier = Modifier
                            .padding(start = 12.dp)
                            .size(64.dp),
                    )
                    Text(
                        stringResource(R.string.ente_title),
                        modifier = Modifier.padding(start = 12.dp),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
            item { Text(stringResource(R.string.ente_stage_note), style = MaterialTheme.typography.bodySmall) }
            item(key = "listenbrainz") { ListenBrainzSection() }
            state.notice?.let { notice -> item { NoticeRow(notice, viewModel::noticeShown, viewModel::showRecap) } }

            // Everyday commands work without a key, free wishes are better with Gemini
            item { Text(stringResource(R.string.ente_settings_moved), style = MaterialTheme.typography.bodySmall) }
            item { SectionTitle(R.string.ente_ask_title) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.ente_ask_note), style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.ente_commands_note), style = MaterialTheme.typography.bodySmall)
                    Text(
                        stringResource(
                            if (state.model == ModelStatus.AVAILABLE) R.string.ente_model_online
                            else R.string.ente_model_setup,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    var wish by rememberSaveable { mutableStateOf("") }
                    OutlinedTextField(
                        value = wish,
                        onValueChange = { wish = it.take(EntePrompts.MAX_WISH_CHARS) },
                        label = { Text(stringResource(R.string.ente_ask_hint)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        enabled = wish.isNotBlank() && !state.wishWorking,
                        onClick = { viewModel.wish(wish) },
                    ) { Text(stringResource(R.string.ente_ask_button)) }
                    de.entenmusic.ui.VoiceButton { spoken -> wish = spoken; viewModel.wish(spoken) }
                    if (state.wishWorking) Text(stringResource(R.string.ente_loading))
                    state.wishReply?.let { Text(it, color = MaterialTheme.colorScheme.tertiary) }
                    if (state.wishWithoutModel) {
                        Text(
                            state.wishModelError?.let { stringResource(aiErrorText(it)) }
                                ?: stringResource(R.string.ente_model_failed),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
                val savedPlaylist = state.wishSavedPlaylist
                if (savedPlaylist != null) item {
                    Text(
                        pluralStringResource(R.plurals.list_saved_playlist, savedPlaylist.second, savedPlaylist.first, savedPlaylist.second),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                } else if (state.wishTracks.isNotEmpty()) item {
                    val saver = koinInject<de.entenmusic.library.SongListSaver>()
                    val title = state.wishPlaylistName ?: stringResource(R.string.ente_wish_playlist_name)
                    de.entenmusic.library.SaveListButton(title, true, withDate = state.wishPlaylistName == null) { name ->
                        saver.save(name, viewModel.wishSongIds())
                    }
                }
                itemsIndexed(state.wishTracks, key = { _, track -> "wish-" + track.id }) { index, track ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.playFrom(state.wishTracks, index, player) }
                            .padding(vertical = 6.dp),
                    ) {
                        Column {
                            Text(track.title, maxLines = 1)
                            Text(
                                track.artists.joinToString(", "),
                                maxLines = 1,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

            item { SectionTitle(R.string.ente_stats_title) }
            item {
                val stats = state.stats
                if (!state.hasHistory || stats == null || stats.plays == 0) {
                    Text(stringResource(R.string.ente_no_history))
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(pluralStringResource(R.plurals.ente_stats_summary, stats.plays, stats.plays, stats.minutes))
                        Text(stringResource(R.string.ente_top_songs), color = MaterialTheme.colorScheme.tertiary)
                        stats.topSongs.forEach { Text("${it.plays}×  ${it.name}", style = MaterialTheme.typography.bodySmall) }
                        Text(stringResource(R.string.ente_top_artists), color = MaterialTheme.colorScheme.tertiary)
                        stats.topArtists.forEach { Text("${it.plays}×  ${it.name}", style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }

            item { SectionTitle(R.string.ente_auto_title) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.ente_auto_help), style = MaterialTheme.typography.bodySmall)
                    state.working?.let { Text(stringResource(R.string.ente_working, it)) }
                    AutoPeriod.entries.forEach { period ->
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(periodLabel(period), modifier = Modifier.padding(end = 4.dp))
                            OutlinedButton(
                                enabled = state.working == null,
                                onClick = { viewModel.makePlaylist(period, AutoVariant.OWN) },
                            ) { Text(stringResource(R.string.ente_variant_own)) }
                            OutlinedButton(
                                enabled = state.working == null,
                                onClick = { viewModel.makePlaylist(period, AutoVariant.ALTERNATIVE) },
                            ) { Text(stringResource(R.string.ente_variant_alternative)) }
                            OutlinedButton(onClick = { viewModel.showRecap(period) }) {
                                Text(stringResource(R.string.recap_title))
                            }
                        }
                    }
                }
            }

            item { SectionTitle(R.string.ente_recommend_title) }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(enabled = !state.loading, onClick = viewModel::recommendAgain) {
                        Text(stringResource(R.string.ente_recommend_again))
                    }
                    if (state.loading) Text(stringResource(R.string.ente_loading), modifier = Modifier.padding(start = 12.dp))
                }
            }
            if (state.recommendationFailures > 0) {
                item {
                    Text(
                        pluralStringResource(
                            R.plurals.ente_failures, state.recommendationFailures, state.recommendationFailures
                        ),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            if (state.recommendationShortfall > 0 && state.recommendations.isNotEmpty()) {
                item {
                    Text(
                        pluralStringResource(
                            R.plurals.ente_shortfall, state.recommendationShortfall, state.recommendationShortfall
                        ),
                    )
                }
            }
            itemsIndexed(state.recommendations, key = { _, track -> track.id }) { index, track ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.playFrom(state.recommendations, index, player) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(track.title, maxLines = 1)
                        Text(
                            track.artists.joinToString(", "),
                            maxLines = 1,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = { viewModel.reject(track) }) { Text(stringResource(R.string.ente_reject)) }
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun SectionTitle(id: Int) {
    Text(stringResource(id), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary)
}



@Composable
private fun periodLabel(period: AutoPeriod): String = stringResource(
    when (period) {
        AutoPeriod.WEEK -> R.string.ente_period_week
        AutoPeriod.MONTH -> R.string.ente_period_month
        AutoPeriod.YEAR -> R.string.ente_period_year
    }
)

@Composable
private fun NoticeRow(notice: EnteNotice, onShown: () -> Unit, onRecap: (AutoPeriod) -> Unit) {
    val text = when (notice) {
        is EnteNotice.Made ->
            pluralStringResource(R.plurals.ente_made, notice.count, notice.name, notice.count) +
                    if (notice.shortfall > 0) " " + pluralStringResource(
                        R.plurals.ente_made_short, notice.shortfall, notice.minimum, notice.shortfall
                    ) else ""

        is EnteNotice.Failed -> stringResource(R.string.ente_failed, notice.reason.orEmpty())
        EnteNotice.NoHistory -> stringResource(R.string.ente_no_history_playlist)
        EnteNotice.GoneFromCache -> stringResource(R.string.ente_gone)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.tertiary)
        // A new playlist of a span comes with the look back at it
        if (notice is EnteNotice.Made) {
            TextButton(onClick = { onRecap(notice.period) }) { Text(stringResource(R.string.recap_open)) }
        }
        TextButton(onClick = onShown) { Text(stringResource(R.string.action_ok)) }
    }
}


/** A wish the user typed on the home screen, handed to the Ente's page when it opens. */
object PendingWish {
    @Volatile
    private var text: String? = null

    fun set(wish: String) {
        text = wish.trim().takeIf { it.isNotEmpty() }
    }

    fun take(): String? = text.also { text = null }
}

/** The song of the recap: which recap it started for, and the moment until which the player is not opened for it. */
internal object RecapMusic {
    @Volatile var started: Any? = null
    @Volatile var quietUntil = 0L
}
