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
package de.entenmusic.artwork

import coil3.intercept.Interceptor
import coil3.request.ImageResult
import coil3.request.SuccessResult
import coil3.size.Dimension
import coil3.size.Size
import java.util.Collections

/**
 * Resolves YouTube Music and YouTube video cover URLs to their best available quality.
 *
 * - Google image CDN URLs (`googleusercontent.com`, `ggpht.com`) are upgraded to `=s0` (original
 *   full resolution and quality, no forced crop or re-compression), keeping the original URL as a
 *   fallback.
 * - YouTube video frame URLs (`i.ytimg.com/vi/...`) try `maxresdefault.jpg`, `hq720.jpg`,
 *   `sddefault.jpg`, and `hqdefault.jpg` in descending order, keeping the original URL last.
 */
object BestQualityCover {

    private val GOOGLE_IMAGE =
        Regex("""^(https?://[^/]+\.(?:googleusercontent|ggpht)\.com/[^=?#]+)(?:=[^/?#]*)?$""", RegexOption.IGNORE_CASE)

    private val YOUTUBE_FRAME =
        Regex("""^https?://i\d*\.ytimg\.com/(?:vi|vi_webp)/([^/?#]+)/([^/?#]+)""", RegexOption.IGNORE_CASE)

    private val STANDARD_FRAME =
        Regex("""^(?:default|mqdefault|hqdefault|sddefault|hq720|maxresdefault)\.(?:jpg|webp)$""", RegexOption.IGNORE_CASE)

    private val SMALL_FRAME =
        Regex("""^(?:default|mqdefault)\.(?:jpg|webp)$""", RegexOption.IGNORE_CASE)

    private val HIGH_RES_FRAME =
        Regex("""/(?:maxresdefault|hq720|sddefault)\.jpg$""", RegexOption.IGNORE_CASE)

    /**
     * Ordered candidate URLs from highest quality to safe fallback for [url]. Returns a single
     * entry containing [url] when no upgrade applies.
     */
    fun candidates(url: String): List<String> {
        GOOGLE_IMAGE.matchEntire(url)?.let { match ->
            val best = "${match.groupValues[1]}=s0"
            return if (best == url) listOf(url) else listOf(best, url)
        }
        YOUTUBE_FRAME.find(url)?.let { match ->
            val id = match.groupValues[1]
            val file = match.groupValues[2]
            if (!STANDARD_FRAME.matches(file)) return listOf(url)
            val base = "https://i.ytimg.com/vi/$id"
            return listOf(
                "$base/maxresdefault.jpg",
                "$base/hq720.jpg",
                "$base/sddefault.jpg",
                "$base/hqdefault.jpg",
                url,
            ).distinct()
        }
        return listOf(url)
    }

    /**
     * Best URL that is safe for external consumers without HTTP fallback (Cast, MediaSession,
     * Android Auto): upgrades Google CDN images to `=s0` and tiny YouTube frames to `hqdefault.jpg`.
     */
    fun bestDirectUrl(url: String): String {
        GOOGLE_IMAGE.matchEntire(url)?.let { match ->
            return "${match.groupValues[1]}=s0"
        }
        YOUTUBE_FRAME.find(url)?.let { match ->
            val id = match.groupValues[1]
            val file = match.groupValues[2]
            if (SMALL_FRAME.matches(file)) return "https://i.ytimg.com/vi/$id/hqdefault.jpg"
        }
        return url
    }

    internal fun isHighResYouTubeFrame(url: String): Boolean = HIGH_RES_FRAME.containsMatchIn(url)
}

/**
 * Coil interceptor that transparently upgrades YouTube Music and YouTube thumbnail requests to the
 * highest available resolution, falling back automatically and caching the winning URL in memory
 * so missing high-res frames are never retried repeatedly.
 */
class BestQualityCoverInterceptor : Interceptor {

    private val resolved: MutableMap<String, String> = Collections.synchronizedMap(
        object : LinkedHashMap<String, String>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean =
                size > MAX_CACHED_RESOLUTIONS
        },
    )

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val rawUrl = when (val data = request.data) {
            is String -> data
            is android.net.Uri -> data.toString()
            is coil3.Uri -> data.toString()
            else -> return chain.proceed()
        }
        val allCandidates = BestQualityCover.candidates(rawUrl)
        if (allCandidates.size <= 1) return chain.proceed()

        val remembered = resolved[rawUrl]
        val startIndex = if (remembered != null) allCandidates.indexOf(remembered).takeIf { it >= 0 } ?: 0 else 0
        val candidates = allCandidates.subList(startIndex, allCandidates.size)

        var lastResult: ImageResult? = null
        for (candidate in candidates) {
            val candidateRequest = if (candidate == rawUrl) request else request.newBuilder().data(candidate).build()
            val result = chain.withRequest(candidateRequest).proceed()
            if (result is SuccessResult && !isLikelyPlaceholder(candidate, result, chain.size)) {
                resolved[rawUrl] = candidate
                return result
            }
            lastResult = result
        }
        return lastResult ?: chain.proceed()
    }

    private fun isLikelyPlaceholder(
        candidateUrl: String,
        result: SuccessResult,
        requestedSize: Size,
    ): Boolean {
        if (!BestQualityCover.isHighResYouTubeFrame(candidateUrl)) return false
        if (result.image.width != PLACEHOLDER_WIDTH || result.image.height != PLACEHOLDER_HEIGHT) return false
        val w = (requestedSize.width as? Dimension.Pixels)?.px
        val h = (requestedSize.height as? Dimension.Pixels)?.px
        // On full/original or large targets, a 120×90 image is YouTube's placeholder for a missing frame
        return (w == null && h == null) || (w != null && w >= MIN_LARGE_PX) || (h != null && h >= MIN_LARGE_PX)
    }

    private companion object {
        const val MAX_CACHED_RESOLUTIONS = 512
        const val PLACEHOLDER_WIDTH = 120
        const val PLACEHOLDER_HEIGHT = 90
        const val MIN_LARGE_PX = 240
    }
}
