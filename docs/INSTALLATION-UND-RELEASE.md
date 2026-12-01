# EntenMusic: einmal einrichten, danach ein Knopfdruck

## Einmalige Einrichtung des Signaturschlüssels

Der Schlüssel wird automatisch mit einem zufälligen, starken Passwort erstellt. Du musst kein Passwort erfinden oder hier mitteilen.

1. Auf einem Computer ein JDK und OpenSSL installieren.
2. Im Repository den Ordner \`scripts\` öffnen und \`create-signing-bundle.sh\` herunterladen.
3. Das Skript einmal ausführen:
   \`\`\`bash
   bash create-signing-bundle.sh
   \`\`\`
   Es erstellt den Ordner \`entenmusic-signing\` mit dem Schlüssel und einer Datei namens \`ENTENMUSIC_SIGNING_BUNDLE.txt\`.
4. In GitHub **EntenMedia/EntenMusic → Settings → Secrets and variables → Actions → New repository secret** öffnen.
5. Als Namen exakt \`ENTENMUSIC_SIGNING_BUNDLE\` eintragen und den vollständigen Inhalt der erzeugten TXT-Datei als Wert einsetzen.

Das war die einmalige Einrichtung. Die TXT-Datei und den gesamten Ordner sicher aufbewahren. Darin steckt der dauerhafte private Schlüssel samt Zugangsdaten. Niemals diese Dateien in das Repository oder in einen Chat hochladen. Bitte keinen Schlüssel oder Passwort hier im Chat senden.

## Danach: APK mit einem Knopfdruck

1. Im GitHub-Repository **Actions** öffnen.
2. **EntenMusic APK erstellen** auswählen.
3. **Run workflow** drücken. Es sind keine weiteren Optionen nötig.

Der Ablauf erledigt automatisch Unit-Tests, Android Lint, Versionsnummer, Buildnummer, Release-Signierung, Signaturprüfung und SHA-256-Prüfsumme.

Nach erfolgreichem Abschluss unter **Artifacts** das Paket \`EntenMusic-APK-build-...\` herunterladen und entpacken. Darin liegt die fertige Datei \`EntenMusic-v...apk\` samt Build- und Signaturinformationen.

## Wichtig

- Der APK-Workflow startet nicht bei jedem Code-Update. Er läuft nur, wenn du ihn selbst unter **Actions** startest.
- Es wird genau eine signierte Release-APK erstellt. Du musst nicht zwischen Test und Release wählen.
- Bei jedem Lauf wird dieselbe dauerhafte Signatur verwendet. Dadurch können spätere Versionen als Update installiert werden.
- Den Schlüssel niemals neu erstellen oder verlieren. Android akzeptiert Updates nur mit derselben App-Signatur.
- Ohne eingerichtetes Secret stoppt der Workflow mit einer verständlichen Fehlermeldung. Es wird keine unsignierte Release-APK als fertiges Ergebnis ausgegeben.
- Ein erfolgreicher CI-Lauf ersetzt nicht die Prüfung auf echten Smartphones, Tablets, Android TV oder Android Auto.
