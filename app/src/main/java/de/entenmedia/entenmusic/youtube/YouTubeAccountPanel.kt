/*
 * YouTube session integration for EntenMusic.
 * The session-signing approach follows the public Kreate implementation:
 * https://github.com/knighthat/Kreate (GPL-3.0).
 * This file is distributed under GPL-3.0-or-later.
 */
package de.entenmedia.entenmusic.youtube

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch

@Composable
fun YouTubeAccountPanel(profileId: String) {
    val context = LocalContext.current
    var revision by remember(profileId) { mutableStateOf(0) }
    var showSignIn by remember(profileId) { mutableStateOf(false) }
    var checking by remember(profileId) { mutableStateOf(false) }
    var checkStatus by remember(profileId) { mutableStateOf("Sitzung noch nicht geprüft.") }
    val scope = rememberCoroutineScope()
    val store = remember(context, profileId) { YouTubeSessionStore(context, profileId) }
    val session = remember(profileId, revision) { store.load() }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("YouTube / YouTube Music", style = MaterialTheme.typography.titleMedium)
        if (session != null) {
            Text("Sitzung lokal gespeichert. Cookies werden pro Profil verschlüsselt im Android Keystore-geschützten Speicher abgelegt.")
            Text(
                if (session.authorizationHeader() != null)
                    "Cookies erkannt; der sitzungsgebundene Authorization-Header wird je Anfrage erzeugt."
                else "Die gespeicherte Sitzung ist nicht vollständig."
            )
            OutlinedButton(
                enabled = !checking,
                onClick = {
                    scope.launch {
                        checking = true
                        checkStatus = "YouTube-Sitzung wird geprüft …"
                        checkStatus = runCatching { YouTubeSessionValidator.check(session) }
                            .fold(
                                onSuccess = { accepted ->
                                    if (accepted) "YouTube hat die gespeicherte Sitzung akzeptiert."
                                    else "YouTube meldet diese Sitzung als abgemeldet."
                                },
                                onFailure = { error ->
                                    "Prüfung fehlgeschlagen: ${error.message ?: "Verbindungsfehler"}"
                                }
                            )
                        checking = false
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (checking) "Prüfe …" else "Sitzung bei YouTube prüfen") }
            Text(checkStatus, style = MaterialTheme.typography.bodySmall)
            OutlinedButton(
                onClick = {
                    store.clear()
                    revision++
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("YouTube-Konto abmelden") }
        } else {
            Text("Noch kein YouTube-Konto mit diesem Profil verbunden.")
            Button(
                onClick = { showSignIn = true },
                modifier = Modifier.fillMaxWidth()
            ) { Text("YouTube-Konto verbinden") }
        }
    }

    if (showSignIn) {
        YouTubeSignInDialog(
            profileId = profileId,
            onSignedIn = {
                showSignIn = false
                revision++
            },
            onDismiss = { showSignIn = false }
        )
    }
}
