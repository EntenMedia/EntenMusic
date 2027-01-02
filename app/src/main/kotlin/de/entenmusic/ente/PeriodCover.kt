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
package de.entenmusic.ente

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import androidx.core.graphics.createBitmap
import de.entenmusic.ai.AutoPeriod
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.Month
import java.time.temporal.IsoFields
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** What a cover says: the big [lines] (e.g. "Dezember", "2026") and a small [tag] below. */
data class CoverText(val lines: List<String>, val tag: String)

/**
 * Covers for the automatic playlists of a week, a month and a year, drawn by the app itself: a
 * colour gradient, soft shapes and the period as big text, e.g. "Dezember 2026" or "Woche 49 ·
 * 2026". The colours and shapes follow the period, so every month looks different. This is a
 * fixed drawing routine, there is no image model behind it.
 */
object PeriodCover {

    private val PALETTES = listOf(
        0xFF1E3C72 to 0xFF2A9D8F, 0xFF6A11CB to 0xFF2575FC, 0xFFF12711 to 0xFFF5AF19,
        0xFF11998E to 0xFF38EF7D, 0xFFDA22FF to 0xFF9114FF, 0xFFEB3349 to 0xFFF45C43,
        0xFF0F2027 to 0xFF2C5364, 0xFFFF8008 to 0xFFFFC837, 0xFF41295A to 0xFF2F0743,
        0xFF00B4DB to 0xFF0083B0, 0xFFC33764 to 0xFF1D2671, 0xFF134E5E to 0xFF71B280,
    )

    /** The text of the cover for [period] on [date]: the week, the month or the year it is in. */
    fun textFor(period: AutoPeriod, date: LocalDate, alternative: Boolean): CoverText {
        val year = date.year.toString()
        val lines = when (period) {
            AutoPeriod.WEEK -> listOf(
                "Woche ${date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)}",
                date.get(IsoFields.WEEK_BASED_YEAR).toString(),
            )
            AutoPeriod.MONTH -> listOf(Month.of(date.monthValue).getDisplayName(TextStyle.FULL, Locale.GERMAN), year)
            AutoPeriod.YEAR -> listOf("Jahr", year)
        }
        return CoverText(lines, if (alternative) "Ente · Alternative" else "Ente · Mein Rückblick")
    }

    /** The name of the playlist, "Woche 49 · 2026". */
    fun nameFor(text: CoverText, alternative: Boolean): String =
        "Ente: " + text.lines.joinToString(" · ") + if (alternative) ", Alternative" else ""

    /** Which period and variant a playlist of [nameFor] is, or `null` for any other playlist. */
    fun periodOf(name: String): Pair<AutoPeriod, Boolean>? {
        if (!name.startsWith("Ente: ")) return null
        val alternative = name.endsWith(", Alternative")
        val first = name.removePrefix("Ente: ").removeSuffix(", Alternative").substringBefore(" ")
        val months = Month.entries.map { it.getDisplayName(TextStyle.FULL, Locale.GERMAN) }
        val period = when {
            first == "Woche" -> AutoPeriod.WEEK
            first == "Jahr" -> AutoPeriod.YEAR
            first in months -> AutoPeriod.MONTH
            else -> return null
        }
        return period to alternative
    }

    /** A square picture of [size] pixels; the same [text] always gives the same picture. */
    fun render(text: CoverText, size: Int = 768): Bitmap {
        val seed = text.lines.joinToString("|").hashCode() xor text.tag.hashCode()
        val random = Random(seed)
        val (from, to) = PALETTES[Math.floorMod(seed, PALETTES.size)]
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        val s = size.toFloat()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        paint.shader = LinearGradient(0f, 0f, s, s, from.toInt(), to.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, s, s, paint)
        paint.shader = null

        // Soft circles
        repeat(6) {
            paint.color = Color.argb(30 + random.nextInt(40), 255, 255, 255)
            canvas.drawCircle(random.nextFloat() * s, random.nextFloat() * s, s * (0.12f + random.nextFloat() * 0.28f), paint)
        }
        // Waves like a sound wave
        repeat(3) { wave ->
            val path = Path()
            val base = s * (0.55f + wave * 0.13f)
            val amplitude = s * (0.03f + random.nextFloat() * 0.04f)
            val phase = random.nextFloat() * 2 * PI.toFloat()
            path.moveTo(0f, s)
            var x = 0f
            while (x <= s) {
                path.lineTo(x, base + amplitude * sin(x / s * 4 * PI.toFloat() + phase))
                x += s / 64
            }
            path.lineTo(s, s)
            path.close()
            paint.color = Color.argb(38, 0, 0, 0)
            canvas.drawPath(path, paint)
        }

        // The period as big text, each line as large as the width allows
        paint.color = Color.WHITE
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.setShadowLayer(s * 0.012f, 0f, s * 0.006f, Color.argb(120, 0, 0, 0))
        var y = s * 0.32f
        text.lines.forEachIndexed { index, line ->
            paint.textSize = s * if (index == 0) 0.2f else 0.26f
            while (paint.measureText(line) > s * 0.86f && paint.textSize > 10f) paint.textSize -= 2f
            canvas.drawText(line, s * 0.07f, y, paint)
            y += paint.textSize * 1.08f
        }
        paint.clearShadowLayer()

        paint.typeface = Typeface.DEFAULT
        paint.textSize = s * 0.05f
        paint.color = Color.argb(220, 255, 255, 255)
        canvas.drawText(text.tag, s * 0.07f, s * 0.93f, paint)
        return bitmap
    }

    /** Draws the cover and keeps it as a file in the app's cover folder, `null` when that fails. */
    suspend fun save(context: Context, text: CoverText): Uri? = withContext(Dispatchers.IO) {
        try {
            val dir = File(context.filesDir, "covers").apply { mkdirs() }
            val target = File(dir, "period-${System.currentTimeMillis()}.img")
            val bitmap = render(text)
            target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            Uri.fromFile(target)
        } catch (_: Exception) {
            null
        }
    }
}
