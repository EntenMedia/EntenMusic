# Debug-Log (zur Zeit in jeder APK, auch der signierten)

**Übergangsweise** liegt das Debug-Log seit dem 21.12.2026 in `app/src/main/kotlin/de/entenmusic/debuglog/` und ist damit in Debug- und Release-APK, damit die signierte APK ohne Neuinstallation aktualisierbar zum Testen taugt. Zurück zur alten Trennung: die vier Dateien nach `app/src/debug/kotlin/de/entenmusic/debuglog/` verschieben und in `app/src/release/kotlin/de/entenmusic/debuglog/` leere Attrappen (`DebugLog` mit leeren Funktionen, `DebugLogUi`) anlegen, siehe Git-Verlauf (Commit vor dem 21.12.2026).

## Alter Stand: nur in der Debug-APK

Das Debug-Log (Markierung `DEBUGLOG-TEMP`) liegt im Quelltext der **Debug**-Variante
(`app/src/debug/kotlin/de/entenmusic/debuglog/`). Die **Release**-Variante hat an derselben Stelle
(`app/src/release/kotlin/de/entenmusic/debuglog/`) nur leere Attrappen, die Aufrufe im übrigen Code
laufen dort ins Leere: kein Log, kein Log-Bildschirm, kein Download-Punkt, nichts wird geschrieben.

Das Log schreibt in der Debug-APK in eine Datei im App-Speicher (zwei Dateien zu je höchstens 1 MB),
sendet nichts ins Netz und ist in den Einstellungen unter „Debug-Log (temporär)“ zu lesen. Cookies,
Kennwörter und Tokens werden nicht geschrieben, alles geht zusätzlich durch `redact()`.

## Das Log ganz entfernen (falls es einmal nicht mehr gebraucht wird)

1. `app/src/debug/kotlin/de/entenmusic/debuglog/` und `app/src/release/kotlin/de/entenmusic/debuglog/` löschen.
2. Alle Zeilen mit `DEBUGLOG-TEMP` entfernen: `grep -rn "DEBUGLOG-TEMP" --include=*.kt --include=*.xml .`
   (bei mehrzeiligen Aufrufen die ganze Anweisung), in `MainActivity` `DEBUGLOG` aus dem `Screen`-Enum,
   in `SettingsScreen` den Parameter `onOpenDebugLog` und die Texte `debuglog_*` in `strings.xml`.
3. Prüfen, dass die CI grün ist.
