# EntenMusic

Android-Musik-App mit YouTube- und YouTube-Music-Anbindung auf Basis der Kreate-Module.

Die APK gibt es unter [Releases](https://github.com/EntenMedia/EntenMusic/releases). Was die App kann,
steht in `docs/RELEASE_NOTES.md`. Entwickelt und auf einem Android-Tablet getestet; Android TV und
Android Auto sind nicht auf Geräten getestet.

## Bauen

Voraussetzung: JDK 21, Android SDK 37, Internet (JitPack, Google Maven, Maven Central).

```
./gradlew test lint assembleDebug
```

Die APK liegt dann in `app/build/outputs/apk/debug/`. In GitHub Actions läuft dasselbe
(`.github/workflows/ci.yml`). Eine signierte Release-APK baut `release.yml` bei einem Tag `v*`,
die vier Secrets stehen im Kopf der Datei.

## Dokumentation

- `docs/ARCHITECTURE.md`: Module und Entscheidungen
- `docs/KREATE_INTEGRATION.md`: was aus Kreate kam, was nicht, offene Punkte
- `docs/FEATURE_STATUS.md`: Funktionsstand
- `docs/AI_ARCHITECTURE.md`: Ente mit Gemini: Modelle, Einstellungen, Schlüssel
- `CHANGELOG.md`: Änderungen
- `NOTICE.md`: Herkunft und Lizenz (GPL-3.0-or-later)
