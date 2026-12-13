# AI Ente

Stufe 1 ist der Regelmotor im Modul `:ai`. Er läuft ohne Sprachmodell und ohne Netz, wenn die
Songkandidaten da sind. Stufe 2 (lokales Sprachmodell) und Stufe 3 (Online-Modus) sind
**noch nicht begonnen**.

## Prinzip

Die KI erfindet keine Songs. Sie wählt nur unter Songs, die eine Quelle (`CandidateSource`)
liefert, und schreibt nichts ins Konto. Reine Regeln, gleiche Eingabe gibt gleiches Ergebnis.

## Was Stufe 1 kann (Code und Tests im Repo)

| Baustein | Inhalt |
|---|---|
| `TasteProfile` | Geschmack nur aus den eigenen Hördaten; ältere Hörvorgänge zählen weniger (Halbwertszeit 30 Tage); übersprungene Songs zählen nicht |
| `SimilarityLevel` | Sehr ähnlich, Gleicher Künstler, Ausgewogen (Standard), Mehr entdecken |
| `Recommender` | Auswahl mit Anteil unbekannter Künstler, Obergrenze je Künstler, Ausschluss von Duplikaten, abgelehnten und gehörten Songs (je nach Stufe), ehrliche Fehlmenge |
| `PlaylistSuggester` | 8 Vorschläge am Playlist-Ende (Standard), Ablehnen und Ersetzen, nichts wird automatisch übernommen, Duplikatregel mit der Meldung „Dieser Song ist bereits in deiner Playlist.“ |
| `AutoPlaylistBuilder` | Woche (min. 25, bis 50), Monat (100), Jahr (150), jeweils „eigene“ und „Alternative“ |

Auto-Playlists werden nie aufgefüllt. Fehlen Titel, zeigt `AutoPlaylist.shortfall` die Lücke,
und die App muss sie anzeigen.

## Annahmen

- **„Alternative“** heißt hier: Songs, die zu den Favoriten des Zeitraums passen und die der Nutzer
  noch nie gehört hat. Die Bedeutung stand nicht im Auftrag, bitte korrigieren, falls anders gemeint.
- **Hörvorgänge:** Die Datenbank liefert pro Wiedergabe in der Listenansicht keine Spielzeit. Der
  Adapter (`AiMappers.kt`) zählt jede als vollständig gehört. Überspringen wird erst erkannt, wenn
  die Spielzeit angebunden ist.
- **Genres:** YouTube Music liefert für einen Song kein Genre. Genre-Auswahl kommt später über die
  Stimmungs- und Genre-Seiten von YouTube Music, nicht aus dem Hörprofil.
- **Ähnlichkeitseinstellung pro Konto:** Gespeichert in `EnteSettings` je Konto-ID. Ohne Konto gilt
  ein gemeinsamer Eintrag „none“. Nicht auf einem Gerät geprüft.

## Offen

Gleicher-Künstler-Quelle mit Künstlerseite statt Suche, Stufe 3 (Online). Die Oberfläche
(`EnteScreen`) ist gebaut, aber nur kompiliert und nicht auf einem Gerät gesehen. Radio wird nicht
aufgezeichnet und fließt deshalb nicht in Statistik und Empfehlungen ein.

## Sprachmodell

Seit 13.12.2026 ist Googles Gemini-API die einzige KI, das Gerätemodell (Gemini Nano) ist entfernt.
Alles dazu in `docs/AI_ARCHITECTURE.md`. „Frag die Ente“ wandelt einen Wunsch in Suchanfragen bei
YouTube Music um und die Ente antwortet kurz; ohne Schlüssel oder bei einem Fehler wird der Wunsch
so gesucht, wie er geschrieben wurde, mit einem festen Text (`fallbackReply`).

## Rückblick (Slideshow)

Zu Woche, Monat und Jahr zeigt die Ente einen kleinen Rückblick als Slideshow (`ListeningRecap`,
`RecapScreen`): gehörte Minuten und Wiedergaben (mit Vergleich zum gleich langen Zeitraum davor),
verschiedene Songs und Künstler, meistgespielter Titel, Lieblingssongs und -künstler, neu entdeckte
Künstler, Tage mit Musik und der stärkste Tag. Er läuft alle 5 Sekunden von allein weiter, mit
Pause, Zurück und Weiter. Zu sehen ist er nach jeder angelegten Playlist über „Rückblick ansehen“ und
jederzeit über den Knopf „Rückblick“ neben dem Zeitraum. Gezählt wird nur das eigene Hören in dieser
App, übersprungene Songs und Radio zählen nicht. „Neu“ heißt: vorher nie gehört, soweit die
Hörhistorie reicht (bis zu 10 Jahre). Monat sind 30 und Jahr 365 Tage rückwärts ab jetzt, keine
Kalendermonate oder -jahre. Rechnung und Seitenauswahl sind getestet, das Aussehen nicht auf einem
Gerät. Kein Teilen als Bild, keine Musik zur Show.

## Online-Stufe (Gemini)

Siehe `docs/AI_ARCHITECTURE.md` (Modelle, KI-Modus, Schlüssel, Fehler). Standardmäßig aus, eigener
Schlüssel, nur WLAN voreingestellt, der Wunsch und die Titel der gefundenen Songs gehen an Google.
