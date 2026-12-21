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
// DEBUGLOG-TEMP: part of the temporary log, see docs/DEBUGLOG_ENTFERNEN.md
package de.entenmusic.debuglog

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.entenmusic.R
import de.entenmusic.playback.PlayerIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Shows the temporary log, to read, to copy, to share by hand and to delete. */
@Composable
fun DebugLogScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(reload) { text = withContext(Dispatchers.IO) { DebugLog.text() } }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(PlayerIcons.Back, stringResource(R.string.action_back)) }
                Text(
                    stringResource(R.string.debuglog_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            Text(
                stringResource(R.string.debuglog_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = { reload++ }) { Text(stringResource(R.string.debuglog_refresh)) }
                OutlinedButton(enabled = text.isNotEmpty(), onClick = { share(context, text) }) {
                    Text(stringResource(R.string.debuglog_share))
                }
                OutlinedButton(enabled = text.isNotEmpty(), onClick = { copy(context, text) }) {
                    Text(stringResource(R.string.debuglog_copy))
                }
                OutlinedButton(onClick = {
                    DebugLog.clear()
                    text = ""
                }) { Text(stringResource(R.string.debuglog_clear)) }
            }
            val scroll = rememberScrollState()
            // The newest lines are the ones wanted, the view starts at the end
            LaunchedEffect(text) { scroll.scrollTo(scroll.maxValue) }
            Text(
                text.ifEmpty { stringResource(R.string.debuglog_empty) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scroll),
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                lineHeight = 13.sp,
            )
        }
    }
}

/** At most this much goes into a share, the system does not take a larger text. */
private const val SHARE_BYTES = 100_000

private fun share(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, "EntenMusic Debug-Log")
        .putExtra(Intent.EXTRA_TEXT, text.takeLast(SHARE_BYTES))
    context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

private fun copy(context: Context, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    clipboard?.setPrimaryClip(ClipData.newPlainText("EntenMusic Debug-Log", text.takeLast(SHARE_BYTES)))
}
