# EntenMusic: einmal einrichten, danach ein Knopfdruck

## Einmalige Einrichtung

Der Signaturschlüssel wird auf deinem eigenen Computer erstellt. Das Passwort wird automatisch und zufällig erzeugt – du musst mir kein Passwort mitteilen.

1. Installiere ein JDK auf deinem Computer.
2. Lade aus dem Repository das passende Skript herunter:
   - Windows: scripts/create-signing-bundle.ps1
   - macOS/Linux: scripts/create-signing-bundle.sh (zusätzlich OpenSSL erforderlich)
3. Starte das Skript:
   - Windows PowerShell: ./create-signing-bundle.ps1
   - macOS/Linux Terminal: bash create-signing-bundle.sh
4. Das Skript erstellt den Ordner entenmusic-signing. Darin liegt die Datei ENTENMUSIC_SIGNING_BUNDLE.txt.
5. Öffne in GitHub das Repository EntenMedia/EntenMusic und gehe zu Settings → Secrets and variables → Actions → New repository secret.
6. Name: ENTENMUSIC_SIGNING_BUNDLE
7. Wert: den vollständigen Inhalt der Datei ENTENMUSIC_SIGNING_BUNDLE.txt einfügen und speichern.

Das ist die einzige einmalige Einrichtung. Es gibt nur ein GitHub-Secret und keine Passwörter, die du selbst festlegen musst.

WICHTIG: Bewahre den gesamten Ordner entenmusic-signing sicher und dauerhaft auf. Er enthält den privaten App-Schlüssel und die Zugangsdaten. Nicht ins Repository stellen, nicht hier im Chat senden und nicht öffentlich teilen. Den Schlüssel später nicht neu erzeugen, sonst können bereits installierte Versionen nicht mehr regulär aktualisiert werden.

## Danach: APK mit einem Knopfdruck

1. Im Repository den Tab Actions öffnen.
2. Den Workflow EntenMusic APK erstellen auswählen.
3. Run workflow drücken. Weitere Auswahlfelder gibt es nicht.

Der Ablauf erledigt automatisch Unit-Tests, Android Lint, Versionsnummer, Buildnummer, Release-Signierung, Signaturprüfung und SHA-256-Prüfsumme.

Nach erfolgreichem Abschluss im Bereich Artifacts das Paket EntenMusic-APK-build-... herunterladen und entpacken. Darin liegt die fertige signierte APK samt Build- und Signaturinformationen.

## Wichtig

- Der APK-Workflow startet nicht bei jedem Code-Update. Er läuft nur, wenn du ihn selbst unter Actions startest.
- Es wird genau eine signierte APK erstellt. Du musst nicht zwischen Test und Release wählen.
- Jeder Build bekommt eine fortlaufende Android-Buildnummer.
- Bei jedem Lauf wird derselbe dauerhafte Schlüssel verwendet. Dadurch können spätere Versionen als Update installiert werden.
- Ohne eingerichtetes Secret stoppt der Workflow mit einer verständlichen Fehlermeldung. Es wird keine unsignierte Release-APK als fertiges Ergebnis ausgegeben.
- Ein erfolgreicher CI-Lauf ersetzt nicht die Prüfung auf echten Smartphones, Tablets, Android TV oder Android Auto.
