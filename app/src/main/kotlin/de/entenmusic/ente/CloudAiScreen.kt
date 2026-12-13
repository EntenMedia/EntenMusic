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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.RadioButton
import androidx.compose.ui.semantics.Role
import de.entenmusic.ai.AiMode
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import de.entenmusic.R
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * The online model of the Ente (Google's Gemini API): off by default, with the user's own key, the "KI-Modus" and
 * the choice to use it only on Wi-Fi. See [GeminiService] for what leaves the phone.
 */
@Composable
fun CloudAiScreen(onBack: () -> Unit) {
    val settings = koinInject<CloudAiSettings>()
    val model = koinInject<GeminiService>()
    val scope = rememberCoroutineScope()
    var enabled by remember { mutableStateOf(settings.enabled) }
    var key by remember { mutableStateOf(settings.apiKey) }
    var mode by remember { mutableStateOf(settings.mode) }
    var wifiOnly by remember { mutableStateOf(settings.wifiOnly) }
    var result by remember { mutableStateOf<GeminiException?>(null) }
    var tested by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack)
                Text(
                    stringResource(R.string.cloudai_title),
                    modifier = Modifier.padding(start = 12.dp),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            Text(stringResource(R.string.cloudai_explain), style = MaterialTheme.typography.bodyMedium)

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Switch(checked = enabled, onCheckedChange = {
                    enabled = it
                    settings.enabled = it
                })
                Text(stringResource(R.string.cloudai_enabled))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Switch(checked = wifiOnly, onCheckedChange = {
                    wifiOnly = it
                    settings.wifiOnly = it
                })
                Text(stringResource(R.string.cloudai_wifi_only))
            }
            OutlinedTextField(
                value = key,
                onValueChange = {
                    key = it
                    settings.apiKey = it
                    tested = false
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                label = { Text(stringResource(R.string.cloudai_key)) },
            )
            Text(
                stringResource(R.string.cloudai_key_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(stringResource(R.string.cloudai_mode_title), style = MaterialTheme.typography.titleMedium)
            AiMode.entries.forEach { option ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(selected = mode == option, role = Role.RadioButton) {
                            mode = option
                            settings.mode = option
                            tested = false
                        },
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RadioButton(selected = mode == option, onClick = null)
                    Column {
                        Text(stringResource(aiModeTitle(option)))
                        Text(
                            stringResource(aiModeNote(option)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Button(
                enabled = !testing && key.isNotBlank(),
                onClick = {
                    testing = true
                    scope.launch {
                        result = model.test()
                        tested = true
                        testing = false
                    }
                },
            ) { Text(stringResource(R.string.cloudai_test)) }
            if (testing) Text(stringResource(R.string.cloudai_test_running), style = MaterialTheme.typography.bodySmall)
            if (tested) {
                val error = result
                if (error == null) {
                    Text(stringResource(R.string.cloudai_test_ok), color = MaterialTheme.colorScheme.tertiary)
                } else {
                    Text(stringResource(aiErrorText(error.kind)), color = MaterialTheme.colorScheme.error)
                    error.detail?.let {
                        Text(
                            stringResource(R.string.cloudai_test_failed, it),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
