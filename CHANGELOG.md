# Changelog

## 13.12.2026: Gemini als einzige KI

- Gemini-API ist die einzige KI. Entfernt: Gemini Nano über ML Kit GenAI (`GeminiNanoModel`, Abhängigkeit
  `genai-prompt`), `FallbackLanguageModel`, der Modell-Download in der Ente, das frei wählbare Modellfeld.
- Neu: `AiModels.kt` mit `getModelForTask`, Modelle `gemini-3.8-flash` und `gemini-3.5-flash-lite`.
- Neu: Einstellung **KI-Modus** (Automatisch/Smart-Mix als Standard, Maximale Qualität, Sparmodus).
- Neu: Fehlermeldungen je Ursache, bei Limit (429) mit Hinweis auf den Sparmodus; Ladehinweis beim Test.
- Neu: `LibraryPlaylist` (Playlist als JSON aus eigenen Songs, nur vorhandene Ids; noch ohne Oberfläche).
- Doku: `docs/AI_ARCHITECTURE.md`, Hinweise in `docs/AI_ENTE.md`.
- Der Schlüssel bleibt Eingabe des Nutzers (nicht in der APK).

## 13.12.2026: eigene Schriften

- Sechs Schriften im App-Paket: Inter, Space Grotesk, Poppins, Nunito, JetBrains Mono, Caveat (SIL OFL 1.1,
  Lizenzen in `NOTICE.md` und `app/src/main/assets/licenses/`). Die alten System-Familien Serifen, Festbreite
  und Schreibschrift sind weg; wer sie gewählt hatte, bekommt die Systemschrift.
- Gilt für die ganze App und die Songtext-Schrift. Nicht auf einem Gerät angesehen.

## 13.12.2026: Suche robuster

- YouTube-Suche: findet sie nichts, wird sie dreimal anders versucht (Zeilen irgendwo in der Antwort suchen,
  als Besucher ohne Anmeldung, ohne Filter) und die Ursache steht im Debug-Log unter „Search“.
