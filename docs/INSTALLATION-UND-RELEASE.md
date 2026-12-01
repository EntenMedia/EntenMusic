# EntenMusic – APK installieren, aktualisieren und Releases erstellen

## 1. Welche APK ist welche?

- **Test-APK** (\`EntenMusic-test-...\`): wird bei jedem erfolgreichen CI-Lauf gebaut. Sie enthält die aktuelle Entwicklung und ist für Geräteprüfungen gedacht.
- **Release-APK** (\`EntenMusic-release-...\`): wird nur erstellt, wenn der Workflow manuell mit aktivierter Option **„Zusätzlich eine signierte Release-APK erstellen“** gestartet wird. Sie ist für reguläre Installationen vorgesehen.

Beide Varianten verwenden dieselbe Application ID. Sobald der permanente Signaturschlüssel in GitHub eingerichtet ist, werden auch Test-APKs mit diesem Schlüssel signiert. So kann eine Testversion später durch eine Releaseversion aktualisiert werden, ohne die App vorher deinstallieren zu müssen.

Wenn noch kein permanenter Schlüssel eingerichtet wurde, verwendet die Test-APK den temporären Debug-Schlüssel des jeweiligen CI-Läufers. Solche APKs sind installierbar, können aber bei einem späteren Lauf wegen einer anderen Signatur möglicherweise nicht direkt aktualisiert werden. Für wiederholte Gerätetests sollte daher zuerst der permanente Schlüssel eingerichtet werden.

## 2. Den permanenten Signaturschlüssel einmalig erstellen

Der Schlüssel wird lokal auf einem vertrauenswürdigen Rechner erstellt – niemals im GitHub-Repository und niemals im Chat.

Mit einem installierten JDK kann beispielsweise folgender Befehl verwendet werden:

\`\`\`bash
keytool -genkeypair -v \\
  -keystore entenmusic-release.jks \\
  -alias entenmusic \\
  -keyalg RSA -keysize 4096 -validity 10000
\`\`\`

- Einen starken, einzigartigen Keystore-Passwortwert festlegen.
- Ein starkes Passwort für den Schlüssel festlegen.
- Den Alias \`entenmusic\` beibehalten oder später exakt denselben Alias als Secret eintragen.
- Keystore-Datei und beide Passwörter sicher und getrennt sichern. Eine verschlüsselte Offline-Sicherung an mindestens zwei sicheren Orten ist empfehlenswert.
- Den Schlüssel niemals neu erzeugen, solange Updates derselben App veröffentlicht werden sollen. Ein Verlust kann verhindern, dass bestehende Installationen mit einer neuen Version aktualisiert werden können.

## 3. GitHub Actions Secrets einrichten

Im Repository **EntenMedia/EntenMusic**:

1. **Settings → Secrets and variables → Actions** öffnen.
2. Unter **Repository secrets** die folgenden vier Secrets anlegen:

| Secret | Inhalt |
|---|---|
| \`ENTENMUSIC_KEYSTORE_BASE64\` | Base64-kodierter Inhalt der JKS-Datei |
| \`ENTENMUSIC_KEYSTORE_PASSWORD\` | Keystore-Passwort |
| \`ENTENMUSIC_KEY_ALIAS\` | Schlüsselalias, standardmäßig \`entenmusic\` |
| \`ENTENMUSIC_KEY_PASSWORD\` | Passwort des Schlüssels |

Base64 unter Linux/macOS erzeugen:

\`\`\`bash
base64 < entenmusic-release.jks | tr -d '\\n'
\`\`\`

Unter Windows PowerShell:

\`\`\`powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("entenmusic-release.jks"))
\`\`\`

Die komplette Base64-Ausgabe als Wert des ersten Secrets eintragen. Die Keystore-Datei oder Passwörter nicht committen und nicht in Issues, Pull Requests oder Chatnachrichten einfügen. GitHub zeigt Secret-Werte nach dem Speichern nicht mehr vollständig an.

Der Workflow prüft, ob alle vier Werte vorhanden sind, dekodiert den Keystore auf dem kurzlebigen CI-Läufer und prüft Keystore und Alias mit \`keytool\`. Ein unvollständiger Satz von Secrets führt zu einem klaren Fehler statt zu einem scheinbar erfolgreichen, aber unsignierten Release.

## 4. Eine Test-APK herunterladen und installieren

1. Im Repository den Tab **Actions** öffnen.
2. Den letzten erfolgreichen Lauf **Android CI** auswählen.
3. Im Bereich **Artifacts** das Artefakt \`EntenMusic-test-build-...\` öffnen und herunterladen.
4. ZIP-Datei entpacken. Die APK heißt beispielsweise \`EntenMusic-test-v0.2.0-build195.apk\`.
5. APK auf das Android-Gerät übertragen und öffnen.
6. Falls Android danach fragt, die Installation aus dieser Quelle für die verwendete Datei-/Browser-App erlauben.
7. Installation bestätigen und EntenMusic starten.

Die APK ist für Android ab Version 8.0 (API 26) gebaut. Die konkrete Gerätekompatibilität, insbesondere Android Auto und Android TV, muss trotzdem auf den jeweiligen Geräten geprüft werden.

## 5. Eine signierte Release-APK erstellen

Nach Einrichtung und erfolgreicher Prüfung der vier Secrets:

1. **Actions → Android CI → Run workflow** öffnen.
2. Branch \`main\` auswählen.
3. Die Option **„Zusätzlich eine signierte Release-APK erstellen“** aktivieren.
4. Workflow starten und auf den erfolgreichen Abschluss warten.
5. Das Artefakt \`EntenMusic-release-build-...\` herunterladen.

Der Release-Schritt schlägt fehl, wenn die Signaturdaten fehlen oder der Keystore/Alias nicht geprüft werden kann. Die fertige APK wird zusätzlich mit Android \`apksigner\` verifiziert. Die CI speichert außerdem SHA-256-Prüfsummen und Signaturinformationen als Artefakte.

## 6. Versionierung und Aktualisierung

- Jeder CI-Lauf erhält eine eigene Buildnummer.
- Die CI setzt daraus einen fortlaufenden Android-\`versionCode\`, damit neuere Testbuilds ältere Builds aktualisieren können.
- Testversionen tragen die Versionskennung \`-test.<Buildnummer>\`.
- Releaseversionen verwenden die im App-Modul festgelegte \`versionName\`.
- Bei einem neuen Funktionsrelease muss \`versionName\` in \`app/build.gradle.kts\` bewusst erhöht werden.
- Test- und Release-APK können bei eingerichtetem permanentem Schlüssel gegenseitig aktualisiert werden, weil beide dieselbe App-Signatur verwenden.
- Vor einer Installation über eine vorhandene App hinweg niemals den Signaturschlüssel wechseln. Android verhindert Updates mit einer abweichenden Signatur.

## 7. Was die CI-Prüfung bedeutet

Der Workflow führt Unit-Tests, Android Lint und APK-Builds aus. \`apksigner\` prüft anschließend die APK-Signatur. Ein erfolgreicher Workflow beweist jedoch nicht, dass alle Funktionen auf jedem realen Smartphone, Tablet, Fernseher oder Android-Auto-System korrekt funktionieren. Dafür bleiben praktische Gerätetests erforderlich.
