# Entscheidungen und Abhängigkeiten

Jede neue Abhängigkeit bekommt hier einen Satz Begründung (Lastenheft, Kapitel 5).

| Datum | Abhängigkeit / Entscheidung | Begründung |
|---|---|---|
| 2026-12-17 | Installation über Google Play (interner Test), GitHub-APK mit Selbst-Update als Rückfallweg | Gearbeitet wird in Cloud-Sitzungen ohne USB-Zugang zum Handy. Abgefragt werden nur Versionsdaten, Fahrtdaten verlassen das Gerät nicht. |
| 2026-12-17 | Pakete auf eigenem Zweig, `main` nur mit Simons Zustimmung | Jeder Push auf `main` geht ohne Freigabe von Hand als Play-Update an das Handy. |
| 2026-12-17 | Kotlin-JVM-Plugin 2.1.0 für `core` | Dieselbe Kotlin-Version wie in `app`, damit `core` ohne Android gebaut und getestet werden kann. |
| 2026-12-17 | JUnit 4.13.2 (nur Tests) | Standard-Testframework, läuft in `core` ohne Android. |
| 2026-12-17 | minSdk 31 statt 26 | Lastenheft Kapitel 2. Das OnePlus 9 Pro läuft mit Android 13 oder neuer. |
| 2026-12-17 | GPS über `LocationManager.GPS_PROVIDER` statt Google-Play-Diensten | Keine zusätzliche Bibliothek, und das reine GPS arbeitet im Flugmodus (Kapitel 2) ohne Netzhilfe. |
| 2026-12-17 | Partieller WakeLock während der Aufzeichnung | Hält Datenverarbeitung und Simulator bei dunklem Display am Laufen (REC-3). Akkuwirkung wird in AP07 geprüft. |
| 2026-12-17 | FIT-Datei mit eigenem Schreiber (`core/FitExport`), Garmin FIT SDK 21.223.0 nur als Testabhängigkeit | Lizenz geprüft: Die FIT-Protokoll-Lizenz erlaubt das Protokoll in eigener Software, verbietet aber, das SDK an Dritte weiterzugeben (Abschnitt 2c). Die APK liegt öffentlich im GitHub-Release. Von Simon bestätigt, Kapitel 5 angepasst. Die Tests lesen jede Datei mit dem offiziellen SDK zurück. |
| 2026-12-17 | AndroidX Core, Activity Compose, Lifecycle, Compose-BOM mit Material 3, kotlinx-coroutines (Grundgerüst aus AP00/OTA, hier nachgetragen) | Übliche Bausteine für eine Compose-Oberfläche. Coroutines für Hintergrundarbeit und Zustandsflüsse (Dienst, Sensoren, Updater, Oberfläche). |
| 2026-12-17 | MapLibre Android 13.8.0 (aktuelle stabile Version, nicht die „-globe“-Vorabversionen) | Lastenheft Kapitel 5: Vektorkarte aus PMTiles. Läuft fest offline (`MapLibre.setConnected(false)`); die mitgebrachten Netzrechte werden entfernt, die Play-Variante bleibt ohne INTERNET. Native Bibliotheken nur arm64-v8a und x86_64. |
| 2026-12-17 | Kartenstil aus `@protomaps/basemaps` 5.7.2 (BSD-3), Kachelschema v4 | Fertiger dunkler und heller Stil zu den Protomaps-Kacheln, aus denen der Regionsauszug kommt. Wird einmal erzeugt und als JSON in die Assets gelegt (`tools/karte/stil.mjs`), keine Laufzeit-Abhängigkeit. |
| 2026-12-17 | androidx.lifecycle:lifecycle-runtime-compose 2.8.7 | `LocalLifecycleOwner`, damit die Karte Start, Pause und Stopp der App folgt (AKK-4). Gleiche Version wie lifecycle-runtime-ktx. |
| 2026-12-17 | Schriften Noto Sans (OFL) und Kartensymbole (MIT, tangrams/icons) aus `protomaps/basemaps-assets` als Assets | KAR-1: Schriften und Symbole ohne Netz. Nur die Zeichenbereiche 0–511 und 8192–8447 (Latein, Umlaute, Satzzeichen), zusammen gut 0,8 MB. Lizenztexte liegen in `assets/karte/LIZENZEN.txt`. |
| 2026-12-18 | BRouter-App (MIT) über ihre Dienst-Schnittstelle `IBRouterService` (AIDL aus dem BRouter-Quelltext übernommen), keine Bibliothek | Lastenheft Kapitel 5: offline routen ohne eigene Routing-Engine in der APK. Die App muss BRouter mit den Kacheln der Region installiert haben. Antwort als GeoJSON, gelesen von einem kleinen eigenen JSON-Leser in `core`. |
