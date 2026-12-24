# ZYVIX — 1.2.1 Beta

Eigenständiges Android-Projekt für native Netzwerkdiagnose. Java und Android Views, ohne WebView, Website-Wrapper, eigenes Backend, externe UI-Bibliothek, Werbung oder Login. Brand-Asset aus ZYVIX übernommen. Paketname `net.zyvix.network` (separat von ZYVIX SHIELD).

## Download

[**ZYVIX 1.2.1 Beta – signierte APK herunterladen**](https://github.com/zyvix-app/zyvix-android/releases/download/v1.2.1-beta/ZYVIX-1.2.1-release.apk)

[Alle Releases und Versionshinweise](https://github.com/zyvix-app/zyvix-android/releases) · Android 8 oder neuer.

## App-Vorschau

![ZYVIX Android – Aurora-Produktvisualisierung](docs/images/zyvix-android-aurora-v121.webp)

*KI-gestützte Produktvisualisierung und nachgezeichnete Designvorschauen aus Version 1.2.1 Beta. Messwerte und lokale Adressen sind Beispiele; keine tatsächlichen Handy-Screenshots.*

| Netzwerk | Analyse-Tools | Speedtest | Gerätesuche |
| --- | --- | --- | --- |
| [![Netzwerkübersicht](docs/images/zyvix-android-home-v121.png)](docs/images/zyvix-android-home-v121.png) | [![Analyse-Tools](docs/images/zyvix-android-tools-v121.png)](docs/images/zyvix-android-tools-v121.png) | [![Speedtest](docs/images/zyvix-android-speed-v121.png)](docs/images/zyvix-android-speed-v121.png) | [![Gerätesuche](docs/images/zyvix-android-devices-v121.png)](docs/images/zyvix-android-devices-v121.png) |

[App-Seite auf zyvix.net](https://zyvix.net/android)

## Lizenz

GPL-3.0-only. Der unveränderte vollständige Lizenztext befindet sich in `LICENSE` und in der App unter Mehr. Hinweise zu Urheber- und Markenrechten: `NOTICE.md`. Öffentlicher Projektquellcode: https://github.com/zyvix-app/zyvix-android.

## Funktionen
- Übersicht der aktiven Verbindung: WLAN, Mobilfunk, Ethernet oder VPN, Android-Verbindungsstatus, SSID (wenn erlaubt), Signal, Frequenz/Kanal, Link-Geschwindigkeit, IP-Adressen, Router, DNS, privater DNS, Verschlüsselung, getaktete Verbindung.
- DNS-Auflösung über den aktiven Netzwerkresolver.
- TCP-Latenz: fünf Verbindungen zu Port 443, Median, Min/Max, Schwankung, Fehlversuche. Kein ICMP-Ping.
- TLS: natives Systemvertrauen, Zertifikatskette und Hostname, Gültigkeit, Protokoll und Cipher.
- HTTPS-Header: HEAD auf /, ohne Redirects; Anwesenheit ausgewählter Security-Header.
- Speedtest: adaptive Messung mit Vorprobe und drei Intervallen je Richtung, TCP-Latenz und Jitter, maximal ca. 65 MB synthetische Testdaten gegen einen konfigurierbaren HTTPS-Testserver (Standard LibreSpeed Frankfurt, optional London oder ausdrücklich kompatibler eigener Server; gewöhnliche Domains gehören in die TCP-Latenz-Prüfung); explizite Bestätigung.
- Lokale Gerätesuche: im eigenen WLAN, maximal ein direkt angeschlossener privater IPv4-/24-Bereich mit kurzen TCP-Erreichbarkeitsprüfungen (80/443, keine Nutzdaten); zehn mDNS/DNS-SD-Diensttypen mit Auflösung von Adressen, Dienstnamen und Ports. Zeigt auch eigene IP und konfiguriertes Gateway laut Android. Namen, Typ-Hinweise, Modell und Hersteller nur anhand von Android-Daten oder unbestätigten Dienstankündigungen. Keine vollständige Geräteinventarisierung und keine MAC-Erkennung.
- Keine gespeicherte Historie oder Telemetrie. Keine Übertragung an ZYVIX; Online-Diagnosen kontaktieren Resolver, Ziel bzw. den gewählten Testserver.

## Build (durch Entwickler)
Projektwurzel in Android Studio öffnen. JDK 17 oder kompatibles JDK, Gradle 8.13, Android Gradle Plugin 8.12.2, Android SDK Platform 36 und passende Build Tools 35.0.0 oder neuer. Minimum Android 8 (API 26), Ziel API 36. Nach Installation/Abstimmung der SDK-Lizenzen Gradle synchronisieren. Das Projekt enthält absichtlich keinen Gradle-Wrapper-Binary und keinen Signierschlüssel. Falls nötig mit lokalem Gradle 8.13 `gradle wrapper --gradle-version 8.13` erzeugen.
- Debug-APK: `gradle :app:assembleDebug` (oder `./gradlew :app:assembleDebug`), Ausgabe `app/build/outputs/apk/debug/app-debug.apk`.
- Direkte APK-Veröffentlichung: eigener lokal erzeugter Signierschlüssel; siehe [SIGNING.md](SIGNING.md). Keine Debug-APK als endgültigen Release verwenden.

## Geräteprüfung vor Freigabe
Version 1.2.1-beta wurde gebaut, mit dem Entwicklerzertifikat signiert und vom Entwickler auf einem Android-Handy erfolgreich getestet. Weitere Geräte- und Netzwerktests stehen aus. Vor Nutzung: Gradle-Sync, Android-Lint, Debug-Build und Tests auf mindestens Android 8, 12, 13 und 16. Prüfen: Insets bei Tastatur/Displayausschnitt; WLAN-Berechtigungen (Standortdienste und SSID-Redaktion), Geräte in der Nähe/NSD; Flugmodus, Mobilfunk, WPA2/WPA3, VPN, IPv4/IPv6, Captive Portal, DNS-/TLS-Fehler, Serverzeitlimits, Abbruch, Tabwechsel und Rotation. Online-Ziele und LibreSpeed-Endpoint-Betrieb sowie Nutzungsbedingungen erneut prüfen. Externe Requests können IP-Adressen gegenüber diesen Diensten offenlegen. DNS und TLS beurteilen keine Malware-/Phishing-Reputation, ein erfolgreicher Test ist kein Sicherheitsnachweis. Nicht antwortende Geräte, isolierte WLAN-Clients und IPv6-Geräte ohne angekündigte Dienste können fehlen. Das Dashboard zeigt keine erfundenen Testwerte; Beispielwerte im separaten Designbild sind reine Illustration.

## Unit-Test ohne Android-SDK
Mit einem lokalen JDK im Projektverzeichnis:
```sh
mkdir -p test-output
javac -d test-output app/src/main/java/net/zyvix/network/{NetMath,SpeedServer,DeviceMetadata}.java tests/NetMathTest.java
java -cp test-output net.zyvix.network.NetMathTest
```

## Optionaler Speedtest-Server
In der aktualisierten App kann die HTTPS-Domain des Speedtestservers vor dem Start gewählt werden (Standard: fra.speedtest.clouvider.net; Alternative: lon.speedtest.clouvider.net). `tools/speedserver.py` ist ein optionaler einfacher kompatibler Server für die eigene Infrastruktur (nur Loopback, vor einer Freigabe müssen TLS, Zugriffsbeschränkung, Rate-Limits und sichere Betriebsparameter am Reverse Proxy eingerichtet werden). Die App überträgt ausschließlich synthetische Testdaten beim Speedtest, keine persönlichen Dateien.
