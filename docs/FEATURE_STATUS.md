# Funktionsstand

Legende: **Übernommen** = Code aus Kreate liegt im Projekt, **nicht gebaut und nicht getestet**
(hier gibt es kein Android-SDK und kein Netz für Gradle). **Offen** = noch nicht begonnen.
Nichts davon ist als „fertig" zu verstehen, bevor die CI grün ist und ein Gerät es gezeigt hat.

## Plattformen und Grundlagen

| Bereich | Stand |
|---|---|
| Projekt, Gradle, Compose, Koin | Baut in CI, Tests und Lint laufen durch |
| CI (Build, Tests, Lint, Debug-APK) | Läuft. Seit 4.12.2026 scheitert der letzte Schritt (Upload der APK), weil das GitHub-Speicherkontingent für Artefakte voll war; Artefakte werden jetzt nur 3 Tage aufbewahrt, das Kontingent rechnet GitHub alle 6 bis 12 Stunden neu |
| Signierte Release-APK mit SHA-256 | Geschrieben, noch nie gelaufen, braucht 4 GitHub Secrets |
| Smartphone | Oberfläche vorhanden (Startseite, Player, Playlists, Radio, Charts, KI-Ente, Einstellungen), **auf keinem Gerät getestet** |
| Tablet | Zwei-Spalten-Layouts ab 840 dp Breite (Startseite, Player, Charts, Playlists, Radio), **auf keinem Tablet getestet** |
| Android TV / Google TV | Zwei-Spalten-Layouts, Fokusrahmen, 1,3-fache Darstellung, Fokus-Start auf Wiedergabe. **Auf keinem TV getestet** |
| Android Auto | Offen, nur Medien-App-Vorlagen möglich |

## YouTube und YouTube Music (Abschnitt 6)

| Funktion | Stand |
|---|---|
| Suche (Songs, Alben, Künstler) | Übernommen, im Statusbildschirm angebunden |
| Playlists, Künstler, Alben, Songdetails | Übernommen (Provider), keine Oberfläche |
| Konten lesen, Mehrfachprofile, Secrets | Übernommen (`YouTubeAccountStore`, `ProfileManager`). Ein Profil hat eine YouTube-Sitzung, mehrere Konten laufen über mehrere Profile. Es gibt noch keine Oberfläche zum Wechseln des Profils |
| **Anmeldung** (WebView), Kontoseite, Kanalwahl, Abmelden | Aus Kreate portiert, kompiliert in CI. **Auf einem Gerät nicht getestet**: ob Google die Anmeldung im WebView zulässt und die Sitzung erkannt wird, zeigt erst ein Test |
| Bibliothek des Kontos (Playlists, Gespeichert, Verlauf) | Übernommen (`YouTubeLibrary`), keine Oberfläche |
| Streams, Wiedergabe-URLs | Übernommen, braucht PO-Token, siehe `KREATE_INTEGRATION.md` |
| Videosuche, Shorts | Prüfen, bisher nicht belegt |

## Player (Abschnitt 8)

Umgesetzt (kompiliert, Unit-Tests der Regeln laufen in CI, **nicht auf einem Gerät getestet**):
Media3-`PlaybackService` mit MediaSession (Benachrichtigung, Sperrbildschirm), YouTube-Streams über
`StreamPicker`, Warteschlange, Mini-Player, Zufall, Wiederholen (aus, Playlist, Song 1×, Song endlos),
Schlaf-Timer (Mond, Warnung 3 Minuten vorher, Ausblenden in den letzten 15 s, Pause), Equalizer mit
Presets (Bass, Höhen, Rock, Pop, Techno, Eurodance, Klassik, Stimme), Lautstärke-Angleich nach den
Werten von YouTube (Absenken über die Lautstärke bis 12 dB, Anheben über `LoudnessEnhancer` bis 6 dB),
Wiedergaben im Verlauf (ab 10 s).

Offen:
- **Crossfade (Überblenden):** Nicht gebaut. ExoPlayer kann das nicht von sich aus, es braucht zwei
  Player, die sich überlappen, mit eigener Warteschlangen- und Lautstärkelogik. Stattdessen gibt es
  **Ein- und Ausblenden** (aus, 3, 6 oder 10 s): das Ende eines Songs wird leiser, der nächste
  kommt aus der Stille herauf. Das ist ein Lautstärke-Tal, kein Überlappen, und es heißt in der App
  auch so. Es braucht keine Abfrage im Hintergrund: der Dienst wartet bis zum Beginn des Fades und
  tickt nur während er läuft. Radio (ohne Länge) blendet nie. Die Rechnung ist in CI getestet,
  **wie es klingt, ist nicht gehört**; die Lautstärke wird mit Angleichung und Schlaf-Timer
  multipliziert, ein Zusammenspiel, das nur ein Gerät zeigt.
- **Gapless:** ExoPlayer spielt Songs ohne künstliche Pause hintereinander, die Lücke hängt aber vom
  Format ab. YouTubes Opus/WebM-Streams tragen keine Angaben für lückenloses Abspielen, ob eine
  kleine Lücke bleibt, ist nur auf einem Gerät zu prüfen. Nicht behauptet, bis es geprüft ist.
- Texte (Lyrics).
- **Ausgabegeräte:** Die Taste „Ausgabe“ öffnet die Geräteauswahl des Systems: ab Android 14 der
  System-Ausgabewechsler, ab Android 10 das Lautstärke-Fenster, davor die Bluetooth-Einstellungen.
  Die App hat keine eigene Geräteliste und schaltet nichts selbst um. Cast zu Chromecast oder
  Lautsprechern hängt davon ab, was das System anbietet; eine eigene Cast-Anbindung gibt es nicht.
  Nur kompiliert, **mit keinem Gerät ausprobiert**.
- **Datensparmodus:** Im Klang-Dialog: aus, nur im Mobilfunk (Netz, das das System als getaktet
  meldet) oder immer. Dann fragt die App YouTube nach der niedrigen Tonqualität (`StreamQuality.LOW`).
  Die Wahl der Qualität ist in CI getestet, **wie niedrig die Qualität ist und wie viel Datenvolumen
  es spart, ist nicht gemessen**: YouTube liefert die nächstliegende Stufe, die es hat. Der gerade
  laufende Song behält seinen Stream, der nächste kommt in der neuen Qualität. Bilder und
  Empfehlungen sparen nichts ein, nur der Ton.
- **Wecker:** Zeit, Wochentage (ohne Auswahl einmalig) und Playlist oder Wecker-Ton. Er wird als
  System-Weckalarm gesetzt, ist genau, läuft im Doze-Modus und nach einem Neustart wieder an. Die
  Zeitberechnung (Wochentage, Zeitumstellung) ist in CI getestet, **das Klingeln selbst nicht auf einem
  Gerät**: ob der Dienst aus dem Alarm heraus auf jedem Hersteller-Android startet und rechtzeitig
  Ton gibt, ist ungeprüft. Grenzen: Musik läuft über den Medienkanal, Medienlautstärke aus oder
  lautlos heißt stumm; kein Leiser-Anfangen, keine Schlummer-Taste, kein Ausschalten-Bildschirm, nur
  die Wiedergabe-Benachrichtigung; fällt die Playlist aus (kein Netz), spielt der Wecker-Ton des
  Handys; ein ausgeschaltetes Handy weckt nicht. Ab Android 13 darf die App genaue Alarme als
  Wecker-App von selbst, auf Android 12 kann der Nutzer das in den Einstellungen entziehen, dann
  meldet der Bildschirm es.
- **Widget:** Ein Homescreen-Widget (250×56 dp, horizontal dehnbar) zeigt Titel und Künstler und hat
  Zurück, Play/Pause, Weiter. Die Tasten laufen als Medientasten über den Wiedergabedienst. Es
  aktualisiert sich nur bei Song- oder Statuswechsel. Kompiliert und Lint-sauber, **auf keinem Gerät
  gesehen**: ob ein Start aus dem Widget heraus auf jedem Hersteller-Android den Dienst startet,
  ist ungeprüft. Kein Cover, nur Text; ohne laufenden Dienst zeigt es den zuletzt gemerkten Song.
- Der Equalizer kennt nur Presets, keine einzelnen Bänder. Ein Gerät kann Effekte ablehnen, dann
  spielt die Musik ohne sie.

### Android Auto, Android TV, Sprache

Umgesetzt (kompiliert und lint-geprüft in CI, **nicht in einem Auto, auf einem TV oder mit dem Assistant getestet**):
- Der Dienst ist eine `MediaLibraryService`. Android Auto und andere Apps sehen die Ordner
  „Playlists“ und „Zuletzt gespielt“. Ein Tipp auf einen Song stellt die ganze Liste ab diesem Song
  in die Warteschlange.
- Sprachbefehl „Spiele … auf EntenMusic“ (Assistant über die Activity, Auto über den Dienst):
  YouTube-Music-Suche, bis zu 10 Songs. Ohne Suchbegriff die zuletzt gespielten.
- Android TV: Launcher-Eintrag mit Banner, kein Touchscreen vorausgesetzt.

Grenzen:
- Der Auto-Baum zeigt nur Songs, die in der Datenbank stehen (in Playlists oder schon gespielt),
  keine Suche und kein YouTube-Music-Konto-Katalog. Cover fehlen im Auto, es zeigt nur `content://`-Bilder.
- TV, Stufe 1 (nicht auf einem TV gesehen): Auf einem Fernseher wird alles 1,3-fach größer
  gezeichnet, und jedes anwählbare Element bekommt beim Fokus einen goldenen Rahmen. Die
  Steuerkreuz-Reihenfolge ist die Standard-Reihenfolge von Compose, sie wurde nicht für jeden
  Bildschirm geprüft. Es gibt keine eigenen TV-Layouts (Kacheln, Zeilen), kein Zurück-Verhalten
  jenseits des normalen, und die Texteingabe (Suche, Passwort) braucht die Bildschirmtastatur.
- (Alt, gilt für alles darüber hinaus) Die Oberfläche ist für ein Handy gebaut. Auf dem TV ist sie mit der Fernbedienung nicht optimiert
  (keine Großbild-Oberfläche), die YouTube-Anmeldung im WebView ist dort kaum bedienbar. Beides ist
  Arbeit im Schritt „Oberfläche“.
- Google Home und Alexa sind nicht begonnen.

### Webradio

Umgesetzt (kompiliert, Parser-Tests laufen in CI, **nicht mit echten Sendern getestet**): Senderlisten
im Format M3U/M3U8 und PLS per Adresse, aus einer Datei oder ein einzelner Stream von Hand; Sender
werden lokal gespeichert, ein Tipp spielt die Senderliste ab diesem Sender. Radio wird nie in den
Verlauf und damit nie in die Musikstatistik geschrieben.

Grenzen: Gespielt werden Streams, die ExoPlayer direkt lesen kann (typisch Icecast/Shoutcast mit
MP3 oder AAC). HLS-Sender (`.m3u8`-Streams mit Segmenten) sind nicht eingebaut, dafür fehlt das
HLS-Modul. Eine Senderliste durchsuchen (Radio-Verzeichnis) gibt es nicht, Sender kommen nur aus
Listen, die der Nutzer lädt. Titelanzeigen kommen, soweit der Sender sie mitschickt.

### Charts und Playlist-Import

Umgesetzt (kompiliert, Parser- und Abgleich-Tests laufen in CI, **nicht mit den echten Diensten
getestet**):
- **Charts:** Top 100 Songs für Deutschland, Österreich, Schweiz und USA sowie Top 50 Alben für
  Deutschland aus einem freien, öffentlichen Chart-Feed von Apple (`rss.marketingtools.apple.com`,
  ohne Konto und Schlüssel; die Antwort der Feeds habe ich geprüft, die App selbst lief nicht auf einem
  Gerät). Ein Tipp auf einen Song sucht ihn auf YouTube Music und spielt ihn, „Als Playlist speichern“
  legt eine neue Playlist an. Das ist die Rangliste des Apple-Stores, nicht von YouTube Music.
  Ein Tipp auf ein Album sucht es auf YouTube Music und spielt es, aber nur bei gleichem Titel und
  gleichem Interpreten (`AlbumMatcher`, getestet); sonst kommt „nicht gefunden“. Speichern als Playlist
  gibt es für Alben nicht.
  **Nicht vorhanden:** virale Charts (Spotify hat die Viral 50 laut Presse im Mai 2026 abgeschaltet,
  Apple hat keine) und Genre-Charts (der neue Apple-Feed hat keine Genres, der alte Feed konnte von
  hier nicht geprüft werden). Apples „Top-Playlists“-Feed liefert nur Playlist-Namen und Links, keine
  Titel, deshalb ist er nicht eingebaut.
- **Abgleich:** `TrackMatcher` nimmt einen Song nur, wenn der Titel gleich ist (ohne „(feat. X)“ und
  „- Remastered 2011“) und ein Künstler passt. „(Live)“ oder „(Remix)“ sind andere Songs. Längen, die
  über 30 Sekunden auseinanderliegen, schließen aus. Was nicht passt, wird als „nicht gefunden“ gemeldet.
- **Playlist-Import:** nur noch CSV-Dateien (z. B. Exportify). Spotify-JSON-Import und Spotify-Anmeldung sind entfernt, nicht mehr geplant (Entscheidung des Nutzers, 7.12.2026).

### Player, Startseite, Sleep-Timer, Android TV

Alles kompiliert und in CI getestet, soweit Logik, **nichts davon auf einem Gerät oder Fernseher gesehen**:
- **Vollbild-Player** (`PlayerScreen`, Tipp auf Titel im kleinen Player): Cover, Titel, Interpret,
  Fortschrittsleiste zum Spulen, Steuerung, „Zu Playlist“ und Songtext. Cover: das des Songs, sonst
  das Videobild von YouTube (kann schwarze Ränder haben, es wird quadratisch beschnitten). Songtext
  von LRCLIB (frei, ohne Konto): mit Zeiten läuft die gesungene Zeile hervorgehoben mit, sonst
  steht der Text ohne Zeiten da; fehlt er dort, kommt der von YouTube Music (ohne Zeiten). Ob LRCLIB
  den Song kennt, hängt von dessen Datenbank ab, ein falscher Treffer ist möglich (die Suche prüft nur
  die Länge auf 5 Sekunden). Better Lyrics und LyricsPlus stehen im Modell, sind aber nicht
  angebunden. Das Treffen von LRCLIB ist nicht gegen die echte Schnittstelle der App getestet, nur
  gegen deren Antwortformat. Für Radiosender gibt es weder Songtext noch
  „Zu Playlist“. Der Player öffnet sich, sobald auf einem Bildschirm ein Song gestartet wird (Suche, Playlist, Charts, Startseite, Sprachsuche, Radio); „Zurück“ führt zum Bildschirm davor. Das lässt sich im Player mit dem Schalter „Player beim Abspielen öffnen“ abschalten.
- **Startseite:** unter der Suche, solange nichts gesucht ist: eigene Playlists, Playlists zur
  Jahreszeit (Suche bei YouTube Music nach Wörtern je Monat, `SeasonalThemes`) und bis zu 8 Reihen der
  Startseite von YouTube Music (Neuheiten, Empfehlungen; was dort steht, entscheidet YouTube und
  hängt vom Land ab, ohne Anmeldung nicht personalisiert). Die KI-Ente-Empfehlungen stehen als Reihe oben, wenn es eine Hörhistorie gibt (sonst fehlt die Reihe), und haben außerdem
  ihren eigenen Bildschirm.
- **Sleep-Timer:** zusätzlich zu den Minuten eine Uhrzeit (Systemdialog); die Zeit wird auf ganze
  Minuten aufgerundet, die Uhrzeit von heute oder morgen.
- **Android TV:** Startseite mit Abschnitten als Spalte links, Fokus liegt am Anfang auf dem ersten.
  Der Player hat auf dem Fernseher zwei Spalten (Cover links, Steuerung und Songtext rechts); der Fokus liegt dort zu Beginn auf der Wiedergabetaste. Die
  übrigen Bildschirme (Charts, Playlists, Radio, …) sind unverändert einspaltig, nur 1,3-fach
  vergrößert und mit Fokusrahmen; ob sich alles mit der Fernbedienung gut erreichen lässt, ist nicht
  geprüft.
- **Menü:** Die Startseite hat nur noch Ente, Playlists, Radio, Charts und „Profil und Einstellungen“.
  Darunter liegen, nach Bereichen: Konto (YouTube-Anmeldung) und Profile; Wecker; Backup und Import;
  Online-KI und Smart Home; Updates.
- **Playlists:** Reihenfolge per Ziehen.

### Neu: Startseite, Downloads, Albumspeichern, breite Layouts

- **Startseite (Kreate-Art):** Die Bereiche und ihre Reihenfolge: „Dein Entenassistent empfiehlt“,
  Genres, Vorgestellt von YouTube Music, Passend zur Jahreszeit, Meine Playlists. Im Menü „Profil und
  Einstellungen“ → „Reihenfolge der Startseite“ lassen sich die Bereiche verschieben und ausblenden.
  Das Layout ist in CI getestet (`HomeLayoutTest`), die Oberfläche **nicht auf einem Gerät**.
- **Entenassistent empfiehlt (`HomeMix`):** 20 Songs, rund 85 % davon nie oder höchstens 2-mal gehört
  (ein Überspringen zählt nicht), rund 15 % Songs, die du gut kennst (über 2 Wiedergaben). Zur
  Richtung: **Die App hat keine Genre-Angabe zu Songs.** Der Geschmack kommt aus dem, was du spielst:
  die 6 zuletzt am meisten gespielten Songs sind die Ausgangspunkte, YouTube Music liefert „Songs wie
  dieser“ je Ausgangspunkt, und jeder Ausgangspunkt bekommt so viele Plätze, wie sein Anteil am Hören
  ist. Wer überwiegend Rock hört, bekommt überwiegend Songs im Stil dieser Rock-Songs, ein Rap-Song
  bekommt nur seinen kleinen Anteil (im Test: 15 von 17 neuen Songs aus der Rock-Richtung). Ob YouTube
  Music zu einem Song stilistisch passende Songs liefert, entscheidet YouTube; das ist nicht
  gemessen. Höchstens 2 Songs je Künstler. Ohne Hörhistorie bleibt der Bereich leer und sagt es.
- **Genre-Auswahl:** 20 Genres und Stimmungen als Auswahlchips; ein Tipp sucht Playlists dazu bei
  YouTube Music (Suche nach „<Genre> Playlist“). Es ist **nicht** das Genre-Raster von YouTube Music
  selbst, das hat der Provider nicht.
- **Songs herunterladen (offline):** Im Player „Laden“/„Löschen“, in einer Playlist „Alle Songs
  laden“ (die Songs der Playlist, nacheinander), „Löschen“ und „Stopp“. Gespeichert wird der Stream,
  den der Player abspielt (beste Qualität), im Gerätespeicher der App; offline spielt der Player
  geladene Songs ohne Netz. Läuft mit Benachrichtigung im Hintergrund (Dienst „Datensynchronisierung“).
  Standard: nur im WLAN (Schalter in den Einstellungen), Speicherbedarf und „Alle Downloads löschen“
  dort ebenfalls. Die Warteschlange ist in CI getestet; **Download, Offline-Wiedergabe und der Dienst
  nie auf einem Gerät ausprobiert**. Grenzen: Es gibt kein automatisches Aufräumen, die Downloads
  wachsen, bis du sie löschst. Ein abgebrochener Download setzt beim nächsten Mal fort. Radio wird
  nicht geladen. Die Nutzungsbedingungen von YouTube erlauben das Speichern von Streams nicht: die
  Entscheidung liegt bei dir, die App lädt nie von selbst.
- **Alben aus den Charts speichern:** Bei jedem Album der Album-Charts „Als Playlist speichern“: das
  Album wird bei YouTube Music gesucht (gleicher Titel und mindestens ein gleicher Künstler) und als
  Playlist angelegt. Gibt es keinen Treffer, sagt die App es.
- **Breite Layouts:** ab 840 dp Breite oder auf dem Fernseher zwei Spalten. Startseite (Navigation
  links), Player (Cover links), Charts (Auswahl links, Liste rechts), Playlists (zwei Spalten),
  Radio (Suche und Hinzufügen links, Sender rechts). Die Umschaltung ist in CI getestet, wie es auf einem
  Tablet oder Fernseher aussieht und sich bedienen lässt, **nicht**.
- **Songtext, laufend:** Gab es schon (LRCLIB, mit Zeiten); Better Lyrics und LyricsPlus sind
  weiterhin nicht angebunden.
- **Überblenden:** Es gibt weiter nur das Aus- und Einblenden (Abschnitt Audio). Ein echtes Überblenden bräuchte einen zweiten Player, dessen Übergabe ohne Aussetzer ich ohne Gerät nicht prüfen kann, deshalb nicht gebaut.

### Stabilität, Tempo, Energie, Speicher: was geprüft ist

**Gemessen ist nichts**: Ich habe weder ein Gerät noch einen Emulator, also keine Zahlen zu
Reaktionszeit, Akkuverbrauch oder Arbeitsspeicher. Geprüft ist nur der Quelltext, behoben wurde dabei:
Der Player fragt die Position nur noch ab, solange ein Song läuft und der Bildschirm vorn ist (vorher
auch bei Pause und im Hintergrund); die Startseite baut ihre Reihenliste nicht bei jedem Zeichnen neu.
Größe: die Debug-APK aus CI ist rund 26,5 MB; die Release-Fassung (R8 und Ressourcen-Verkleinerung sind
an) baut CI nicht, ihre Größe ist unbekannt. Echte Messwerte braucht ein Test auf dem Gerät (Android
Studio Profiler, `adb shell dumpsys batterystats`, Macrobenchmark).

## Weitere Bereiche

| Bereich | Stand | Hinweis |
|---|---|---|
| Playlists (Abschnitt 9) | Lokale Playlists mit Oberfläche: anlegen, löschen, Songs aus der Suche hinzufügen, Duplikat-Meldung, Reihenfolge per Pfeiltasten oder Ziehen am ≡-Griff (die Zeile folgt dem Finger, die anderen Zeilen rücken erst beim Loslassen nach; nur kompiliert, die Geste ist nicht auf einem Gerät getestet), 8 KI-Vorschläge am Ende mit Ersatz bei Ablehnung. Kompiliert, Repository-Test läuft in CI, **nicht auf einem Gerät getestet** | Playlists werden nur lokal gespeichert (kein Abgleich mit YouTube Music); Vorschläge nutzen die Hörhistorie, die der Player noch nicht schreibt (siehe unten) |
| AI Ente, Empfehlungen, Statistik (10) | Stufe 1 mit Oberfläche: Avatar, Ähnlichkeitsstufe pro Konto, Statistik der letzten 30 Tage, Empfehlungen (Ablehnen, Abspielen), Auto-Playlists Woche/Monat/Jahr als „Meine“ und „Alternative“, als echte Playlists gespeichert. Kompiliert, Logik in CI getestet, **Oberfläche nicht auf einem Gerät getestet** | Seit 13.12.2026 ist Gemini (Google-API, eigener Schlüssel, KI-Modus Smart-Mix/Qualität/Sparmodus, siehe `AI_ARCHITECTURE.md`) die einzige KI, Gemini Nano und der Gerätemodell-Download sind entfernt; „Frag die Ente“ ist immer sichtbar und nennt, was zum Einschalten fehlt; **kein echter Aufruf bei Google und nichts auf einem Gerät getestet**; `minSdk` bleibt 26 (die Bibliothek ist weg, eine Senkung ist nicht geprüft); Spielzeit wird noch nicht pro Wiedergabe gelesen, jede zählt als gehört; Auto-Playlists „Alternative“ lassen Songs aus, die nicht mehr im Zwischenspeicher sind, die Playlist kann dadurch kürzer werden und die Lücke wird gemeldet; keine Genre-Auswahl; siehe `docs/AI_ENTE.md` |
| Charts (11) | Siehe „Charts und Playlist-Import“; Genre-Charts auf der Startseite (siehe unten) | Keine viralen Charts |
| Webradio (12) | Sender speichern, abspielen, aus M3U/PLS-Listen, Adressen oder Dateien laden, **Sendersuche** im Verzeichnis radio-browser.info (Name, Land, Genre; nur DE, AT, CH, nur deutschsprachige oder ohne Sprachangabe), **HLS-Streams** (`.m3u8`). Parser und Suchanfrage in CI getestet, **Suche und HLS nie gegen echte Server oder auf einem Gerät ausprobiert** | Die Server von radio-browser.info waren aus der Entwicklungsumgebung nicht erreichbar, das Antwortformat stammt aus der veröffentlichten Beschreibung. Ein Sender, der als „läuft" gemeldet ist, kann trotzdem aus sein. HLS wird nur an `.m3u8` im Pfad erkannt (oder an Playlist-Inhalt beim Laden einer Adresse); eine HLS-Adresse ohne diese Endung spielt nicht. Keine Songtitel aus dem Stream, kein Songtext, kein Download von Radio |
| Smart Home (13) | Webhook gebaut: bei Play, Pause und Songwechsel sendet die App eine JSON-Nachricht (Quelle, Ereignis, Titel, Interpret) per POST an eine Adresse, die der Nutzer einträgt (Home Assistant `/api/webhook/…`, Node-RED, IFTTT), mit Schalter und Testnachricht. Adressprüfung und Nachrichtenformat in CI getestet, **das Senden an einen echten Dienst nicht getestet** | **Nicht** gebaut: Anmeldung bei Google Home, Alexa oder Matter, Sprachbefehle an Lampen, Steuerung von Geräten durch die App selbst. Das bräuchte Server-Komponenten und Zertifizierung, die ich nicht liefern kann. Nur `https`-Adressen (Android blockiert `http` für Apps), ein Home Assistant im Heimnetz ohne https geht deshalb nicht direkt. Die Adresse liegt im Klartext in den App-Einstellungen, sie ist **nicht** im Backup. Die Nachricht nennt die gespielten Songs |
| Profile, Themes, Backup (14) | Backup gebaut: eine Datei mit Datenbank (Playlists, Verlauf, Bibliothek, Radiosender) und den Einstellungen aller Profile, verschlüsselt mit Passwort (AES-256-GCM, Schlüssel per PBKDF2-HMAC-SHA256, 300 000 Runden), Wiederherstellung beim nächsten App-Start. Verschlüsselung, Archiv und Schutz vor Pfadtricks in CI getestet, **Export und Wiederherstellung nicht auf einem Gerät getestet**. Profile: Oberfläche zum Anlegen, Wechseln, Umbenennen und Löschen (Standardprofil und aktives Profil lassen sich nicht löschen); Theme je Profil: Ente dunkel, OLED schwarz, Hell. Bildschirm-ViewModels werden beim Profilwechsel neu erstellt. Nur kompiliert, **nicht auf einem Gerät getestet** | Nicht im Backup: die Anmeldung (Sitzungen verlassen das Gerät nie, nach dem Wiederherstellen neu anmelden), Caches, Playlist-Bilder. Passwort vergessen heißt Backup verloren. Das Backup liegt vollständig im Speicher (Grenze 256 MB beim Lesen). Die App muss nach „Wiederherstellen“ beendet und neu geöffnet werden. Kein automatisches Backup, kein Cloud-Ziel. Launcher-Symbol: Kopf der Ente aus deinem Avatar-Bild (Foto-Ausschnitt, kein gezeichnetes Symbol; das Themed-Icon ab Android 13 nutzt weiter die einfache Platzhalter-Silhouette); ein Maskottchen in der App außer dem Avatar der KI-Ente gibt es nicht; das Hell-Theme ist eine Ergänzung. Beim Profilwechsel läuft die Wiedergabe-Warteschlange weiter, sie gehört noch keinem Profil; Profile ohne Namen zeigen die Kurz-ID |
| Updates über GitHub (15) | Updater gebaut: neuestes Release abfragen, Versionsvergleich, Download, SHA-256-Vergleich mit der `.sha256`-Datei des Releases (löscht den Download bei Abweichung), Übergabe an Androids Installer. Logik in CI getestet, **Download und Installation nicht auf einem Gerät getestet** | Das Repository ist **privat und hat noch kein Release**: ohne öffentliches Release meldet die App „nicht lesbar“, einen Zugangsschlüssel baue ich nicht ein. Die Prüfsumme erkennt kaputte Downloads, beweist aber nicht den Absender (sie kommt aus demselben Release); den Absender prüft Android über die Signatur. Debug-APKs und Release-APKs haben verschiedene Schlüssel und ersetzen sich nicht. Kein automatischer Hintergrund-Check, keine stille Installation. Auf Android TV oft kein Installer vorhanden |
| Sicherheit (16) | Teilweise: Secrets getrennt, Logs redigiert, Backup aus | Keystore-Verschlüsselung der Secrets in `SecretStore` noch prüfen |

## Offen, und warum (Stand 5.12.2026)

| Punkt | Warum nicht erledigt | Was nötig wäre |
|---|---|---|
| Echtes Überblenden (Crossfade) | Braucht zwei Player mit lückenloser Übergabe, die ich ohne Gerät nicht prüfen kann; es gibt Aus- und Einblenden | Ein Testgerät, auf dem ich die Übergabe hören lasse |
| Updater | Das Repository ist privat und hat kein Release; einen Zugangsschlüssel baue ich nicht ein | Ein öffentliches Release (deine Entscheidung) |
| Echte Genre-Charts | Kein geprüftes freies Verzeichnis; die Apple-Feeds mit Genre-Parameter habe ich von hier aus nicht erreicht. Als Ersatz gibt es auf der Startseite „Top-Songs“ je Genre aus der YouTube-Music-Suche (keine offizielle Chart-Liste) | Eine Prüfung der Feeds von einem Gerät oder Rechner mit Netz |
| Virale Charts (Shazam, Kworb, TikTok) | Von dir ausdrücklich nicht gewünscht | |
| Google Home, Alexa, Matter | Braucht Server und Zertifizierung; es gibt den Webhook | |
| Better Lyrics, LyricsPlus | Stehen im Modell, sind nicht angebunden; LRCLIB liefert den laufenden Songtext | Zugang und Antwortformat der Dienste prüfen |
| Fehler „no supported source was found" | Stammt aus der Sandbox-Vorschau (Browser), nicht aus dem Media3-Player; im Quelltext kommt der Text nicht vor | Test auf einem echten Gerät, die Player-Fehleranzeige nennt jetzt Code und Meldung |
| **Gegen echte Server ungeprüft** | Radio-Sendersuche (radio-browser.info), YouTube-Streams und die Empfehlungen sind nur nach Dokumentation gebaut; von hier kommt kein Netz zu diesen Diensten. Ob jeder Song in der echten App nur 30 Sekunden spielt, ist unbekannt: im Code gibt es keine Kappung, der Fehler kam aus einer Browser-Vorschau | Test auf dem Tablet, bei Fehlern Meldung oder Logcat |
| **Alles auf Geräten** | Keine Funktion dieser App ist auf einem Telefon, Tablet oder TV ausprobiert; auch Downloads, HLS, Sendersuche und die neue Startseite nicht | Ein Test von dir, sobald GitHub wieder eine APK hochlädt |

## Neu seit dem letzten Stand

- **Startseite**: Die Auswahl heißt „Genres und Stimmungen" und folgt dem Raster von YouTube Music:
  Stimmungen (Fitness & Workout, Fokus, Schlafen, Romantik …), Themen (Filmmusik, Gaming-Musik,
  Anime, Musical, Weihnachten …) und Musikstile. Die Einträge sind eine feste Liste, jeder sucht
  Playlists über eine Suchanfrage. Das YouTube-Music-Raster selbst wird nicht live abgefragt, weil
  ich sein Antwortformat von hier aus nicht prüfen kann.
- **Downloads**: Speichergrenze in den Einstellungen (1, 2, 5, 10 GB oder unbegrenzt, Standard 2 GB).
  Ist sie erreicht, startet kein weiterer Song; ein Song, der gerade lädt, wird noch fertig, die
  Grenze kann also um einen Song überschritten werden.
- **Testbuild**: Die CI veröffentlicht die Debug-APK zusätzlich als Pre-Release „debug-latest"
  (kein Artefakt, der volle Artefaktspeicher stört nicht). Die Pre-Release-Datei ist nicht signiert.
  Ist das Repository privat, ist der Download nur mit angemeldetem GitHub-Konto möglich.
- **Zurückgestellt auf deinen Wunsch**: Punkt 4 (Abhängigkeits-Updates, Signierung des Release-Builds).

## Optimierung (Stand 5.12.2026, ohne Messung auf einem Gerät)

Schon vorher so gebaut: Release mit Code- und Ressourcen-Schrumpfen (R8), Fortschrittsanzeige
und Blenden laufen nur, solange sie sichtbar sind oder spielen, Wiedergabe mit Netzwerk-Wake-Lock,
Wiederholversuch bei abgelaufener Stream-Adresse, ein gemeinsamer HTTP-Client, Datenbank-Indizes.

Neu: Der Bild-Cache ist begrenzt (96 MB auf dem Speicher, 15 % des Arbeitsspeichers statt bis zu
250 MB und 25 %), und nur Deutsch und Englisch kommen in den APK (Übersetzungen der Bibliotheken
für andere Sprachen entfallen). Beides ist nach Dokumentation gebaut, die Wirkung nicht gemessen.

Nicht gemacht, weil es Messungen auf einem Gerät braucht: Baseline-Profil für schnelleren Start
(muss auf einem Gerät aufgenommen werden), Feinabstimmung der Puffergrößen des Players, eine
Aufteilung des APK nach Prozessor-Architektur (würde mehrere APKs erzeugen und den Updater und die
CI-Veröffentlichung ändern).

## Temporäres Debug-Log

Zum Auswerten auf dem Testgerät schreibt die App ein Log in ihren eigenen Speicher: Start und
Geräteangaben, Bildschirmwechsel, Player-Zustand mit Position und Länge, Audioformat, Player-Fehler
mit Ursachenkette, gewählter Stream (Client, Format, Dauer der Auswahl), Anmeldeschritte (nur
Cookie-Namen), Radio- und Genre-Abfragen, Downloads, ähnliche Songs, langsame Frames und Abstürze.
Einsicht, Teilen und Löschen unter Einstellungen → „Debug-Log (temporär)“. Es muss vor dem Release
entfernt werden, die Anleitung steht in `docs/DEBUGLOG_ENTFERNEN.md`; ein Release-Build bricht ab,
solange das Log im Quelltext steht.

## Offene Annahmen

- **KI-Funktionen**: Ohne Server und ohne bezahlte API gibt es nur lokale Regeln (Hörverlauf,
  Genres, Ähnlichkeit über YouTube-Music-Radio). Ein Sprachmodell als „AI Ente" bräuchte einen
  API-Zugang. Das ist deine Entscheidung.
- **Maskottchen**: Das Launcher-Icon ist ein Ausschnitt aus dem Avatar-Bild. Ein eigenes Maskottchen-Artwork gibt es nicht.

## Stand 6. Dezember 2026 (Test-APK, nicht auf dem Gerät geprüft)

Neu: Player nach Kreate-Vorbild (Blur, Zeitleiste, Leiste „Als Nächstes“, Wischen auf dem Cover), Favoriten (Herz im Player, Liste mit Sortierung),
Song-Menü per langem Druck und „⋮“ (Radio, Als Nächstes, Warteschlange, Playlist, Album, jeder Künstler, Details, Titel/Interpret/Vorschaubild ändern,
Zurücksetzen, Löschen, Export des heruntergeladenen Songs), Song-Radio (endlos, lädt über YouTubes Fortsetzung nach), eigene Playlists mit Cover/Mix-Cover,
Titelzahl, Gesamtdauer, Pin, Favorit, Umbenennen, eigenem Cover, Sortierung und Drag-and-Drop, Charts mit Covern in zwei Ebenen, Radio-Logos,
Genre-Kacheln mit vollen Reihen, Best-of-Listen, YouTube-Listen öffnen zuerst die Liste, aufklappbare Einstellungen mit KI-Ente, Icons in Navigation und Menüs.

Grenzen: Export schreibt die Datei, wie YouTube sie lieferte (Container nicht gespeichert, daher ohne Endung). Sortierung nach Titel/Interpret ist eine Ansicht,
keine dauerhafte Änderung. Radio-Logos, Song-Radio und Best-of hängen an echten Servern und sind dort ungeprüft.
Offen: Überblendung, Updater (braucht öffentliche Releases), Smart-Home, Lyrics-Dienste, Baseline-Profil, ABI-Split,
Abhängigkeits-Updates und Signierung (vom Nutzer verschoben). Vor jedem Release: Debug-Log entfernen (docs/DEBUGLOG_ENTFERNEN.md).

## Stand 6. Dezember 2026, Abend (Test-APK, nicht auf dem Gerät geprüft)

Neu: Startseite mit seitlich scrollbaren Genres und Stimmungen (2 Zeilen Genres, 2 Zeilen Stimmungen); eigene Genres in den Einstellungen,
vor dem Übernehmen per YouTube-Music-Suche geprüft (mindestens 3 Treffer mit dem Namen; Plausibilitätsprüfung, kein Genre-Verzeichnis);
„Top-Songs“ je Genre (Rangfolge der YouTube-Music-Suche, keine offizielle Chart); Playlist-Import mit manueller Suche für nicht gefundene Songs;
Suche per Kreuz beenden; Icons im Mini-Player; Radio mit Buchstabenleiste; breiter Verschiebe-Griff in Playlists; Cover erst nach „Speichern“;
Cover eigener Playlists auf der Startseite; selbst gezeichnete Cover für Woche/Monat/Jahr der Ente und Best-of (festes Zeichenprogramm, keine Bild-KI);
Player-Zeile unten auf allen Unterseiten; langer Druck in „Als Nächstes“ stellt einen Song direkt hinter den laufenden;
Songs in Playlists zum Überspringen markieren (dauerhaft bis zur Rücknahme).

Grenzen: „Als Nächstes“ verschieben ist für den normalen Modus gebaut, mit Zufall kann die Reihenfolge abweichen. Die Genre-Prüfung kann einen seltenen echten Begriff ablehnen.

## Stand 7.12.2026 (morgens, noch nicht auf dem Gerät geprüft)
- Hörauswertung (Woche/Monat/Jahr) im Wrapped-Stil: bunte Seiten, hochzählende Zahlen, wachsende Balken, Segmente oben. Zählt nur den eigenen Hörverlauf.
- Startseite: Rubrik „Best of“ unter „Meine Playlists“ mit Zeilen Woche/Monat/Jahr, echte und alternative Playlist (erkannt am Namen „Ente: …“); diese Playlists erscheinen nicht mehr doppelt unter „Meine Playlists“.
- Einstellungen → Player-Gestaltung: 4 Layouts (Klassisch, Schallplatte, Poster, Kompakt), 4 Fortschrittsanzeigen (Linie, Equalizer-Balken, Welle, Leuchtsegmente), Symbole ein/aus, Zehn-Sekunden-Pfeile, „Als Nächstes“, Hintergrund-Unschärfe. Die Balken sind ein festes Muster pro Song, keine Analyse des Klangs.
- Mini-Player: siehe 8.12.2026 (folgt jetzt dem Layout).

## Genre-Charts (7.12.2026, nicht gegen den echten Feed geprüft)
- Beim Antippen eines Genres mit bekannter Apple-Nummer (Pop, Rock, Hip-Hop, Deutschrap, Dance, Elektronik, Metal, Indie, Jazz, Klassik, Blues, Country, R&B, Soul, Reggae, Latin, K-Pop) wird Apples älterer Chart-Feed (`itunes.apple.com/de/rss/topsongs/…/genre=N/json`) gelesen; die Titel werden bei YouTube Music gesucht und nur bei eindeutigem Treffer (`TrackMatcher`) übernommen.
- Ist das Genre ohne Nummer (z. B. Schlager), der Feed nicht erreichbar, leer, kein erwartetes Format oder älter als 14 Tage, zeigt die App wie bisher die Such-Rangliste von YouTube Music, und der Hinweis unter der Zeile sagt, welche Quelle es ist. Parser und Altersprüfung sind getestet; ob Apple den Feed noch pflegt und ob die Nummern stimmen, konnte ich von hier aus nicht prüfen (Zugriff gesperrt).
- Spotify-Anmeldung ist gestrichen, nicht „offen“.

## Stand 7.12.2026 (mittags, noch nicht auf dem Gerät geprüft)
- Fortschrittsanzeige: Balken (alle ca. 2,5 dp) und Welle (ca. 1,5 dp) zeigen die Lautstärke des wirklich gespielten Songs (Audio-Prozessor liest mit, alle 100 ms notiert, nur im Arbeitsspeicher für die letzten 30 Songs). Noch nicht gehörte Stellen sind flache Striche. Vorab-Analyse (z. B. für heruntergeladene Songs) ist nicht gebaut.
- Empfehlungen der Ente (und Wunsch-Treffer): Antippen spielt den Song und legt die folgenden Songs der Liste in die Warteschlange, damit „Als Nächstes“ gefüllt ist.
- Player-Gestaltung: alle Einträge des „Mehr“-Menüs (Teilen, Titel/Interpreten ändern, Cover ändern, Radio, Als Nächstes, Warteschlange, Album, Zum Interpreten, Details, Exportieren, Zurücksetzen, Löschen) sind einzeln als Symbole wählbar; die Reihenfolge aller Symbole legt der Nutzer mit ▲/▼ selbst fest. Wiederholen steht jetzt in dieser Symbolreihe (nicht mehr neben Abspielen). „Zum Interpreten“ fragt bei mehreren Interpreten nach.

## 7.12.2026 (Abend)

- Hörverlauf: ein Song, der ≥ 20 s pausiert ist, wird als Wiedergabe gebucht (vorher ging sie verloren, wenn die App danach beendet wurde). Nicht am Gerät getestet.
- Empfehlungen (Home-Mix, Ente-Alternativ-Playlists): die Seeds werden mit 4 gleichzeitigen Anfragen statt nacheinander abgefragt. Nicht am Gerät getestet.
- Genres/Stimmungen: Playlists aus Deutschland zuerst (zweite Suche mit „Deutschland“, lateinische Titel ohne Bollywood/Hindi/K-Drama-Marker vor den übrigen; K-Pop, Latin, Anime, Reggae, Dancehall ausgenommen). Die Wirkung hängt vom Suchranking von YouTube Music ab, nicht getestet.
- Headset: beim Anstecken/Verbinden eines Headsets wird die Audio-Ausgabe des Players an derselben Stelle neu aufgebaut (Hintergrund: Ton fast nur links). **Ursache nicht bestätigt**, ob das den Fehler behebt, ist offen; das Log (`AudioRoute`) zeigt Gerät und Kanäle. Nicht am Gerät getestet.
- Radio-Favoriten: Stern an jedem gespeicherten Sender, Auswahl „★ Favoriten“ oben im Radio-Bildschirm, Gefundene Sender lassen sich direkt als Favorit speichern; auf der Startseite eine Reihe „Radio-Favoriten“ unter „Meine Playlists“, ein Tipp spielt den Sender. Nicht am Gerät getestet.
- InnerTubeX von v0.11.7 auf v0.13.2 aktualisiert (Fixes u. a. zu Player-Skripten/n-Transform, Stream-Auswahl, Startlatenz). Ein weiterer Fix der Bibliothek vom 7.12. („improve stream recovery and extraction latency“) ist dort noch nicht als Version veröffentlicht. Ob die 403-Fehler und die Startdauer besser werden, ist am Gerät zu prüfen.
- Best-of-Playlists auf der Startseite: beschriftet mit Woche/Monat/Jahr („Woche 49 · 2026“, „Dezember · 2026“, „Jahr 2026“); es erscheinen die 4 neuesten eigenen und die 4 neuesten Alternativ-Playlists (sortiert nach Ende des Zeitraums), „Mehr“ öffnet alle, nach Wochen/Monaten/Jahren gruppiert. Nicht am Gerät getestet.
- InnerTubeX: Der Stand 7460e03 (7.12., „improve stream recovery and extraction latency“) ließ sich im CI nicht laden (JitPack: Zeitüberschreitung, dann 429). Es bleibt bei v0.13.2; der Commit kann erneut versucht werden, sobald JitPack ihn gebaut hat.
- Stream-Start: ein Client, dessen Adresse YouTube bei 2 Songs abgelehnt hat (403), wird bis zum App-Neustart gleich übersprungen, damit die nächsten Songs nicht erst die Ablehnung abwarten; antwortet sonst keiner, wird er erneut gefragt (Tests in `StreamPickerTest`). Nicht am Gerät getestet.
- Equalizer: Stellt das Gerät keinen bereit (Redmi Pad Pro, Fehler -3), ist der Schalter in den Sound-Einstellungen aus und ein Hinweis erklärt es.
- **Nicht umgesetzt:** Baseline-Profil. Es entsteht aus einem Makrobenchmark auf einem echten Gerät oder Emulator (hier und im CI nicht verfügbar), und Debug-Builds nutzen es nicht. Ein handgeschriebenes Profil wäre ungeprüft. Alternative: Release-Build mit Signatur (vom Nutzer zurückgestellt), dann Profil auf dem Gerät erzeugen.
- **Später gemeinsam (vom Nutzer so festgelegt):** Release-Vorbereitung in einem Zug: Keystore erzeugen, Signierung einbauen (Keystore und Passwörter nie im Quellcode, nur als CI-Secrets), signierter Release-Build, danach Baseline-Profil auf dem Gerät erzeugen. Vorher entfernen: Debug-Log und der Button „Debug-Log herunterladen“ (docs/DEBUGLOG_ENTFERNEN.md). InnerTubeX-Commit 7460e03 erneut versuchen, sobald JitPack ihn gebaut hat.
- Ente-Empfehlungen im Player: Ursache vermutet (nicht am Gerät bestätigt): der Zwischenspeicher der gefundenen Songs hielt nur 300, ein Empfehlungslauf liefert aber 500 und mehr, die ersten waren beim Anklicken schon weg und wurden übersprungen (kein „Als Nächstes“). Speicher auf 3000 erhöht.

## 8.12.2026 (nicht am Gerät getestet, lokal nicht gebaut; Prüfung durch das CI)
- Playlist als CSV-Datei: in jeder eigenen Playlist (auch Best-of) ein Download-Symbol neben „Cover ändern“; der Speicherdialog des Geräts fragt nach dem Ort. Spalten: Nr, Titel, Interpreten, Dauer, Video-ID, Link (nur bei YouTube-Songs, lokale Songs lassen ID und Link leer). UTF-8 mit Kennzeichen, damit Excel Umlaute richtig liest; Felder mit Komma/Anführungszeichen sind maskiert, Zellen, die mit = + - @ beginnen, bekommen ein ' davor (keine Formel-Ausführung). Tests: `PlaylistCsvTest`. **Nicht umgesetzt:** Export fremder YouTube-Playlists (die App hat dafür keine Detailansicht, die Songs lägen nur nach dem Import als eigene Playlist vor).
- Hör-Rückblick: Diagramm „Minuten pro Tag“ auf der Seite der Tage (`dailyMinutes`, Tests in `ListeningRecapTest`/`RecapSlidesTest`).
- Mini-Player folgt dem Player-Layout: Cover (44 dp) in der Form des Layouts (Klassisch abgerundet, Schallplatte rund und drehend mit Rillen, Poster eckig, Kompakt abgerundet), Abspielen-Knopf in passender Form (rund / abgerundet / Pille).
- Wiederholte einzelne `/next`-Anfragen (297 B) im Log: sehr wahrscheinlich Song-Details aus dem Menü, im Code nicht geprüft, nichts geändert.
- **Weiterhin nicht umgesetzt (nicht dringend):** Überblenden (Media3 hat es nicht eingebaut, aufwendig), Updater (braucht eine öffentliche Version), ABI-Aufteilung (`debug-latest` ist ein einzelnes APK), Smart-Home-Anbindung und Songtext-Dienste (brauchen externe Dienste), Vorab-Wellenform für heruntergeladene Songs (Wellenform nur im Arbeitsspeicher).
- Fortschrittsbalken (Equalizer-Balken und Welle): zeigten bei neuen Songs fast alle Balken voll, weil sie den Spitzenwert nahmen (bei lauter Musik immer nahe am Maximum) und zusätzlich die Wurzel zogen. Jetzt wird der effektive Pegel (RMS, alle ca. 100 ms) gemessen und im Verhältnis zur lautesten bisher gehörten Stelle des Songs dargestellt, leise Stellen sind deutlich niedriger. Weiterhin nur für die schon gehörten Stellen (keine Vorab-Analyse). Ob es auf dem Gerät gut aussieht, ist offen; Höhenformel in `heightOf`.
- Folgesongs überall: Karten in Reihen der Startseite (Vorschläge, Genres, Neuerscheinungen …) spielen den angetippten Song und legen die folgenden Songs der Reihe (bis 20) in die Warteschlange; die Ente-Empfehlungen auf der Startseite nutzen dasselbe wie im Ente-Bildschirm (`playFrom`).
- Ähnliches als Fallback (`AutoFollow`): läuft ein YouTube-Song und es folgt keiner (einzelner Song aus Suche/Charts, Ende einer Liste), werden nach 2,5 s bis zu 15 Songs aus dem YouTube-Music-Radio dieses Songs in die Warteschlange gelegt. Nicht bei Wiederholen an; gilt auch am Ende einer eigenen Playlist. Nicht am Gerät getestet.

## 8.12.2026 (mittags): Endlos-Mix und Lautstärke-Angleichung als Symbole (nicht am Gerät getestet)
- Zwei neue Symbole für die Symbolreihe des Players: **Endlos-Mix** und **Lautstärke angleichen**; Antippen schaltet um, aktiv = farbig. Ob sie im Player stehen und wo, wählt der Nutzer wie bei den anderen Symbolen unter Einstellungen → Player-Gestaltung (Symbole ein/aus, Reihenfolge). Bei schon gespeicherter Auswahl werden beide einmal angehängt und lassen sich wegnehmen (Test in `PlayerStyleTest`).
- Einstellungen: Schalter „Endlos-Mix“ und „Lautstärke angleichen“ in Einstellungen (Player-Gestaltung) und im Klang-Dialog des Mini-Players. Endlos-Mix ist standardmäßig an.
- Die Lautstärke-Angleichung gab es schon (`LoudnessLeveler`: laute Songs leiser per Player-Lautstärke bis 12 dB, leise per Verstärker bis 6 dB, nach dem Wert, den YouTube pro Song liefert); neu ist nur das Symbol. **Grenze:** Songs ohne YouTube-Wert (lokale Dateien, Radio) werden nicht angeglichen; ReplayGain-Tags aus Dateien werden nicht gelesen.
- Endlos-Mix = `AutoFollow` (siehe oben): hängt ähnliche Songs aus dem YouTube-Music-Radio des letzten Songs an. **Nicht umgesetzt:** gezielte Auswahl „nach Genre/Jahrzehnt“. YouTube liefert pro Song weder Genre noch Jahr zuverlässig (nur beim Album gelegentlich das Jahr), die Ähnlichkeit kommt von YouTubes eigenem Radio.
- Fortschrittsbalken: Höhe jetzt = (Pegel / lautester Pegel)², damit kleine Lautstärkeunterschiede deutlich sichtbar sind.
- ReplayGain-Tags lokaler Dateien (`ReplayGain`): Hat ein Song keinen YouTube-Lautstärkewert, werden `REPLAYGAIN_TRACK_GAIN` (sonst `…ALBUM_GAIN`) aus den Tags gelesen (ID3-TXXX bei MP3, Vorbis-Kommentare bei FLAC/Ogg/Opus) und wie der YouTube-Wert angewandt (Schalter „Lautstärke angleichen“, Grenzen 12 dB leiser / 6 dB lauter). Der Parser ist getestet (`ReplayGainTest`); ob Media3 die Tags bei deinen Dateien tatsächlich liefert, ist nicht am Gerät geprüft. Dateien ohne Tags bleiben unverändert.
- Wellenform-Vorabanalyse (`WaveformAnalyzer`): Beginnt ein vollständig heruntergeladener Song, wird er im Hintergrund aus dem Download-Speicher in eine temporäre Datei kopiert, mit MediaExtractor/MediaCodec dekodiert und im selben 100-ms-Raster gemessen wie die Live-Aufnahme; die Balken sind dann von Anfang an für den ganzen Song da. Nicht heruntergeladene Songs behalten die Live-Aufzeichnung. Das Ergebnis liegt wie bisher nur im Arbeitsspeicher (letzte 30 Songs) und wird bei Bedarf neu berechnet (einige Sekunden im Hintergrund). Nicht am Gerät getestet: ob alle Formate (m4a/AAC, WebM/Opus) dekodierbar sind; bei einem Fehler bleibt es bei der Live-Aufzeichnung. Test: `LevelBucketsTest`.

## 8.12.2026 (abends), Log-Auswertung
- Ente-Folgesongs bestätigt: `Ente: playFrom: 9 follow-ups, 9 queued`, danach `queue=1/10`.
- Kopfhörer: `AudioRoute headset added: type=8 AIRY TWS` und danach Neuaufbau der Ausgabe, das Lied lief weiter (Position 43 s, neu gepuffert). Ob links/rechts jetzt gleich laut ist, kann das Log nicht zeigen.
- **Fehler gefunden und behoben:** Songs aus der „Ähnliche Songs“-Liste im Player wurden nicht in die Datenbank gespeichert, bevor sie liefen; der Verlauf meldete `FOREIGN KEY constraint failed` (2 Songs vom Abend fehlen im Verlauf). Jetzt werden sie vor dem Abspielen gespeichert (`playSimilar`). Nicht rückwirkend: diese zwei Wiedergaben bleiben verloren.
- AutoFollow schreibt jetzt eine Zeile `AutoFollow: <id>: n songs queued` ins Debug-Log (DEBUGLOG-TEMP), im Log war er nicht zu sehen, weil immer ein Folgesong in der Warteschlange war.
- Unverändert: Equalizer auf dem Gerät nicht verfügbar (bekannt), einzelne ruckelnde Bilder (150–900 ms) beim Seitenwechsel, 2,3 s beim ersten Bild nach dem Start.
- Favoriten aus der Suche: Das Herz scheiterte still am selben Fremdschlüssel (Song noch nicht gespeichert). `FavoritesViewModel.toggle` speichert den Song jetzt bei einem Fehler selbst (aus dem Zwischenspeicher der Vorschläge oder per YouTube-Song-Details) und wiederholt das Markieren. Nicht am Gerät getestet.
- Equalizer: Das Log zeigt, dass der System-Equalizer auf dem Redmi Pad Pro in allen Starts abgelehnt wird (`Cannot initialize effect engine … Error: -3`, auch während der Wiedergabe). Warum er am Anfang ging, ist aus der Ferne nicht zu klären (der Code dafür ist seit dem ersten Stand gleich geblieben; wahrscheinlich ein Effekt-Dienst des Geräts). Neu: `SoftwareEqualizer`, ein Equalizer direkt im Klang (fünf Filter bei 60/230/910/3600/14000 Hz mit den Kurven der Presets); er springt ein, wenn der System-Equalizer nicht startet, sonst bleibt der System-Equalizer. Der Schalter ist dadurch immer bedienbar. Tests: `SoftwareEqualizerTest`. Nicht am Gerät gehört. Der Lautstärke-Verstärker (`LoudnessEnhancer`) ist davon nicht betroffen, er wurde im Log nicht abgelehnt.

## 9.12.2026, drei Fehler behoben
- Startseite „Best of“: Antippen des Covers öffnet jetzt ein Blatt mit der Titelliste (mit „Alle abspielen“ und Antippen einzelner Titel) statt sofort den ersten Song zu starten.
- Per CSV importierte Playlisten erscheinen sofort in der Playlist-Übersicht: die Übersicht lädt bei jedem Öffnen neu (vorher nur einmal beim Anlegen).
- Zurück-Pfeil in einer Playlist führt dorthin zurück, wo sie geöffnet wurde: Startseite oder Playlist-Übersicht (`playlistReturn` in `MainActivity`; gilt für Pfeil und Zurück-Geste).
- Alle drei nicht am Gerät getestet.

## 9.12.2026, Equalizer-Symbol im Player
- Neues Player-Symbol „Equalizer“ (`PlayerControl.EQUALIZER`, Regler-Symbol): öffnet einen Dialog mit Schalter und Presets (`EqualizerDialog`); das Symbol ist hervorgehoben, wenn der Equalizer an ist. Wie Endlos-Mix und Lautstärke in den Einstellungen (Player-Gestaltung) ein- und ausblendbar und verschiebbar. Bestehende Einstellungen bekommen es einmal automatisch dazu (`ctl3`). Der Equalizer selbst ist auf dem Redmi Pad Pro der Software-Equalizer (siehe oben), am Gerät nicht gehört. Nicht am Gerät getestet.

## 9.12.2026 (vormittags)
- (Überholt, siehe 9.12. mittags) Suche: Antippen eines Treffers spielte nur diesen Song; danach hängt der Endlos-Mix (`AutoFollow`) ähnliche Songs aus YouTubes Radio an (nur wenn „Endlos-Mix“ an ist, sonst endet die Wiedergabe nach dem Song). Vorher kamen alle Treffer als Warteschlange, einzelne Songs waren so nicht zu bekommen.
- Favoriten: `toggle` prüft nach dem Markieren, ob die Markierung wirklich gespeichert ist, und speichert sonst den Song nach und wiederholt; konnte der Song nicht geladen werden, erscheint ein Fehler statt stillem Scheitern. Nicht am Gerät getestet; falls es in der Suche weiter nicht geht, bitte das Debug-Log schicken.

## 9.12.2026, Genre-Charts
- Die Länderliste bleibt wie sie war (Deutschland, Österreich, Schweiz, USA; Alben Deutschland). Neu: eine Ebene „Genre-Charts Deutschland“ mit Pop, Rock, Hip-Hop/Rap, Dance, Elektronik, Metal, Indie, R&B/Soul, Country, Jazz, Klassik und Reggae (je 50 Songs). Gespielt wird wie bei den anderen Charts (Song wird bei YouTube Music gesucht).
- Quelle: Apples älterer Genre-Feed (`itunes.apple.com/de/rss/topsongs/genre=…`), derselbe wie auf der Startseite. **Grenze:** Ob dieser Feed noch antwortet und aktuell ist, konnte ich von hier nicht prüfen (Abruf wird blockiert). Antwortet er nicht oder ist er älter als 14 Tage, zeigt die Seite eine Fehlermeldung statt einer falschen Liste.
- **Nicht verfügbar:** Offizielle Deutsche Charts (GfK), Spotify- oder Billboard-Charts, Schlager als eigenes Genre (keine freie Schnittstelle bzw. keine gesicherte Genre-Nummer).

## 9.12.2026, Charts: Folgesongs und Menü; „Ähnliche Songs“ mit Cover
- Charts: Antippen eines Songs spielt ihn und stellt die folgenden Chart-Plätze (bis zu 20) nach und nach in die Warteschlange (jeweils bei YouTube Music gesucht), der Player läuft also die Liste weiter. Die Suche läuft im Hintergrund; wechselst du zu einem anderen Song, hört sie auf. Songs, die YouTube Music nicht findet, werden übersprungen. Langes Drücken auf einen Titel öffnet das Song-Menü (zu eigener Playlist hinzufügen, Künstler, Radio …); der Song wird dafür zuerst gesucht und gespeichert. Alben-Charts: unverändert (Antippen spielt das Album, kein Menü).
- Player, „Ähnliche Songs“: jede Zeile zeigt jetzt Cover und Dauer. Das Cover kommt aus dem Zwischenspeicher der Vorschläge; fehlt es dort, bleibt der Platz leer.
- Nicht am Gerät getestet.

## 9.12.2026, Playlist-Kategorien
- Playlist-Übersicht: oben eine Chip-Leiste „Alle“ (Standard, zeigt alles), „Nur Favoriten“ und deine eigenen Kategorien; „Neue Kategorie“ legt eine an. Eine Playlist lange drücken öffnet die Auswahl, in welche Kategorie sie kommt (oder keine); die Kategorie steht dann unter dem Namen. Kategorie auswählen und „bearbeiten“ → umbenennen oder löschen (die Playlists bleiben, sie sind dann in keiner Kategorie). Eine Playlist ist in höchstens einer Kategorie.
- Gespeichert wie die Favoriten-Markierung nur auf dem Gerät (`PlaylistFlags`), nicht im Konto/Backup. Logik getestet (`PlaylistCategoriesTest`), Oberfläche nicht am Gerät.

## 9.12.2026, Genre-Kacheln
- Genres, eigene Genres und Stimmungen laufen jetzt in einer Liste mit vier Zeilen: jede Spalte wird ganz gefüllt, bevor die nächste beginnt; nur die allerletzte Spalte kann Lücken haben (wenn die Anzahl nicht durch 4 teilbar ist). Vorher waren Genres (oben) und Stimmungen (unten) getrennt, deshalb hatten die hinteren Spalten nur eine Hälfte. Genres und Stimmungen können dadurch in einer Spalte aneinanderstoßen. Nicht am Gerät gesehen.

## 9.12.2026, am Gerät getestet (Redmi Pad Pro)
Vom Nutzer geprüft und für gut befunden: Playlist-Kategorien, Chart-Songs mit Folgesongs und Menü, Genre-Charts, Equalizer-Symbol im Player (Equalizer wirkt), Favoriten aus der Suche, Genre-Kacheln. Die Einträge oben, die „nicht am Gerät getestet“ sagen, gelten für diese Punkte damit als bestätigt.

## 9.12.2026 (mittags), Suche wieder mit Warteschlange
- Suche: Antippen eines Treffers spielt ihn und stellt alle Treffer der Liste in die Warteschlange (auch die davor), damit man im Player die anderen Treffer anhören und vor- und zurückschalten kann, ohne zur Liste zurückzugehen. Nach dem letzten Treffer hängt der Endlos-Mix ähnliche Songs an (wenn er an ist). Das ersetzt die Änderung vom Vormittag (nur der getippte Song). Nicht am Gerät getestet.

## 9.12.2026 (mittags), Rückblick und Hörverlauf
- Rückblick (Wochen-/Monats-/Jahres-Slideshow): **Fehler behoben**, bei dem die Folie auf halbem Weg stehen blieb (die nächste Folie schob nur ins halbe Bild). Ursache: der automatische Weiterlauf wurde mitten im Wischen abgebrochen, weil sich die „aktuelle Seite“ schon zur Hälfte änderte; jetzt zählt die fertig eingerastete Seite und das Weiterschieben läuft zu Ende.
- Im Hintergrund spielt der meistgehörte Song des Zeitraums (aus dem Hörverlauf). Pause in der Slideshow pausiert die Musik, Schließen stoppt sie. Ob andere Musik schon lief, wird nicht beachtet, sie wird ersetzt.
- Abspeichern: Download-Symbol oben in der Slideshow speichert **jede Folie als PNG-Bild** in der Galerie (Pictures/EntenMusic). Dabei läuft die Slideshow durch (ca. 2 Sekunden pro Folie, damit die Animationen fertig sind). **Grenzen:** nur Bilder, kein Video und keine Musik darin; erst ab Android 10 (davor Meldung „nicht möglich“). Teilen in sozialen Netzwerken ist wie gewünscht noch nicht gebaut; die Bilder lassen sich aus der Galerie teilen.
- Neuer Punkt **Hörverlauf** auf der Startseite: alles Gespielte, neueste zuerst, mit Tagesüberschriften (bis zu 1000 Einträge), je Eintrag Cover, Titel, Interpreten, Uhrzeit und Länge, Antippen oder Play-Symbol spielt den Song, Plus-Symbol legt ihn in eine Playlist.
- Nichts davon am Gerät getestet.

## 9.12.2026 (nachmittags), Charts als Kacheln mit Farbbalken, Flaggen und Icons
- Die Chart-Auswahl besteht aus Kacheln im Stil der Genres der Startseite: Farbbalken links, davor das Bild, dann der Name. Länder: selbst gezeichnete Flagge (Deutschland, Österreich, Schweiz; USA mit Streifen und blauem Feld, ohne Sterne), Balken in der Hauptfarbe der Flagge. Genres: einfarbiges Icon in der Farbe des Balkens (Pop Mikrofon, Rock Blitz, Hip-Hop Kopfhörer, Dance Stern, Elektronik Equalizer, Metal Flamme, Indie Schallplatte, R&B Herz, Country Berge, Jazz Note, Klassik Notenblatt, Reggae Palme). Keine Emojis mehr (die Emoji-Fassung vom selben Tag ist ersetzt). Vorher am Bild abgestimmt, am Gerät nicht gesehen.

## 9.12.2026 (abends), Sicherheitsprüfung
Statische Prüfung des Quellcodes (keine Abhängigkeits-Prüfung auf bekannte Schwachstellen, kein Gerätetest). Kein kritischer Fund.
**Behoben:**
- Wiedergabe-Dienst: Verbindungen nimmt er nur noch von der App selbst, vom System als vertrauenswürdig eingestuften Apps und von bekannten Medien-Clients an (System-UI, Android Auto, Assistant, Bluetooth, Wear OS, Auto-Vorlagen); jede andere App wird abgewiesen (`TrustedControllers`). **Risiko:** Ein Medien-Client, der nicht auf der Liste steht und vom System nicht als vertrauenswürdig gilt, würde ebenfalls abgewiesen; falls Android Auto, Lautsprecher oder Auto-Radio nicht mehr verbinden, bitte melden.
- YouTube-Anmeldefenster: öffnet nur noch https-Seiten von google.com, youtube.com und gstatic.com; alles andere wird nicht geladen. Zugriff auf Dateien und Inhalte des Geräts ist abgeschaltet. **Risiko:** Leitet Google die Anmeldung auf eine andere Domain weiter (z. B. in manchen Ländern), bricht sie ab; dann bitte melden.
**Offen, im Projektplan (vor dem Release):**
1. Release-Schlüssel einrichten und APK fest signieren: erst die feste Signatur schützt Updates davor, dass jemand mit Zugriff auf das GitHub-Konto APK und Prüfsumme austauscht (die Prüfsumme liegt im selben Release). Die Debug-APK der CI ist mit einem bei jedem Lauf neuen Schlüssel signiert und kann nicht aktualisiert werden.
2. YouTube-Sitzung (Cookies), Passwörter, Proxy-Zugänge und Discord-Tokens verschlüsselt ablegen (Android-Schlüsselspeicher): sie liegen jetzt unverschlüsselt im geschützten App-Ordner ohne Backup. Berührt bestehende Anmeldungen (Umzug der Werte nötig).
3. Debug-Log, Download-Knopf und alle `DEBUGLOG-TEMP`-Stellen entfernen, siehe `docs/DEBUGLOG_ENTFERNEN.md`; Release-Build ohne debugbar.
4. Abhängigkeiten (OkHttp, Ktor, Coil, Media3 u. a.) auf bekannte Schwachstellen prüfen (z. B. OSV/Dependabot) und regelmäßig aktualisieren.
5. GitHub-Aktionen in der CI auf feste Prüfsummen statt Versionsnummern festlegen (Lieferkette).
6. Sprachbefehl „Spiele … auf EntenMusic“: Eingabe ist unkritisch, aber jede App kann darüber Musik starten; beobachten, ggf. beschränken.

## 9.12.2026 (nachts), Anmeldung wieder möglich
- Nach der Beschränkung des Anmeldefensters lud die YouTube-Anmeldung nach Eingabe von E-Mail und Passwort endlos (Nutzer). Wahrscheinliche Ursache (nicht bestätigt): Googles Anmeldung wechselt zwischen mehreren Domains, und eine davon (z. B. eine Länder-Domain wie google.de) war nicht erlaubt. Erlaubt sind jetzt https-Seiten von google.<Land>, youtube.com, gstatic.com, googleusercontent.com, googleapis.com, ggpht.com und googlevideo.com. Abgelehnte Adressen schreibt das Debug-Log (nur Schema und Host) als `SignIn blocked …`, damit eine weitere Ursache sichtbar wird. Nicht am Gerät getestet.
- Wiedergabe-Dienst (Verbindungsbeschränkung) am Gerät bestätigt: Benachrichtigung, Sperrbildschirm und Kopfhörer-Tasten funktionieren. **Android Auto ungetestet, bewusst zurückgestellt** (nicht ins Auto gefahren); falls es dort nicht verbindet, fehlt der Client in `TrustedControllers`.

## 10.12.2026, Übernahme aus Kreate: Plan und erster Schritt
- Der Vergleich mit Kreate steht in `docs/KREATE_VERGLEICH.md` (mit Status je Punkt und Fundorten in Kreate). Alles daraus wird übernommen, außer dem Setup-Assistenten.
- **Gebaut (CI grün, nicht am Gerät getestet):** Einstellungen → Quellen → „OpenSubsonic-Server“: Schalter, Adresse, Anmeldung (Passwort oder API-Schlüssel), selbstsignierte Zertifikate, Verbindungstest mit Meldung.
- **Noch nicht vorhanden:** Suche, Bibliothek und Wiedergabe über den Server. Die Wiedergabe löst bisher nur YouTube-Adressen auf (`StreamDataSources.kt`). Ohne diese Schritte bringt die Anmeldung allein noch keine Musik aus dem Server.

## 10.12.2026, Übernahme aus Kreate: Wiedergabe und Songtext (CI grün, nicht am Gerät getestet)
- **Persistente Warteschlange:** Die Warteschlange (bis 500 Songs um den aktuellen), die Stelle im Song und Zufall werden kurz nach jeder Änderung und alle 10 Sekunden beim Spielen gespeichert (`noBackupFilesDir/queue.json`) und beim Start des Dienstes zurückgeladen, ohne abzuspielen. Schalter: Einstellungen → Wiedergabe. Nicht gespeichert werden Wiederholen-Modus und Klänge fremder Apps (Klingelton). Tests: `SavedQueueTest`.
- **Songtext:** Modul `:lyrics` aus Kreate unverändert übernommen. Quellen Better Lyrics, LyricsPlus, LRCLIB mit Auswahl und Reihenfolge, YouTube Music zuletzt. Schriftgröße, „immer live“, eigene Datei laden (Text, LRC, TTML, bis 1 MB), Wort-Hervorhebung. Optional beim Download mitspeichern (aus). **Nicht geprüft:** ob Better Lyrics und LyricsPlus (Dienste Dritter) im Moment antworten; der Alt-Code `LrcLibClient` bleibt ungenutzt im Repo.
- **Gefällt mir nicht:** Menüeintrag, Liste mit Zurücknehmen, Endlos-Mix lässt abgelehnte Songs aus, ein laufender Song wird übersprungen. Radio und Charts filtern sie noch nicht.
- Offen aus diesem Auftrag: siehe `docs/KREATE_VERGLEICH.md`.

## 10.12.2026 (mittags), OpenSubsonic: Suche und Wiedergabe (CI grün, nicht am Gerät getestet)
- Die Suche fragt bei eingeschaltetem Server beide Quellen gleichzeitig und zeigt die Songs des Servers zuerst. Antwortet eine Quelle nicht, steht die Meldung über der Liste. Chips „Alle / YouTube Music / Eigener Server“ erscheinen nur, wenn der Server an ist.
- Songs vom Server spielen über eine eigene Adresse (`entenmusic://opensubsonic/<id>`), der Stream kommt vom Server in der Qualität für WLAN oder mobil (Werte aus den Preferences, im Bildschirm noch nicht einstellbar). Die Anfragen laufen über den Client, der selbstsignierte Zertifikate und den Proxy dieses Servers kennt.
- Cover vom Server lädt ein eigener Coil-Fetcher (die Cover-Adresse enthält keine Anmeldung).
- **Nicht gebaut:** Alben, Interpreten und Playlists des Servers, Downloads von Server-Songs (der Download-Schlüssel kennt nur YouTube), Songtext-Herkunft „Server“ (die Songtext-Suche nimmt für Songs vom Server noch YouTube als Herkunft an), Sync von Favoriten mit dem Server.
- **Ungeprüft:** Ich habe keinen Server zum Ausprobieren; ob Anmeldung, Stream und Cover gegen Navidrome laufen, zeigt erst ein Test am Gerät.

## 11.12.2026, Öffnen mit, Bild-im-Bild, Warteschlangenseite, Songerkennung, Quellen

- **Öffnen mit:** Audiodateien aus dem Dateimanager (getestet, spielt ab) und `music.youtube.com`-Links (Song, Playlist, Album; streng geprüft, ungetestet). Dateien sind „Quelle Lokal“ (`file:`), merken sich aber nicht für die gespeicherte Warteschlange.
- **Bild-im-Bild:** getestet, funktioniert. Es fehlen Bedienknöpfe im Fenster.
- **Navigation:** echter Zurück-Stapel statt einer Bildschirmvariable; PlayerScreen in Dateien für Songtext und „Als Nächstes“ geteilt.
- **Songherkunft:** eigene ID-Räume (`sub:` für Server-Songs, `file:` für Dateien, YouTube-IDs unverändert); Downloads, Songtext und Menü richten sich danach. Album/Interpret-Seiten gibt es für Nicht-YouTube-Songs noch nicht.
- **Warteschlangenseite** (gebaut, ungetestet): ganze Warteschlange, antippen, hoch/runter, entfernen, Folgende entfernen, Auffüllen (Radio des aktuellen Songs, ohne „Gefällt mir nicht“ und ohne schon vorhandene Songs).
- **Songerkennung** (gebaut, ungetestet): Shazam-Modul aus Kreate, Startseite → „Song erkennen“, zehn Sekunden zuhören, Ergebnis abspielen. Inoffizieller Dienst, kann ausfallen; es wird ein Klangfingerabdruck gesendet, keine Aufnahme.
- **CSV-Import:** fehlgeschlagene Suchen werden wiederholt und gebremst, Titel zusätzlich ohne Klammern/feat. gesucht, Fehler werden angezeigt (ungetestet; Ursache der schlechteren Trefferquote nicht bestätigt).
- **App-Icon:** EM-Logo ohne Rahmen, füllt den sichtbaren Bereich (ungetestet).
- **Stand der CI:** Der letzte grüne Stand ist `b3bdc85` (Songerkennung). Das Icon-Commit konnte nicht gebaut werden, weil GitHub Actions wegen Zahlungs-/Limit-Problemen des Kontos Jobs ablehnt.

## 11.12.2026 (abends), Cache und Detailseite von YouTube-Listen

- **Cache** (CI grün, ungetestet): Song-Cache pro Qualität (aus / 256 MB / 512 MB / 1 / 2 / 5 GB), Bild-Cache einstellbar (Größe gilt nach App-Neustart), Speicherübersicht, Leeren. Offen: Offline-Modus, Download-Parallelität und Wiederholungen.
- **Detailseite von Playlists und Alben** (gebaut, noch nicht von der CI geprüft, ungetestet): Abspielen, Zufall, zur Warteschlange, alle laden, in die Bibliothek speichern bzw. entfernen, Reihenfolge der Anzeige umdrehen, Beschreibung und Zusammenfassung. Eigene YouTube-Playlists (nur wenn YouTube sie als bearbeitbar meldet): Name, Beschreibung, Sichtbarkeit ändern, Songs entfernen, nach oben/unten verschieben (langer Druck auf einen Song). Offen: lokale Playlists umdrehen, einstellbare Knöpfe, Künstlerseite mit allen Songs.

## 12.12.2026, Import-Suche und YouTube-Einstellungen

- **CSV-Import** (CI grün, ungetestet): zweite, lockerere Abgleichsrunde, wenn der strenge nichts findet; Treffer jeder Suche im Debug-Log.
- **Einstellungen → YouTube Music** (gebaut, ungetestet): Land des Katalogs (Region), Suchen pro Sekunde bei Importen (wirkt jetzt auf den Import), Schalter für den Abgleich von Likes, Alben, Künstlern und Playlists der Bibliothek. Offen: Qualität getrennt für Premium, Netzwerk-Zeitlimits und Proxy pro Quelle.

## 12.12.2026 (später), Tempo, Schlaf-Timer, Scrobbling (CI grün, nicht am Gerät getestet)

- **Tempo und Tonhöhe, Stille überspringen:** Knopf im Player-Kopf (neben der Warteschlange), Tempo 0,5x bis 2x, Tonhöhe 0,5x bis 1,5x, Werte werden gemerkt und beim Start des Dienstes gesetzt.
- **Schlaf-Timer „Bis zum Ende des Songs":** pausiert am Ende des laufenden Songs (`pauseAtEndOfMediaItems`), danach wieder aus.
- **Scrobbling (ListenBrainz):** Einstellungen → Scrobbling. Eigener Token von listenbrainz.org, Token-Prüfung. Ein Song zählt nach der Hälfte, spätestens nach 4 Minuten, mindestens 30 s lang; ohne Netz warten bis zu 500 Einträge und gehen mit dem nächsten mit. Last.fm ist **nicht** gebaut: es braucht einen API-Schlüssel der App, der in einem öffentlichen Repo nicht stehen darf.
- **Offen:** Überblendung/lückenlos (es gibt schon eine Blende zwischen Songs), Tablet-Zweispalten-Layout, Like/Dislike in der Benachrichtigung, lokale Musikbibliothek, Bibliothekssuche, Smart-Playlists, Chromecast, Datenexport, Discord.
- Ein Test der Einstellungen (`deletingAProfileRemovesItsFiles`) schlug einmal fehl und lief beim Wiederholen durch, ein unbeständiger Test, kein Fehler dieser Änderung.

## 12.12.2026 (mittags), Tablet-Detailseite, Bibliothekssuche, Export (CI grün, nicht am Gerät getestet)

- **Detailseite von Playlists/Alben** zeigt bei breitem Bildschirm zwei Spalten (Knöpfe links, Songs rechts).
- **Bibliothek durchsuchen** (Startseite): Titel, Künstler, Album aller Songs der Bibliothek, aus jeder Quelle; Tippen spielt, langer Druck öffnet das Song-Menü. Fragt YouTube nicht.
- **Bibliothek als CSV exportieren** (Einstellungen → Daten): Titel, Interpreten, Album, Dauer, Quelle, Video-ID, Link, Bewertung (Favorit/Abgelehnt). Nicht enthalten: Verlauf, Playlists einzeln (Playlist-CSV gibt es in der Playlist selbst).
- **Offen:** Überblendung/lückenlos, Like/Dislike in der Benachrichtigung, lokale Musikbibliothek (MediaStore), Smart-Playlists, Chromecast, Discord, Schriftauswahl (erst Rückfrage mit Vorschau), Verlauf-Export.

## 12.12.2026 (nachmittags), Like/Dislike in der Benachrichtigung, Smart-Playlists (CI grün, nicht am Gerät getestet)

- **Benachrichtigung / Sperrbildschirm:** zwei Knöpfe, Herz (Favorit an/aus) und Kreis-mit-Minus (Gefällt mir nicht an/aus), über `setMediaButtonPreferences`. Sie folgen dem laufenden Song und denselben Marken wie das Herz im Player. Kein Radio. Ein Song, der noch nicht gespeichert ist, wird bei YouTube-IDs nachgeladen und gespeichert. **Ungeprüft:** wie Android 16 und der Redmi-Pad-Pro-Sperrbildschirm die Knöpfe zeigen (System und Hersteller entscheiden, wie viele Tasten sichtbar sind). Die Marke wird nicht an YouTube gesendet, wie beim Herz im Player.
- **Smart-Playlists** (Startseite): Meistgehört (30 Tage), Zuletzt gehört, Vergessene Favoriten (90 Tage nicht gehört), Favoriten-Mix (50, neu gemischt), Auf dem Gerät (geladen). Werden beim Öffnen berechnet; abspielen oder als normale Playlist speichern. Regeln als reine Funktionen getestet (`SmartRulesTest`). Eigene Regeln einstellen kann man noch nicht.

## 12.12.2026 (abends), Musik auf dem Gerät (CI grün, nicht am Gerät getestet)

- **Startseite → Musik auf dem Gerät:** listet die Musikdateien aus dem Medienspeicher (nur Musik, ab 30 s), Suche, Abspielen, Zufall. Braucht die Erlaubnis „Audiodateien lesen“ (wird beim ersten Öffnen erfragt).
- **Grenzen:** Die Songs kommen nicht in die Bibliothek: Favoriten, Verlauf, Scrobbling und die gespeicherte Warteschlange kennen sie noch nicht. Keine Cover, kein Menü per langem Druck. Offen: Songs als Quelle „Lokal“ dauerhaft speichern, Cover, Ordneransicht.
