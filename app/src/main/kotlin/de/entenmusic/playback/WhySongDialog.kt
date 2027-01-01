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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.entenmusic.R
import de.entenmusic.ai.SongReason
import de.entenmusic.ai.Track
import de.entenmusic.ente.EnteViewModel
import kotlinx.coroutines.CancellationException
import org.koin.androidx.compose.koinViewModel

/** Says what the user's own listening knows about [track], and what it doesn't. */
@Composable
fun WhySongDialog(track: Track, onDismiss: () -> Unit) {
    val ente = koinViewModel<EnteViewModel>()
    val result by produceState<Result<SongReason>?>(null, track.id) {
        value = try {
            Result.success(ente.reasonFor(track))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.why_close)) } },
        title = { Text(stringResource(R.string.why_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val reason = result?.getOrNull()
                if (result == null) Text(stringResource(R.string.ente_loading))
                else if (reason == null) Text(stringResource(R.string.why_failed))
                else {
                    if (reason.favorite) Text(stringResource(R.string.why_favorite))
                    if (reason.liked) Text(stringResource(R.string.why_liked))
                    if (reason.isNew) Text(stringResource(R.string.why_new))
                    else Text(pluralStringResource(R.plurals.why_plays, reason.plays, reason.plays))
                    reason.daysSinceLast?.let {
                        Text(
                            if (it == 0) stringResource(R.string.why_today)
                            else pluralStringResource(R.plurals.why_last, it, it),
                        )
                    }
                    if (reason.artistPlays > 0) {
                        Text(pluralStringResource(R.plurals.why_artist, reason.artistPlays, reason.artistPlays))
                    }
                }
                Text(
                    stringResource(R.string.why_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}
