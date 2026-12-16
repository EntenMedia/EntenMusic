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
package de.entenmusic.playback

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.entenmusic.R
import me.knighthat.kreate3.lyrics.SyncedLyrics

/** The lyrics of the song over the whole screen, large, the list follows the line sung now. A tap closes it. */
@Composable
internal fun LyricsFullscreen(lyrics: SyncedLyrics, nowMs: Long, sizeSp: Int, onClose: () -> Unit) {
    val lines = lyrics.lines.sortedBy { it.start }
    val active = lines.indexOfLast { !it.background && it.start.inWholeMilliseconds <= nowMs }
    val state = rememberLazyListState()
    LaunchedEffect(active) { state.animateScrollToItem((active - 2).coerceAtLeast(0)) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().clickable(onClick = onClose), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.safeDrawingPadding().padding(horizontal = 24.dp)) {
                LazyColumn(state = state, modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    itemsIndexed(lines) { index, line ->
                        val current = index == active
                        Text(
                            line.text.ifBlank { "♪" },
                            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                            textAlign = TextAlign.Center,
                            fontSize = (if (current) sizeSp + 12 else sizeSp + 6).sp,
                            fontStyle = if (line.background) FontStyle.Italic else null,
                            color = if (current) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text(
                    stringResource(R.string.lyrics_full_close),
                    modifier = Modifier.align(Alignment.BottomCenter),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
