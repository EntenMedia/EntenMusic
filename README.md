# EntenMusic

EntenMusic is an Android music app foundation for phones, tablets, Android TV, Google TV and Android Auto.

## Current implementation

- Kotlin with AGP built-in Kotlin support, Jetpack Compose and Material 3.
- AndroidX Media3 / ExoPlayer playback foundation.
- Official YouTube Data API v3 read-only integration: in-app account connection, German video search, own-playlist listing and playlist-item browsing, with hand-off to the official YouTube Music/YouTube app. Watch Later contents and non-owned YouTube Music library collections are not exposed by the supported API. See [YouTube integration](docs/YOUTUBE-INTEGRATION.md).
- Initial navigation: Start, Bibliothek, Playlists and Profil.
- Local audio selection through Android's Storage Access Framework, including multi-file selection.
- Per-device local profiles with independent library databases and listening-history preferences. Profile-local playback positions are stored and restored independently of listening-history recording. A portable, metadata-only cloud snapshot format and per-profile opt-in/provider boundary are in place; Google Drive authorization, encryption/key setup and actual remote transfer are still pending. No cross-device sync occurs until all required setup is complete.
- Persistent playlists, playlist covers, suggestion rejection, listening history and weekly/monthly/yearly listening summaries.
- Per-profile annual recap archive storage and automatic, idempotent generation for the last completed calendar year, with separate music and radio summaries.
- Web-radio station catalogue, favorites, personal named station lists with membership management, list-based filtering, rename/delete support, versioned local JSON backup/restore for stations, favorites and named-list memberships with a pre-import preview that also counts favorite changes and explicit confirmation; individual named lists can also be exported as separate portable backup files, manual station management (including editing station name, genre and stream URL without resetting favorites or history, plus confirmation before hiding a station; historical listening statistics remain preserved), searchable and filterable station browsing with incremental display in batches of 20 for large catalogues (search across station names, genres and stream addresses; built-in and playlist-provided custom genres; favorites-only filtering; sorting by name, favorites first or most recently heard), M3U playlist import/refresh and stream playback, with per-profile radio data kept separate from personal music history. M3U radio playlists can be imported from HTTP/HTTPS URLs and exported as local extended-M3U backups for all stations or favorites only; saved M3U backup files can be selected through Android's document picker and restored locally without network access; the restore summary distinguishes newly added, updated existing and skipped entries, and local restore accepts absolute HTTP/HTTPS stream URLs only (relative entries are skipped), parsed as extended M3U (including relative stream URLs and genre metadata), stored per profile and refreshed manually. Downloads are bounded to 5 MB with connection/read timeouts; HLS video playlists are rejected. The persistent data-saving preference is checked immediately before every playlist download and blocks imports/refreshes on cellular connections by default while allowing Wi-Fi. Saved playlist sources and their last successful update times are shown in the radio management area. Each source can be refreshed individually or all saved sources can be refreshed together; the mobile-data protection is checked before the individual download as well. Manual refresh now reports each source individually with sender counts or a concise error reason; sensitive playlist URLs are omitted from error text, and long reports are shortened after eight source entries. Sources can be renamed or removed independently; removing a source never deletes already imported stations, favorites, listening sessions or airplay history. Listening sessions, a per-profile "Zuletzt gehört" list (five most recently heard visible stations, with relative timestamps and direct playback), airplay metadata, period-based station/song rankings and a compact profile ranking are implemented. Station listening-time rankings include currently active sessions, are clipped to the selected reporting period, and refresh approximately every 30 seconds during playback. Removed stations are archived from the visible catalogue while their historical listening sessions and airplays remain available for statistics and annual recaps. Transient stream errors trigger up to three automatic retries with increasing delays. The retry counter resets only after 30 seconds of stable playback, preventing endless retry loops on streams that repeatedly fail just after connecting; failed stations show a clear unavailable status.
- Android Auto media-library browsing through the Media3 playback service, including radio folders for favorites, all visible stations, genre-based browsing (including unclassified stations) and personal named radio lists with direct stream playback (requires real-device validation). Playback configures audio focus handling and pauses on headphone disconnection; station genres are exposed as genre metadata rather than artist metadata, preventing false radio-song airplay records; the radio screen includes a cancellable 15–90 minute sleep timer.
- GitHub Actions runs manually from **Actions → EntenMusic Tests und APK-Build**. The standard run executes unit tests and Android Lint, builds and verifies a debug test APK, and compiles the optimized Release variant with R8/resource shrinking. A permanently signed Release APK is optional and requires the `ENTENMUSIC_SIGNING_BUNDLE` repository secret. Test APKs, optional release APKs, build metadata, signature information, checksums and diagnostic build logs are uploaded as separate artifacts. No build starts automatically for ordinary code updates.

## Technical identifiers

- Application ID / namespace: `de.entenmedia.entenmusic`
- Minimum Android version: Android 8.0 (API 26)
- Compile SDK: 37; target SDK: 35
- Java: 17
- Android Gradle Plugin: 9.1.1; Gradle: 9.3.1

## Build

```bash
gradle :app:assembleDebug
```

## APK erstellen und Signaturschlüssel

Die aktuelle Test- und Release-Anleitung steht in [docs/INSTALLATION-UND-RELEASE.md](docs/INSTALLATION-UND-RELEASE.md). Für normale Test-Builds ist kein Signaturschlüssel erforderlich. Eine dauerhaft signierte Release-APK benötigt das GitHub-Secret `ENTENMUSIC_SIGNING_BUNDLE`. Skripte für Windows PowerShell und macOS/Linux liegen im Ordner `scripts`.

## Roadmap

Die Reihenfolge ist verbindlich und wird nacheinander abgearbeitet:

1. **Technische Stabilität und Zuverlässigkeit** – Energieverbrauch, Speicherbedarf, Reaktionsgeschwindigkeit, Datenbankzuverlässigkeit, Fehlerbehandlung und automatisierte Tests optimieren. Praktische Gerätetests folgen später.
2. **Design, Grafik und Benutzeroberfläche** – Anpassung für Smartphones, Tablets, Android TV und Google TV; TV-Bedienung bleibt fernbedienungsfreundlich. Dieser Punkt bleibt zurückgestellt, bis er ausdrücklich freigegeben wird.
3. **YouTube und YouTube Music als Hauptquelle** – Google-/YouTube-Autorisierung, Suche, eigene Playlists und offizielle Wiedergabeoberfläche integrieren. YouTube Music bleibt die zentrale Musikquelle; die Data API wird nicht als vollständige YouTube-Music-API ausgegeben. Details und Grenzen stehen in [docs/YOUTUBE-INTEGRATION.md](docs/YOUTUBE-INTEGRATION.md).
4. **Benutzerprofile, Konten und Cloud-Synchronisierung** – getrennte Profile und Konten weiterentwickeln. Synchronisierung bleibt optional und funktioniert nur nach ausdrücklicher Einrichtung und Autorisierung eines Cloud-Anbieters (z. B. Google Drive). Ohne Cloud-Einrichtung bleiben Profile, Playlists, Statistiken, Hörverlauf und Wiedergabepositionen gerätegebunden. Keine Speicherung oder Synchronisierung persönlicher Nutzerdaten auf einem NAS oder über Heimnetz/VPN.
5. **Musikstatistiken und Jahresrückblicke** – Hörtrends, Top-Titel, Interpreten, Alben und Genres sowie den Jahresrückblick ausbauen. Musik- und Radiostatistiken bleiben getrennt.
6. **Playlist-System und Musikbibliothek** – persönliche Playlists, Empfehlungen sowie Import und Export vervollständigen. Spotify-Playlists sollen per Link oder unterstützter Kontoverbindung importierbar sein: Titel und Interpreten automatisch erkennen, passende YouTube-Treffer suchen und bei mehreren oder unsicheren Treffern eine manuelle Auswahl pro Titel anbieten. Eigene EntenMusic-Playlists sollen exportierbar sein. YouTube-/YouTube-Music-Funktionen nur über offizielle, erlaubte Schnittstellen und Kontoberechtigungen.
6. **KI-Musikassistent** – Musik entdecken, suchen und passende Empfehlungen oder Playlists unterstützen; geltende Anbieterbedingungen und Altersbeschränkungen beachten.
7. **Sprachsteuerung und Smart-Home-Integration** – Google Home und Amazon Alexa für ausdrücklich unterstützte EntenMusic-Funktionen anbinden. Keine allgemeine Steuerung fremder Smart-Home-Geräte.
8. **Android Auto und Geräteintegration** – Medienbibliothek, Radio, Wiedergabesteuerung und kompatible Geräteintegrationen vervollständigen und validieren.
9. **Abschließende Tests und Veröffentlichung** – umfassende Tests auf Smartphones, Tablets, Android TV/Google TV und Android Auto sowie Release-Vorbereitung und Veröffentlichung.

## YouTube and YouTube Music integration

- Allow the user to connect their own Google/YouTube account using supported official authorization flows.
- Display and open the user's own playlists, and manage them only where the official APIs permit it.
- Integrate relevant YouTube Music-curated or generated playlists into matching genre, mood and music-style sections where supported access is available.
- YouTube Data API capabilities and permissions do not equal a complete YouTube Music API. Private playlist access, curated Music catalogue discovery, playlist management and playback must each be validated against currently available official interfaces and account permissions.
- Do not extract stream audio, bypass advertisements, evade age restrictions, or promise unsupported background playback. Respect YouTube/YouTube Music terms and playback restrictions.
- Keep connected accounts and their data separated by EntenMusic user profile; store authorization tokens securely and use the minimum required permissions.

## Smart assistant integration scope

Google Home and Amazon Alexa are planned integrations, not implemented features yet. A shared internal control interface should keep assistant-specific adapters separate from the player and app navigation logic. Only explicitly supported EntenMusic commands should be exposed. Assistant availability and speaker-transfer capabilities depend on each platform's supported APIs, device compatibility and account setup; they must be validated before promising individual commands.

## Privacy and content rules

- Keep personal listening data local by default.
- Cloud synchronization is optional, provider-based and explicitly authorized by the user. It is the only planned mechanism for cross-device playback-position synchronization.
- Never store personal profiles, listening history or playback-position synchronization data on a NAS or through home-network/VPN sync.
- Audio files remain in their selected media locations; user-data synchronization does not upload music files.
- User age profiles may filter app-displayed content, but must never bypass provider age restrictions or age verification.

- Einzelne JSON-Senderlisten können bei der Wiederherstellung wahlweise unter ihrem ursprünglichen Namen oder in eine bereits vorhandene eigene Senderliste übernommen werden. Die Vorschau wird passend zum gewählten Ziel berechnet; die Übernahme bleibt ausdrücklich bestätigungspflichtig.

## KI-Assistent – visuelle Identität

- Verbindliche Designreferenz: das vom Nutzer ausgewählte gelbe Enten-Maskottchen mit großen schwarzen Brillen, blauen Kopfhörern, weißem Hemd, roter Fliege und blauem Buch mit der Aufschrift „Musik / Pop / Rock“ vor einem dunkelblauen Hintergrund mit Musiknoten und Notenlinien.
- Das ausgewählte Originalmotiv soll als dauerhaftes App-Asset eingebunden werden und als wiederverwendbare visuelle Identität des EntenMusic-KI-Assistenten dienen. Es darf nicht durch eine abweichende Neugenerierung ersetzt werden.
- Geplante Zustände/Animationen: zuhören, nachdenken, sprechen, Musik suchen und Ergebnis/Empfehlung anzeigen. Bewegungen sollen dezent bleiben und die Bedienung nicht stören.
- Geplante Einsatzorte: KI-Chat und Sprachassistent sowie passende Einstiege in Suche und Musikentdeckung; auf Android Auto nur eine reduzierte, ablenkungsarme Darstellung.

## License

EntenMusic is distributed under the GNU General Public License v3.0 only
(GPL-3.0-only). The project incorporates or adapts code from Kreate
(version 2.2.5); see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)
for upstream attribution and source details. The corresponding source code
and modifications are published in this repository.
