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
package de.entenmusic.backup

import androidx.core.net.toUri
import de.entenmusic.ui.BackButton
import android.net.Uri
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import kotlinx.coroutines.launch
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.entenmusic.R
import org.koin.androidx.compose.koinViewModel
import kotlin.system.exitProcess

private enum class Action { EXPORT, RESTORE }

/** Backup to an encrypted file, and restore from one. */
@Composable
fun BackupScreen(onBack: () -> Unit, viewModel: BackupViewModel = koinViewModel()) {
    val activity = LocalActivity.current
    val state by viewModel.state.collectAsStateWithLifecycle()

    // The file is picked first, the password is asked for after
    var picked by rememberSaveable { mutableStateOf<Uri?>(null) }
    var action by rememberSaveable { mutableStateOf<Action?>(null) }

    val create = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri -> if (uri != null) { picked = uri; action = Action.EXPORT } }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { picked = uri; action = Action.RESTORE }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack)
                Text(
                    stringResource(R.string.backup_title),
                    modifier = Modifier.padding(start = 12.dp),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            Text(stringResource(R.string.backup_help), style = MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.backup_not_included), style = MaterialTheme.typography.bodySmall)

            Button(enabled = !state.busy, onClick = { create.launch("EntenMusic-Backup.entbk") }) {
                Text(stringResource(R.string.backup_export))
            }
            OutlinedButton(enabled = !state.busy, onClick = { open.launch(arrayOf("*/*")) }) {
                Text(stringResource(R.string.backup_restore))
            }
            if (state.busy) Text(stringResource(R.string.backup_busy))
            AutoBackupBlock()

            state.notice?.let { notice ->
                Text(noticeText(notice), color = MaterialTheme.colorScheme.tertiary)
                if (notice is BackupNotice.Staged) {
                    Button(onClick = { activity?.finishAffinity(); exitProcess(0) }) {
                        Text(stringResource(R.string.backup_quit))
                    }
                } else {
                    TextButton(onClick = viewModel::noticeShown) { Text(stringResource(R.string.action_ok)) }
                }
            }
        }
    }

    val current = action
    val uri = picked
    if (current != null && uri != null) {
        PasswordDialog(
            confirm = current == Action.EXPORT,
            onCancel = { action = null; picked = null },
            onDone = { password ->
                action = null; picked = null
                if (current == Action.EXPORT) viewModel.export(uri, password) else viewModel.restore(uri, password)
            },
        )
    }
}

@Composable
private fun PasswordDialog(confirm: Boolean, onCancel: () -> Unit, onDone: (CharArray) -> Unit) {
    var first by rememberSaveable { mutableStateOf("") }
    var second by rememberSaveable { mutableStateOf("") }
    val long = first.length >= BackupCrypto.MIN_PASSWORD_LENGTH
    val valid = long && (!confirm || first == second)

    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.backup_password_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (confirm) Text(stringResource(R.string.backup_password_warning), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = first,
                    onValueChange = { first = it },
                    label = { Text(stringResource(R.string.backup_password)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (confirm) {
                    OutlinedTextField(
                        value = second,
                        onValueChange = { second = it },
                        label = { Text(stringResource(R.string.backup_password_repeat)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        isError = second.isNotEmpty() && first != second,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (!long) Text(
                        pluralStringResource(
                            R.plurals.backup_password_short, BackupCrypto.MIN_PASSWORD_LENGTH, BackupCrypto.MIN_PASSWORD_LENGTH
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid || (!confirm && first.isNotEmpty()), onClick = { onDone(first.toCharArray()) }) {
                Text(stringResource(R.string.action_ok))
            }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun noticeText(notice: BackupNotice): String = when (notice) {
    BackupNotice.Exported -> stringResource(R.string.backup_done)
    is BackupNotice.Staged -> stringResource(R.string.backup_staged, notice.appVersion)
    BackupNotice.WrongPassword -> stringResource(R.string.backup_wrong_password)
    BackupNotice.NotABackup -> stringResource(R.string.backup_not_a_backup)
    is BackupNotice.TooNew -> stringResource(R.string.backup_too_new, notice.backup, notice.own)
    BackupNotice.TooLarge -> stringResource(R.string.backup_too_large)
    is BackupNotice.Failed -> stringResource(R.string.backup_failed, notice.reason)
}

/** The automatic backup: switch, folder, password, days, and a button to make one now. */
@Composable
private fun AutoBackupBlock() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val manager = org.koin.compose.koinInject<BackupManager>()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val on by me.knighthat.kreate3.preferences.Preferences.AUTO_BACKUP.state.collectAsStateWithLifecycle()
    val folder by me.knighthat.kreate3.preferences.Preferences.AUTO_BACKUP_FOLDER.state.collectAsStateWithLifecycle()
    val days by me.knighthat.kreate3.preferences.Preferences.AUTO_BACKUP_DAYS.state.collectAsStateWithLifecycle()
    val status by AutoBackup.status.collectAsStateWithLifecycle()
    var password by remember { mutableStateOf(me.knighthat.kreate3.preferences.Secrets.BACKUP_PASSWORD.value) }
    var saved by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            me.knighthat.kreate3.preferences.Preferences.AUTO_BACKUP_FOLDER.update(uri.toString())
        }
    }
    Text(stringResource(R.string.auto_backup_title), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.auto_backup_help), style = MaterialTheme.typography.bodySmall)
    androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.Switch(
            checked = on,
            onCheckedChange = { me.knighthat.kreate3.preferences.Preferences.AUTO_BACKUP.update(it) },
        )
        Text(stringResource(R.string.auto_backup_enable), modifier = Modifier.padding(start = 12.dp))
    }
    OutlinedButton(onClick = { pick.launch(null) }) {
        Text(stringResource(if (folder.isBlank()) R.string.auto_backup_folder else R.string.auto_backup_folder_change))
    }
    if (folder.isNotBlank()) Text(folder.toUri().lastPathSegment.orEmpty(), style = MaterialTheme.typography.bodySmall)
    androidx.compose.material3.OutlinedTextField(
        value = password,
        onValueChange = { password = it; saved = false },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.backup_password)) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    )
    androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(1, 7, 30).forEach { d ->
            TextButton(onClick = { me.knighthat.kreate3.preferences.Preferences.AUTO_BACKUP_DAYS.update(d) }) {
                Text(
                    pluralStringResource(R.plurals.auto_backup_days, d, d),
                    color = if (d == days) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = {
            me.knighthat.kreate3.preferences.Secrets.BACKUP_PASSWORD.update(password)
            saved = true
        }) { Text(stringResource(R.string.auto_backup_save_password)) }
        OutlinedButton(onClick = {
            me.knighthat.kreate3.preferences.Secrets.BACKUP_PASSWORD.update(password)
            saved = true
            scope.launch { AutoBackup.run(context, manager) }
        }) { Text(stringResource(R.string.auto_backup_now)) }
    }
    if (saved) Text(stringResource(R.string.auto_backup_saved), style = MaterialTheme.typography.bodySmall)
    if (status.isNotBlank()) Text(status, color = MaterialTheme.colorScheme.tertiary)
}
