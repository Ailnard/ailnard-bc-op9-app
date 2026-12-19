# Lastenheft: Radcomputer-App für Android

Stand: 19.12.2026 · Arbeitstitel „Radcomputer“ · private Nutzung, ein Nutzer

Mit **[ANNAHME]** markierte Punkte hat Simon noch nicht bestätigt. Er ändert sie bei Bedarf vor dem Start.

## 1. Ziel

Die App macht ein Android-Handy am Lenker zum Fahrradcomputer. Sie ersetzt die Garmin-Uhr, die bei Navigation und Trainingsvorgaben schlecht ablesbar ist.

Bei Zielkonflikten gilt diese Reihenfolge:

1. Die Aufzeichnung geht nie verloren.
2. Die Anzeige ist bei Sonne und mit einem kurzen Blick lesbar.
3. Der Akkuverbrauch ist gering.
4. Funktionsumfang und Optik.

## 2. Rahmenbedingungen

| Thema | Vorgabe |
|---|---|
| Zielgerät | OnePlus 9 Pro, OLED, Hochformat **[ANNAHME]** |
| Android | minSdk 31 (Android 12), targetSdk aktuell **[ANNAHME]** |
| Technik | Kotlin, Jetpack Compose, Coroutines/Flow |
| Sensoren | nur Bluetooth LE, kein ANT+ |
| Sprache | Deutsch, metrische Einheiten |
| Installation | Google Play, Track „interner Test“ (nur Simon). Rückfallweg: signierte APK aus GitHub Releases mit Selbst-Update. Keine öffentliche Play-Store-Veröffentlichung |
| Netz | Während der Fahrt läuft alles im Flugmodus mit eingeschaltetem Bluetooth und GPS |
| Daten | bleiben auf dem Gerät: kein Konto, kein Server, keine Analyse-Dienste |

## 3. Nicht enthalten

ANT+, iOS, Play-Store-Veröffentlichung, automatischer Strava-Upload, Live-Segmente, Live-Tracking, Radar, Di2, Steuerung von Rollentrainern. Nichts davon wird vorbereitet oder „mitgedacht“.

## 4. Funktionale Anforderungen

### 4.1 Aufzeichnung (REC)

- **REC-1** Start, Pause, Fortsetzen, Runde, Beenden. Beenden nur durch langes Drücken.
- **REC-2** Ein Datenpunkt pro Sekunde: Zeit, Position, Höhe, Geschwindigkeit, Puls, Leistung, Trittfrequenz.
- **REC-3** Die Aufzeichnung läuft als Vordergrunddienst weiter, auch bei ausgeschaltetem Display oder wenn eine andere App offen ist.
- **REC-4** Nach Absturz, Neustart oder leerem Akku fehlen höchstens 5 Sekunden. Beim nächsten Start bietet die App an, die Fahrt fortzusetzen oder abzuschließen.
- **REC-5** Automatische Pause bei Stillstand, abschaltbar. Schwellen: unter 2 km/h pausieren, über 4 km/h fortsetzen.
- **REC-6** Höhenmeter aus dem Luftdrucksensor, sonst aus GPS. Rauschen wird mit einer Schwelle unterdrückt.
- **REC-7** Automatische Runde nach Distanz (Standard 5 km) oder beim Passieren einer gemerkten Position, abschaltbar **[ANNAHME]**.

### 4.2 Sensoren (SEN)

| Sensor | Dienst | Messwert |
|---|---|---|
| Puls | 0x180D | 0x2A37 |
| Leistung | 0x1818 | 0x2A63 |
| Tempo/Trittfrequenz | 0x1816 | 0x2A5B |
| Batterie | 0x180F | 0x2A19 |

- **SEN-1** Sensoren suchen, koppeln, benennen, entfernen. Bekannte Sensoren verbinden sich beim Start selbst.
- **SEN-2** Nach einem Aussetzer verbindet sich der Sensor ohne Zutun neu, sobald er wieder erreichbar ist.
- **SEN-3** Kommen länger als 3 Sekunden keine Werte, zeigt das Feld „--“. Alte Werte bleiben nie stehen, fehlende werden nie als 0 gespeichert.
- **SEN-4** Trittfrequenz aus den Kurbeldaten des Leistungsmessers, wenn kein eigener Sensor vorhanden ist. Zählerüberläufe (16 Bit) und Stillstand werden richtig behandelt.
- **SEN-5** Nullpunktabgleich des Leistungsmessers (Control Point 0x2A66), wenn der Sensor ihn unterstützt.
- **SEN-6** Einseitige und beidseitige Leistungsmesser funktionieren. Links/rechts wird angezeigt, wenn vorhanden.
- **SEN-7** Akkustand der SRAM-AXS-Teile (Schaltwerk, Schalthebel) aus ihren BLE-Werbepaketen, ohne Kopplung und ohne Verbindung. Schaltwerk in Prozent, Schalthebel (Knopfzelle) als Spannung mit Warnstufe. Anzeige als Feld und in der Sensorliste, Warnung bei niedrigem Stand. Das Protokoll ist nicht offiziell, sondern nachgebaut **[ANNAHME]**: Werte gelten nur, solange SRAM es nicht ändert. Die Teile senden nur kurz nach Bewegung oder Tastendruck, deshalb wird der letzte Wert mit Uhrzeit gezeigt.

### 4.3 Anzeige (ANZ)

- **ANZ-1** Seiten durch Wischen wechseln, je Seite 1 bis 8 Felder, frei belegbar.
- **ANZ-2** Felder mindestens: Geschwindigkeit, Schnitt, Distanz, Fahrzeit, Uhrzeit, Puls, Pulszone, Leistung (aktuell, 3 s, 10 s, 30 s, Schnitt, Runde, NP), Leistungszone, Trittfrequenz, Höhe, Höhenmeter, Steigung, Handyakku. Dazu: IF, TSS, Arbeit (kJ), Kalorien (aus der Arbeit), Schnitt-Trittfrequenz, Rundenschnitt von Tempo, Puls und Leistung, Maximalwerte von Tempo, Puls und Leistung.
- **ANZ-3** Reines Schwarz als Hintergrund, weiße Ziffern. Zusätzlich ein helles Sonnendesign.
- **ANZ-4** Bei 4 Feldern sind die Ziffern mindestens 15 mm hoch. Zonen haben Farbe **und** Zahl.
- **ANZ-5** Bedienflächen mindestens 14 mm, bedienbar mit dünnen Handschuhen. Eine Sperre schützt vor Regentropfen.
- **ANZ-6** FTP, Maximalpuls und Zonen sind einstellbar.
- **ANZ-7** Ersatzfelder: Ist kein Leistungsmesser verbunden, zeigen Leistungsfelder einen festgelegten Ersatzwert (z. B. Puls statt Leistung, Pulszone statt Leistungszone) **[ANNAHME]**.

### 4.4 Akku (AKK)

- **AKK-1** Datenfelder werden höchstens einmal pro Sekunde neu gezeichnet. Keine Animationen während der Fahrt.
- **AKK-2** Sparansicht: schwarz, 2 bis 3 Werte, minimale Helligkeit.
- **AKK-3** Das Display wird nur bei Ereignissen hell: Abbiegen, Intervallwechsel, Abweichung von der Route, Berührung. Danach dunkelt es nach einstellbarer Zeit ab (Standard 8 s).
- **AKK-4** Die Karte wird nur berechnet, wenn sie sichtbar ist.
- **AKK-5** Die App speichert den Akkuverbrauch je Fahrt und zeigt ihn in Prozent pro Stunde.
- **AKK-6** Zielwerte **[ANNAHME]**: Sparansicht höchstens 8 %/h, Karte dauerhaft an höchstens 18 %/h. Nach der ersten Messfahrt anpassen.

### 4.5 Export (EXP)

- **EXP-1** Jede beendete Fahrt wird als FIT-Datei gespeichert, mit Leistung, Puls, Trittfrequenz, Runden und Pausen.
- **EXP-2** Teilen über das Android-Menü. Der Upload zu Strava bleibt Handarbeit.
- **EXP-3** Liste der Fahrten mit Datum, Distanz, Zeit, Schnittleistung. Löschen nur mit Rückfrage.

### 4.6 Karte und Route (KAR)

- **KAR-1** Die Vektorkarte liegt als Datei auf dem Gerät und funktioniert ohne Netz, einschließlich Schriften und Symbolen.
- **KAR-2** Karte in Fahrtrichtung oder nach Norden, Position im unteren Drittel, dunkles und helles Design.
- **KAR-3** GPX importieren, auch über „Teilen“ aus anderen Apps. Route deutlich sichtbar, Reststrecke und Resthöhenmeter als Felder.
- **KAR-4** Warnung bei Abweichung über 40 m für länger als 5 Sekunden. Entwarnung bei Rückkehr.
- **KAR-5** Höhenprofil der Route mit aktueller Position.
- **KAR-6** Anstiege voraus: Anstiege der Route werden aus dem Höhenprofil erkannt (Schwelle **[ANNAHME]**: mindestens 500 m lang, im Schnitt mindestens 3 %). Für den aktuellen bzw. nächsten Anstieg: Restlänge, Resthöhenmeter, aktuelle und mittlere Steigung, Profil des Anstiegs mit Abschnitten farbig nach Steigung. Liste der kommenden Anstiege mit Entfernung.

### 4.7 Training (TRN)

- **TRN-1** Strukturierte Einheiten als ZWO-Datei importieren. Ziele in % FTP werden in Watt umgerechnet.
- **TRN-2** Trainingsseite mit Zielbereich, Ist-Leistung (3 s), Restzeit des Intervalls und nächstem Intervall.
- **TRN-3** Auf einen Blick erkennbar: zu niedrig, im Ziel, zu hoch, durch Farbe **und** Symbol.
- **TRN-4** Ton und Vibration 5 Sekunden vor jedem Wechsel.
- **TRN-5** Intervall überspringen, wiederholen, Einheit anhalten.
- **TRN-6** Einfacher Editor: Dauer, Ziel in Watt, % FTP oder Pulsbereich, Wiederholungen.

### 4.8 Navigation (NAV)

- **NAV-1** Abbiegehinweise mit Pfeil, Entfernung und Straßenname, sofern vorhanden. Ankündigung bei etwa 200 m und 50 m, abhängig vom Tempo.
- **NAV-2** Hinweise auch für importierte GPX-Routen.
- **NAV-3** Offline-Neuberechnung nach Verlassen der Route, zurück zur Route oder direkt zum Ziel.
- **NAV-4** Ziel auf der Karte wählen, Profile Rennrad und Gravel.
- **NAV-5** Trainingsvorgabe und Abbiegehinweis passen gleichzeitig auf eine Seite.
- **NAV-6** Felder Restfahrzeit und Ankunftszeit bis zum Ende der Route, geschätzt aus dem bisherigen Schnitt und den Resthöhenmetern **[ANNAHME]**.

### 4.9 Erinnerungen und Alarme (ALM)

Alle Alarme mit Ton, Vibration und hellem Display (wie AKK-3), einzeln abschaltbar.

- **ALM-1** Erinnerung an Essen und Trinken nach Zeit oder Distanz, Abstände einstellbar (Standard **[ANNAHME]**: Trinken alle 20 min, Essen alle 45 min). Bestätigen mit einem Tippen.
- **ALM-2** Bereichsalarme für Puls und Leistung (Ober- und Untergrenze), unabhängig vom Training. Während einer Trainingseinheit gelten die Ziele der Einheit (TRN-3). Ein Alarm wiederholt sich frühestens nach 60 s **[ANNAHME]**.
- **ALM-3** Warnung, wenn die geschätzte Ankunft (NAV-6) nach Sonnenuntergang liegt. Sonnenuntergang wird offline aus Position und Datum berechnet. Feld „Zeit bis Sonnenuntergang“.

## 5. Technische Vorgaben

- **Module:** `core` (reines Kotlin ohne Android: Datenmodell, Berechnungen, Parser, Training, Navigation), `app` (Android, Dienst, Bluetooth, Oberfläche). Alles, was sich ohne Handy testen lässt, gehört in `core`.
- **Simulator:** Eine abspielbare Fahrt (GPS, Puls, Leistung, Aussetzer) ersetzt echte Sensoren in Tests und im Emulator. Wird zuerst gebaut.
- **Aufzeichnung:** Anhängendes Protokoll auf dem Speicher. Die FIT-Datei entsteht erst beim Beenden daraus.
- **FIT:** eigener Schreiber in `core` (`FitExport`). Das offizielle FIT Java SDK von Garmin darf laut Lizenz nicht weitergegeben werden und steckt deshalb nicht in der öffentlichen APK. Es dient nur in den Tests dazu, jede erzeugte Datei zurückzulesen und zu prüfen.
- **Karte:** MapLibre Native für Android ab 11.7, lokale PMTiles-Datei (`pmtiles://file://…`). Alle Kartendaten in **einer** Datei. Quelle: OpenStreetMap-Auszug, zunächst Oberbayern und Schwaben **[ANNAHME]**. Der Hinweis „© OpenStreetMap-Mitwirkende“ ist sichtbar.
- **Routing:** BRouter (MIT-Lizenz). Zuerst die Dienst-Schnittstelle der installierten BRouter-App nutzen, nur bei Problemen als Bibliothek einbinden.
- **Bibliotheken:** Jede neue Abhängigkeit in `docs/entscheidungen.md` mit einem Satz begründen.

## 6. Abnahme

| Meilenstein | Bestanden, wenn |
|---|---|
| **M1** Grundfunktion | 2 Stunden Fahrt ohne Aussetzer der App. Die FIT-Datei wird von Strava angenommen. Distanz höchstens 2 % und Schnittleistung höchstens 2 % neben der Vergleichsaufzeichnung der Fenix. |
| **M2** Karte | 1 Stunde entlang einer GPX-Route im Flugmodus. Abweichung wird gemeldet. |
| **M3** Training | Eine importierte Einheit mit mindestens 4 Intervallen draußen gefahren, ohne anzuhalten. |
| **M4** Navigation | 30 km mit Abbiegehinweisen, dabei einmal absichtlich falsch abbiegen. Die Neuberechnung dauert höchstens 15 Sekunden. |

Für den Leistungsvergleich in M1 muss der Leistungsmesser mit App und Uhr gleichzeitig verbunden sein, am einfachsten die Uhr über ANT+ und das Handy über Bluetooth.

## 7. Bekannte Risiken

| Risiko | Gegenmaßnahme |
|---|---|
| Android/OxygenOS beendet die App im Hintergrund | Vordergrunddienst, Hinweis zur Akku-Optimierung beim ersten Start, Test mit ausgeschaltetem Display |
| Display in praller Sonne zu dunkel | Vor dem Bau mit einer fertigen App prüfen. Das lässt sich per Software nicht lösen. |
| Handy drosselt bei Hitze die Helligkeit | Temperatur mitprotokollieren, nicht in der Sonne laden |
| Navigation oder Training falsch | Die App ist eine Hilfe. Verkehr und Beschilderung gehen vor. |
