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

package me.knighthat.kreate3.provider.youtube

import org.junit.Assert.assertEquals
import org.junit.Test

class YouTubeCookieMergeTest {

    @Test
    fun renewedCookieReplacesTheOldOneInPlace() {
        val merged = YouTubeSession.merged("SID=a; __Secure-1PSIDTS=old; HSID=h", listOf("__Secure-1PSIDTS=new; Path=/; Secure"))
        assertEquals("SID=a; __Secure-1PSIDTS=new; HSID=h", merged)
    }

    @Test
    fun newCookieIsAddedAndExpiredOneRemoved() {
        val merged = YouTubeSession.merged("SID=a; X=1", listOf("Y=2; Path=/", "X=; Max-Age=0"))
        assertEquals("SID=a; Y=2", merged)
    }

    @Test
    fun nothingToApplyKeepsTheHeader() {
        assertEquals("SID=a; X=1", YouTubeSession.merged("SID=a; X=1", emptyList()))
    }
}
