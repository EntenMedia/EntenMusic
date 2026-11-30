package de.entenmedia.entenmusic

/**
 * Builds and parses stable IDs used by the Android Auto playlist browser.
 * Unknown or malformed parent IDs must never be interpreted as playlist IDs.
 */
internal object MediaLibraryIds {
    private const val PLAYLIST_PREFIX = "playlist:"

    fun playlistParentId(playlistId: Long): String = "$PLAYLIST_PREFIX$playlistId"

    fun playlistIdFromParent(parentId: String): Long? {
        if (!parentId.startsWith(PLAYLIST_PREFIX)) return null
        return parentId.removePrefix(PLAYLIST_PREFIX)
            .toLongOrNull()
            ?.takeIf { it > 0L }
    }
}
