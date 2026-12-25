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
import android.webkit.WebStorage
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import de.entenmusic.R
import de.entenmusic.ui.SimpleTopBar
import me.knighthat.kreate3.provider.youtube.YouTubeChannel
import org.koin.androidx.compose.koinViewModel

/** Google's sign in page, which lands on YouTube Music once the user is signed in. */
private const val SIGN_IN_URL =
    "https://accounts.google.com/ServiceLogin?ltmpl=music&service=youtube&passive=true" +
            "&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue" +
            "%26next%3Dhttps%253A%252F%252Fmusic.youtube.com%252F"

private const val YOUTUBE_MUSIC = "https://music.youtube.com"

/** How long to wait for the account's channels before its own channel is used. */
private const val CHANNELS_TIMEOUT_MS = 10_000L

/** Forgets every cookie and page storage of the app's web views. */
private fun clearWebData() {
    CookieManager.getInstance().apply {
        removeAllCookies(null)
        flush()
    }
    WebStorage.getInstance().deleteAllData()
}

/**
 * Google's sign in page in a web view, derived from Kreate's. The user signs in there, the app
 * never sees the password: once the page lands on YouTube Music signed in, its cookies are kept as
 * the session (encrypted, see `Secrets`) and the web view forgets them. Leaving before that keeps
 * nothing. An account with several channels then picks the one to act as.
 *
 * Kreate's detour of the page through a configured proxy is not taken over: EntenMusic has no
 * proxy settings yet, so the page goes online directly.
 */
@Composable
fun YouTubeSignInScreen(
    onBack: () -> Unit,
    onSignedIn: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: YouTubeAccountViewModel = koinViewModel(),
) = YouTubeSignInContent(
    onBack = onBack,
    onSignedIn = onSignedIn,
    signIn = viewModel::signIn,
    channelsAfterSignIn = viewModel::channelsAfterSignIn,
    finishSignIn = viewModel::finishSignIn,
    modifier = modifier,
)

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun YouTubeSignInContent(
    onBack: () -> Unit,
    onSignedIn: () -> Unit,
    signIn: (String) -> Boolean,
    channelsAfterSignIn: suspend () -> List<YouTubeChannel>,
    finishSignIn: (YouTubeChannel?) -> Unit,
    modifier: Modifier = Modifier,
) {
    SecureScreen()

    var webView by remember { mutableStateOf<WebView?>(null) }
    // The session is kept, what is left is choosing a channel
    var signedIn by remember { mutableStateOf(false) }
    var channels by remember { mutableStateOf<List<YouTubeChannel>?>(null) }
    BackHandler(enabled = !signedIn) { webView?.takeIf { it.canGoBack() }?.goBack() ?: onBack() }

    val finish = { channel: YouTubeChannel? ->
        finishSignIn(channel)
        onSignedIn()
    }
    LaunchedEffect(signedIn) {
        if (!signedIn) return@LaunchedEffect
        // Whatever goes wrong here, the session is kept already and the sign in must finish
        val found = try {
            withTimeoutOrNull(CHANNELS_TIMEOUT_MS) { channelsAfterSignIn() }.orEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        // An account with a single channel has nothing to choose
        if (found.size > 1) channels = found else finish(null)
    }

    DisposableEffect(Unit) {
        onDispose {
            webView?.destroy()
            // What the page left behind, signed in or half way, is not kept here
            clearWebData()
        }
    }

    channels?.let { found ->
        YouTubeChannelPicker(
            channels = found,
            pageId = "",
            onPick = { finish(it) },
            // Without a choice the account's own channel is used
            onDismiss = { finish(null) },
            dismissLabel = stringResource(R.string.action_skip),
        )
    }

    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.fillMaxSize()) {
            SimpleTopBar(stringResource(R.string.sign_in_title), onBack)
            if (signedIn) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    CircularProgressIndicator()
                }
            } else {
                AndroidView(
                    factory = { context ->
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            // The window needs no files of the device
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            webViewClient = object : WebViewClient() {
                                // This page is for signing in only: a song or playlist of YouTube
                                // Music must never play in its web player, the app plays it
                                override fun shouldOverrideUrlLoading(
                                    view: WebView,
                                    request: WebResourceRequest,
                                ): Boolean {
                                    // Only https pages of Google and YouTube open here, anything
                                    // else (an ad, a redirect elsewhere, another scheme) is not opened
                                    if (!SignInPages.allows(request.url.scheme, request.url.host)) {
                                        // Only scheme and host, never the rest of the address
                                        return true
                                    }
                                    val path = request.url.path.orEmpty()
                                    return request.url.host == YOUTUBE_MUSIC.toUri().host &&
                                            (path.startsWith("/watch") || path.startsWith("/playlist"))
                                }

                                // YouTube Music finishes loading more than once, it signs in once
                                override fun onPageFinished(view: WebView, url: String?) {
                                    if (signedIn) return
                                    // Any page of youtube.com may be the one the sign in ends on
                                    // (the redirect to YouTube Music does not always come); what
                                    // counts is the session cookie, which the check below needs
                                    val host = url?.toUri()?.host ?: return
                                    if (host != "youtube.com" && !host.endsWith(".youtube.com")) return

                                    val cookies =
                                        CookieManager.getInstance().getCookie(YOUTUBE_MUSIC)
                                    // Without a cookie nobody is signed in
                                    if (cookies == null) return
                                    val kept = signIn(cookies)
                                    if (kept) signedIn = true
                                }
                            }
                            // Starts from a clean slate, without a session of an earlier attempt
                            CookieManager.getInstance().removeAllCookies { loadUrl(SIGN_IN_URL) }
                            webView = this
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                )
            }
        }
    }
}
