# EntenMusic

EntenMusic is an Android music app foundation for phones, tablets, Android TV, Google TV and Android Auto.

## Current implementation

- Kotlin, Jetpack Compose and Material 3.
- AndroidX Media3 / ExoPlayer playback foundation.
- Initial navigation: Start, Bibliothek, Playlists and Profil.
- Local audio selection through Android's Storage Access Framework (no broad storage permission required).
- GitHub Actions build with APK and diagnostic-log artifacts.

## Technical identifiers

- Application ID / namespace: `de.entenmedia.entenmusic`
- Minimum Android version: Android 8.0 (API 26)
- Compile / target SDK: 35
- Java: 17

## Build

The GitHub Actions workflow builds the debug APK:

```bash
gradle :app:assembleDebug
```

## Signing

Release signing must use a private keystore stored as GitHub Actions secrets. Never commit the keystore or passwords to this repository. A stable release signing key must be retained for all future updates.

## Roadmap

1. Playback service and Android Auto media session.
2. Persistent library, playlists and user profiles.
3. Listening history, preferences and backup.
4. YouTube/provider integration that respects provider terms, account restrictions and age gates.
5. AI discovery and generated playlists.
6. Crossfade, gapless playback, loudness normalization, sleep timer, widgets and alarm.
7. Form-factor adaptation for phones, tablets, Android TV and Google TV.

## Privacy and content rules

- Keep personal listening data local by default and make sync/backup behavior explicit.
- User age profiles may filter app-displayed content, but must never bypass provider age restrictions or age verification.
