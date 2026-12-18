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
package de.entenmusic.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

/** What looking for an update came to. */
sealed interface UpdateCheck {
    data class Available(val release: ReleaseInfo) : UpdateCheck
    data class UpToDate(val latest: AppVersion) : UpdateCheck

    /** The repository answers 404: no release yet, or it is private and can't be read without a token. */
    data object NoPublicRelease : UpdateCheck

    /** A release exists but has no APK with its `.sha256`, or the tag is no version. */
    data object Unusable : UpdateCheck
}

/**
 * Looks for a newer release on GitHub and downloads it, checking its SHA-256 against the
 * `.sha256` file of the same release before it is handed to the installer.
 *
 * The checksum catches a broken or cut-off download. It does not prove who made the APK, since the
 * checksum comes from the same place. That proof is Android's own check at install time: an update
 * only installs over the app when it is signed with the same key.
 */
class UpdateRepository(
    private val http: OkHttpClient,
    private val cacheDir: File,
    private val repository: String = "EntenMedia/EntenMusic",
) {

    /** @throws IOException when GitHub can't be reached or answers with an error */
    suspend fun check(installed: AppVersion): UpdateCheck = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://api.github.com/repos/$repository/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .build()
        val (code, body) = http.newCall(request).execute().use { it.code to it.body.string() }
        when {
            code == 404 -> UpdateCheck.NoPublicRelease
            code !in 200..299 -> throw IOException("HTTP $code")
            else -> {
                val release = ReleaseInfo.parse(body) ?: return@withContext UpdateCheck.Unusable
                if (release.version > installed) UpdateCheck.Available(release)
                else UpdateCheck.UpToDate(release.version)
            }
        }
    }

    /**
     * Downloads the APK and verifies it. A file that doesn't match is deleted.
     *
     * @return the verified file
     * @throws IOException when the download fails, the checksum can't be read, or it doesn't match
     */
    suspend fun download(release: ReleaseInfo): File = withContext(Dispatchers.IO) {
        require(release.apkUrl.startsWith("https://") && release.sha256Url.startsWith("https://")) {
            "Only https addresses are used"
        }
        val expected = Checksum.expectedFrom(text(release.sha256Url))
            ?: throw IOException("The checksum file of the release has no SHA-256")

        val dir = File(cacheDir, DIR).apply { mkdirs() }
        // Older downloads are of no use any more
        dir.listFiles()?.forEach { it.delete() }
        val target = File(dir, safeName(release.apkName))

        try {
            http.newCall(Request.Builder().url(release.apkUrl).build()).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                response.body.byteStream().use { input -> target.outputStream().use { input.copyTo(it) } }
            }
            val actual = target.inputStream().use { Checksum.sha256Of(it) }
            if (!Checksum.matches(expected, actual)) {
                throw IOException("SHA-256 does not match, the download was not used")
            }
            target
        } catch (e: Exception) {
            target.delete()
            throw e
        }
    }

    private fun text(url: String): String =
        http.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            response.body.string()
        }

    private fun safeName(name: String) = name.replace(Regex("[^A-Za-z0-9._-]"), "_")

    companion object {
        const val DIR = "updates"
    }
}
