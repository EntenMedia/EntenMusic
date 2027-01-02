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
package de.entenmusic.library

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import de.entenmusic.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * "Als Playlist speichern" for the list a screen shows: [make] saves it under the name given and
 * returns how many songs went in. The result, or why it failed, is shown under the button.
 */
@Composable
fun SaveListButton(title: String, enabled: Boolean, withDate: Boolean = true, make: suspend (name: String) -> Int) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var savedCount by remember { mutableStateOf<Int?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    val day = remember { LocalDate.now().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)) }
    val name = if (withDate) "$title, $day" else title
    Column {
        OutlinedButton(
            enabled = enabled && !busy,
            onClick = {
                busy = true
                savedCount = null
                failure = null
                scope.launch {
                    try {
                        val count = make(name)
                        savedCount = count
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        failure = e.message ?: e.javaClass.simpleName
                    }
                    busy = false
                }
            },
        ) { Text(stringResource(R.string.list_save_playlist)) }
        savedCount?.let {
            Text(
                pluralStringResource(R.plurals.list_saved_playlist, it, name, it),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.tertiary,
            )
        }
        failure?.let {
            Text(
                stringResource(R.string.list_save_failed, it),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}
