# EntenMusic: Test-Builds und Release-APK

## Einmalige Einrichtung für dauerhaft signierte Releases

Der dauerhafte Signaturschlüssel wird auf deinem eigenen Computer erstellt. Das Passwort wird automatisch und zufällig erzeugt – du musst mir kein Passwort mitteilen.

1. Installiere ein JDK auf deinem Computer.
2. Lade aus dem Repository das passende Skript herunter:
   - Windows: `scripts/create-signing-bundle.ps1`
   - macOS/Linux: `scripts/create-signing-bundle.sh` (zusätzlich OpenSSL erforderlich)
3. Starte das Skript:
   - Windows PowerShell: `./create-signing-bundle.ps1`
   - macOS/Linux Terminal: `bash create-signing-bundle.sh`
4. Das Skript erstellt den Ordner `entenmusic-signing`. Darin liegt `ENTENMUSIC_SIGNING_BUNDLE.txt`.
5. Öffne in GitHub das Repository `EntenMedia/EntenMusic` und gehe zu **Settings → Secrets and variables → Actions → New repository secret**.
6. Name: `ENTENMUSIC_SIGNING_BUNDLE`
7. Füge den vollständigen Inhalt der Datei `ENTENMUSIC_SIGNING_BUNDLE.txt` als Secret ein und speichere ihn.

Bewahre den gesamten Ordner `entenmusic-signing` sicher und dauerhaft auf. Er enthält den privaten App-Schlüssel und Zugangsdaten. Nicht ins Repository stellen, nicht im Chat senden und nicht öffentlich teilen. Den Schlüssel später nicht neu erzeugen, sonst können bereits installierte Release-Versionen nicht regulär aktualisiert werden.

## Test-Build erstellen

1. Im Repository den Tab **Actions** öffnen.
2. Den Workflow **EntenMusic Tests und APK-Build** auswählen.
3. **Run workflow** öffnen.
4. Die Option `build_release` ausgeschaltet lassen und den Workflow starten.

Dieser Standardlauf führt Unit-Tests, Android Lint und einen Debug-Test-Build aus. Zusätzlich wird der optimierte Release-Build einschließlich R8-Code- und Ressourcenverkleinerung kompiliert. Die Debug-Test-APK wird mit `apksigner` geprüft und als Artefakt bereitgestellt.

Der Test-Build verwendet einen temporären Debug-Schlüssel. Er ist für Tests gedacht und nicht als dauerhaftes Update einer Release-Installation.

## Dauerhaft signierte Release-APK erstellen

Erst nachdem das Secret `ENTENMUSIC_SIGNING_BUNDLE` eingerichtet wurde:

1. Wieder **Actions → EntenMusic Tests und APK-Build → Run workflow** öffnen.
2. `build_release` aktivieren.
3. Den Workflow starten.

Dann werden zusätzlich die Release-APK mit dem dauerhaft hinterlegten Schlüssel erstellt und ihre Signatur geprüft. Ohne korrekt eingerichtetes Secret bricht ein angeforderter Release-Build mit einer verständlichen Fehlermeldung ab.

## Artefakte und Protokolle

- **EntenMusic-Test-Build-…**: Debug-Test-APK, Build-Informationen, Signaturprüfung und SHA-256-Prüfsumme.
- **EntenMusic-Release-Build-…**: dauerhaft signierte Release-APK und Prüfinformationen (nur beim Release-Lauf).
- **EntenMusic-Build-Log-…**: Build-Protokoll zur Fehleranalyse.

Die Artefakte werden zeitlich begrenzt in GitHub Actions gespeichert. Die jeweils angezeigte Aufbewahrungsfrist gilt.

## Wichtige Hinweise

- Der Workflow startet nicht bei jedem Code-Update. Er wird manuell unter **Actions** gestartet.
- Für normale Entwicklungsprüfungen ist kein dauerhafter Signaturschlüssel erforderlich.
- Ein erfolgreicher CI-Lauf ersetzt nicht die praktische Prüfung auf echten Smartphones, Tablets, Android TV und Android Auto. Diese Geräteprüfungen erfolgen später.
