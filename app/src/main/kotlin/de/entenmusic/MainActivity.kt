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
package de.entenmusic

import de.entenmusic.library.RemoteNavigator
import de.entenmusic.playback.OpenWith
import de.entenmusic.playback.PictureInPicture
import de.entenmusic.playback.PipPlayer
import de.entenmusic.library.RemoteKind
import de.entenmusic.library.YouTubePlaylistsScreen
import android.Manifest
import android.os.Build
import android.app.SearchManager
import android.app.PictureInPictureParams
import android.content.Intent
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.util.Rational
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import de.entenmusic.account.OpenSubsonicScreen
import de.entenmusic.account.AccountScreen
import de.entenmusic.account.YouTubeSignInScreen
import de.entenmusic.library.FavoritesScreen
import de.entenmusic.library.PlaylistDetailScreen
import de.entenmusic.library.PlaylistsScreen
import de.entenmusic.library.RemoteListScreen
import de.entenmusic.playback.PlayerConnection
import de.entenmusic.ui.NowPlayingBar
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import de.entenmusic.charts.ChartsScreen
import de.entenmusic.alarm.AlarmScreen
import de.entenmusic.backup.BackupScreen
import de.entenmusic.ente.EnteScreen
import de.entenmusic.update.UpdateScreen
import de.entenmusic.importing.ImportScreen
import de.entenmusic.radio.RadioScreen
import de.entenmusic.ui.EntenTheme
import de.entenmusic.home.HomeOrderScreen
import de.entenmusic.ui.isTelevision
import de.entenmusic.ui.TvFocusIndication
import de.entenmusic.ui.TV_SCALE
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.LocalIndication
import org.koin.compose.koinInject
import me.knighthat.kreate3.database.ActiveUser
import de.entenmusic.ui.ThemeSettings
import de.entenmusic.ui.AppearanceSettings
import de.entenmusic.ui.LocalIconOnly
import de.entenmusic.ui.ThemeChoice
import de.entenmusic.ui.ProfileScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.res.stringResource
import androidx.compose.material3.NavigationBarItem
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.activity.SystemBarStyle
import android.graphics.Color
import de.entenmusic.ui.StatusScreen
import de.entenmusic.smarthome.SmartHomeScreen
import de.entenmusic.settings.SettingsScreen
import de.entenmusic.ente.CloudAiScreen
import de.entenmusic.playback.PlayerScreen
import de.entenmusic.playback.PlayerSettings
import androidx.lifecycle.lifecycleScope
import de.entenmusic.playback.VoiceSearch
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

private const val PIP_ACTION = "de.entenmusic.PIP_ACTION"
private const val PIP_CODE = "code"
private const val PIP_PREVIOUS = 1
private const val PIP_TOGGLE = 2
private const val PIP_NEXT = 3

class MainActivity : ComponentActivity() {

    private val player: PlayerConnection by inject()
    private val voice: VoiceSearch by inject()
    private val backups: de.entenmusic.backup.BackupManager by inject()
    private val openWith: OpenWith by inject()
    private val pip: PictureInPicture by inject()

    /** The three buttons of the small window: previous, play or pause, next. */
    private fun pipActions(): List<android.app.RemoteAction> {
        fun action(code: Int, icon: Int, title: String) = android.app.RemoteAction(
            android.graphics.drawable.Icon.createWithResource(this, icon),
            title,
            title,
            android.app.PendingIntent.getBroadcast(
                this,
                code,
                Intent(PIP_ACTION).setPackage(packageName).putExtra(PIP_CODE, code),
                android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
            ),
        )
        val playing = player.state.value.isPlaying
        return listOf(
            action(PIP_PREVIOUS, android.R.drawable.ic_media_previous, "Zurück"),
            if (playing) action(PIP_TOGGLE, android.R.drawable.ic_media_pause, "Pause")
            else action(PIP_TOGGLE, android.R.drawable.ic_media_play, "Wiedergabe"),
            action(PIP_NEXT, android.R.drawable.ic_media_next, "Weiter"),
        )
    }

    private val pipReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context, intent: Intent) {
            when (intent.getIntExtra(PIP_CODE, -1)) {
                PIP_PREVIOUS -> player.previous()
                PIP_TOGGLE -> player.togglePlayback()
                PIP_NEXT -> player.next()
            }
        }
    }

    private fun pipParams(autoEnter: Boolean): PictureInPictureParams =
        PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .setActions(pipActions())
            // Where the window starts from, for a smooth change into picture in picture
            .setSourceRectHint(android.graphics.Rect().also { window.decorView.getGlobalVisibleRect(it) })
            .apply { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setAutoEnterEnabled(autoEnter) }
            .build()

    // Before Android 12 the window is opened by hand when the user leaves
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && pip.ready.value && !isInPictureInPictureMode) {
            try {
                enterPictureInPictureMode(pipParams(false))
            } catch (_: IllegalStateException) {
                // The device doesn't allow it, the app just goes to the background
            }
        }
    }

    override fun onDestroy() {
        unregisterReceiver(pipReceiver)
        super.onDestroy()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pip.setActive(isInPictureInPictureMode)
    }
    private val playerSettings: PlayerSettings by inject()

    /** Without the permission the player still plays, only its notification is not shown. */
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    /** The Assistant's "play … on EntenMusic": searches and plays what was asked for. */
    private fun playFromSearch(intent: Intent?) {
        if (intent?.action != MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH) return
        val query = intent.getStringExtra(SearchManager.QUERY)?.takeIf { it.isNotBlank() } ?: return
        lifecycleScope.launch {
            val songs = try {
                voice.find(query)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            player.play(songs, 0)
        }
    }

    /** A file or a link of YouTube Music that another app opens with EntenMusic. */
    private fun openFromOutside(intent: Intent?) {
        val action = intent?.action
        if (action != Intent.ACTION_VIEW && action != Intent.ACTION_SEND) return
        lifecycleScope.launch {
            try {
                // "Share" from the YouTube app sends the link as text, open it like a tapped link
                if (action == Intent.ACTION_SEND) openWith.openText(intent?.getStringExtra(Intent.EXTRA_TEXT)) else openWith.handle(intent)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                // What can't be opened is left, the app stays as it was
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        playFromSearch(intent)
        openFromOutside(intent)
    }

    override fun onStart() {
        super.onStart()
        player.connect()
    }

    override fun onStop() {
        player.disconnect()
        // Playlists may have changed, the widget with the list shows them again
        de.entenmusic.widget.PlaylistsWidget.refresh(applicationContext)
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        androidx.core.content.ContextCompat.registerReceiver(
            this, pipReceiver, android.content.IntentFilter(PIP_ACTION), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        // A due automatic backup, a little after the start so that it does not compete with it
        lifecycleScope.launch {
            kotlinx.coroutines.delay(45_000)
            runCatching { de.entenmusic.backup.AutoBackup.runIfDue(applicationContext, backups) }
        }
        // The play/pause button follows the player
        lifecycleScope.launch {
            player.state.map { it.isPlaying }.distinctUntilChanged().collect {
                if (packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
                    setPictureInPictureParams(pipParams(pip.ready.value))
                }
            }
        }
        lifecycleScope.launch {
            pip.ready.collect { ready ->
                if (packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) setPictureInPictureParams(pipParams(ready))
            }
        }
        if (savedInstanceState == null) {
            playFromSearch(intent)
            openFromOutside(intent)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent {
            val themes = koinInject<ThemeSettings>()
            val activeUser = koinInject<ActiveUser>()
            val choice by themes.choice.collectAsStateWithLifecycle(ThemeChoice.DEFAULT)
            val appearance = koinInject<AppearanceSettings>()
            val font by appearance.font.collectAsStateWithLifecycle()
            val contrast by appearance.contrast.collectAsStateWithLifecycle()
            val iconOnly by appearance.iconOnly.collectAsStateWithLifecycle()
            val profileId by activeUser.id.collectAsStateWithLifecycle()

            // The bar icons follow the app's theme, not the system's
            DisposableEffect(choice) {
                val style = if (choice.isLight) SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                else SystemBarStyle.dark(Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }

            // On a television everything is drawn bigger and the focus of the remote is framed
            val tv = remember { isTelevision(this@MainActivity) }
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides if (tv) Density(density.density * TV_SCALE, density.fontScale) else density,
                LocalIndication provides if (tv) TvFocusIndication else LocalIndication.current,
                LocalIconOnly provides iconOnly,
            ) {
            EntenTheme(choice, font, contrast) {
              ProfileScope(profileId) {
                val stack = rememberBackStack()
                val screen = stack.top.screen
                val navigator = koinInject<RemoteNavigator>()
                // A playlist, album or artist asked for by a menu or a link opens on top of what is shown
                LaunchedEffect(navigator) {
                    navigator.target.collect { target ->
                        if (target != null) {
                            stack.push(Route(Screen.REMOTE, target.id, target.title, target.image, target.kind.name))
                            navigator.consumed()
                        }
                    }
                }
                // Starting a song shows the player with its cover, as the user asked for
                LaunchedEffect(Unit) {
                    player.playStarted.collect {
                        // Drive mode stays in front, whatever is started there
                        if (stack.top.screen != Screen.PLAYER && stack.top.screen != Screen.DRIVE && playerSettings.openOnPlay &&
                            android.os.SystemClock.elapsedRealtime() >= de.entenmusic.ente.RecapMusic.quietUntil
                        ) stack.push(Screen.PLAYER)
                    }
                }
                // The back button takes the screen in front off the stack, on the home screen it leaves the app
                BackHandler(enabled = stack.canGoBack) { stack.pop() }

                val playerState by player.state.collectAsStateWithLifecycle()
                val showBar = playerState.hasMedia && screen != Screen.HOME && screen != Screen.PLAYER &&
                    screen != Screen.SIGN_IN && screen != Screen.DRIVE
                val classicNav by me.knighthat.kreate3.preferences.Preferences.NAV_CLASSIC.state.collectAsStateWithLifecycle()
                // Only a television keeps the sections in a column on the home screen
                val context = androidx.compose.ui.platform.LocalContext.current
                val tvNav = remember(context) { de.entenmusic.ui.isTelevision(context) }
                androidx.compose.runtime.LaunchedEffect(Unit) { ScreenRequests.flow.collect { stack.push(it) } }
                val showTabs = !classicNav && !tvNav && (screen == Screen.HOME || screen == Screen.LIBRARY_HUB ||
                    screen == Screen.ENTE || screen == Screen.LIBRARY_SEARCH || screen == Screen.PLAYLISTS ||
                    screen == Screen.SETTINGS || screen == Screen.RADIO || screen == Screen.CHARTS)
                Box(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .weight(1f)
                        .then(if (showBar || showTabs) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier),
                ) {
                val back = { stack.pop() }
                when (screen) {
                    Screen.HOME -> StatusScreen(
                        onOpenAlarm = { stack.push(Screen.ALARM) },
                        onOpenPlaylists = { stack.push(Screen.PLAYLISTS) },
                        onOpenRadio = { stack.push(Screen.RADIO) },
                        onOpenCharts = { stack.push(Screen.CHARTS) },
                        onOpenFavorites = { stack.push(Screen.FAVORITES) },
                        onOpenHistory = { stack.push(Screen.HISTORY) },
                        onOpenDownloads = { stack.push(Screen.DOWNLOADS) },
                        onOpenLiked = { stack.push(Screen.LIKED) },
                        onOpenRecognition = { stack.push(Screen.RECOGNIZE) },
                        onOpenLibrarySearch = { stack.push(Screen.LIBRARY_SEARCH) },
                        onOpenSmartPlaylists = { stack.push(Screen.SMART) },
                        onOpenDeviceMusic = { stack.push(Screen.DEVICE_MUSIC) },
                        onOpenEnte = { stack.push(Screen.ENTE) },
                        onOpenSettings = { stack.push(Screen.SETTINGS) },
                        onOpenRemote = { album, id, title, image ->
                            stack.push(Route(Screen.REMOTE, id, title, image, (if (album) RemoteKind.ALBUM else RemoteKind.PLAYLIST).name))
                        },
                        onOpenPlayer = { stack.push(Screen.PLAYER) },
                        onOpenPlaylist = { stack.push(Route(Screen.PLAYLIST, it.toString())) },
                    )

                    Screen.PLAYER -> PlayerScreen(
                        onBack = back,
                        onOpenQueue = { stack.push(Screen.QUEUE) },
                        onOpenAlarm = { stack.push(Screen.ALARM) },
                        onOpenDrive = { stack.push(Screen.DRIVE) },
                    )
                    Screen.DRIVE -> de.entenmusic.playback.DriveScreen(onBack = back)
                    Screen.RECOGNIZE -> de.entenmusic.recognition.RecognitionScreen(onBack = back)
                    Screen.LIBRARY_SEARCH -> de.entenmusic.library.LibraryScreen(onBack = back)
                    Screen.ARTISTS -> de.entenmusic.library.ArtistsScreen(onBack = back)
                    Screen.ALBUMS -> de.entenmusic.library.AlbumsScreen(onBack = back)
                    Screen.LIBRARY_HUB -> de.entenmusic.library.LibraryHubScreen(onOpen = { stack.push(it) })
                    Screen.SMART -> de.entenmusic.library.SmartPlaylistsScreen(onBack = back)
                    Screen.DEVICE_MUSIC -> de.entenmusic.device.DeviceMusicScreen(onBack = back)
                    Screen.QUEUE -> de.entenmusic.library.QueueScreen(onBack = back)
                    Screen.SMARTHOME -> SmartHomeScreen(onBack = back)
                    Screen.SUBSONIC -> OpenSubsonicScreen(onBack = back)
                    Screen.ALARM -> AlarmScreen(onBack = back)
                    Screen.BACKUP -> BackupScreen(onBack = back)
                    Screen.UPDATE -> UpdateScreen(onBack = back)
                    Screen.ENTE -> EnteScreen(onBack = back)
                    Screen.CLOUDAI -> CloudAiScreen(onBack = back)
                    Screen.HOMEORDER -> HomeOrderScreen(onBack = back)

                    Screen.SETTINGS -> SettingsScreen(
                        onBack = back,
                        onOpenAccount = { stack.push(Screen.ACCOUNT) },
                        onOpenAlarm = { stack.push(Screen.ALARM) },
                        onOpenBackup = { stack.push(Screen.BACKUP) },
                        onOpenImport = { stack.push(Screen.IMPORT) },
                        onOpenCloudAi = { stack.push(Screen.CLOUDAI) },
                        onOpenHomeOrder = { stack.push(Screen.HOMEORDER) },
                        onOpenSmartHome = { stack.push(Screen.SMARTHOME) },
                        onOpenSubsonic = { stack.push(Screen.SUBSONIC) },
                        onOpenUpdate = { stack.push(Screen.UPDATE) },
                    )

                    Screen.LB_ASSISTANT -> de.entenmusic.account.ListenBrainzAssistantScreen(onBack = back)
                    Screen.IMPORT -> ImportScreen(onBack = back)
                    Screen.FAVORITES -> FavoritesScreen(onBack = back)
                    Screen.HISTORY -> de.entenmusic.library.HistoryScreen(onBack = back)
                    Screen.DOWNLOADS -> de.entenmusic.library.DownloadsScreen(onBack = back)
                    Screen.LIKED -> de.entenmusic.library.LikedScreen(onBack = back)

                    Screen.REMOTE -> {
                        val route = stack.top
                        RemoteListScreen(
                            kind = RemoteKind.entries.firstOrNull { it.name == route.kind } ?: RemoteKind.PLAYLIST,
                            id = route.id,
                            title = route.title,
                            image = route.image,
                            onBack = back,
                        )
                    }

                    Screen.CHARTS -> ChartsScreen(onBack = back)
                    Screen.RADIO -> RadioScreen(onBack = back)
                    Screen.YTPLAYLISTS -> YouTubePlaylistsScreen(onBack = back)

                    Screen.PLAYLISTS -> PlaylistsScreen(
                        onBack = back,
                        onOpenYouTube = { stack.push(Screen.YTPLAYLISTS) },
                        onOpenImport = { stack.push(Screen.IMPORT) },
                        onOpen = { stack.push(Route(Screen.PLAYLIST, it.toString())) },
                    )

                    Screen.PLAYLIST -> PlaylistDetailScreen(
                        playlistId = stack.top.id.toLongOrNull() ?: 0L,
                        onBack = back,
                    )

                    Screen.ACCOUNT -> AccountScreen(
                        onBack = back,
                        onSignIn = { stack.push(Screen.SIGN_IN) },
                    )

                    Screen.SIGN_IN -> YouTubeSignInScreen(
                        onBack = back,
                        onSignedIn = back,
                    )
                }
                }
                if (showBar) NowPlayingBar(playerState, player) { stack.push(Screen.PLAYER) }
                if (showTabs) {
                    // The four fixed areas: a tap on one replaces the screen, so back leaves the app from here
                    val go = { target: Screen -> if (screen != target) { stack.popTo(Screen.HOME); if (target != Screen.HOME) stack.push(target) } }
                    androidx.compose.material3.NavigationBar {
                        NavigationBarItem(
                            selected = screen == Screen.HOME, onClick = { go(Screen.HOME) },
                            icon = { androidx.compose.material3.Icon(de.entenmusic.playback.PlayerIcons.Home, null) },
                            label = { androidx.compose.material3.Text(stringResource(R.string.tab_home)) },
                        )
                        NavigationBarItem(
                            selected = screen == Screen.PLAYLISTS, onClick = { go(Screen.PLAYLISTS) },
                            icon = { androidx.compose.material3.Icon(de.entenmusic.playback.PlayerIcons.PlaylistAdd, null) },
                            label = { androidx.compose.material3.Text(stringResource(R.string.tab_playlists)) },
                        )
                        NavigationBarItem(
                            selected = screen == Screen.LIBRARY_HUB || screen == Screen.LIBRARY_SEARCH, onClick = { go(Screen.LIBRARY_HUB) },
                            icon = { androidx.compose.material3.Icon(de.entenmusic.playback.PlayerIcons.Queue, null) },
                            label = { androidx.compose.material3.Text(stringResource(R.string.library_search_title)) },
                        )
                        NavigationBarItem(
                            selected = screen == Screen.ENTE, onClick = { go(Screen.ENTE) },
                            icon = { androidx.compose.material3.Icon(de.entenmusic.playback.PlayerIcons.Duck, null) },
                            label = { androidx.compose.material3.Text(stringResource(R.string.ente_title)) },
                        )
                    }
                }
                }
                // The small window shows only the cover and the line that is sung
                val inPip by pip.active.collectAsStateWithLifecycle()
                if (inPip) PipPlayer()
                }
              }
            }
            }
        }
    }
}
