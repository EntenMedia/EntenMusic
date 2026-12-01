# Datenspeicherung und geräteübergreifende Wiedergabe

## Verbindliche Produktentscheidung

EntenMusic funktioniert vollständig ohne Cloud-Konto und ohne Netzwerk-Synchronisierung persönlicher Benutzerdaten.

### 1. Lokaler Standardbetrieb

- Profile, Profileinstellungen, Bibliotheksdaten, persönliche Playlists, Statistiken, Hörverlauf und Wiedergabeposition werden standardmäßig lokal auf dem jeweiligen Gerät gespeichert.
- Jedes Gerät führt seinen eigenen Datenbestand und seinen eigenen Wiedergabefortschritt.
- Eine lokale Profil-Auswahl ist keine geräteübergreifende Anmeldung und erzeugt keine gemeinsame Identität zwischen Geräten.
- Ohne eingerichteten Cloud-Anbieter darf die App keine geräteübergreifende Fortsetzung anbieten oder suggerieren.

### 2. Optionale Cloud-Synchronisierung

- Eine geräteübergreifende Wiedergabeposition ist ausschließlich möglich, wenn der Nutzer einen unterstützten Cloud-Anbieter aktiv verbindet und die erforderlichen Berechtigungen ausdrücklich erteilt.
- Google Drive ist ein möglicher Anbieter. Weitere Anbieter können später ergänzt werden, sofern sie technisch und datenschutzrechtlich geeignet sind.
- Die Synchronisierung ist standardmäßig ausgeschaltet. Sie beginnt erst nach erfolgreicher Einrichtung und ausdrücklicher Aktivierung.
- Wird die Verbindung getrennt oder die Synchronisierung ausgeschaltet, arbeitet jedes Gerät wieder unabhängig mit seinem lokalen Datenbestand.
- Die App muss den Verbindungsstatus klar anzeigen und Fehler oder ausstehende Synchronisierung verständlich melden.
- Konflikte zwischen Wiedergabeständen verschiedener Geräte müssen nach einer transparenten, nachvollziehbaren Regel behandelt werden; eine stille Datenüberschreibung ist zu vermeiden.

### 3. Klare NAS-Abgrenzung

- Ein NAS ist kein Speicherort für EntenMusic-Benutzerprofile, persönliche Einstellungen, Hörverlauf, Statistiken oder Synchronisierungsdaten.
- Keine automatische Synchronisierung dieser Daten über das Heimnetz oder VPN.
- Ein NAS kann weiterhin eine Quelle für Musikdateien sein, sofern der Nutzer es als Medienquelle eingebunden hat. Das ändert nichts an der lokalen Speicherung der persönlichen App-Daten.
- Musikdateien und andere Mediendateien werden nicht als Teil der Cloud-Synchronisierung persönlicher Benutzerdaten hochgeladen.

### 4. Technische Trennung

- Lokale Datenhaltung muss unabhängig von Cloud-Komponenten funktionieren.
- Die lokale Datenbank bleibt die unmittelbar verwendete Datenquelle für Wiedergabe und App-Oberfläche.
- Eine spätere Cloud-Anbindung wird über eine klar abgegrenzte Provider-/Sync-Schicht ergänzt. Datenmodell und lokale Funktionen dürfen keine permanente Cloud-Verbindung voraussetzen.
- Der Sync-Datensatz soll nur die ausdrücklich vereinbarten persönlichen Metadaten enthalten. Medieninhalte selbst sind ausgeschlossen.
- Wiedergabepositionen werden pro Profil und Titel/Medieneintrag verwaltet. Eine Cloud-Fortsetzung darf nur für Profile aktiv sein, die der Nutzer im verbundenen Cloud-Speicher ausdrücklich synchronisieren möchte.

### 5. Erwartetes Verhalten

| Situation | Verhalten |
|---|---|
| Keine Cloud eingerichtet | Nur lokale Daten und lokale Wiedergabeposition |
| Cloud verbunden, Sync nicht aktiviert | Weiterhin nur lokale Daten |
| Cloud verbunden und Sync aktiviert | Unterstützte persönliche Daten und Wiedergabeposition können geräteübergreifend synchronisiert werden |
| Cloud getrennt oder deaktiviert | Keine geräteübergreifende Fortsetzung; lokale Daten bleiben erhalten |
| NAS vorhanden | Musikquelle möglich, aber keine Speicherung persönlicher App-Daten auf dem NAS |

Diese Vorgaben sind verbindlich für alle zukünftigen Profil-, Statistik-, Playlist-, Wiedergabe- und Synchronisierungsfunktionen.
