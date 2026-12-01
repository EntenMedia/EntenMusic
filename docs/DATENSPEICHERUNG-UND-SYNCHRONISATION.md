# Datenspeicherung und geräteübergreifende Wiedergabe

## Verbindliche Produktentscheidung

EntenMusic funktioniert vollständig ohne Cloud-Konto. Persönliche Benutzerdaten werden standardmäßig ausschließlich lokal auf dem jeweiligen Gerät gespeichert.

### 1. Lokaler Standardbetrieb

- Profile, Profileinstellungen, Bibliotheksdaten, persönliche Playlists, Statistiken, Hörverlauf und Wiedergabeposition werden standardmäßig lokal auf dem jeweiligen Gerät gespeichert.
- Jedes Gerät führt seinen eigenen Datenbestand und seinen eigenen Wiedergabefortschritt.
- Eine lokale Profil-Auswahl ist keine geräteübergreifende Anmeldung und erzeugt keine gemeinsame Identität zwischen Geräten.
- Ohne eingerichteten und ausdrücklich aktivierten Cloud-Anbieter darf die App keine geräteübergreifende Fortsetzung anbieten oder suggerieren.
- Wiedergabepositionen werden je lokalem Profil gespeichert. Das funktioniert auch dann, wenn die Person die Aufzeichnung des Hörverlaufs deaktiviert.

### 2. Optionale Cloud-Synchronisierung

- Eine geräteübergreifende Wiedergabeposition ist ausschließlich möglich, wenn der Nutzer einen unterstützten Cloud-Anbieter aktiv verbindet und die erforderlichen Berechtigungen ausdrücklich erteilt.
- Google Drive ist der zuerst vorgesehene Anbieter. Weitere Anbieter können später ergänzt werden, sofern sie technisch und datenschutzrechtlich geeignet sind.
- Die Synchronisierung ist standardmäßig ausgeschaltet. Eine erfolgreiche Konto-Verbindung allein aktiviert sie ausdrücklich nicht.
- Die Synchronisierung beginnt erst nach erfolgreicher Einrichtung, ausdrücklicher Aktivierung und erfolgreicher Verschlüsselung des Synchronisierungsdatensatzes.
- Die Verbindung und die Aktivierung werden getrennt und pro EntenMusic-Profil gespeichert. Ein Profil kann daher unabhängig von anderen Profilen auf demselben Gerät synchronisieren.
- Wird die Verbindung getrennt oder die Synchronisierung ausgeschaltet, arbeitet jedes Gerät wieder unabhängig mit seinem lokalen Datenbestand. Lokale Daten werden dabei nicht gelöscht.
- Die App muss den Verbindungsstatus klar anzeigen und Fehler oder ausstehende Synchronisierung verständlich melden.
- Konflikte zwischen Wiedergabeständen verschiedener Geräte werden nicht still überschrieben. Ein eindeutig neuerer Zeitstempel kann als nachvollziehbare Regel dienen; bei gleichem Zeitstempel und unterschiedlichem Fortschritt ist eine Auswahl erforderlich.

### 3. Umfang und Datenschutz des Synchronisierungsdatensatzes

- Der erste geräteübergreifende Datentyp sind Wiedergabepositionen pro Profil und Musiktitel.
- Titel, Interpret, Album, Laufzeit, Position, Änderungszeitpunkt und eine zufällige Installationskennung dürfen als Metadaten übertragen werden.
- Es werden keine Musikdateien, Audioinhalte, lokalen Datei- oder Dokument-URIs, Dateisystempfade, Zugangsdaten oder Profilpasswörter übertragen.
- Für die Zuordnung zwischen Geräten wird ein stabiler Fingerabdruck aus Titel, Interpret, Album und Laufzeit verwendet. Einträge ohne ausreichend eindeutige Metadaten bleiben lokal.
- Weitere persönliche Daten wie Playlists oder vollständige Hörverläufe werden erst ergänzt, wenn deren Umfang und Konfliktverhalten separat festgelegt und getestet wurden.

### 4. Klare NAS-Abgrenzung

- Ein NAS ist kein Speicherort für EntenMusic-Benutzerprofile, persönliche Einstellungen, Hörverlauf, Statistiken oder Synchronisierungsdaten.
- Keine automatische Synchronisierung dieser Daten über das Heimnetz oder VPN.
- Ein NAS kann weiterhin eine Quelle für Musikdateien sein, sofern der Nutzer es als Medienquelle eingebunden hat. Das ändert nichts an der lokalen Speicherung der persönlichen App-Daten.
- Musikdateien und andere Mediendateien werden nicht als Teil der Cloud-Synchronisierung persönlicher Benutzerdaten hochgeladen.

### 5. Technische Trennung und Sicherheit

- Lokale Datenhaltung muss unabhängig von Cloud-Komponenten funktionieren; die lokale Datenbank bleibt die unmittelbar verwendete Datenquelle für Wiedergabe und App-Oberfläche.
- OAuth-Zugriffstoken gehören ausschließlich in den Android-Keystore-gestützten Credential-Speicher und niemals in normale Profileinstellungen, Cloud-Snapshots oder Diagnoseprotokolle.
- Die Verschlüsselung der OAuth-Credentials bindet den Chiffretext zusätzlich kryptografisch an Anbieter und Konto. Ein Kopieren eines verschlüsselten Eintrags auf ein anderes Konto oder einen anderen Anbieter ist damit nicht gültig.
- Providerzugriffe verwenden nur den erforderlichen privaten App-Speicherbereich und die geringstmöglichen Berechtigungen.
- Cloud-Payloads werden vor dem Upload anwendungsseitig mit einer portablen, vom Nutzer separat verwahrten Wiederherstellungsphrase verschlüsselt. Diese Phrase ist weder das Google-Passwort noch ein OAuth-Token und wird nicht in Drive gespeichert.
- Die Sync-Koordination führt einen nicht-destruktiven Abgleich durch. Konflikte mit identischem Änderungszeitpunkt und unterschiedlichem Fortschritt führen zu einer Benutzerauswahl; ein geänderter Serverstand während des Uploads wird als Revisionskonflikt gemeldet und nicht überschrieben.
- Die Sync-Koordination schreibt nicht direkt in die lokale Datenbank. Die aufrufende Profil-Schicht muss Opt-in prüfen und ein erfolgreich zusammengeführtes Ergebnis anschließend lokal speichern.

### 6. Aktueller Implementierungsstand

- Lokale Profile und getrennte lokale Datenbanken sind vorhanden.
- Lokale Wiedergabepositionen werden je Profil gespeichert und beim erneuten Abspielen desselben Titels wiederhergestellt.
- Eine portable Snapshot-Struktur, Größenbegrenzungen, ein pro Profil gespeicherter Opt-in-/Verbindungsstatus und eine Provider-Schnittstelle sind vorhanden.
- Android-Keystore-gestützte OAuth-Credential-Verschlüsselung ist ergänzt; Zugangsdaten werden kryptografisch an Provider und Konto gebunden.
- Die Provider-unabhängige Sync-Koordination verschlüsselt Snapshots, führt den positionsbezogenen Merge aus und stoppt bei Benutzer- oder Serverkonflikten.
- Die tatsächliche Google-Drive-Anmeldung und -API-Implementierung, die Einrichtung der Wiederherstellungsphrase, die Konfliktauswahl in der Oberfläche und die Anbindung an das lokale Wiedergabe-Repository sind noch offen. Bis dahin bleibt Cloud-Synchronisierung vollständig inaktiv.

### 7. Erwartetes Verhalten

| Situation | Verhalten |
|---|---|
| Keine Cloud eingerichtet | Nur lokale Daten und lokale Wiedergabeposition |
| Cloud verbunden, Sync nicht aktiviert | Weiterhin nur lokale Daten |
| Cloud verbunden und Sync aktiviert | Nur ausdrücklich unterstützte und verschlüsselte persönliche Metadaten werden synchronisiert |
| Cloud getrennt oder deaktiviert | Keine geräteübergreifende Fortsetzung; lokale Daten bleiben erhalten |
| NAS vorhanden | Musikquelle möglich, aber keine Speicherung persönlicher App-Daten auf dem NAS |

Diese Vorgaben sind verbindlich für alle zukünftigen Profil-, Statistik-, Playlist-, Wiedergabe- und Synchronisierungsfunktionen.
