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
package de.entenmusic.settings

import androidx.core.net.toUri
import de.entenmusic.playback.PlayerIcons
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import de.entenmusic.ui.BackButton
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.saveable.rememberSaveable
import de.entenmusic.ai.SimilarityLevel
import de.entenmusic.ente.EnteViewModel
import org.koin.androidx.compose.koinViewModel
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import de.entenmusic.home.AddGenreResult
import de.entenmusic.home.CustomGenres
import de.entenmusic.home.GenreCheck
import kotlinx.coroutines.launch
import de.entenmusic.home.GenreVerdict
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import android.text.format.Formatter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.entenmusic.download.DownloadLimit
import de.entenmusic.download.DownloadSettings
import de.entenmusic.download.SongDownloads
import org.koin.compose.koinInject
import androidx.compose.ui.unit.dp
import de.entenmusic.R
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import de.entenmusic.playback.PlayerControl
import de.entenmusic.playback.icon
import de.entenmusic.playback.label
import de.entenmusic.playback.PlayerLayout
import de.entenmusic.playback.PlayerStyle
import de.entenmusic.playback.ProgressStyle

/** Everything that belongs to the person and the app rather than to the music, in one place. */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenAccount: () -> Unit,
    onOpenAlarm: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenCloudAi: () -> Unit,
    onOpenHomeOrder: () -> Unit,
    onOpenSmartHome: () -> Unit,
    onOpenSubsonic: () -> Unit,
    onOpenUpdate: () -> Unit,
) {
    var search by rememberSaveable { mutableStateOf("") }
    // The area that is open; none on a narrow screen means the list of areas
    // Kept outside the screen: coming back from a page of an area shows that area again
    var chosen by lastArea
    val searching = search.isNotBlank()

    val secrets = me.knighthat.kreate3.preferences.Secrets
    val youtube by secrets.YOUTUBE_COOKIES.state.collectAsStateWithLifecycle()
    val subsonicUser by secrets.OPEN_SUBSONIC_USERNAME.state.collectAsStateWithLifecycle()
    val subsonicKey by secrets.OPEN_SUBSONIC_API_KEY.state.collectAsStateWithLifecycle()
    val listenBrainz by secrets.LISTENBRAINZ_TOKEN.state.collectAsStateWithLifecycle()
    val cloudAi = koinInject<de.entenmusic.ente.CloudAiSettings>()
    val enteKey = cloudAi.apiKey.isNotEmpty()
    val subsonic = subsonicUser.isNotEmpty() || subsonicKey.isNotEmpty()

    val accountsSummary = listOfNotNull(
        stringResource(if (youtube.isNotEmpty()) R.string.settings_youtube_on else R.string.settings_youtube_off),
        stringResource(R.string.settings_ente_key_missing).takeIf { !enteKey },
    ).joinToString(", ")

    val content: @Composable (SettingsArea) -> Unit = { area ->
        when (area) {
            SettingsArea.ACCOUNTS -> {
                ServiceCard(
                    R.string.yt_settings_title, stringResource(R.string.settings_card_youtube),
                    if (youtube.isNotEmpty()) Chip(R.string.settings_chip_signed_in, ChipKind.GOOD)
                    else Chip(R.string.settings_chip_signed_out, ChipKind.NONE),
                ) {
                    Entry(R.string.account_title, PlayerIcons.Person, onOpenAccount)
                    YouTubeSettingsBlock()
                }
                ServiceCard(
                    R.string.settings_section_ente, stringResource(R.string.settings_card_ente),
                    if (enteKey) Chip(R.string.settings_chip_connected, ChipKind.GOOD)
                    else Chip(R.string.settings_chip_key_missing, ChipKind.MISSING),
                ) {
                    Entry(R.string.keys_gemini_open, PlayerIcons.Similar, onOpenCloudAi)
                    EnteSettingsBlock(onOpenCloudAi)
                    val weekly by me.knighthat.kreate3.preferences.Preferences.ENTE_WEEKLY.state.collectAsStateWithLifecycle()
                    SwitchRow(R.string.ente_weekly, weekly) {
                        me.knighthat.kreate3.preferences.Preferences.ENTE_WEEKLY.update(it)
                    }
                }
                val scrobbling by me.knighthat.kreate3.preferences.Preferences.SCROBBLE_LISTENBRAINZ.state.collectAsStateWithLifecycle()
                ServiceCard(
                    R.string.scrobble_title,
                    stringResource(if (scrobbling) R.string.settings_card_scrobble_on else R.string.settings_card_scrobble_off),
                    if (listenBrainz.isNotEmpty()) Chip(R.string.settings_chip_connected, ChipKind.GOOD)
                    else Chip(R.string.settings_chip_none, ChipKind.NONE),
                ) {
                    OutlinedButton(
                        onClick = { de.entenmusic.ScreenRequests.flow.tryEmit(de.entenmusic.Screen.LB_ASSISTANT) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.lbw_start)) }
                    ListenBrainzKeyBlock()
                    ScrobbleSettingsBlock()
                }
                ServiceCard(
                    R.string.settings_card_server_title, stringResource(R.string.settings_card_server),
                    if (subsonic) Chip(R.string.settings_chip_connected, ChipKind.GOOD)
                    else Chip(R.string.settings_chip_none, ChipKind.NONE),
                    onClick = onOpenSubsonic,
                )
                val smartHome = koinInject<de.entenmusic.smarthome.SmartHomeSettings>()
                ServiceCard(
                    R.string.smarthome_title, stringResource(R.string.settings_card_smarthome),
                    if (smartHome.enabled && smartHome.url.isNotEmpty()) Chip(R.string.settings_chip_connected, ChipKind.GOOD)
                    else Chip(R.string.settings_chip_none, ChipKind.NONE),
                    onClick = onOpenSmartHome,
                )
                // Discord comes back with a later update
                if (de.entenmusic.discord.DiscordPresence.AVAILABLE) {
                    Group(R.string.discord_title, PlayerIcons.Cloud) {
                        DiscordKeyBlock()
                        DiscordSettingsBlock()
                    }
                }
            }

            SettingsArea.PLAYBACK -> {
                Group(R.string.settings_section_playback, PlayerIcons.Play) {
                    Entry(R.string.alarm_title, PlayerIcons.Alarm, onOpenAlarm)
                    KeepQueueRow()
                    PictureInPictureRow()
                    BatteryRow()
                    FadeRow()
                }
                Group(R.string.gesture_title, PlayerIcons.Tune) {
                    GestureSettingsBlock()
                }
                Group(R.string.drive_title, PlayerIcons.Play) {
                    Text(
                        stringResource(R.string.drive_help),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Entry(R.string.drive_open, PlayerIcons.Play, onClick = {
                        de.entenmusic.ScreenRequests.flow.tryEmit(de.entenmusic.Screen.DRIVE)
                    })
                }
                Group(R.string.lyrics_settings_title, PlayerIcons.Lyrics) {
                    LyricsSettingsBlock()
                }
            }

            SettingsArea.LOOK -> {
                Group(R.string.appearance_title, PlayerIcons.Tune) {
                    AppearanceBlock()
                }
                Group(R.string.player_look_title, PlayerIcons.Tune) {
                    PlayerLookBlock()
                }
                Group(R.string.settings_section_home, PlayerIcons.Home) {
                    Entry(R.string.home_order_entry, PlayerIcons.Sort, onOpenHomeOrder)
                    CustomGenresBlock()
                }
            }

            SettingsArea.STORAGE -> {
                Group(R.string.offline_title, PlayerIcons.Download) {
                    val offline by me.knighthat.kreate3.preferences.Preferences.OFFLINE_MODE.state.collectAsStateWithLifecycle()
                    SwitchRow(R.string.offline_enable, offline) {
                        me.knighthat.kreate3.preferences.Preferences.OFFLINE_MODE.update(it)
                    }
                    Text(
                        stringResource(R.string.offline_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Group(R.string.download_settings_title, PlayerIcons.Download) {
                    DownloadSettingsBlock()
                }
                Group(R.string.cache_title, PlayerIcons.Download) {
                    CacheSettingsBlock()
                }
            }

            SettingsArea.DATA -> {
                Group(R.string.profile_own_title, PlayerIcons.Person) {
                    de.entenmusic.profile.OwnNameBody()
                }
                Group(R.string.profiles_title, PlayerIcons.Person) {
                    de.entenmusic.profile.ProfilesBody()
                }
                Group(R.string.settings_section_data, PlayerIcons.Cloud) {
                    Entry(R.string.backup_title, PlayerIcons.Cloud, onOpenBackup)
                    Entry(R.string.import_title, PlayerIcons.PlaylistAdd, onOpenImport)
                    LibraryExportButton()
                }
                Group(R.string.keys_backup, PlayerIcons.Cloud) {
                    Entry(R.string.keys_backup_open, PlayerIcons.Cloud, onOpenBackup)
                }
            }

            SettingsArea.HELP -> {
                if (LocalSettingsQuery.current.isBlank()) {
                    Entry(R.string.update_title, PlayerIcons.Download, onOpenUpdate)
                }
                Group(R.string.info_head, PlayerIcons.Info) { InfoFaq() }
                Group(R.string.about_title, PlayerIcons.Info) { AboutBlock() }
            }
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalSettingsQuery provides search) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.safeDrawingPadding()) {
            val wide = maxWidth >= TWO_PANES
            val shown = chosen ?: SettingsArea.ACCOUNTS.takeIf { wide }
            androidx.activity.compose.BackHandler(enabled = !wide && chosen != null && !searching) { chosen = null }

            val header: @Composable () -> Unit = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BackButton({
                        chosen = null
                        onBack()
                    })
                    Text(
                        stringResource(R.string.settings_heading),
                        modifier = Modifier.padding(start = 12.dp),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
                androidx.compose.material3.OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(50),
                    placeholder = { Text(stringResource(R.string.settings_search)) },
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        unfocusedBorderColor = Color.Transparent,
                    ),
                )
            }
            val areas: @Composable () -> Unit = {
                SettingsArea.entries.forEach { area ->
                    AreaRow(
                        area,
                        summary = if (area == SettingsArea.ACCOUNTS) accountsSummary else stringResource(area.summary),
                        selected = wide && area == shown,
                        onClick = { chosen = area; search = "" },
                    )
                }
            }
            val results: @Composable () -> Unit = { SettingsArea.entries.forEach { content(it) } }

            if (wide) {
                Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Column(
                        Modifier.width(300.dp).verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        header()
                        areas()
                    }
                    // A new scroll position for every area
                    androidx.compose.runtime.key(shown, searching) {
                        Column(
                            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (searching) results() else shown?.let {
                                AreaTitle(it)
                                content(it)
                            }
                        }
                    }
                }
            } else {
                androidx.compose.runtime.key(chosen) {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val open = chosen
                        if (open != null && !searching) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                BackButton({ chosen = null })
                                Spacer(Modifier.width(12.dp))
                                AreaTitle(open)
                            }
                            content(open)
                        } else {
                            header()
                            if (searching) results() else areas()
                        }
                    }
                }
            }
        }
    }
    }
}

/** The width from which the areas and their content stand side by side. */
private val TWO_PANES = 700.dp

/** The area that was open last, forgotten when the settings are left with their back button. */
private val lastArea = mutableStateOf<SettingsArea?>(null)

/** The areas of the settings, in the order of the list. */
private enum class SettingsArea(val title: Int, val summary: Int) {
    ACCOUNTS(R.string.settings_area_accounts, R.string.settings_area_accounts),
    PLAYBACK(R.string.cat_playback, R.string.settings_sum_playback),
    LOOK(R.string.settings_area_look, R.string.settings_sum_look),
    STORAGE(R.string.cat_storage, R.string.settings_sum_storage),
    DATA(R.string.settings_area_data, R.string.settings_sum_data),
    HELP(R.string.settings_area_help, R.string.settings_sum_help),
}

@Composable
private fun AreaTitle(area: SettingsArea) {
    Text(stringResource(area.title), style = MaterialTheme.typography.titleLarge)
}

@Composable
private fun AreaRow(area: SettingsArea, summary: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(area.title), style = MaterialTheme.typography.titleMedium)
            Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** What is typed in the search field of the settings, blank when nothing is searched. */
private val LocalSettingsQuery = androidx.compose.runtime.compositionLocalOf { "" }

/** The look of the player: the layout, the progress display, the small buttons and some switches. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlayerLookBlock() {
    val settings = koinInject<de.entenmusic.playback.PlayerStyleSettings>()
    val look by settings.style.collectAsStateWithLifecycle()

    Text(stringResource(R.string.player_look_layout), style = MaterialTheme.typography.titleSmall)
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PlayerLayout.entries.forEach { layout ->
            val chosen = look.layout == layout
            Column(
                modifier = Modifier
                    .width(112.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(
                        if (chosen) 2.dp else 1.dp,
                        if (chosen) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
                        RoundedCornerShape(12.dp),
                    )
                    .clickable { settings.update { it.copy(layout = layout) } }
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LayoutSketch(layout)
                Text(stringResource(layoutName(layout)), style = MaterialTheme.typography.labelLarge)
            }
        }
    }

    Text(stringResource(R.string.player_look_progress), style = MaterialTheme.typography.titleSmall)
    ProgressStyle.entries.forEach { style ->
        val chosen = look.progress == style
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .border(
                    if (chosen) 2.dp else 1.dp,
                    if (chosen) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
                    RoundedCornerShape(12.dp),
                )
                .clickable { settings.update { it.copy(progress = style) } }
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text(stringResource(progressName(style)), style = MaterialTheme.typography.labelLarge)
            // A live sample at 40 %, it only shows the look and can't be moved
            de.entenmusic.playback.PlayerProgress(style, 40f, 100f, "sample", true, {}, {})
        }
    }

    Text(stringResource(R.string.player_look_controls), style = MaterialTheme.typography.titleSmall)
    Text(stringResource(R.string.player_look_controls_note), style = MaterialTheme.typography.bodySmall)
    // The shown buttons, in the order of the player; the arrows move one place, the cross takes it away
    look.controls.forEach { control ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(control.icon(), null, Modifier.size(22.dp))
            Text(stringResource(control.label()), modifier = Modifier.weight(1f).padding(start = 8.dp))
            TextButton(onClick = { settings.update { it.moved(control, -1) } }) { Text("▲") }
            TextButton(onClick = { settings.update { it.moved(control, 1) } }) { Text("▼") }
            TextButton(onClick = { settings.update { it.copy(controls = it.controls - control) } }) { Text("✕") }
        }
    }
    val hidden = PlayerControl.entries.filter { it !in look.controls }
    if (hidden.isNotEmpty()) {
        Text(stringResource(R.string.player_look_available), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            hidden.forEach { control ->
                FilterChip(
                    selected = false,
                    onClick = { settings.update { it.copy(controls = it.controls + control) } },
                    leadingIcon = { Icon(control.icon(), null, Modifier.size(18.dp)) },
                    label = { Text(stringResource(control.label())) },
                )
            }
        }
    }

    SwitchRow(R.string.player_look_skip, look.skipButtons) { on -> settings.update { it.copy(skipButtons = on) } }
    SwitchRow(R.string.player_look_next, look.upNext) { on -> settings.update { it.copy(upNext = on) } }
    val audioSettings = koinInject<de.entenmusic.audio.AudioSettings>()
    val audio by audioSettings.state.collectAsStateWithLifecycle()
    SwitchRow(R.string.sound_endless, audio.endlessMix) { on -> audioSettings.setEndlessMix(on) }
    SwitchRow(R.string.sound_loudness, audio.loudnessLeveling) { on -> audioSettings.setLoudnessLeveling(on) }
    SwitchRow(R.string.player_look_blur, look.blurredBackground) { on -> settings.update { it.copy(blurredBackground = on) } }
    OutlinedButton(onClick = { settings.update { PlayerStyle() } }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.player_look_reset))
    }
}

/** Per gesture on the cover: a switch and what it does. */
@Composable
private fun GestureSettingsBlock() {
    val settings = koinInject<de.entenmusic.playback.GestureSettings>()
    val config by settings.config.collectAsStateWithLifecycle()
    Text(
        stringResource(R.string.gesture_help),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    de.entenmusic.playback.PlayerGesture.entries.forEach { gesture ->
        var choosing by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
        val on = config.isEnabled(gesture)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Switch(checked = on, onCheckedChange = { checked -> settings.update { it.enable(gesture, checked) } })
            Text(stringResource(gesture.label), modifier = Modifier.weight(1f))
            androidx.compose.foundation.layout.Box {
                OutlinedButton(onClick = { choosing = true }, enabled = on) {
                    Text(stringResource(config.assigned(gesture).label))
                }
                androidx.compose.material3.DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
                    de.entenmusic.playback.GestureAction.entries.forEach { action ->
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(stringResource(action.label)) },
                            onClick = {
                                choosing = false
                                settings.update { it.assign(gesture, action) }
                            },
                        )
                    }
                }
            }
        }
    }
    OutlinedButton(onClick = { settings.reset() }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.gesture_reset))
    }
}

@Composable
private fun SwitchRow(label: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Switch(checked = checked, onCheckedChange = onChange)
        Text(stringResource(label))
    }
}

/** A tiny drawing of how [layout] is built: where the cover and the buttons are. */
@Composable
private fun LayoutSketch(layout: PlayerLayout) {
    val ink = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
    val accent = MaterialTheme.colorScheme.secondary
    Canvas(modifier = Modifier.size(width = 64.dp, height = 84.dp)) {
        val w = size.width
        val h = size.height
        fun bar(top: Float, width: Float, left: Float = (w - width) / 2) =
            drawRoundRect(ink, Offset(left, top), Size(width, 4.dp.toPx()), CornerRadius(2.dp.toPx()))
        when (layout) {
            PlayerLayout.CLASSIC -> {
                drawRoundRect(ink, Offset(w * 0.12f, 0f), Size(w * 0.76f, w * 0.76f), CornerRadius(8.dp.toPx()))
                bar(w * 0.82f, w * 0.6f)
                drawCircle(accent, 7.dp.toPx(), Offset(w / 2, h * 0.92f))
            }
            PlayerLayout.VINYL -> {
                drawCircle(ink, w * 0.38f, Offset(w / 2, w * 0.4f))
                drawCircle(Color.Black.copy(alpha = 0.5f), w * 0.07f, Offset(w / 2, w * 0.4f))
                bar(w * 0.86f, w * 0.6f)
                drawCircle(accent, 8.dp.toPx(), Offset(w / 2, h * 0.94f))
            }
            PlayerLayout.POSTER -> {
                drawRect(ink, Offset(0f, 0f), Size(w, w))
                bar(w * 1.06f, w * 0.5f, 0f)
                drawRoundRect(accent, Offset(0f, h * 0.84f), Size(w * 0.3f, h * 0.16f), CornerRadius(5.dp.toPx()))
            }
            PlayerLayout.COMPACT -> {
                drawRoundRect(ink, Offset(0f, 0f), Size(w * 0.38f, w * 0.38f), CornerRadius(4.dp.toPx()))
                bar(2.dp.toPx(), w * 0.52f, w * 0.46f)
                bar(14.dp.toPx(), w * 0.36f, w * 0.46f)
                bar(h * 0.55f, w * 0.9f)
                drawRoundRect(accent, Offset(w * 0.18f, h * 0.78f), Size(w * 0.64f, h * 0.16f), CornerRadius(10.dp.toPx()))
            }
        }
    }
}

private fun layoutName(layout: PlayerLayout) = when (layout) {
    PlayerLayout.CLASSIC -> R.string.player_layout_classic
    PlayerLayout.VINYL -> R.string.player_layout_vinyl
    PlayerLayout.POSTER -> R.string.player_layout_poster
    PlayerLayout.COMPACT -> R.string.player_layout_compact
}

private fun progressName(style: ProgressStyle) = when (style) {
    ProgressStyle.LINE -> R.string.player_progress_line
    ProgressStyle.BARS -> R.string.player_progress_bars
    ProgressStyle.WAVE -> R.string.player_progress_wave
    ProgressStyle.SEGMENTS -> R.string.player_progress_segments
}

private enum class ChipKind { GOOD, MISSING, NONE }

private class Chip(val label: Int, val kind: ChipKind)

/** A submenu of the other areas that opens and closes with a tap on its title, closed at first. */
@Composable
private fun Group(title: Int, icon: ImageVector, content: @Composable () -> Unit) {
    val query = LocalSettingsQuery.current.trim()
    // A search shows the topics whose name has the words, opened
    if (query.isNotEmpty() && !stringResource(title).contains(query, ignoreCase = true)) return
    var openState by rememberSaveable(title) { mutableStateOf(false) }
    val open = openState || query.isNotEmpty()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { openState = !open }
                .padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.secondary)
            Spacer(Modifier.width(12.dp))
            Text(stringResource(title), modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(if (open) "▲" else "▼", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (open) {
            content()
            Spacer(Modifier.size(4.dp))
        }
    }
}

/**
 * One card: the title, at the right a chip with the state, below it what is inside. A tap runs
 * [onClick] or, without one, opens and closes [content].
 */
@Composable
private fun ServiceCard(
    title: Int,
    subtitle: String? = null,
    chip: Chip? = null,
    onClick: (() -> Unit)? = null,
    content: (@Composable () -> Unit)? = null,
) {
    val query = LocalSettingsQuery.current.trim()
    // A search shows the cards whose name has the words, opened
    if (query.isNotEmpty() && !stringResource(title).contains(query, ignoreCase = true)) return
    var openState by rememberSaveable(title) { mutableStateOf(false) }
    val open = content != null && (openState || query.isNotEmpty())
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { if (onClick != null) onClick() else openState = !open }
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(title), modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (chip != null) StatusChip(chip)
            }
            if (subtitle != null) Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (open) Column(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) { content?.invoke() }
    }
}

@Composable
private fun StatusChip(chip: Chip) {
    // The colours of the design: green is ready, amber needs something, grey is unused
    val (back, front) = when (chip.kind) {
        ChipKind.GOOD -> Color(0xFF17402A) to Color(0xFF86E0AE)
        ChipKind.MISSING -> Color(0xFF49330F) to Color(0xFFFFCB6B)
        ChipKind.NONE -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f) to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(
        stringResource(chip.label),
        modifier = Modifier.clip(RoundedCornerShape(50)).background(back).padding(horizontal = 12.dp, vertical = 4.dp),
        style = MaterialTheme.typography.labelMedium,
        color = front,
    )
}

/** What the AI Ente is set by: how close its recommendations stay, and the online model. */
@Composable
private fun EnteSettingsBlock(onOpenCloudAi: () -> Unit, viewModel: EnteViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Text(stringResource(R.string.ente_level_title), style = MaterialTheme.typography.bodyMedium)
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SimilarityLevel.entries.forEach { level ->
            FilterChip(
                selected = level == state.level,
                onClick = { viewModel.setLevel(level) },
                label = { Text(stringResource(levelLabelRes(level))) },
            )
        }
    }
    Entry(R.string.cloudai_title, PlayerIcons.Similar, onOpenCloudAi)
}

private fun levelLabelRes(level: SimilarityLevel): Int = when (level) {
    SimilarityLevel.VERY_SIMILAR -> R.string.ente_level_very_similar
    SimilarityLevel.SAME_ARTIST -> R.string.ente_level_same_artist
    SimilarityLevel.BALANCED -> R.string.ente_level_balanced
    SimilarityLevel.DISCOVER -> R.string.ente_level_discover
}

/** Genres and moods of the user's own for the home screen, e.g. "Rap". */
@Composable
private fun CustomGenresBlock() {
    val store = koinInject<CustomGenres>()
    val genres by store.genres.collectAsStateWithLifecycle()
    var name by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var result by remember { mutableStateOf<AddGenreResult?>(null) }
    var checking by remember { mutableStateOf(false) }
    val check = koinInject<GenreCheck>()
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.genres_custom_help), style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(
            value = name,
            onValueChange = { name = it; result = null },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(stringResource(R.string.genres_custom_name)) },
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(stringResource(R.string.genres_custom_query)) },
        )
        Button(enabled = name.isNotBlank() && !checking, onClick = {
            val problem = store.validate(name)
            if (problem != null) {
                result = problem
            } else scope.launch {
                // YouTube Music has to know the genre before it is taken
                checking = true
                result = when (check.check(name.trim())) {
                    GenreVerdict.EXISTS -> store.add(name, query).also {
                        if (it == AddGenreResult.ADDED) {
                            name = ""
                            query = ""
                        }
                    }
                    GenreVerdict.UNKNOWN -> AddGenreResult.NOT_FOUND
                    GenreVerdict.UNREACHABLE -> AddGenreResult.UNREACHABLE
                }
                checking = false
            }
        }) { Text(stringResource(if (checking) R.string.genres_custom_checking else R.string.genres_custom_add)) }
        result?.let {
            Text(
                stringResource(
                    when (it) {
                        AddGenreResult.ADDED -> R.string.genres_custom_added
                        AddGenreResult.EMPTY -> R.string.genres_custom_empty
                        AddGenreResult.TOO_LONG -> R.string.genres_custom_too_long
                        AddGenreResult.EXISTS -> R.string.genres_custom_exists
                        AddGenreResult.NOT_FOUND -> R.string.genres_custom_not_found
                        AddGenreResult.UNREACHABLE -> R.string.genres_custom_unreachable
                    }
                ),
                style = MaterialTheme.typography.bodySmall,
                color = if (it == AddGenreResult.ADDED) MaterialTheme.colorScheme.secondary
                else MaterialTheme.colorScheme.error,
            )
        }
        genres.forEach { genre ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(genre.label, modifier = Modifier.weight(1f))
                IconButton(onClick = { store.remove(genre) }) {
                    Icon(PlayerIcons.Delete, stringResource(R.string.genres_custom_remove, genre.label))
                }
            }
        }
    }
}

@Composable
private fun Entry(label: Int, icon: ImageVector, onClick: () -> Unit, status: String? = null) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Icon(icon, null, Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(stringResource(label), modifier = Modifier.weight(1f))
        if (status != null) Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Saves every song of the library, with the user's rating, as a CSV file where the user picks it. */
@Composable
private fun LibraryExportButton() {
    val songs = koinInject<me.knighthat.kreate3.database.repository.UserSongRepository>()
    val context = LocalContext.current
    val done = stringResource(R.string.library_export_done)
    val failed = stringResource(R.string.library_export_failed)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val saver = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri != null) scope.launch {
            val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                try {
                    val text = de.entenmusic.library.libraryCsv(songs.list(withDisliked = true))
                    // A byte order mark so Excel reads the umlauts as UTF-8
                    context.contentResolver.openOutputStream(uri, "wt")
                        ?.use { it.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + text.toByteArray()) } != null
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    false
                }
            }
            android.widget.Toast.makeText(context, if (ok) done else failed, android.widget.Toast.LENGTH_LONG).show()
        }
    }
    OutlinedButton(onClick = { saver.launch("EntenMusic-Bibliothek.csv") }, modifier = Modifier.fillMaxWidth()) {
        Icon(PlayerIcons.Download, null, Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(stringResource(R.string.library_export), modifier = Modifier.weight(1f))
    }
}

/** Switch and last result for sending the songs heard to ListenBrainz; the token is under accounts and keys. */
@Composable
private fun ScrobbleSettingsBlock() {
    val scrobbler = koinInject<de.entenmusic.scrobble.ListenBrainzScrobbler>()
    val on by me.knighthat.kreate3.preferences.Preferences.SCROBBLE_LISTENBRAINZ.state.collectAsStateWithLifecycle()
    val stored by me.knighthat.kreate3.preferences.Secrets.LISTENBRAINZ_TOKEN.state.collectAsStateWithLifecycle()

    SwitchRow(R.string.scrobble_enable, on) {
        me.knighthat.kreate3.preferences.Preferences.SCROBBLE_LISTENBRAINZ.update(it)
    }
    if (stored.isEmpty()) Text(
        stringResource(R.string.keys_missing_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
    )
    Text(
        stringResource(R.string.scrobble_last, scrobbler.lastResult().ifBlank { "-" }),
        style = MaterialTheme.typography.bodySmall,
    )
    Text(
        stringResource(R.string.scrobble_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** The token of ListenBrainz with a check, under accounts and keys. */
@Composable
private fun ListenBrainzKeyBlock() {
    val scrobbler = koinInject<de.entenmusic.scrobble.ListenBrainzScrobbler>()
    val stored by me.knighthat.kreate3.preferences.Secrets.LISTENBRAINZ_TOKEN.state.collectAsStateWithLifecycle()
    var token by remember { mutableStateOf(stored) }
    // The saved token arrives when the profile's file is read, after the first frame
    androidx.compose.runtime.LaunchedEffect(stored) { if (token.isEmpty()) token = stored }
    var result by remember { mutableStateOf<String?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    androidx.compose.material3.OutlinedTextField(
        value = token,
        onValueChange = {
            token = it
            me.knighthat.kreate3.preferences.Secrets.LISTENBRAINZ_TOKEN.update(it.trim())
            result = null
        },
        label = { Text(stringResource(R.string.scrobble_token)) },
        singleLine = true,
        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
    )
    OutlinedButton(enabled = token.isNotBlank(), onClick = { scope.launch { result = scrobbler.check() } }) {
        Text(stringResource(R.string.scrobble_check))
    }
    result?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
}

/** Switch, warning and status for the Discord status; the token is under accounts and keys. */
@Composable
private fun DiscordSettingsBlock() {
    val preference = me.knighthat.kreate3.preferences.Preferences.DISCORD_PRESENCE
    val discordStatus by de.entenmusic.discord.DiscordPresence.status.collectAsStateWithLifecycle()
    val on by preference.state.collectAsStateWithLifecycle()
    val stored by me.knighthat.kreate3.preferences.Secrets.DISCORD_TOKEN.state.collectAsStateWithLifecycle()

    Text(
        stringResource(R.string.discord_warning),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.error,
    )
    var confirm by remember { mutableStateOf(false) }
    SwitchRow(R.string.discord_enable, on) {
        if (it) {
            // Switching it on needs a confirmation of the risk
            confirm = true
        } else {
            preference.update(false)
            de.entenmusic.discord.DiscordPresence.stop()
        }
    }
    if (confirm) androidx.compose.material3.AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.discord_risk_title)) },
        text = { Text(stringResource(R.string.discord_risk_text)) },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = {
                confirm = false
                preference.update(true)
            }) { Text(stringResource(R.string.discord_risk_accept)) }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.discord_risk_cancel)) }
        },
    )
    if (stored.isEmpty()) Text(
        stringResource(R.string.keys_missing_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
    )
    Text(
        stringResource(R.string.discord_status, discordStatus.ifBlank { "Noch nichts gespielt oder aus" }),
        style = MaterialTheme.typography.bodySmall,
    )
}

/** The token of the Discord account with save and test, under accounts and keys. */
@Composable
private fun DiscordKeyBlock() {
    val stored by me.knighthat.kreate3.preferences.Secrets.DISCORD_TOKEN.state.collectAsStateWithLifecycle()
    var token by remember { mutableStateOf(stored) }
    var saved by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(stored) { if (token.isEmpty()) token = stored }

    androidx.compose.material3.OutlinedTextField(
        value = token,
        onValueChange = { token = it },
        label = { Text(stringResource(R.string.discord_token)) },
        singleLine = true,
        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
    )
    androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        androidx.compose.material3.Button(onClick = {
            me.knighthat.kreate3.preferences.Secrets.DISCORD_TOKEN.update(token.trim().trim('"'))
            saved = true
        }) { Text(stringResource(R.string.discord_save)) }
        androidx.compose.material3.OutlinedButton(onClick = {
            me.knighthat.kreate3.preferences.Secrets.DISCORD_TOKEN.update(token.trim().trim('"'))
            saved = true
            de.entenmusic.discord.DiscordPresence.test()
        }) { Text(stringResource(R.string.discord_test)) }
    }
    if (saved) Text(stringResource(R.string.discord_saved), style = MaterialTheme.typography.bodySmall)
    val discordStatus by de.entenmusic.discord.DiscordPresence.status.collectAsStateWithLifecycle()
    Text(
        stringResource(R.string.discord_status, discordStatus.ifBlank { "Noch nichts gespielt oder aus" }),
        style = MaterialTheme.typography.bodySmall,
    )
}

/** Region of the catalog, the pace of many searches in a row and what of the YouTube library is synced. */
@Composable
private fun YouTubeSettingsBlock() {
    val prefs = me.knighthat.kreate3.preferences.Preferences
    var region by remember { mutableStateOf(prefs.YOUTUBE_REGION.value) }
    var perSecond by remember { mutableStateOf(prefs.YOUTUBE_SEARCHES_PER_SECOND.value) }
    var songs by remember { mutableStateOf(prefs.YOUTUBE_SYNC_SONGS.value) }
    var albums by remember { mutableStateOf(prefs.YOUTUBE_SYNC_ALBUMS.value) }
    var artists by remember { mutableStateOf(prefs.YOUTUBE_SYNC_ARTISTS.value) }
    var playlists by remember { mutableStateOf(prefs.YOUTUBE_SYNC_PLAYLISTS.value) }
    var menu by remember { mutableStateOf(false) }
    val deviceCountry = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].country.ifEmpty { "US" }
    fun name(code: String) = java.util.Locale.Builder().setRegion(code).build().getDisplayCountry(java.util.Locale.GERMAN).ifEmpty { code }

    Text(stringResource(R.string.yt_region), style = MaterialTheme.typography.titleSmall)
    Box {
        OutlinedButton(onClick = { menu = true }) {
            Text(if (region.isEmpty()) stringResource(R.string.yt_region_device, name(deviceCountry)) else "${name(region)} ($region)")
        }
        androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            androidx.compose.material3.DropdownMenuItem(
                text = { Text(stringResource(R.string.yt_region_device, name(deviceCountry))) },
                onClick = { region = ""; prefs.YOUTUBE_REGION.update(""); menu = false },
            )
            me.knighthat.kreate3.provider.youtube.YOUTUBE_REGIONS.sortedBy { name(it) }.forEach { code ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("${name(code)} ($code)") },
                    onClick = { region = code; prefs.YOUTUBE_REGION.update(code); menu = false },
                )
            }
        }
    }
    Text(
        stringResource(R.string.yt_region_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Text(stringResource(R.string.yt_searches), style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(1, 2, 4, 8).forEach { choice ->
            FilterChip(
                selected = perSecond == choice,
                onClick = { perSecond = choice; prefs.YOUTUBE_SEARCHES_PER_SECOND.update(choice) },
                label = { Text(choice.toString()) },
            )
        }
    }
    Text(
        stringResource(R.string.yt_searches_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Text(stringResource(R.string.yt_sync_title), style = MaterialTheme.typography.titleSmall)
    SwitchRow(R.string.yt_sync_songs, songs) { songs = it; prefs.YOUTUBE_SYNC_SONGS.update(it) }
    SwitchRow(R.string.yt_sync_albums, albums) { albums = it; prefs.YOUTUBE_SYNC_ALBUMS.update(it) }
    SwitchRow(R.string.yt_sync_artists, artists) { artists = it; prefs.YOUTUBE_SYNC_ARTISTS.update(it) }
    SwitchRow(R.string.yt_sync_playlists, playlists) { playlists = it; prefs.YOUTUBE_SYNC_PLAYLISTS.update(it) }
}

/** What the downloads, the songs heard and the pictures take, how much the last two may take, and emptying them. */
@Composable
private fun CacheSettingsBlock() {
    val settings = koinInject<de.entenmusic.playback.CacheSettings>()
    val songCache = koinInject<de.entenmusic.playback.SongCache>()
    val downloads = koinInject<SongDownloads>()
    val downloadState by downloads.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var songBytes by remember { mutableStateOf(settings.songBytes) }
    var imageBytes by remember { mutableStateOf(settings.imageBytes) }
    // Counts up after emptying a cache, so the sizes are read again
    var version by remember { mutableStateOf(0) }
    val songUsed = remember(version) { songCache.usedBytes }
    val imageUsed = remember(version) { coil3.SingletonImageLoader.get(context).diskCache?.size ?: 0L }
    fun size(bytes: Long): String = Formatter.formatShortFileSize(context, bytes)

    Text(
        stringResource(R.string.cache_total, size(downloadState.usedBytes + songUsed + imageUsed)),
        style = MaterialTheme.typography.bodyMedium,
    )
    Text(stringResource(R.string.cache_songs_title), style = MaterialTheme.typography.titleSmall)
    Text(
        stringResource(R.string.cache_songs_used, size(songUsed)),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        de.entenmusic.playback.CacheSettings.SONG_CHOICES.forEach { choice ->
            FilterChip(
                selected = songBytes == choice,
                onClick = {
                    songBytes = choice
                    settings.songBytes = choice
                },
                label = { Text(if (choice == 0L) stringResource(R.string.cache_off) else size(choice)) },
            )
        }
    }
    OutlinedButton(
        enabled = songUsed > 0,
        onClick = {
            songCache.clear()
            version++
        },
        modifier = Modifier.fillMaxWidth(),
    ) { Text(stringResource(R.string.cache_songs_clear)) }
    Text(stringResource(R.string.cache_images_title), style = MaterialTheme.typography.titleSmall)
    Text(
        stringResource(R.string.cache_images_used, size(imageUsed)),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        de.entenmusic.playback.CacheSettings.IMAGE_CHOICES.forEach { choice ->
            FilterChip(
                selected = imageBytes == choice,
                onClick = {
                    imageBytes = choice
                    settings.imageBytes = choice
                },
                label = { Text(size(choice)) },
            )
        }
    }
    OutlinedButton(
        enabled = imageUsed > 0,
        onClick = {
            coil3.SingletonImageLoader.get(context).let {
                it.diskCache?.clear()
                it.memoryCache?.clear()
            }
            version++
        },
        modifier = Modifier.fillMaxWidth(),
    ) { Text(stringResource(R.string.cache_images_clear)) }
    Text(
        stringResource(R.string.cache_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Whether to download on mobile data, what the downloads take and deleting them. */
@Composable
private fun DownloadSettingsBlock() {
    val settings = koinInject<DownloadSettings>()
    val downloads = koinInject<SongDownloads>()
    val state by downloads.state.collectAsStateWithLifecycle()
    var wifiOnly by remember { mutableStateOf(settings.wifiOnly) }
    var maxBytes by remember { mutableStateOf(settings.maxBytes) }

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Switch(checked = wifiOnly, onCheckedChange = {
            wifiOnly = it
            settings.wifiOnly = it
        })
        Text(stringResource(R.string.download_settings_wifi))
    }
    Text(
        stringResource(
            R.string.download_settings_used,
            Formatter.formatShortFileSize(LocalContext.current, state.usedBytes),
        ),
        style = MaterialTheme.typography.bodyMedium,
    )
    Text(stringResource(R.string.download_settings_limit), style = MaterialTheme.typography.bodyMedium)
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DownloadLimit.CHOICES.forEach { choice ->
            val gigabytes = DownloadLimit.gigabytes(choice)
            FilterChip(
                selected = maxBytes == choice,
                onClick = {
                    maxBytes = choice
                    settings.maxBytes = choice
                },
                label = {
                    Text(
                        if (gigabytes == null) stringResource(R.string.download_settings_limit_none)
                        else stringResource(R.string.download_settings_limit_gb, gigabytes.toInt()),
                    )
                },
            )
        }
    }
    OutlinedButton(
        enabled = state.usedBytes > 0 || state.busy,
        onClick = downloads::removeAll,
        modifier = Modifier.fillMaxWidth(),
    ) { Text(stringResource(R.string.download_settings_clear)) }
    Text(
        stringResource(R.string.download_settings_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** The switch that keeps the queue for the next start of the app, see `QueuePersistence`. */
@Composable
private fun KeepQueueRow() {
    val settings = org.koin.compose.koinInject<de.entenmusic.playback.PlayerSettings>()
    var keep by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(settings.keepQueue) }
    SwitchRow(R.string.queue_keep, keep) { on ->
        keep = on
        settings.keepQueue = on
    }
}

/**
 * Some phones stop music a short time after the screen goes off to save power. An app that is
 * allowed to ignore the battery saving keeps playing. The system asks the person to allow it; it
 * can only be taken back in the system's own list, so switching off opens that list.
 */
// Asking directly is meant: playback in the background needs it and the app is not in the Play Store
@android.annotation.SuppressLint("BatteryLife")
@Composable
private fun BatteryRow() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val power = remember { context.getSystemService(android.os.PowerManager::class.java) }
    var allowed by remember { mutableStateOf(power?.isIgnoringBatteryOptimizations(context.packageName) == true) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        allowed = power?.isIgnoringBatteryOptimizations(context.packageName) == true
        onPauseOrDispose {}
    }
    SwitchRow(R.string.battery_enable, allowed) { wanted ->
        val intent = if (wanted) {
            android.content.Intent(
                android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                "package:${context.packageName}".toUri(),
            )
        } else {
            android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            // The phone has no such window: the list of all apps is the way left
            runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        }
    }
    Text(
        stringResource(if (allowed) R.string.battery_allowed else R.string.battery_limited),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (android.os.Build.MANUFACTURER.lowercase() in XIAOMI_MAKERS) {
        Text(
            stringResource(R.string.battery_xiaomi_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { openXiaomi(context, autostart = true) }) { Text(stringResource(R.string.battery_xiaomi_autostart)) }
            OutlinedButton(onClick = { openXiaomi(context, autostart = false) }) { Text(stringResource(R.string.battery_xiaomi_power)) }
        }
    }
}

private val XIAOMI_MAKERS = setOf("xiaomi", "redmi", "poco")

/**
 * Opens the pages of Xiaomi's security app (MIUI and HyperOS) for autostart or the battery mode of
 * this app. Those pages are not part of Android and may be called otherwise on a version; then the
 * settings page of the app opens.
 */
private fun openXiaomi(context: android.content.Context, autostart: Boolean) {
    val intent = android.content.Intent().apply {
        if (autostart) {
            setClassName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")
        } else {
            setClassName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity")
            putExtra("package_name", context.packageName)
            putExtra("package_label", context.getString(R.string.app_name))
        }
        addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
        runCatching {
            context.startActivity(
                android.content.Intent(
                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    "package:${context.packageName}".toUri(),
                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}

/** The switch for the small window when the app is left while the player plays. */
@Composable
private fun PictureInPictureRow() {
    val settings = org.koin.compose.koinInject<de.entenmusic.playback.PlayerSettings>()
    var on by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(settings.pictureInPicture) }
    SwitchRow(R.string.pip_enable, on) { value ->
        on = value
        settings.pictureInPicture = value
    }
}

/** Size of the lyrics, which sources are asked and in which order, and how lyrics are kept. */
@Composable
private fun LyricsSettingsBlock() {
    val settings = org.koin.compose.koinInject<de.entenmusic.lyrics.LyricsSettings>()
    var size by remember { mutableStateOf(settings.sizeSp) }
    var live by remember { mutableStateOf(settings.alwaysLive) }
    var save by remember { mutableStateOf(settings.saveWithDownload) }
    var sources by remember { mutableStateOf(settings.sources) }
    var font by remember { mutableStateOf(settings.font) }
    val all = de.entenmusic.lyrics.LyricsSettings.CHOOSABLE
    // The chosen ones in their order, then the ones left out
    val rows = sources + all.filter { it !in sources }

    Text(stringResource(R.string.lyrics_settings_size, size), style = MaterialTheme.typography.bodyMedium)
    androidx.compose.material3.Slider(
        value = size.toFloat(),
        onValueChange = { size = it.toInt() },
        onValueChangeFinished = { settings.sizeSp = size },
        valueRange = de.entenmusic.lyrics.LyricsSettings.MIN_SIZE.toFloat()..de.entenmusic.lyrics.LyricsSettings.MAX_SIZE.toFloat(),
    )
    Text(stringResource(R.string.lyrics_settings_sources), style = MaterialTheme.typography.bodyMedium)
    rows.forEach { provider ->
        val on = provider in sources
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Switch(checked = on, onCheckedChange = { enable ->
                sources = if (enable) sources + provider else sources - provider
                settings.sources = sources
            })
            Text(
                when (provider) {
                    me.knighthat.kreate3.model.LyricsProvider.BETTER_LYRICS -> "Better Lyrics"
                    me.knighthat.kreate3.model.LyricsProvider.LYRICS_PLUS -> "LyricsPlus"
                    else -> "LRCLIB"
                },
                modifier = Modifier.weight(1f),
            )
            if (on) {
                val at = sources.indexOf(provider)
                androidx.compose.material3.TextButton(
                    enabled = at > 0,
                    onClick = {
                        sources = sources.toMutableList().also { it.add(at - 1, it.removeAt(at)) }
                        settings.sources = sources
                    },
                ) { Text("▲") }
                androidx.compose.material3.TextButton(
                    enabled = at < sources.lastIndex,
                    onClick = {
                        sources = sources.toMutableList().also { it.add(at + 1, it.removeAt(at)) }
                        settings.sources = sources
                    },
                ) { Text("▼") }
            }
        }
    }
    Text(stringResource(R.string.lyrics_settings_font), style = MaterialTheme.typography.bodyMedium)
    FontChoices(selected = font, includeApp = true) { chosen ->
        font = chosen
        settings.font = chosen
    }
    SwitchRow(R.string.lyrics_settings_live, live) { on ->
        live = on
        settings.alwaysLive = on
    }
    SwitchRow(R.string.lyrics_settings_save, save) { on ->
        save = on
        settings.saveWithDownload = on
    }
    Text(stringResource(R.string.lyrics_settings_hint), style = MaterialTheme.typography.bodySmall)
}

/** The typeface, the contrast and whether the section buttons show names, each with a preview. */
@Composable
private fun AppearanceBlock() {
    val settings = org.koin.compose.koinInject<de.entenmusic.ui.AppearanceSettings>()
    val font by settings.font.collectAsState()
    val contrast by settings.contrast.collectAsState()
    val iconOnly by settings.iconOnly.collectAsState()

    Text(stringResource(R.string.theme_title), style = MaterialTheme.typography.bodyMedium)
    de.entenmusic.ui.ThemePicker()
    var classic by remember { mutableStateOf(me.knighthat.kreate3.preferences.Preferences.NAV_CLASSIC.value) }
    SwitchRow(R.string.nav_classic, classic) {
        classic = it
        me.knighthat.kreate3.preferences.Preferences.NAV_CLASSIC.update(it)
    }
    Text(stringResource(R.string.appearance_font), style = MaterialTheme.typography.bodyMedium)
    FontChoices(selected = font.name, includeApp = false) { settings.setFont(de.entenmusic.ui.AppFont.fromName(it)) }
    Text(stringResource(R.string.appearance_font_note), style = MaterialTheme.typography.bodySmall)

    Text(stringResource(R.string.appearance_contrast), style = MaterialTheme.typography.bodyMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        de.entenmusic.ui.ContrastLevel.entries.forEach { level ->
            androidx.compose.material3.FilterChip(
                selected = contrast == level,
                onClick = { settings.setContrast(level) },
                label = {
                    Text(
                        stringResource(
                            when (level) {
                                de.entenmusic.ui.ContrastLevel.STANDARD -> R.string.appearance_contrast_standard
                                de.entenmusic.ui.ContrastLevel.MEDIUM -> R.string.appearance_contrast_medium
                                de.entenmusic.ui.ContrastLevel.HIGH -> R.string.appearance_contrast_high
                            },
                        ),
                    )
                },
            )
        }
    }
    SwitchRow(R.string.appearance_icon_only, iconOnly) { settings.setIconOnly(it) }
}

/**
 * The typefaces to pick from, each written in its own face so the choice can be seen. With
 * [includeApp] there is one more, "like the app", which is [selected] `null`.
 */
@Composable
private fun FontChoices(selected: String?, includeApp: Boolean, onChoose: (String?) -> Unit) {
    val names = mapOf(
        de.entenmusic.ui.AppFont.SYSTEM to R.string.font_system,
        de.entenmusic.ui.AppFont.INTER to R.string.font_inter,
        de.entenmusic.ui.AppFont.SPACE_GROTESK to R.string.font_space_grotesk,
        de.entenmusic.ui.AppFont.POPPINS to R.string.font_poppins,
        de.entenmusic.ui.AppFont.NUNITO to R.string.font_nunito,
        de.entenmusic.ui.AppFont.JETBRAINS_MONO to R.string.font_jetbrains_mono,
        de.entenmusic.ui.AppFont.CAVEAT to R.string.font_caveat,
    )
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (includeApp) {
            FontRow(stringResource(R.string.font_like_app), null, selected == null) { onChoose(null) }
        }
        names.forEach { (font, name) ->
            FontRow(stringResource(name), font.family, selected == font.name) { onChoose(font.name) }
        }
    }
}

@Composable
private fun FontRow(name: String, family: androidx.compose.ui.text.font.FontFamily?, chosen: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        androidx.compose.material3.RadioButton(selected = chosen, onClick = onClick)
        Column {
            Text(name, style = MaterialTheme.typography.labelMedium)
            Text(
                stringResource(R.string.font_sample),
                fontFamily = family,
                style = MaterialTheme.typography.titleMedium,
                color = if (chosen) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/** The fade between songs, set here as well as in the sound dialog of the small player. */
@Composable
private fun FadeRow() {
    val settings = koinInject<de.entenmusic.audio.AudioSettings>()
    val state by settings.state.collectAsStateWithLifecycle()
    Text(stringResource(R.string.sound_fade), style = MaterialTheme.typography.bodyMedium)
    androidx.compose.foundation.layout.Row {
        de.entenmusic.audio.SongFade.CHOICES.forEach { seconds ->
            androidx.compose.material3.TextButton(onClick = { settings.setFadeSeconds(seconds) }) {
                Text(
                    if (seconds == 0) stringResource(R.string.sound_fade_off) else "$seconds s",
                    color = if (seconds == state.fadeSeconds) MaterialTheme.colorScheme.secondary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** What the app is, that it builds on Kreate, and where to support the people behind Kreate. */
@Composable
private fun AboutBlock() {
    val links = androidx.compose.ui.platform.LocalUriHandler.current
    Text(stringResource(R.string.about_text), style = MaterialTheme.typography.bodyMedium)
    Text(stringResource(R.string.about_kreate), style = MaterialTheme.typography.bodyMedium)
    Text(stringResource(R.string.about_thanks), style = MaterialTheme.typography.bodyMedium)
    OutlinedButton(onClick = { links.openUri("https://github.com/knighthat/kreate") }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.about_kreate_link))
    }
    OutlinedButton(onClick = { links.openUri("https://liberapay.com/knighthat") }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.about_donate_liberapay))
    }
    OutlinedButton(onClick = { links.openUri("https://patreon.com/knighthat") }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.about_donate_patreon))
    }
}
