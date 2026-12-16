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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.entenmusic.R
import de.entenmusic.ai.AiTask
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.koin.compose.koinInject

/** A question to the Ente about one song, for example who made it and what is like it. */
@Composable
fun AskEnteDialog(title: String, artists: String, songId: String? = null, onDismiss: () -> Unit) {
    val model = koinInject<EnteLanguageModel>()
    val songRepo = koinInject<me.knighthat.kreate3.database.repository.SongRepository>()
    val albumRepo = koinInject<me.knighthat.kreate3.database.repository.AlbumRepository>()
    val historyRepo = koinInject<me.knighthat.kreate3.database.repository.HistoryRepository>()
    val scope = rememberCoroutineScope()
    var question by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    val defaultQuestion = stringResource(R.string.ask_default)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ask_title, title)) },
        text = {
            Column(modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = question,
                        onValueChange = { question = it },
                        modifier = Modifier.weight(1f),
                        label = { Text(defaultQuestion) },
                    )
                    de.entenmusic.ui.VoiceButton { spoken -> question = spoken }
                }
                if (working) Text(stringResource(R.string.ask_working))
                answer?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !working,
                onClick = {
                    working = true
                    scope.launch {
                        val asked = question.ifBlank { defaultQuestion }.take(MAX_QUESTION)
                        // What the app knows about the song goes with the question, so the answer need not guess it
                        val facts = if (songId == null) "" else try {
                            val song = songRepo.find(songId).first()
                            val album = song?.albumId?.let { albumRepo.find(it).first() }?.name
                            val plays = historyRepo.recentPlays(500).first().count { it.songId == songId }
                            listOfNotNull(
                                album?.let { "Album: $it" },
                                song?.albumId?.let { albumRepo.find(it).first()?.year }?.let { "Erschienen: $it" },
                                song?.duration?.let { "Länge: ${it.inWholeSeconds / 60}:%02d".format(it.inWholeSeconds % 60) },
                                if (plays > 0) "Der Hörer hat ihn zuletzt $plays-mal gespielt" else null,
                            ).joinToString(". ").let { if (it.isEmpty()) "" else "Bekannt aus der App: $it. " }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            ""
                        }
                        answer = try {
                            withTimeout(ASK_TIMEOUT_MS) {
                                model.generate(
                                    "Der Song ist \"$title\" von $artists. $facts" +
                                        "Antworte auf Deutsch in höchstens fünf kurzen Sätzen. Nenne nur, was du sicher weißt " +
                                        "(Künstler, Album, Erscheinungsjahr, Genre, Stimmung, bekannte Ähnliche); wenn das Erscheinungsjahr oben steht, nutze es; wenn du etwas nicht sicher " +
                                        "weißt, schreibe das und erfinde nichts. Frage: $asked",
                                    AiTask.SHORT_SUMMARY,
                                )
                            } ?: "Keine Antwort."
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            "Die Ente konnte nicht antworten: " + (e.message ?: e.javaClass.simpleName)
                        }
                        working = false
                    }
                },
            ) { Text(stringResource(R.string.ask_send)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cast_close)) } },
    )
}

private const val MAX_QUESTION = 400
private const val ASK_TIMEOUT_MS = 30_000L
