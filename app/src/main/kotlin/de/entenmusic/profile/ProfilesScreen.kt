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
package de.entenmusic.profile

import de.entenmusic.ui.BackButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.entenmusic.R
import de.entenmusic.ui.ThemeChoice
import de.entenmusic.ui.ThemeSettings
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

private sealed interface Dialog {
    data object Create : Dialog
    data class Rename(val item: ProfileItem) : Dialog
    data class Delete(val item: ProfileItem) : Dialog
}

/** The profiles of the app and the theme of the active one. */
@Composable
fun ProfilesScreen(onBack: () -> Unit, viewModel: ProfilesViewModel = koinViewModel()) {
    val themes = koinInject<ThemeSettings>()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val theme by themes.choice.collectAsStateWithLifecycle(ThemeChoice.DEFAULT)
    val appearance = org.koin.compose.koinInject<de.entenmusic.ui.AppearanceSettings>()
    val playerStyle = org.koin.compose.koinInject<de.entenmusic.playback.PlayerStyleSettings>()
    var dialog by remember { mutableStateOf<Dialog?>(null) }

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
                    Text(
                        stringResource(R.string.profiles_title),
                        modifier = Modifier.padding(start = 12.dp),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
            item { Text(stringResource(R.string.profiles_help), style = MaterialTheme.typography.bodySmall) }
            error?.let {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(it, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = viewModel::errorShown) { Text(stringResource(R.string.action_ok)) }
                    }
                }
            }

            item {
                Text(
                    stringResource(R.string.theme_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ThemeChoice.entries.forEach { choice ->
                        val label = stringResource(
                            when (choice) {
                                ThemeChoice.DARK -> R.string.theme_dark
                                ThemeChoice.OLED -> R.string.theme_oled
                                ThemeChoice.LIGHT -> R.string.theme_light
                                ThemeChoice.NEON -> R.string.theme_neon
                            }
                        )
                        if (choice == theme) Button(onClick = {}) { Text(label) }
                        else OutlinedButton(onClick = {
                            themes.set(choice)
                            // Nacht-Neon is a whole look: its typeface and the player's bars come with it
                            if (choice == ThemeChoice.NEON) {
                                appearance.setFont(de.entenmusic.ui.AppFont.SPACE_GROTESK)
                                playerStyle.update {
                                    it.copy(progress = de.entenmusic.playback.ProgressStyle.BARS, blurredBackground = false)
                                }
                            }
                        }) { Text(label) }
                    }
                }
            }
            item { Text(stringResource(R.string.theme_note), style = MaterialTheme.typography.bodySmall) }

            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.profiles_list),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    OutlinedButton(onClick = { dialog = Dialog.Create }) {
                        Text(stringResource(R.string.profiles_create))
                    }
                }
            }
            items(profiles, key = { it.id }) { item ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            item.name + if (item.active) " " + stringResource(R.string.profiles_active) else "",
                            modifier = Modifier.weight(1f),
                            color = if (item.active) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onBackground,
                        )
                        if (!item.active) TextButton(onClick = { viewModel.switchTo(item) }) {
                            Text(stringResource(R.string.profiles_switch))
                        }
                        TextButton(onClick = { dialog = Dialog.Rename(item) }) {
                            Text(stringResource(R.string.profiles_rename))
                        }
                        if (!item.isDefault && !item.active) TextButton(onClick = { dialog = Dialog.Delete(item) }) {
                            Text(stringResource(R.string.profiles_delete))
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }

    when (val current = dialog) {
        Dialog.Create -> NameDialog(
            title = stringResource(R.string.profiles_create),
            initial = "",
            onCancel = { dialog = null },
            onDone = { viewModel.create(it); dialog = null },
        )

        is Dialog.Rename -> NameDialog(
            title = stringResource(R.string.profiles_rename),
            initial = current.item.name,
            onCancel = { dialog = null },
            onDone = { viewModel.rename(current.item, it); dialog = null },
        )

        is Dialog.Delete -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(stringResource(R.string.profiles_delete_title, current.item.name)) },
            text = { Text(stringResource(R.string.profiles_delete_text)) },
            confirmButton = {
                TextButton(onClick = { viewModel.delete(current.item); dialog = null }) {
                    Text(stringResource(R.string.profiles_delete))
                }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.action_cancel)) } },
        )

        null -> Unit
    }
}

@Composable
private fun NameDialog(title: String, initial: String, onCancel: () -> Unit, onDone: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text(stringResource(R.string.profiles_name)) },
            )
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onDone(name) }) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) } },
    )
}
