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

import de.entenmusic.library.SongMenuSheet
import de.entenmusic.library.MenuSong
import androidx.core.net.toUri
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.CompositionLocalProvider
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.runtime.mutableIntStateOf
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.blur
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import coil3.compose.AsyncImage
import de.entenmusic.R
import de.entenmusic.ai.DUPLICATE_MESSAGE
import de.entenmusic.ai.Track
import de.entenmusic.ai.YouTubeCandidateSource
import de.entenmusic.ui.SleepControl
import de.entenmusic.library.AddResult
import de.entenmusic.library.PlaylistsViewModel
import de.entenmusic.download.SongDownloads
import de.entenmusic.lyrics.LyricsRepository
import de.entenmusic.lyrics.LyricsSettings
import de.entenmusic.lyrics.ShownLyrics
import me.knighthat.kreate3.lyrics.LyricsException
import me.knighthat.kreate3.lyrics.PlainLyrics
import me.knighthat.kreate3.lyrics.SyncedLyrics
import me.knighthat.kreate3.model.LyricsProvider
import me.knighthat.kreate3.model.Origin
import de.entenmusic.radio.RadioIds
import de.entenmusic.ui.isTelevision
import de.entenmusic.ui.rememberIsWide
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.knighthat.kreate3.provider.youtube.YouTubeProvider
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

internal sealed interface LyricsState {
    data object Hidden : LyricsState
    data object Loading : LyricsState
    data object None : LyricsState
    data class Found(val text: String, val credit: String?, val provider: LyricsProvider? = null) : LyricsState

    /** Lyrics with a time for every line (and word), the one sung now is highlighted. */
    data class Timed(val lyrics: SyncedLyrics, val credit: String?, val provider: LyricsProvider?) : LyricsState
    data class Failed(val reason: String?) : LyricsState
}

/** The lyrics a repository found, as the player shows them. */
internal fun ShownLyrics.toState(): LyricsState = when (val shown = content) {
    is SyncedLyrics -> LyricsState.Timed(shown, credit, provider)
    is PlainLyrics -> LyricsState.Found(shown.text, credit, provider)
}

/** Largest lyrics file taken, in bytes: a book is not a song. */
internal const val LYRICS_FILE_LIMIT = 1_000_000

/** Who the lyrics are from, and the way to load a file of the person's own or drop the one loaded. */
@Composable
internal fun LyricsFooter(
    credit: String?,
    provider: LyricsProvider?,
    importLyrics: androidx.activity.result.ActivityResultLauncher<Array<String>>,
    songId: String?,
    onRemove: (String) -> Unit,
) {
    credit?.let {
        Text(
            it,
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { importLyrics.launch(arrayOf("text/*", "application/xml", "application/octet-stream")) }) {
            Text(stringResource(R.string.player_lyrics_import))
        }
        if (provider == LyricsProvider.FILE && songId != null) {
            TextButton(onClick = { onRemove(songId) }) { Text(stringResource(R.string.player_lyrics_remove)) }
        }
    }
}
