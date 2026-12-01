package de.entenmedia.entenmusic.data

import java.security.MessageDigest

data class TrackPlaybackMetadata(
    val title: String,
    val artist: String?,
    val album: String?,
    val durationMs: Long?
)

data class StoredPlaybackPosition(
    val mediaKey: String,
    val title: String,
    val artist: String?,
    val album: String?,
    val durationMs: Long?,
    val positionMs: Long,
    val updatedAt: Long,
    val deviceId: String,
    val syncable: Boolean
)

/**
 * Stable metadata fingerprints allow progress to match the same recording on another device.
 * URI-based fallback keys are deliberately local-only because document URIs are device-specific.
 */
object PlaybackMediaKey {
    fun fromMetadata(metadata: TrackPlaybackMetadata): String? {
        val title = normalize(metadata.title)
        val artist = normalize(metadata.artist.orEmpty())
        if (title.isBlank() || artist.isBlank()) return null
        val album = normalize(metadata.album.orEmpty())
        val durationBucket = metadata.durationMs?.takeIf { it > 0L }?.let { (it + 2_500L) / 5_000L } ?: 0L
        return "meta:" + digest(listOf(title, artist, album, durationBucket.toString()).joinToString("|"))
    }

    fun localOnly(uri: String): String {
        require(uri.isNotBlank())
        return "local:" + digest(uri)
    }

    private fun normalize(value: String): String =
        value.trim().lowercase().replace(Regex("\\s+"), " ")

    private fun digest(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }
}
