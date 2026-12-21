// DEBUGLOG-TEMP: part of the temporary log, see docs/DEBUGLOG_ENTFERNEN.md
package de.entenmusic.debuglog

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.entenmusic.R
import de.entenmusic.playback.PlayerIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The log as a whole (both files, up to 2 MB). */
private const val DOWNLOAD_BYTES = 2_000_000

/**
 * A button of the settings that saves the temporary log as a text file where the user picks it
 * (e.g. Downloads), so it can be sent on without looking for it in the app's folder.
 */
@Composable
fun DebugLogDownloadButton() {
    val context = LocalContext.current
    // Read here, in the composition, so a change of language or size is followed
    val doneText = stringResource(R.string.debuglog_download_done)
    val failedText = stringResource(R.string.debuglog_download_failed)
    val scope = rememberCoroutineScope()
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val text = DebugLog.text(DOWNLOAD_BYTES)
                    context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) } != null
                } catch (_: Exception) {
                    false
                }
            }
            Toast.makeText(context, if (ok) doneText else failedText, Toast.LENGTH_LONG).show()
        }
    }
    OutlinedButton(onClick = { saver.launch("EntenMusic-Debug-Log.txt") }, modifier = Modifier.fillMaxWidth()) {
        Icon(PlayerIcons.Download, null, Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(stringResource(R.string.debuglog_download), modifier = Modifier.weight(1f))
    }
}
