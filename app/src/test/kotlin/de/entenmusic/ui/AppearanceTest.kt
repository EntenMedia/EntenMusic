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

package de.entenmusic.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Test

class AppearanceTest {

    @Test
    fun `unknown names give the defaults`() {
        assertEquals(AppFont.SYSTEM, AppFont.fromName(null))
        assertEquals(AppFont.SYSTEM, AppFont.fromName("Comic"))
        assertEquals(AppFont.SYSTEM, AppFont.fromName("SERIF"))
        assertEquals(AppFont.POPPINS, AppFont.fromName("POPPINS"))
        assertEquals(AppFont.JETBRAINS_MONO, AppFont.fromName("JETBRAINS_MONO"))
        assertEquals(ContrastLevel.STANDARD, ContrastLevel.fromName("x"))
        assertEquals(ContrastLevel.HIGH, ContrastLevel.fromName("HIGH"))
    }

    @Test
    fun `standard contrast leaves the colours as they are`() {
        val colors = darkColorScheme()
        assertSame(colors, colors.withContrast(ContrastLevel.STANDARD, light = false))
    }

    @Test
    fun `a dark scheme gets lighter text and a light scheme darker text`() {
        val dark = darkColorScheme(onSurface = Color(0xFFCCCCCC), onSurfaceVariant = Color(0xFF888888))
        val raised = dark.withContrast(ContrastLevel.HIGH, light = false)
        assertEquals(true, raised.onSurface.red > dark.onSurface.red)
        assertEquals(true, raised.onSurfaceVariant.red > dark.onSurfaceVariant.red)

        val light = lightColorScheme(onSurface = Color(0xFF333333), onSurfaceVariant = Color(0xFF777777))
        val sharper = light.withContrast(ContrastLevel.HIGH, light = true)
        assertEquals(true, sharper.onSurface.red < light.onSurface.red)
    }

    @Test
    fun `the higher level changes more than the lower one`() {
        val colors = darkColorScheme()
        val medium = colors.withContrast(ContrastLevel.MEDIUM, light = false)
        val high = colors.withContrast(ContrastLevel.HIGH, light = false)
        assertNotEquals(medium.onSurfaceVariant, high.onSurfaceVariant)
        assertEquals(true, high.onSurfaceVariant.red >= medium.onSurfaceVariant.red)
    }
}
