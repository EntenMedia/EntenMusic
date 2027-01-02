# Changelog

## Unveröffentlicht
- Gestensteuerung auf dem Cover: rechts nächster Song, links voriger, hoch und runter wie bisher, dazu doppelt tippen und lange drücken. Unter Einstellungen, Wiedergabe, Gestensteuerung frei belegbar und einzeln abschaltbar
- Fahrmodus mit großen Tasten, eingeschaltetem Bildschirm und Sprachwunsch
- "Warum dieser Song?" im Player, aus den eigenen Hördaten
- Ente versteht Alltagsbefehle ohne Schlüssel, zum Beispiel "Spiel was Ruhiges", und spielt das Ergebnis sofort
- Die Gesteneinstellungen sind jetzt Teil der Sicherung (je Profil).
- Anzahlangaben stimmen auch bei 1 („1 Song“ statt „1 Songs“).
- Alte Lint-Warnungen in Code und Ressourcen behoben.

## Version 1.0.3
- In Playlists und smarten Playlists stehen Titel und Künstler des laufenden Songs in der Akzentfarbe

## Version 1.0.1
- Fix: Neu berechnete Empfehlungen erscheinen auch auf der Hauptseite
- Fix: Überblendung bleibt gleich laut; der alte Song läuft weiter, während der nächste lädt, mit Verstärker und Equalizer

## Version 1.0

## 25.12.2026
- Ente: veraltete Hinweise auf ein Sprachmodell auf dem Gerät entfernt
- Einstellungen, "Daten und Sicherung": eigene Karte "Profil" zum Ändern deines Namens
- Fix: Nach Unterseiten (z. B. Backup) öffnet sich in den Einstellungen wieder derselbe Bereich
- Info: neuer Punkt Spotify (Playlists als CSV exportieren) mit Links zu Exportify, Chosic und TuneMyMusic.
- Debug-Log vollstaendig entfernt.
- Akku: Die Lautstaerke fuer die Wellenform wird nur noch gemessen, wenn der Fortschritt als Balken oder Welle angezeigt wird.
- Einstellungen: Zurueck aus einer Unterseite zeigt wieder den zuletzt geoeffneten Bereich.

## 24.12.2026
- Einstellungen neu aufgebaut: sechs Bereiche (Tablet zweispaltig), jeder Dienst als eine Karte mit Status; Discord ausgeblendet bis zu einem spaeteren Update.
- Tablet: Die linke Leiste gibt es nur noch in den Einstellungen (Profile jetzt darin); die Hauptseite hat die Leiste unten. Fernseher unveraendert.
- Texte: "Ente" statt KI-/Gemini-Bezeichnungen, ausser wo der Hinweis noetig ist (Datenschutz, Schluessel).
- Smartwatch: Play, Pause, Vor und Zurueck werden auch von nicht als vertrauenswuerdig erkannten Apps (z. B. Mi Fitness) angenommen.
- Ente: "Neu laden" zeigt andere Empfehlungen statt derselben.
- Wochenrueckblick: Genres auch dann, wenn die Kuenstler der Woche keine Tags haben (Rueckgriff auf die Favoriten).
- ListenBrainz-Anmeldeassistent im Info-Bereich: Konto anlegen, anmelden, Token wird automatisch uebernommen und geprueft.
- Assistent: Scrobbeln laesst sich nach der Uebernahme gleich einschalten; Info-Texte erklaeren den Assistenten und nennen die richtigen Wege in den Einstellungen.
- Rueckblick: die Genres kommen ohne ListenBrainz-Genres aus den MusicBrainz-Tags der in der App meistgehoerten Kuenstler.
- Rueckblick: ListenBrainz-Abfragen senden jetzt immer den Token (Fehler 401 bei Hits und Genres); Kuenstler wie "A, B" werden ueber den ersten Namen gefunden.
- Player: Tipp auf den Kuenstlernamen oeffnet die Kuenstlerseite.
- Bibliothek Kuenstler: fehlende Bilder werden nachgeladen.
- Radio und Charts zeigen die untere Navigationsleiste.
- "Info: Schluessel und Zugaenge" ist ein eigener Punkt in den Einstellungen unter App.

## 22.12.2026
- Radio-Widget: Tipp auf Logo oder Name oeffnet eine Senderauswahl (gespeicherte Sender, Favoriten zuerst); ohne gespeicherte Sender oeffnet Play/Zurueck/Weiter die App mit Hinweis statt nichts zu tun. Info-Text erklaert, was MusicBrainz ist.

## 16.12.2026
- Ueber EntenMusic: neuer Bereich "Info: Schluessel und Zugaenge" mit aufklappbaren Erklaerungen zu Gemini-Schluessel, ListenBrainz-Token, Discord (noch nicht verfuegbar), OpenSubsonic-Server und Backup-Passwort: wozu, was es freischaltet, Schritt-fuer-Schritt, Kosten, mit Links zu den Seiten.
- Neue Widgets: Player klein (2x2: Cover, Titel, Zurueck, Pause, Weiter), Playlists gross (Liste deiner Playlists, antippen spielt sie ab) und Radio (2x2: Senderlogo und -name, Sender davor und danach, Wiedergabe oder Pause; wechselt zwischen den Favoriten, ohne Favoriten zwischen allen gespeicherten Sendern).
- Testbuild ist jetzt die signierte APK mit Debug-Log (Pre-Release "test-latest"), sie aktualisiert die installierte App ohne Neuinstallation und ohne Verlust der Einstellungen. Die Debug-APK wird nicht mehr veroeffentlicht. Das Debug-Log liegt dafuer uebergangsweise im Hauptquelltext und ist in jeder APK.
- Rueckblick: Hits der Lieblingskuenstler: ein Kuenstler, der fehlschlaegt, bricht die anderen nicht mehr ab; im Debug-Log steht, woran es liegt.
- Bibliothek: Alben und Kuenstler der Songs in der Bibliothek erscheinen jetzt auch ohne YouTube-Konto in den Listen (beim Oeffnen der Bibliothek werden sie eingetragen).
- Radio: Knopf "Liste aktualisieren" fragt das Verzeichnis mit den gewaehlten Filtern neu ab.
- Einstellungen, Wiedergabe: auf Xiaomi, Redmi und POCO (HyperOS) Knoepfe, die Autostart und den Akku-Modus der App oeffnen, dazu ein Hinweis, damit die Musik bei ausgeschaltetem Display weiterlaeuft.
- Lautstaerke-Verstaerkung ueber das Geraetemaximum wieder da: sie wirkt jetzt direkt im Klang (mit weichem Begrenzer gegen Verzerren) und haengt nicht mehr vom System-Effekt ab, den manche Geraete ignorieren.
- YouTube-Anmeldung bleibt laenger bestehen: Was Google an der Sitzung erneuert (Set-Cookie), uebernimmt die App jetzt, bisher blieb die Sitzung starr und lief nach einer Weile ab.
- Rueckblick: Hits und Genres funktionieren auch ohne ListenBrainz-IDs (YouTube-Scrobbles): Kuenstler werden ueber MusicBrainz per Name gesucht, Genres aus deren Tags berechnet.
- Neues App-Symbol: die goldene Ente als adaptives Icon (Vordergrund mit Sicherheitsrand, dunkler Hintergrund mit blauem Schimmer, rundes Icon, Themen-Icon), dazu die Bilder fuer aeltere Android-Versionen.
- Bibliothek: Alben und Kuenstler lassen sich auch ohne YouTube-Anmeldung hinzufuegen ("Zur Bibliothek hinzufuegen" auf der Album- und Kuenstlerseite); die Kacheln Alben, Kuenstler und Playlists zaehlen live mit. Einstellungen zeigen die untere Leiste, Rueckblick-Tageszeit zeigt Stundenzahlen, Offline: ohne Internet bleibt der Player nach zwei Fehlversuchen stehen.
- Das GitHub-Projekt heisst jetzt EntenMusic (vorher EntenMusic1): Update-Pruefung und Kennungen der Anfragen zeigen auf den neuen Namen.
- Fixes aus Testliste 4: Schalter fuer Scrobbling, Discord, Offline-Modus und Ente-Wochenrueckblick zeigen immer den gespeicherten Stand, Scrobbling wartet beim Start auf die geladenen Einstellungen. Offline-Modus: nach zwei nicht geladenen Songs bleibt der Player stehen und zeigt sofort die Meldung. "Weiterspielen bei ausgeschaltetem Display erlauben" ist ein Schalter, der an und aus geht (aus oeffnet die Systemliste).
- Neues Enten-Icon: App-Symbol (auch als Themen-Icon), Reiter und Kachel "Ente" und "Ente fragen" im Songmenue nutzen die neue Ente.
- Release: Das Debug-Log steckt nur noch in der Debug-APK, die signierte Release-APK hat statt dessen leere Attrappen und baut ohne Sperre. Die Namen der Signatur-Secrets sind SIGNING_KEY_BASE64, KEY_STORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD.
- Wiedergabe: Einstellung "Weiterspielen erlauben" (Akkusparmodus uebergehen), damit der Player bei ausgeschaltetem Display nicht vom Handy beendet wird. Das Debug-Log zeigt jetzt, warum der Player pausiert (Audiofokus, Kopfhoerer, Fernsteuerung).
- Rückblick (mit ListenBrainz-Token): Folge "Aus welcher Zeit deine Musik kommt" (Jahrzehnte und Lieblingsjahr nach Erscheinungsjahr, für den Zeitraum) und Folge "Deine Genres" (meistgehörte Genres, gilt für alle Zeiträume).
- Energie: Der Player laedt in groesseren Schueben (60 bis 120 Sekunden voraus, Funkmodul wacht seltener auf), die Wellenform prueft bei ausgeschaltetem Bildschirm nur alle 5 Sekunden, der Verlauf zaehlt alle 5 statt 2 Sekunden, die Schallplatte dreht sich mit 20 statt bis zu 120 Bildern pro Sekunde und steht im Hintergrund still.
- Rückblick: Folge "Dein Künstler des Zeitraums" mit Vergleich zum Zeitraum davor.
- Rückblick: Folge "Entdeckungen" (neue Songs im Zeitraum, davon mehrmals gehört) und Teilen der angezeigten Folie als Bild.
- Rückblick: drei neue Folgen aus der eigenen Hörhistorie: Hörzeit (Tageszeit-Typ mit Balken über 24 Stunden), längste Serie (Tage in Folge) und Treue-Song (an den meisten verschiedenen Tagen gehört).
- Rückblick: zwei neue Folgen von ListenBrainz, nur mit eingetragenem und erkanntem Token: Hörverwandte (ähnlicher Geschmack) und die Hits der drei meistgehörten Künstler des Zeitraums (mit "Als Playlist speichern").
- Künstlerliste: Favoriten-Reihe, Wiedergabezahl und letztes Hören pro Künstler (aus dem Verlauf), Sortierung nach Meist gehört und Zuletzt gehört, Buchstabenleiste zum Springen.
- Der Gemini-Key liegt jetzt bei den verschlüsselten Secrets (vorher unverschlüsselt in einer eigenen Datei); ein vorhandener Key wird beim ersten Start umgezogen. Status in Konten und Schlüssel.
- Einstellungen neu geordnet: Daten und Profile, Konten und Schlüssel (YouTube, OpenSubsonic, Gemini, ListenBrainz, Discord, Backup-Passwort mit Status), Design und Anzeige, Wiedergabe, Ente, Quellen und Verbindungen, Speicher und Offline, App.
- Secrets (Tokens, Passwörter, Cookies) werden mit einem Schlüssel im Android-Keystore verschlüsselt gespeichert; alte Werte werden beim ersten Lesen automatisch umgeschrieben.
- CI: GitHub-Actions sind auf feste Commits gepinnt.
- Teilen aus der YouTube-App öffnet den Link in EntenMusic (Android 12+ zeigt unbestätigten Apps keine Link-Auswahl).
- Songmenü: Enten-Symbol bei "Ente fragen".
- Wünsche an die Ente: Mixe, Zusammenstellungen und überlange Videos werden aus den Treffern gefiltert.
- Ohne Internet bleibt der Player nach zwei Fehlern stehen und meldet es sofort, statt die ganze Warteschlange durchzuprobieren.
- Künstler: Suche und Sortierung (Name, Songs). Alben: neue Seite als Cover-Raster mit Suche und Sortierung (Name, Künstler, Jahr, Songs).
- Automatisches Backup in einen gewählten Ordner (verschlüsselt, Passwort in der App, behält die letzten 5).
- Wecker auch im Songmenü; Spracheingabe bei "Ente fragen"; Schalter "Alte Knopfreihe" unter Design.
- Bibliothek und Verlauf aktualisieren sich über ein Datenbank-Signal statt per Dauerabfrage.

- Navigation: Leiste unten (Start, Playlists, Bibliothek, Ente), Bibliothek als Kacheln mit Zählern, Suche oben, Künstler-Ansicht, Wecker-Kachel; die alte Knopfreihe ist per Einstellung wieder da.
- Discord: Speichern- und Test-Button für den Token, Risiko-Dialog beim Einschalten.
- Links von youtube.com und youtu.be werden erkannt und von Android angeboten.
- Offline: Hinweis statt Fehlercode; Überblenden auch in den Einstellungen.
- Wecker: Knopf auf der Startseite, im Player wählbar, Einschlafen-Timer im Wecker.
- Playlist: Doppelte entfernen, Sortierung übernehmen, in andere Playlist übernehmen; ListenBrainz-Top-Songs als Playlist.
- Songtexte im Vollbild; Ente zu diesem Song mit Album, Länge und Hörverhalten; Rückblick-Schleife behoben.
- Android Auto: Ordner „Mag ich“. Über EntenMusic mit Dank und Spendenlinks an Kreate.
- Ungenutzte Texte und Klassen entfernt.

## 15.12.2026
- Startseite: die Startseite von YouTube Music lädt bis zu zwei weitere Teile nach (mehr Reihen, zum Beispiel Zurzeit angesagt).
- Design-Auswahl (inklusive Nacht-Neon) jetzt auch in Einstellungen, Aussehen; Startseite: Angesagte Songs aus der ersten Chart-Playlist, Neue Alben mit Ersatzanzeige und Log der Seitenelemente.
- Startseite: Neue Alben und Angesagte Songs fehlten, weil ihre Anfragen hinter den vielen Suchen der Saison-Reihen warteten und in die Zeitgrenze liefen. Sie starten jetzt zuerst, die Zeitgrenze je Quelle ist 30 s, bis zu 10 gleichzeitige Anfragen je Server. Keine Endlosabfrage: jede Quelle läuft genau einmal pro Laden.
- Chromecast: das Cover (bei YouTube-Songs das Bild des Videos) und der Albumname gehen jetzt mit an den Fernseher.
- Neues Design "Nacht-Neon" (Profil, Design): fast schwarz mit einer neongrünen Akzentfarbe; die Auswahl setzt auch die Schrift Space Grotesk und die Balken als Fortschrittsanzeige im Player.
- ListenBrainz: im Bereich der Ente Top-Künstler, -Songs und -Alben (Woche, Monat, Jahr, gesamt) und "Zuletzt gehört"; Antippen sucht und spielt den Eintrag. Der Benutzername kommt vom Token aus den Einstellungen. Empfehlungen fehlen (ListenBrainz liefert dort nur IDs).
- Energie: Bibliothek und Verlauf lesen die Datenbank nur noch, solange die App sichtbar ist (vorher auch im Hintergrund alle 2 bis 2,5 s); die Wellenform wird bei ausgeschaltetem Bildschirm nicht mehr aufgezeichnet; HTTP/2-Pings der Verbindungen alle 45 s statt 15 s.
- Startseite: gesperrte Songs (Daumen runter) fehlen in den Reihen und bei Angesagte Songs. Knopf "Link aus der Zwischenablage öffnen" (YouTube-Music-Link kopieren, in der App öffnen), weil Chrome die App nicht von selbst anbietet.
- Startseite: Neue Alben, Angesagte Songs und die Startseite von YouTube Music laden unabhängig voneinander mit eigener Zeitgrenze (15 s); das "Lade Empfehlungen" endet spätestens nach 18 s. Zeiten und Fehler stehen im Debug-Log (Tag "Home").
- Widget: Cover, "Als Nächstes", größenveränderbar. Playlist teilen (CSV). Ente: Playlist der Woche (Schalter, beim ersten Öffnen der Ente in der Woche) und "Ente zu diesem Song fragen" im Songmenü.

## 14.12.2026 (Abend, Fehlerkorrekturen und Paket A)
- Album speichern legt das Album an (Alben-Ansicht); Playlist-Namen nehmen den Titel der Seite; Geräte-Songs werden einzeln aufgenommen, Fehler werden angezeigt; "Auf dem Gerät" enthält Musikdateien.
- Ente: bis zu 50 Titel durch mehrere Suchen; Discord-Status live mit Fehlercode; Speicherübersicht als Tabelle mit freiem Platz.
- Klang pro Ausgabegerät, Lyrics-Versatz pro Song, Wecker langsam lauter.

## 14.12.2026 (Rückstand)
- Bild-in-Bild: Knöpfe Zurück, Pause/Play, Weiter im kleinen Fenster.
- Downloads: ein fehlgeschlagener Song wird zweimal nach kurzer Wartezeit erneut versucht.

## 14.12.2026 (Offline-Modus)
- Offline-Modus (Einstellungen > Speicher): keine Netzanfragen, nur Downloads und Geräte-Musik spielen, Startseite zeigt Hinweis. Ungetestet.

## 14.12.2026 (Geräte-Musik)
- Musik auf dem Gerät: Schalter, der die Dateien dauerhaft in die Bibliothek aufnimmt.

## 14.12.2026 (Einstellungen-Suche)
- Einstellungen: Suchfeld, das die Themen nach Namen filtert.

## 14.12.2026 (Startseite)
- Startseite: Zeitlimits gegen endloses Laden der Empfehlungen; Charts als Liste, wenn keine Einzelsongs kommen.

## 14.12.2026 (Testergebnisse)
- Bibliothek: Alben-Ansicht; Künstler- und Albumseite: Playlist heißt wie Künstler bzw. "Künstler - Album"; Künstlerbild; "Auf dem Gerät" liest Downloads frisch; Ente-Wünsche ohne Pro-Künstler-Grenze (50 Titel).

## 14.12.2026 (Überblenden)
- Überblenden: kurzer zweiter Player nur für die Dauer der Überblendung (Einstellung Überblenden 3/6/10 s, Standard aus). Ungetestet.

## 14.12.2026 (Discord)
- Discord-Status "Hört EntenMusic" über das Gateway mit dem eigenen Token (aus, mit ToS-Warnung). Ungetestet.

## 14.12.2026 (Chromecast)
- Chromecast: Cast-Symbol im Player, Geräteauswahl, die Wiedergabe läuft dann auf dem Cast-Gerät (Telefon-Player läuft stumm mit). Ungetestet.

## 14.12.2026 (Nachtrag)
- Verlauf: Export als CSV (Zeitpunkt, Titel, Interpreten, Album, Quelle, Video-ID, Link) oben rechts im Verlauf.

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

## 13.12.2026: Bibliothek, Verlauf sofort

- **Bibliothek** ist jetzt eine eigene Seite (erster Punkt der Startseite): alle Songs, oben das Suchfeld,
  Sortierung nach Titel, Künstler, Album und Länge, Anzahl. Sie liest alle 2,5 Sekunden neu. „Bibliothek durchsuchen“ gibt es nicht mehr.
- Ursache der Verzögerung: Songs, die in eine Playlist oder per Import kamen, wurden nur gespeichert, aber
  erst beim Hören (oder beim Öffnen von Verlauf und Ente) in die Bibliothek aufgenommen. Jetzt gleich beim Speichern.
- **Hörverlauf:** ein Song steht im Verlauf, sobald er 10 Sekunden gespielt hat (nicht erst am Ende); seine Zeit wird
  alle 15 Sekunden nachgeführt. Die Seite liest alle 2 Sekunden neu (vorher nur beim ersten Öffnen).

## 13.12.2026: Smart-Playlists aus Bibliothek und Gerät, Mag ich nicht

- Neue Smart-Playlists „Bibliotheks-Mix“ und „Mix vom Gerät“; Musikdateien vom Gerät kommen dabei in die Bibliothek
  und spielen auch aus einer Playlist.
- „Als Playlist speichern“ auf der Bibliothek (auch für das Suchergebnis) und auf „Songs auf dem Gerät“.
- „Mag ich nicht“ überspringt den laufenden Song erst nach 5 Sekunden; ein zweiter Tipp nimmt es zurück.
  Das Symbol ist jetzt ein Daumen nach unten (App und Benachrichtigung), das Herz bleibt für Favoriten.

- Künstlerseite: 5 Top-Songs und 5 Top-Alben mit "Mehr anzeigen"; Warteschlange mit Covern und "Zu Playlist hinzufügen"; Scrobbling zeigt die Antwort des Servers im Test.

- 14.12.: Ente mit bis zu 50 Titeln, Playlist daraus und Spracheingabe (auch in der Suche und auf der Startseite); Verlauf zählt Pause und Weiterhören als einen Eintrag; Songtext mit Versatz-Knöpfen; Playlist aus Künstler- und Albumseite; Scrobble-Token wird beim Start sicher gelesen; Lautstärke-Verstärkung bis 300 % im Tempo-Dialog; "Mag ich" als eigene Liste; Startseite mit Neue Alben und Angesagte Songs; Einstellungen in Oberkategorien.
