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

package de.entenmusic.account

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.entenmusic.R
import de.entenmusic.scrobble.ListenBrainzScrobbler
import de.entenmusic.ui.SimpleTopBar
import kotlinx.coroutines.delay
import me.knighthat.kreate3.preferences.Preferences
import me.knighthat.kreate3.preferences.Secrets
import org.koin.compose.koinInject

/** One step of the assistant: its button, what to do there and the page it opens. */
private class AssistantStep(val label: Int, val hint: Int, val url: String)

private val STEPS = listOf(
    AssistantStep(R.string.lbw_step_register, R.string.lbw_hint_register, "https://musicbrainz.org/register"),
    AssistantStep(R.string.lbw_step_login, R.string.lbw_hint_login, "https://listenbrainz.org/login/"),
    AssistantStep(R.string.lbw_step_token, R.string.lbw_hint_token, "https://listenbrainz.org/settings/"),
)

private val DOMAINS = listOf("musicbrainz.org", "listenbrainz.org", "metabrainz.org")

/** A ListenBrainz user token is a UUID. */
private val TOKEN = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")

private const val POLL_MS = 1_000L

private fun allowed(scheme: String?, host: String?): Boolean =
    scheme == "https" && host != null && DOMAINS.any { host == it || host.endsWith(".$it") }

/**
 * Leads through creating a MusicBrainz account, signing in to ListenBrainz and taking over the user
 * token. The pages are the real ones in a web view, the app sees no password. On the settings page
 * of ListenBrainz it reads the token, stores it with the secrets and checks it.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ListenBrainzAssistantScreen(onBack: () -> Unit) {
    SecureScreen()
    val scrobbler = koinInject<ListenBrainzScrobbler>()
    var webView by remember { mutableStateOf<WebView?>(null) }
    var step by remember { mutableIntStateOf(0) }
    var found by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<String?>(null) }
    val scrobbling by Preferences.SCROBBLE_LISTENBRAINZ.state.collectAsStateWithLifecycle()
    BackHandler { webView?.takeIf { it.canGoBack() }?.goBack() ?: onBack() }

    // The settings page builds itself after it has loaded, so the field is looked for again and again
    LaunchedEffect(Unit) {
        while (found == null) {
            delay(POLL_MS)
            val view = webView ?: continue
            val page = view.url?.toUri() ?: continue
            // Only the settings page of ListenBrainz itself is read
            if (page.scheme != "https" || page.host != "listenbrainz.org" || !page.path.orEmpty().startsWith("/settings")) continue
            view.evaluateJavascript("(document.getElementById('auth-token')||{}).value||''") { value ->
                value?.trim('"')?.takeIf { TOKEN.matches(it) }?.let { found = it }
            }
        }
    }
    LaunchedEffect(found) {
        val token = found ?: return@LaunchedEffect
        Secrets.LISTENBRAINZ_TOKEN.update(token)
        // Waits until the token is stored before it is checked
        Secrets.LISTENBRAINZ_TOKEN.current()
        result = scrobbler.check()
    }

    DisposableEffect(Unit) {
        onDispose {
            webView?.destroy()
            CookieManager.getInstance().removeAllCookies(null)
            WebStorage.getInstance().deleteAllData()
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            SimpleTopBar(stringResource(R.string.lbw_title), onBack)
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                STEPS.forEachIndexed { index, entry ->
                    FilterChip(
                        selected = step == index,
                        onClick = {
                            step = index
                            webView?.loadUrl(entry.url)
                        },
                        label = { Text(stringResource(entry.label)) },
                    )
                }
            }
            Text(
                if (found == null) stringResource(STEPS[step].hint)
                else stringResource(R.string.lbw_done) + " " + result.orEmpty(),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = if (found == null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.secondary,
            )
            // Sending what is heard is the user's choice, it is offered here so it is not forgotten
            if (found != null) Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.scrobble_enable), Modifier.weight(1f))
                Switch(checked = scrobbling, onCheckedChange = { Preferences.SCROBBLE_LISTENBRAINZ.update(it) })
            }
            AndroidView(
                factory = { context ->
                    WebView(context).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        webViewClient = object : WebViewClient() {
                            // Only the pages of the three services open here
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                                !allowed(request.url.scheme, request.url.host)
                        }
                        loadUrl(STEPS[0].url)
                        webView = this
                    }
                },
                modifier = Modifier.fillMaxSize().navigationBarsPadding(),
            )
        }
    }
}
