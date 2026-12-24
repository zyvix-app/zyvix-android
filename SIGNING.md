# ZYVIX: eigener Signierschlüssel (Windows)
Der Schlüssel gehört dir und wird ausschließlich lokal erzeugt. GitHub-Action-Artefakte mit Debug-Signatur sind nur zum Testen gedacht. F-Droid kann seine eigenen Builds mit einem eigenen Schlüssel signieren; Installationen aus verschiedenen Signaturkanälen sind nicht automatisch gegenseitig aktualisierbar.

## Einmalig
1. Android Studio installieren und im SDK Manager Android SDK Build-Tools installieren. JDK 17 oder das mit Android Studio gelieferte JBR nutzen.
2. Unter Android Studio: **Build → Generate Signed Bundle / APK → APK → Create new**. Erstelle einen neuen Keystore außerhalb des Projekts, z. B. im Ordner deiner privaten Offline-Schlüssel. Alias: `zyvix`, Gültigkeit mindestens 25 Jahre. Alternativ in einer PowerShell mit Java im PATH:
   ```powershell
   keytool -genkeypair -v -keystore "$HOME\zyvix-release.p12" -storetype PKCS12 -alias zyvix -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=ZYVIX"
   ```
   Wähle selbst ein starkes Kennwort. Keystore und Passwort in zwei sicheren, getrennten Sicherungen verwahren. Nicht in GitHub, ChatGPT, Cloud-Logs oder ein unverschlüsseltes Projektverzeichnis hochladen.
3. Behalte den SHA-256-Fingerabdruck des Zertifikats. Nicht den privaten Schlüssel teilen.

## Bei jedem Release
- Den **unsigned release**-Build (nicht die Debug-APK) aus dem zugehörigen GitHub-Actions-Run herunterladen und entpacken.
- Im Projektordner PowerShell ausführen:
  ```powershell
  .\tools\sign-release.ps1 -UnsignedApk ".\app-release-unsigned.apk" -Keystore "$HOME\zyvix-release.p12" -Output ".\ZYVIX-release.apk"
  ```
  Das Skript richtet die APK aus und ruft apksigner auf; Passwörter werden interaktiv eingegeben. Es prüft die fertige Signatur und berechnet die Prüfsumme. Falls PowerShell lokale Skripte blockiert, verwende stattdessen Android Studio oder die offiziellen zipalign/apksigner-Befehle; deaktiviere nicht global die Sicherheitsrichtlinie.
- Für alle direkten Releases denselben Schlüssel, dieselbe Application ID (`net.zyvix.network`) und steigende VersionCodes nutzen. Den ersten signierten Release nach dem Entfernen der Debug-Beta installieren und spätere Updates darüber testen.
- Für F-Droid: F-Droid-Builds gegebenenfalls separat installieren. Reproduzierbare Entwickler-Signaturen können später mit dem F-Droid-Team geprüft werden.
