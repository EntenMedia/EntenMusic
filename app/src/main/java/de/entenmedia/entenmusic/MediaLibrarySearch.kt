package de.entenmedia.entenmusic

internal object MediaLibrarySearch {
    fun likePattern(query: String): String? {
        val normalized = query.trim()
        if (normalized.isEmpty()) return null
        val escaped = normalized
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
        return "%$escaped%"
    }
}
