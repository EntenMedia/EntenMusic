/*
 * YouTube session integration for EntenMusic.
 * The session-signing approach follows the public Kreate implementation:
 * https://github.com/knighthat/Kreate (GPL-3.0).
 * This file is distributed under GPL-3.0-or-later.
 */
package de.entenmedia.entenmusic.youtube

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.net.Uri
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

private const val YOUTUBE_MUSIC_SIGN_IN_URL =
    "https://accounts.google.com/ServiceLogin?ltmpl=music&service=youtube&passive=true" +
        "&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue" +
        "%26next%3Dhttps%253A%252F%252Fmusic.youtube.com%252F"

/**
 * Google sign-in runs in a WebView. EntenMusic does not inspect or store the password;
 * after YouTube Music returns with an authenticated cookie session, only that session
 * is copied to the encrypted per-profile store.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeSignInDialog(
    profileId: String,
    onSignedIn: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val status = remember { mutableStateOf("Bei Google anmelden. Das Passwort wird nicht von EntenMusic ausgelesen.") }
    val completed = remember { mutableStateOf(false) }
    val webViewRef = remember { mutableStateOf<WebView?>(null) }
    val store = remember(context, profileId) { YouTubeSessionStore(context, profileId) }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef.value?.apply {
                stopLoading()
                loadUrl("about:blank")
                removeAllViews()
                destroy()
            }
            webViewRef.value = null
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
            WebStorage.getInstance().deleteAllData()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("YouTube-Konto verbinden") },
        text = {
            Column {
                Text(status.value)
                AndroidView(
                    modifier = Modifier.fillMaxWidth().height(440.dp),
                    factory = { viewContext ->
                        WebView(viewContext).apply {
                            webViewRef.value = this
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.loadsImagesAutomatically = true
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView, url: String) {
                                    super.onPageFinished(view, url)
                                    if (completed.value || Uri.parse(url).host != "music.youtube.com") return
                                    val cookieHeader = CookieManager.getInstance()
                                        .getCookie("https://music.youtube.com").orEmpty()
                                    val session = YouTubeSession.fromCookieHeader(cookieHeader)
                                    if (session != null) {
                                        runCatching { store.save(session) }
                                            .onSuccess {
                                                completed.value = true
                                                status.value = "YouTube-Sitzung wurde verschlüsselt gespeichert."
                                                onSignedIn()
                                            }
                                            .onFailure {
                                                status.value = "Sitzung konnte nicht sicher gespeichert werden."
                                            }
                                    }
                                }
                            }
                            CookieManager.getInstance().removeAllCookies {
                                CookieManager.getInstance().flush()
                                loadUrl(YOUTUBE_MUSIC_SIGN_IN_URL)
                            }
                        }
                    }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Schließen") }
        }
    )
}
