# EntenMusic

Android-Musik-App mit YouTube- und YouTube-Music-Anbindung auf Basis des Kreate-Moduls.
Geplant für Smartphone, Tablet, Android TV, Google TV und Android Auto.

**Stand: Gerüst, Kreate-Module, AI-Ente-Regelmotor (Stufe 1) und YouTube-Anmeldung bauen und
testen in GitHub Actions grün, aber nichts davon lief bisher auf einem Gerät.** Siehe `docs/FEATURE_STATUS.md` für den ehrlichen Stand jeder Funktion.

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
- `docs/AI_ARCHITECTURE.md`: KI (Gemini), Modelle, KI-Modus, Schlüssel
- `CHANGELOG.md`: Änderungen
- `NOTICE.md`: Herkunft und Lizenz (GPL-3.0-or-later)
