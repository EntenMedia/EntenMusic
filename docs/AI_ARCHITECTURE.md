# KI-Architektur

Stand 13.12.2026. Die einzige KI der App ist **Googles Gemini-API**. Es gibt kein Gerätemodell
(Gemini Nano / ML Kit GenAI) und keinen zweiten Anbieter mehr; ohne Schlüssel arbeitet die Ente nur
mit ihrem Regelmotor (`:ai`, Stufe 1), der nie ein Modell braucht.

## Modelle

| Name | Rolle |
|---|---|
| `gemini-3.8-flash` | Qualität und Analyse |
| `gemini-3.5-flash-lite` | schnell und günstig |

Beide Namen wurden am 13.12.2026 gegen die Modellliste von ai.google.dev geprüft (beide „Stable“).
Sie stehen nur in `ai/.../AiModels.kt` (`GeminiModels`). Ändert Google sie, ist das die einzige Stelle.

## Aufbau

- `ai/.../AiModels.kt`: `AiMode`, `AiTask`, `getModelForTask(task, mode)`. Reines Kotlin, mit Tests.
- `app/.../ente/CloudAiSettings.kt`: gespeicherte Einstellungen (an/aus, Schlüssel, KI-Modus, nur WLAN).
- `app/.../ente/GeminiService.kt`: **die eine Tür zu Gemini** (`generate(prompt, task)`), Fehlerarten
  (`AiErrorKind`), Anfrage- und Antwortformat. Kein anderer Code nennt ein Modell oder spricht mit Google.
- `app/.../ente/EnteLanguageModel.kt`: die Schnittstelle, die `EnteViewModel` sieht.
- `app/.../ente/LibraryPlaylist.kt`: Prompt und Prüfung für Playlists aus den eigenen Songs.
- `app/.../ente/CloudAiScreen.kt`, `AiTexts.kt`: Einstellungsseite und Meldungen.

## KI-Modus

Einstellungen › **KI-Modus (Gemini)**. Gespeichert (SharedPreferences `cloud_ai`, nicht im Backup).

| Modus | Wirkung |
|---|---|
| **Automatisch (Smart-Mix)**, Standard | je Aufgabe das passende Modell, siehe unten |
| **Maximale Qualität** | immer `gemini-3.8-flash` |
| **Sparmodus** | immer `gemini-3.5-flash-lite` |

## Aufgaben und Modelle im Smart-Mix

| `AiTask` | Modell | Im Code angebunden? |
|---|---|---|
| `NATURAL_LANGUAGE_SEARCH` (Wunsch → Suchbegriffe) | flash | **ja**, „Frag die Ente“ |
| `SHORT_SUMMARY` (kurze Antwort der Ente) | flash-lite | **ja**, „Frag die Ente“ |
| `PLAYLIST_GENERATION` | flash | Prompt und Prüfung fertig (`LibraryPlaylist`), **noch keine Oberfläche** |
| `LISTENING_ANALYSIS`, `RECOMMENDATION` | flash | noch nicht: Analyse und Empfehlungen sind Regelmotor (kein Modell) |
| `TITLE_OR_DESCRIPTION`, `TAGS_OR_MOODS`, `SEARCH_TERM_NORMALIZATION` | flash-lite | noch nicht angebunden |

Die nicht angebundenen Aufgaben sind in `AiTask` und im Router schon festgelegt, damit eine spätere
Anbindung nur noch `generate(prompt, AiTask.X)` aufruft.

## Keine erfundenen Songs

- Der Regelmotor wählt Songs nur aus Kandidaten einer Quelle; das Modell formuliert nur.
- Bekommt das Modell eine Songliste (`LibraryPlaylist.prompt`), darf es nur Ids daraus nennen. Der Prompt
  sagt es, und `LibraryPlaylist.parse` setzt es durch: unbekannte und doppelte Ids werden verworfen,
  ein Ergebnis ohne einen einzigen echten Song ist ungültig.

## Fehler

`GeminiException(kind)` mit `AiErrorKind`: kein Schlüssel, Schlüssel abgelehnt (400 „API key“, 401, 403),
**Limit erreicht (429, mit Hinweis auf den Sparmodus für das Gratis-Kontingent)**, Modell unbekannt (404),
offline, Serverfehler (5xx), sonst. Die Texte stehen in `strings.xml` (`ai_error_*`). Beim Wunsch zeigt
die Ente den Grund und sucht den Wunsch trotzdem so, wie er geschrieben wurde.

## Schlüssel (`GEMINI_API_KEY`)

Der Schlüssel ist der **eigene des Nutzers** und wird in der App eingetragen (Einstellungen › KI-Modus).
Er steht nie im Quelltext und nicht in der APK: das Repository ist öffentlich und die Debug-APK liegt
öffentlich, ein beim Bauen eingebauter Schlüssel wäre für alle auslesbar. Eine Umgebungsvariable
`GEMINI_API_KEY` liest die App deshalb bewusst nicht.

## Was nicht getestet ist

Format, Modellwahl, Fehlerzuordnung und die ID-Prüfung laufen als Tests in CI. **Ein echter Aufruf bei
Google und die Oberfläche auf einem Gerät sind nicht getestet** (kein Schlüssel in der Entwicklungsumgebung).
