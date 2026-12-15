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
package de.entenmusic.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.entenmusic.R
import de.entenmusic.Screen
import de.entenmusic.playback.PlayerIcons

private class Tile(val label: Int, val icon: ImageVector, val target: Screen)

private class TileGroup(val title: Int, val tiles: List<Tile>)

/** The library as tiles under headings: everything the old button row held, grouped by what it is for. */
@Composable
internal fun LibraryHubScreen(onOpen: (Screen) -> Unit) {
    val groups = listOf(
        TileGroup(
            R.string.hub_mine,
            listOf(
                Tile(R.string.hub_songs, PlayerIcons.Queue, Screen.LIBRARY_SEARCH),
                Tile(R.string.hub_albums, PlayerIcons.Album, Screen.LIBRARY_SEARCH),
                Tile(R.string.hub_artists, PlayerIcons.Similar, Screen.LIBRARY_SEARCH),
                Tile(R.string.hub_playlists, PlayerIcons.PlaylistAdd, Screen.PLAYLISTS),
            ),
        ),
        TileGroup(
            R.string.hub_heard,
            listOf(
                Tile(R.string.history_title, PlayerIcons.History, Screen.HISTORY),
                Tile(R.string.favorites_title, PlayerIcons.Heart, Screen.FAVORITES),
                Tile(R.string.liked_title, PlayerIcons.ThumbUp, Screen.LIKED),
            ),
        ),
        TileGroup(
            R.string.hub_away,
            listOf(
                Tile(R.string.downloads_title, PlayerIcons.Download, Screen.DOWNLOADS),
                Tile(R.string.device_title, PlayerIcons.Album, Screen.DEVICE_MUSIC),
            ),
        ),
        TileGroup(R.string.hub_auto, listOf(Tile(R.string.smart_title, PlayerIcons.Similar, Screen.SMART))),
    )
    Surface(modifier = Modifier, color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(R.string.library_search_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
            groups.forEach { group ->
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(group.title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                group.tiles.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { tile ->
                            Surface(
                                onClick = { onOpen(tile.target) },
                                modifier = Modifier.weight(1f),
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(tile.icon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
                                    Text(stringResource(tile.label), style = MaterialTheme.typography.titleSmall)
                                }
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
