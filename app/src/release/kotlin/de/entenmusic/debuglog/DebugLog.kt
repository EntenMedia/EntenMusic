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
package de.entenmusic.debuglog

import android.content.Context

/**
 * The release build has no debug log: the calls in the code (marked DEBUGLOG-TEMP) land here and do
 * nothing, nothing is written and no log screen exists. The real log is in the debug build's sources.
 */
@Suppress("UNUSED_PARAMETER", "unused")
object DebugLog {
    fun start(context: Context) = Unit
    fun d(tag: String, message: String) = Unit
    fun i(tag: String, message: String) = Unit
    fun w(tag: String, message: String) = Unit
    fun e(tag: String, message: String) = Unit
    fun change(key: String, value: String, tag: String = "State") = Unit
    fun text(maxBytes: Int = 120_000): String = ""
    fun clear() = Unit
}
