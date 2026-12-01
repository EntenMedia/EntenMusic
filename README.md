# EntenMusic

EntenMusic is an Android music app foundation for phones, tablets, Android TV, Google TV and Android Auto.

## Current implementation

- Kotlin with AGP built-in Kotlin support, Jetpack Compose and Material 3.
- AndroidX Media3 / ExoPlayer playback foundation.
- Initial navigation: Start, Bibliothek, Playlists and Profil.
- Local audio selection through Android's Storage Access Framework, including multi-file selection.
- Per-device local profiles with independent library databases and listening-history preferences. These are not authenticated or synchronized accounts.
- Persistent playlists, playlist covers, suggestion rejection, listening history and weekly/monthly/yearly listening summaries.
- Per-profile annual recap archive storage and automatic, idempotent generation for the last completed calendar year, with separate music and radio summaries.
- Web-radio station catalogue, favorites, personal named station lists with membership management, list-based filtering, rename/delete support, versioned local JSON backup/restore for stations, favorites and named-list memberships with a pre-import preview that also counts favorite changes and explicit confirmation; individual named lists can also be exported as separate portable backup files, manual station management (including editing station name, genre and stream URL without resetting favorites or history, plus confirmation before hiding a station; historical listening statistics remain preserved), searchable and filterable station browsing with incremental display in batches of 20 for large catalogues (search across station names, genres and stream addresses; built-in and playlist-provided custom genres; favorites-only filtering; sorting by name, favorites first or most recently heard), M3U playlist import/refresh and stream playback, with per-profile radio data kept separate from personal music history. M3U radio playlists can be imported from HTTP/HTTPS URLs and exported as local extended-M3U backups for all stations or favorites only; saved M3U backup files can be selected through Android's document picker and restored locally without network access; the restore summary distinguishes newly added, updated existing and skipped entries, and local restore accepts absolute HTTP/HTTPS stream URLs only (relative entries are skipped), parsed as extended M3U (including relative stream URLs and genre metadata), stored per profile and refreshed manually. Downloads are bounded to 5 MB with connection/read timeouts; HLS video playlists are rejected. The persistent data-saving preference is checked immediately before every playlist download and blocks imports/refreshes on cellular connections by default while allowing Wi-Fi. Saved playlist sources and their last successful update times are shown in the radio management area. Each source can be refreshed individually or all saved sources can be refreshed together; the mobile-data protection is checked before the individual download as well. Manual refresh now reports each source individually with sender counts or a concise error reason; sensitive playlist URLs are omitted from error text, and long reports are shortened after eight source entries. Sources can be renamed or removed independently; removing a source never deletes already imported stations, favorites, listening sessions or airplay history. Listening sessions, a per-profile "Zuletzt gehört" list (five most recently heard visible stations, with relative timestamps and direct playback), airplay metadata, period-based station/song rankings and a compact profile ranking are implemented. Station listening-time rankings include currently active sessions, are clipped to the selected reporting period, and refresh approximately every 30 seconds during playback. Removed stations are archived from the visible catalogue while their historical listening sessions and airplays remain available for statistics and annual recaps. Transient stream errors trigger up to three automatic retries with increasing delays. The retry counter resets only after 30 seconds of stable playback, preventing endless retry loops on streams that repeatedly fail just after connecting; failed stations show a clear unavailable status.
- Android Auto media-library browsing through the Media3 playback service, including radio folders for favorites, all visible stations, genre-based browsing (including unclassified stations) and personal named radio lists with direct stream playback (requires real-device validation). Playback configures audio focus handling and pauses on headphone disconnection; station genres are exposed as genre metadata rather than artist metadata, preventing false radio-song airplay records; the radio screen includes a cancellable 15–90 minute sleep timer.
- GitHub Actions runs unit tests and Android lint, builds a uniquely named test APK, verifies its APK signature, and uploads APK, build information, SHA-256 checksums and logs as artifacts. When the permanent signing key is configured, test APKs use the same key as releases so they can be updated in place.
- Signed release APKs are built only through a manual workflow run with the release option enabled. The workflow validates all four signing secrets and the keystore/alias before building, then verifies the release APK with `apksigner`.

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

## APK installation and release signing

See [docs/INSTALLATION-UND-RELEASE.md](docs/INSTALLATION-UND-RELEASE.md) for the complete step-by-step guide to creating and backing up the permanent signing key, configuring GitHub Actions secrets, downloading/installing test APKs and manually creating signed release APKs.

### Release signing (one permanent key)

The release workflow expects these GitHub Actions repository secrets:

- `ENTENMUSIC_KEYSTORE_BASE64`: Base64-encoded JKS/PKCS12 keystore file.
- `ENTENMUSIC_KEYSTORE_PASSWORD`: keystore password.
- `ENTENMUSIC_KEY_ALIAS`: key alias.
- `ENTENMUSIC_KEY_PASSWORD`: key password.

Create and back up the release keystore securely before configuring these secrets. Keep the same keystore for every future app update. Never commit the keystore or passwords to this repository. Until the secrets are configured, CI creates an installable test APK using the runner's temporary debug key; repeated test builds may not be update-installable over one another because that temporary key can change. A release request without all four valid secrets fails explicitly. The permanent key is used for both test and release APKs once configured.

## Roadmap

1. Validate playback, profile switching, library persistence and Android Auto browsing on physical devices.
2. Improve reliability, accessibility, error handling and automated test coverage. Radio station removal is non-destructive: hidden stations disappear from the catalogue, while their listening history and airplay records are retained for statistics and annual recaps. Re-adding the same stream URL makes the existing station visible again.
3. Adapt the interface for phones, tablets, Android TV and Google TV; keep TV navigation remote-friendly.
4. Add optional, clearly explained synchronization over the home network or VPN. Do not silently enable public-cloud synchronization.
5. Add Google Home and Amazon Alexa integration through a shared assistant-control layer. Scope is limited to EntenMusic itself: music search and playback, playlists, compatible speakers and playback destinations, and supported in-app navigation/actions. No general smart-home device control (lights, plugs, blinds, heating, etc.). Any cloud connection required by an assistant must be separately disclosed and opt-in; it must not silently broaden the local/VPN sync policy.
6. Evaluate provider integrations, AI discovery and generated playlists while respecting provider terms, account restrictions and age gates.
7. Evaluate crossfade, gapless playback, loudness normalization, sleep timer, widgets and alarm features.
8. Add a dedicated **Statistik** area in the user profile with period filters (current week, month, year and all time), listening trends, top tracks/artists/albums and genre breakdowns. Genre detail pages should show the user's Top 10 tracks for the selected period, with recent plays distinguishable from most-played tracks.
9. Present the automatically generated annual **Jahresrecap** as a personal story in the profile and retain it in an archive for later years. The current foundation stores one recap per profile and calendar year and generates the previous completed year on profile initialization; the story presentation and archive browsing UI are in an initial implementation and require further validation. It should summarize music and radio separately, including listening time, top tracks, artists, albums, genres, radio airplays and favorite stations. Radio airplay metadata must never inflate personal music rankings or generated music playlists.
10. Extend local track metadata (artist, album, genre and duration) and playback-session measurement so statistics are based on reliable metadata and actual listening time rather than estimates. Year-bounded queries keep archived recaps isolated from later listening activity. Keep per-profile data local by default; synchronization remains opt-in and limited to home network or VPN.
11. Complete the playlist system, including personal playlists, playlist recommendations and import/export. Show the user's own YouTube and YouTube Music playlists in EntenMusic where official provider access and account permissions allow it. Also surface suitable playlists curated or generated by YouTube Music in the relevant genre, mood and music-style areas (for example Pop, Rock, Schlager, Eurodance, Oldies and Dance), clearly identifying their source. Users should be able to open or play supported playlists through permitted official playback flows. Imported playlist data may support similarity analysis and alternative recommendations; do not silently add suggested tracks to a user's playlists.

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

- Keep personal listening data local by default and make sync/backup behavior explicit.
- User age profiles may filter app-displayed content, but must never bypass provider age restrictions or age verification.

- Einzelne JSON-Senderlisten können bei der Wiederherstellung wahlweise unter ihrem ursprünglichen Namen oder in eine bereits vorhandene eigene Senderliste übernommen werden. Die Vorschau wird passend zum gewählten Ziel berechnet; die Übernahme bleibt ausdrücklich bestätigungspflichtig.


## KI-Assistent – visuelle Identität

- Verbindliche Designreferenz: das vom Nutzer ausgewählte gelbe Enten-Maskottchen mit großen schwarzen Brillen, blauen Kopfhörern, weißem Hemd, roter Fliege und blauem Buch mit der Aufschrift „Musik / Pop / Rock“ vor einem dunkelblauen Hintergrund mit Musiknoten und Notenlinien.
- Das ausgewählte Originalmotiv soll als dauerhaftes App-Asset eingebunden werden und als wiederverwendbare visuelle Identität des EntenMusic-KI-Assistenten dienen. Es darf nicht durch eine abweichende Neugenerierung ersetzt werden.
- Geplante Zustände/Animationen: zuhören, nachdenken, sprechen, Musik suchen und Ergebnis/Empfehlung anzeigen. Bewegungen sollen dezent bleiben und die Bedienung nicht stören.
- Geplante Einsatzorte: KI-Chat und Sprachassistent sowie passende Einstiege in Suche und Musikentdeckung; auf Android Auto nur eine reduzierte, ablenkungsarme Darstellung.
