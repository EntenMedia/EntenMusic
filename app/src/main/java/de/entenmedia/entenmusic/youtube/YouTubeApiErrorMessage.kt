package de.entenmedia.entenmusic.youtube

internal object YouTubeApiErrorMessage {
    fun from(error: YouTubeApiException, fallback: String): String = when (error.reason) {
        "quotaExceeded", "dailyLimitExceeded" ->
            "Das YouTube-Tageskontingent ist ausgeschöpft. Bitte versuche es später erneut."
        "accessNotConfigured" ->
            "Die YouTube Data API v3 ist im Google-Cloud-Projekt noch nicht aktiviert."
        "youtubeSignupRequired" ->
            "Für dieses Google-Konto ist kein nutzbares YouTube-Konto eingerichtet."
        "playlistNotFound", "playlistItemsNotAccessible" ->
            "Diese Playlist ist nicht verfügbar oder darf von diesem Konto nicht gelesen werden."
        "watchLaterNotAccessible" ->
            "Die Liste „Später ansehen“ kann von der offiziellen Schnittstelle nicht ausgelesen werden."
        "invalidPageToken" ->
            "Die Ergebnisliste hat sich geändert. Bitte starte die Suche erneut."
        else -> fallback + error.message.orEmpty().ifBlank { "Unbekannter YouTube-Fehler." }
    }
}
