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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList

/** The screens there are. */
internal enum class Screen {
    HOME, ACCOUNT, SIGN_IN, PLAYLISTS, PLAYLIST, RADIO, CHARTS, IMPORT, ENTE, UPDATE, BACKUP, PROFILES, ALARM,
    PLAYER, SMARTHOME, SETTINGS, CLOUDAI, HOMEORDER, DEBUGLOG, REMOTE, FAVORITES, YTPLAYLISTS, HISTORY, SUBSONIC, QUEUE, RECOGNIZE, LIBRARY_SEARCH, SMART, DEVICE_MUSIC, DOWNLOADS, LIKED, LIBRARY_HUB, ARTISTS, ALBUMS, LB_ASSISTANT,
}

/**
 * One place in the app: the screen and what it was opened for ([id] and [title] and [image] of a
 * playlist or album, [kind] says which). Only strings and numbers, so the stack survives the
 * system stopping the app.
 */
internal data class Route(
    val screen: Screen,
    val id: String = "",
    val title: String = "",
    val image: String? = null,
    val kind: String = "",
)

/**
 * The way back: every screen is put on top of the one it was opened from and the back button takes
 * it off again, so back always leads where the user came from.
 */
internal class BackStack(initial: List<Route>) {
    val routes: SnapshotStateList<Route> = mutableStateListOf<Route>().apply { addAll(initial) }

    val top: Route get() = routes.last()

    /** Whether there is a screen below the one in front. */
    val canGoBack: Boolean get() = routes.size > 1

    fun push(route: Route) {
        // The same screen twice in a row (a double tap) is one screen
        if (routes.lastOrNull() == route) return
        routes.add(route)
    }

    fun push(screen: Screen) = push(Route(screen))

    fun pop() {
        if (routes.size > 1) routes.removeAt(routes.lastIndex)
    }

    /** Back to the screen [screen] when it is below, else just one step. */
    fun popTo(screen: Screen) {
        val at = routes.indexOfLast { it.screen == screen }
        if (at >= 0) while (routes.lastIndex > at) routes.removeAt(routes.lastIndex) else pop()
    }

    companion object {
        private const val FIELDS = 5

        fun saver() = listSaver<BackStack, String>(
            save = { stack ->
                stack.routes.flatMap { listOf(it.screen.name, it.id, it.title, it.image.orEmpty(), it.kind) }
            },
            restore = { flat ->
                val routes = flat.chunked(FIELDS).mapNotNull { f ->
                    val screen = Screen.entries.firstOrNull { it.name == f[0] } ?: return@mapNotNull null
                    Route(screen, f[1], f[2], f[3].ifEmpty { null }, f[4])
                }
                BackStack(routes.ifEmpty { listOf(Route(Screen.HOME)) })
            },
        )
    }
}

@Composable
internal fun rememberBackStack(): BackStack =
    rememberSaveable(saver = BackStack.saver()) { BackStack(listOf(Route(Screen.HOME))) }
