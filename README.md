# EntenMusic

EntenMusic is an Android music app foundation for phones, tablets, Android TV, Google TV and Android Auto.

## Current implementation

- Kotlin with AGP built-in Kotlin support, Jetpack Compose and Material 3.
- AndroidX Media3 / ExoPlayer playback foundation.
- Initial navigation: Start, Bibliothek, Playlists and Profil.
- Local audio selection through Android's Storage Access Framework.
- GitHub Actions builds debug APKs and diagnostic-log artifacts.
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
