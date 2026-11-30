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
- Initial web-radio data layer: per-profile station catalogue, favorites, listening sessions, and separately stored radio airplay metadata/rankings. This is groundwork; radio playback and UI are not implemented yet.
- Android Auto media-library browsing through the Media3 playback service (requires real-device validation).
- GitHub Actions builds debug APKs and diagnostic-log artifacts; signed release builds are optional.
- Optional signed release APK build, activated only when all signing secrets are configured.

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

## Release signing (one permanent key)

The release workflow expects these GitHub Actions repository secrets:

- `ENTENMUSIC_KEYSTORE_BASE64`: Base64-encoded JKS/PKCS12 keystore file.
- `ENTENMUSIC_KEYSTORE_PASSWORD`: keystore password.
- `ENTENMUSIC_KEY_ALIAS`: key alias.
- `ENTENMUSIC_KEY_PASSWORD`: key password.

Create and back up the release keystore securely before configuring these secrets. Keep the same keystore for every future app update. Never commit the keystore or passwords to this repository. Until the secrets are configured, CI creates the installable debug APK and skips the signed release APK.

## Roadmap

1. Validate playback, profile switching, library persistence and Android Auto browsing on physical devices.
2. Improve reliability, accessibility, error handling and automated test coverage.
3. Adapt the interface for phones, tablets, Android TV and Google TV; keep TV navigation remote-friendly.
4. Add optional, clearly explained synchronization over the home network or VPN. Do not silently enable public-cloud synchronization.
5. Add Google Home and Amazon Alexa integration through a shared assistant-control layer. Scope is limited to EntenMusic itself: music search and playback, playlists, compatible speakers and playback destinations, and supported in-app navigation/actions. No general smart-home device control (lights, plugs, blinds, heating, etc.). Any cloud connection required by an assistant must be separately disclosed and opt-in; it must not silently broaden the local/VPN sync policy.
6. Evaluate provider integrations, AI discovery and generated playlists while respecting provider terms, account restrictions and age gates.
7. Evaluate crossfade, gapless playback, loudness normalization, sleep timer, widgets and alarm features.
8. Add a dedicated **Statistik** area in the user profile with period filters (current week, month, year and all time), listening trends, top tracks/artists/albums and genre breakdowns. Genre detail pages should show the user's Top 10 tracks for the selected period, with recent plays distinguishable from most-played tracks.
9. Present the automatically generated annual **Jahresrecap** as a personal story in the profile and retain it in an archive for later years. The current foundation stores one recap per profile and calendar year and generates the previous completed year on profile initialization; the story presentation and archive browsing UI remain to be built. It should summarize music and radio separately, including listening time, top tracks, artists, albums, genres, radio airplays and favorite stations. Radio airplay metadata must never inflate personal music rankings or generated music playlists.
10. Extend local track metadata (artist, album, genre and duration) and playback-session measurement so statistics are based on reliable metadata and actual listening time rather than estimates. Year-bounded queries keep archived recaps isolated from later listening activity. Keep per-profile data local by default; synchronization remains opt-in and limited to home network or VPN.

## Smart assistant integration scope

Google Home and Amazon Alexa are planned integrations, not implemented features yet. A shared internal control interface should keep assistant-specific adapters separate from the player and app navigation logic. Only explicitly supported EntenMusic commands should be exposed. Assistant availability and speaker-transfer capabilities depend on each platform's supported APIs, device compatibility and account setup; they must be validated before promising individual commands.

## Privacy and content rules

- Keep personal listening data local by default and make sync/backup behavior explicit.
- User age profiles may filter app-displayed content, but must never bypass provider age restrictions or age verification.
