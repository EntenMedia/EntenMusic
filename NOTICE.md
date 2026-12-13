# Herkunft und Lizenz

EntenMusic steht unter der **GNU General Public License v3.0 oder später** (siehe `LICENSE`).

## Übernommener Code

Die Module `model`, `preferences`, `database`, `provider` und (seit 10.12.2026) `lyrics` stammen aus
[Kreate](https://github.com/knighthat/Kreate) (Branch `kreate3`, Copyright (C) 2026 KnightHat,
GPL-3.0-or-later) und sind **unverändert übernommen**: gleiche Pakete (`me.knighthat.kreate3.*`),
gleiche Copyright-Köpfe. Das ist Absicht, siehe `docs/KREATE_INTEGRATION.md`.

Drei Dateien der App-Schicht sind aus Kreate abgeleitet und tragen den Vermerk
„Derived from Kreate":

- `app/.../AppRestart.kt`
- `app/.../ProfileUserSync.kt`
- `app/.../logging/Redaction.kt`

Kreate selbst nennt als Grundlage RiMusic und ViMusic, und der Provider-Code verweist an
einzelnen Stellen auf NewPipe und Metrolist (beide GPL-3.0). Diese Hinweise stehen in den
Quelldateien und müssen erhalten bleiben.

## Folgen der GPL für EntenMusic

- Jede veröffentlichte APK muss mit dem passenden Quellcode erhältlich sein.
- Der Quellcode von EntenMusic bleibt unter GPL-3.0-or-later.
- Eigene Dateien (`de.entenmusic.*`) tragen den EntenMusic-Kopf.

Dies ist keine Rechtsberatung.

## Fremdabhängigkeit

YouTube und YouTube Music laufen über die Bibliothek `innertubex` (MetrolistGroup), die nur
auf JitPack veröffentlicht wird. Die Repositories dafür sind in `settings.gradle.kts` auf genau
diese Gruppen beschränkt.

- Module `shazam` (Songerkennung): unverändert aus Kreate (GPL-3.0-or-later) übernommen; `recognition/SongRecognizer.kt` und `ShazamSongRecognizer.kt` daraus angepasst.

## Schriften

Im App-Paket liegen sechs Schriften unter der SIL Open Font License 1.1 (Lizenztext je Schrift in
`app/src/main/assets/licenses/`): Inter (The Inter Project Authors), Space Grotesk (The Space Grotesk
Project Authors), Poppins (The Poppins Project Authors), Nunito (The Nunito Project Authors),
JetBrains Mono (The JetBrains Mono Project Authors) und Caveat (The Caveat Project Authors).
Quelle: github.com/google/fonts, Ordner `ofl/`. Die Schriftdateien sind unverändert.
