# Arbeitsplan

Jedes Paket endet mit einer App, die baut und startet. Jeder Schritt darin ist ein eigener Commit und damit eine mögliche Haltestelle.

**Größe:** S = klein, M = mittel. Wie viel pro Sitzung angegangen wird, entscheidet Simon nach Augenmaß (Limitprüfung seit AP11 abgeschafft; `docs/verbrauch.csv` bleibt als Verlauf).
**Status:** `[ ]` offen · `[~]` angefangen · `[x]` fertig · `[T]` gebaut, Test durch Simon fehlt

## Stand

- **Nächster Schritt:** AP13 und AP14 sind auf `main` (`v1.0.29`). AP15 ist gebaut auf `claude/project-thread-po0fzl` (PR), Test AP15 unten; auf `main` erst mit Simons Zustimmung. Danach Tests AP13–AP15 und Meilenstein M4 (nur Simon gibt frei). AP12 ist auf `main`, M3 steht noch aus (nur Simon gibt frei). AP10 und AP11 sind auf `main` (`v1.0.26`), Kartenknöpfe korrigiert (`v1.0.27`), Test AP11 unten. AP09 ist auf `main` (`v1.0.25`); Meilensteine M1 und M2 gibt nur Simon frei. AP03 bis AP08 sind auf `main`. Offene Tests: Wiederverbindung (AP03), Leistung, Trittfrequenz, Nullpunktabgleich, Batteriestand (AP04), Ablesbarkeit am Lenker (AP05; Sonnendesign, Sperre und Wischen im Kreis von Simon getestet, Sparansicht bleibt absichtlich schwarz, AKK-2), Akku-Dauerlauf (AP07; Rest von AP07 von Simon getestet), Karte (AP08, siehe unten). 
- **AP20 (AXS-Akku)** ist auf `main` (`v1.0.33`). Test von Simon 2026-12-19: Schaltwerk 65 % (7,79 V) erkannt, aber als „niedrig“ markiert, weil das Teil selbst Zustand 2 meldet; Schalthebel erscheinen nicht (senden keinen Akku). Korrektur AP20.3 auf `claude/project-thread-c1hml3`: mit Prozent zählen SRAMs Prozentschwellen.
- **Test AP20 für Simon:** AXS-App am Handy schließen. „Sensoren“ öffnen, „Sensoren suchen“, Rad anheben und schütteln: Unter „SRAM AXS“ erscheint „Schaltwerk · NN % (x,xx V)“ mit Uhrzeit. Ein Schalthebel taucht nur auf, wenn er selbst einen Akkustand sendet (bei Red AXS nicht). In „Datenseiten und Zonen“ das Feld „AXS-Akku“ auf eine Seite legen, Fahrt starten: Wert erscheint nach der ersten Bewegung. Bei niedrigem Stand ist der Balken links am Feld rot. Bitte melden: was angezeigt wird und ob es zur AXS-App passt.
- **AP16 (Fixes aus externem Review)** ist gebaut auf `claude/project-thread-z4hbir` (PR), auf `main` erst mit Simons Zustimmung. Schritt 1 mit `core`-Test geprüft, Schritte 2 und 3 nur gebaut.
- **Test AP16 für Simon (nicht auf dem Handy getestet):** Normale Fahrt starten, beenden, zweite Fahrt starten und beenden: Unter „Fahrten“ stehen zwei getrennte Fahrten. Ein Speicherfehler lässt sich nicht gezielt auslösen; erscheint unten ein roter Balken „Speicherfehler …“, verschwindet er durch Tippen.
- **Test AP13 für Simon (nur gebaut und mit `core`-Tests geprüft, nicht auf dem Handy getestet):**
  1. BRouter aus dem Play Store oder F-Droid installieren, einmal öffnen, Speicherort bestätigen und unter „Download Manager“ die Kacheln `E10_N45` und `E5_N45` laden (zusammen einige hundert MB, WLAN).
  2. Menü → „Karte“ → eine GPX-Route in der Region importieren → „Mit BRouter“. Erwartet: nach wenigen Sekunden „Route berechnet in … s: BRouter: … · … Hinweise“, die Linie folgt nun Straßen von Start zu Ziel. Ohne BRouter oder Kacheln erscheint eine deutsche Fehlermeldung.
  3. Achtung: Die berechnete Route ersetzt die importierte. Danach die GPX bei Bedarf neu importieren.
  4. GPX-Hinweise: eine Komoot-GPX importieren. Nach „Route geladen“ folgt nach einigen Sekunden „… Abbiegehinweise, davon … aus der Kurvenform“. Erwartet: etwa so viele Hinweise wie Abbiegungen bei Komoot, wenige aus der Kurvenform. Bitte beide Zahlen und die Komoot-Zahl melden. Angezeigt werden die Hinweise erst ab AP14.
  5. Ohne BRouter (oder Kacheln) muss die Meldung „ohne BRouter“ bzw. den Fehler nennen; alle Hinweise kommen dann aus der Kurvenform.
- **Test AP15 für Simon (nur gebaut und mit `core`-Tests geprüft, nicht auf dem Handy getestet):**
  1. Menü → „Karte“: dritte Zeile mit Profil („Rennrad“, Tippen wechselt zu „Gravel“) und „Mit BRouter“. Lange auf die Karte tippen → „Route hierher?“ → „Berechnen“. Ohne laufende Fahrt wird die letzte GPS-Position genommen (höchstens 10 min alt).
  2. Mit Route fahren und absichtlich falsch abbiegen. Nach der Abweichungswarnung (40 m, 5 s) erscheint „Neu berechnet in … s, zurück zur Route“ bzw. „direkt zum Ziel“; die Hinweise gelten danach für die neue Route. M4 verlangt höchstens 15 s.
  3. Bleibt man abseits, wird frühestens nach 30 s neu gerechnet. Die importierte GPX wird durch die neu berechnete Route ersetzt.
- **Test AP14 für Simon (nur gebaut und mit `core`-Tests geprüft, nicht auf dem Handy getestet):**
  1. GPX mit Abbiegungen in der Nähe importieren, warten bis „… Abbiegehinweise“ erscheint, Fahrt starten und losfahren.
  2. Kartenseite: oben über der Karte die Hinweisleiste mit Pfeil, Entfernung und Text. Etwa 30 s vor der Abbiegung (bei 25 km/h gut 200 m) zwei kurze Töne mit Vibration, etwa 8 s vorher (gut 50 m) ein langer Ton; das Display wird jeweils hell.
  3. Mit laufender Trainingseinheit: dieselbe Leiste oben auf der Trainingsseite, Vorgabe bleibt lesbar (NAV-5).
  4. Bitte melden: Kommen die Ansagen zu früh oder zu spät? Sind die Töne von „Route verlassen“ und von der Trainingseinheit zu unterscheiden? Pfeile verständlich, besonders Kreisverkehr und Wenden?
  5. Abseits der Route verschwindet die Leiste und es gibt nur die Abweichungswarnung.
- **Test AP12 für Simon:**
  1. Menü → „Training“: Die bisher importierte Einheit steht in der Liste. „ZWO importieren“ fügt eine weitere hinzu, statt sie zu ersetzen.
  2. „Neu“: Vorlage (Einfahren, 4 × Intervall/Erholung, Ausfahren). Namen ändern, „+ Intervall“ und „+ Wiederholung“, ▲/▼, „Verdoppeln“, „Entfernen“ ausprobieren. Oben steht die Gesamtdauer. Dauer als „m:ss“ oder ganze Minuten.
  3. Ziele umschalten: „% FTP“ (bei Einfahren, Rampe, Ausfahren von–bis), „Watt“, „Puls“ von–bis, „frei“. Eine falsche Eingabe (z. B. Dauer „x“) meldet beim Speichern rot „Block n: …“.
  4. Speichern, Einheit öffnen: Intervallliste stimmt. „Ändern“ öffnet sie wieder, „Kopieren“ legt „… (Kopie)“ an, „Löschen“ fragt nach. „Abbrechen“ mit Änderungen fragt, ob verworfen werden soll.
  5. Eine Einheit mit Pulsziel in einer Simulator-Fahrt starten: Auf der Trainingsseite steht dann „Puls /min“ mit dem Bereich statt der Leistung, Farbe und Symbol wie bei Watt. Einheit nur mit Watt- oder Pulszielen startet auch ohne eingetragene FTP.
  6. Ist der Editor am Handy gut bedienbar (Feldbreiten, Tastatur verdeckt nichts)?
- **Test AP11 für Simon:**
  1. Unter „Datenseiten und Zonen“ eine FTP eintragen. `docs/testeinheit.zwo` aufs Handy laden, Menü → „Training“ → „ZWO importieren“: Name, 8:00, Intervallliste mit Watt.
  2. Simulator-Fahrt starten, Menü → „Training“ → „Einheit starten“: Die App springt auf die Trainingsseite (nach der Sparansicht). Oben Intervall, Ziel und Restzeit, Mitte die 3-s-Leistung auf Blau (▲ zu niedrig), Grün (● im Ziel) oder Rot (▼ zu hoch), unten das nächste Intervall.
  3. 5 s vor jedem Wechsel drei kurze Töne und Vibration, beim Wechsel ein langer Ton, am Ende eine Tonfolge; das dunkle Display wird jeweils hell. Auch auf einer anderen Seite prüfen.
  4. „↺ Nochmal“ beginnt das Intervall neu, „❚❚ Anhalten“ hält die Zeit an, „Weiter ⏭“ springt zum nächsten. Mit Sperre gehen die Knöpfe nicht. Am Ende „Schließen“: Die Trainingsseite verschwindet.
  5. Sind Ziffern, Farben und Symbol am Lenker gut lesbar? Ist der Zielbereich ±5 %, mindestens ±10 W, sinnvoll?
- **Test AP09 für Simon** (ab `v1.0.25`):
  1. `docs/testroute-simulator.gpx` aufs Handy laden. In Dateimanager oder Drive „Teilen“ bzw. „Öffnen mit“ → Bikecomputer: Einblendung „Route geladen: Testroute Simulator · … km · … hm“. Alternativ Menü → „Karte“ → „Route importieren“. „Route löschen“ entfernt sie.
  2. Mit eigener Karte (Raum München): Simulator-Fahrt starten, Kartenseite: Route als magentafarbene Linie mit weißem Rand, unten das Höhenprofil, der gefahrene Teil wird kräftig.
  3. Nach etwa 10 min Simulatorfahrt verläuft die Route 2 min lang 120 m daneben: nach 5 s roter Balken „Route verlassen · … m“ über jeder Seite, Vibration, Ton, Display wird hell. Bei Rückkehr kurzes Vibrieren und der Balken verschwindet. Auch mit dunklem Display oder auf einer anderen Seite prüfen.
  4. In „Datenseiten und Zonen“ die Felder „Reststrecke“ und „Rest-Höhenmeter“ auf eine Seite legen: zählen herunter, ohne Route „–“.
  5. Echte Route, z. B. aus Komoot exportiert oder geteilt: Import klappt, Linie liegt auf den Straßen.
- **Test AP08 für Simon:**
  1. Flugmodus an. Menü → „Karte“: Testkarte Florenz mit Straßen, Gebäuden, Wasser und deutschen Namen. Verschieben und Zoomen gehen.
  2. Regionsauszug nach `docs/karten.md` am PC erstellen, aufs Handy kopieren, „Karte importieren“. Danach zeigt die Karte die Region; Größe und Zoomstufen stehen unten links.
  3. Simulator-Fahrt starten, zur Seite vor dem Menü wischen: Pfeil im unteren Drittel, Karte dreht in Fahrtrichtung (Simulator fährt bei München, also nur mit eigener Karte sichtbar). In „Datenseiten und Zonen“ „Karte nach Norden“ einschalten: Norden bleibt oben. Sonnendesign: helle Karte.
  4. Wischen über der Karte wechselt die Seite. Lässt sich die Karte auf der Wischseite nicht zoomen, ist das Absicht (Zoom fest 15).
  5. Akku: eine Messfahrt nur auf der Kartenseite (AKK-6, Ziel ≤ 18 %/h), Wert in „Fahrten“.
- **Test AP06/AP07 für Simon:**
  1. Simulator-Fahrt einige Minuten, beenden. Menü → „Fahrten“: Eintrag mit Datum, km, Fahrzeit, Ø W. „Teilen (FIT)“ → Datei z. B. in Google Drive ablegen und auf strava.com/upload/select hochladen. Löschen fragt nach. (Von Simon getestet: FIT-Export erfolgreich, Upload zu Coros klappt. Echte Ausfahrt steht noch aus.)
  2. Während der Fahrt: Display bleibt an und wird nach 8 s dunkel; Berühren, Runde oder Pause machen es hell. Ganz links die Sparansicht (schwarz, 3 Felder). Ist die Dunkelstufe (`DIM_BRIGHTNESS` = 0,01) draußen zu dunkel oder zu hell?
  3. Steht im Menü der rote Akku-Hinweis: „App-Info öffnen“ → Akku → Uneingeschränkt. Danach verschwindet der Hinweis.
  4. Dauerlauf: Simulator-Fahrt mit Display aus bzw. dunkel 3 h laufen lassen, Akkustand vorher notieren. Danach in „Fahrten“ den Wert „Akku %/h“ ablesen (Ziel Sparansicht ≤ 8 %/h, AKK-6).
- **Offen für Simon:** Annahmen im Lastenheft prüfen (Kapitel 2, 4.4, 5). AP02 von Simon getestet: normale Aufzeichnung und „Beenden erzwingen“ mit Fortsetzen funktionieren (`v1.0.14`).
- **Bekannte Fehler:** keine
- **Merkposten Training (AP10, AP11, AP12):**
  - Einheiten je als `files/workouts/<id>.zwo` (`w<Zeit>`, die alte `workout.zwo` bleibt dabei). Importe werden unverändert abgelegt, Editor und Kopie schreiben die Datei neu (`WorkoutDraft.toZwo`); Textereignisse aus Zwift gehen dabei verloren.
  - Watt und Puls stehen als eigene Attribute in der ZWO (`Watts`, `HrLow`/`HrHigh`, in `IntervalsT` mit `On`/`Off`). Zwift und andere übergehen sie; dort hat das Intervall dann kein Ziel.
  - Pulsziel wird mit dem aktuellen Puls bewertet, Grenzen wie eingegeben (keine Toleranz).
  - Rampen nur bei Einfahren, Rampe, Ausfahren; Wiederholungen nur aus Belastung und optional Erholung (wie ZWO `IntervalsT`). `WorkoutSession` lebt nur während der Fahrt; das Ende der Fahrt beendet sie. Der Sekundentakt läuft im Aufzeichnungsdienst, unabhängig vom GPS.
  - Die Einheit läuft bei Auto-Pause und manueller Fahrtpause weiter ([ANNAHME]); anhalten nur über den Knopf.
  - Starten oder Beenden ändert die Seitenzahl, der Pager beginnt dann neu (bei laufender Fahrt auf Seite 1 = Trainingsseite).
  - Zielbereich ±5 %, mindestens ±10 W (`TargetBand`, [ANNAHME]). Bewertet wird die 3-s-Leistung.
- **Merkposten Route (AP09):**
  - Eine aktive Route in `files/routes/route.gpx` (`route/RouteStore`). GPX 1.0/1.1, Trackpunkte vor Routenpunkten, SAX ohne DTD/externe Entitäten, höchstens 50 MB.
  - Anstieg mit 3 m Hysterese (`GpxRoute.CLIMB_THRESHOLD_M`, [ANNAHME], mit Komoot/Strava vergleichen). Entwarnung unter 30 m ([ANNAHME]).
  - `RouteMatcher`: Fenster 50 m zurück und 600 m voraus um die letzte Position, bei Gleichstand Fortschritt nach vorn; erst ohne Treffer ganze Route. Neue Route oder Fortsetzen: Suche beginnt global.
  - „Teilen“-Filter: gpx+xml, gpx, xml, octet-stream. Die App erscheint deshalb auch beim Teilen anderer Binärdateien; ein falscher Import meldet nur einen Fehler.
- **Merkposten Karte (AP08):**
  - MapLibre 13.8.0 fest offline (`MapLibre.setConnected(false)`), Netzrechte aus dem Manifest entfernt, Play-Variante ohne INTERNET. Nur im Simulator nicht prüfbar (kein Emulator in der Cloud-Sitzung): Stil, Daten, Schriften und Symbole wurden mit MapLibre Native am PC gezeichnet und angesehen, nicht auf dem Handy.
  - Stil aus `@protomaps/basemaps` 5.7.2 (Kachelschema v4). Die Testkarte (Florenz, ursprünglich Schema v3) ist mit `tools/karte/testkarte_v4.mjs` auf v4 umgeschrieben. Schriften nur Zeichenbereiche 0–511 und 8192–8447; seltene Zeichen fehlen dann in Namen.
  - Karten liegen in `files/maps/`; ein Import heißt `karte-<Zeit>.pmtiles`, die Testkarte wird aus den Assets kopiert. Vor dem Import 500 MB Reserve.
  - Position kommt aus `RecordingService.status.last` (1 Hz), Richtung aus `core/HeadingTracker` (erst nach 10 m Bewegung). Der Pfeil wird zwischen den Punkten mit höchstens 10 Bildern/s animiert (`MAX_ANIMATION_FPS`, Akku).
  - Die Kartenseite ist seit AP08.4 geteilt: oben 60 % Karte, unten 6 Felder (Vorgabe Tempo, 3-s-Leistung, Puls, Trittfrequenz, Distanz, Fahrzeit). Eine Karte über die ganze Höhe gibt es nicht mehr. Die Position steht im unteren Drittel des Kartenteils.
  - Auf der Wischseite hat die Karte keine Gesten (Überlagerung in `MapPage`), Zoom fest 15. Die Kartenseite dunkelt wie die Datenseiten ab.
  - APK: native MapLibre-Bibliotheken nur arm64-v8a und x86_64; Debug-APK jetzt 54 MB.
- **Merkposten Export und Akku (AP06, AP07):**
  - FIT-Datei mit eigenem Schreiber (`core/FitExport`), das Garmin-SDK nur in den Tests (Lizenz, `docs/entscheidungen.md`). Von Simon so entschieden, Lastenheft Kapitel 5 angepasst.
  - Je Fahrt in `files/rides/`: `<Start>.log`, `.fit`, `.summary`. FIT und Kurzfassung entstehen beim Beenden im Hintergrund, fehlende baut die Liste nach. Ältere Fahrten ohne FIT bekommen so beim Teilen eine.
  - Akku: Android meldet nur ganze Prozent. %/h zählt zwischen erstem und letztem Wechsel, braucht mindestens 10 min dazwischen und kein Laden. Bei kurzen Fahrten steht „–“.
  - Abdunkeln nur auf den Datenseiten während der Fahrt. Im Menü gelten Systemhelligkeit und Bildschirm-Timeout. Hell = Systemhelligkeit (auch automatisch).
  - Der Akkuverbrauch wird nicht nach Ansicht getrennt (Sparansicht/Karte, AKK-6). Für den Vergleich je Messfahrt nur eine Ansicht nutzen.
- **Merkposten Datenseiten (AP05):**
  - `rememberPageSnapshot` liest Werte nur auf die volle Sekunde (AKK-1); Seiten zeichnen nur bei neuem Abzug.
  - Ohne eingetragene FTP bzw. Maximalpuls gibt es keine Zonen (Feld zeigt „–“).
  - Ziffernhöhe bei 4 Feldern nur gerechnet (≈ 21 mm), nicht gemessen. Lange Werte wie „1:01:01“ werden kleiner, deshalb steht die Fahrzeit nicht auf der 4er-Seite.
  - Start, Pause, Runde und Beenden gibt es nur auf der letzten Seite (Menü). Die Sperre-Fläche ist 14 mm hoch (88 dp), die Knöpfe im Menü sind kleiner, dort wird bei der Fahrt nicht getippt.
- **Merkposten Sensoren (AP03):**
  - `RecordingService` verbindet beim Start alle gekoppelten Pulsgurte (`SensorConnections`, verbindet nach Abbruch selbst neu). Der Puls kommt über `FreshValue` (3 s) in jeden GPS-Datenpunkt; im Simulator-Modus ersetzt ein echter Gurt den simulierten Puls.
  - Datenpunkte entstehen nur mit GPS-Fix. Ohne Fix (drinnen, Tunnel) werden auch Puls, Leistung und Trittfrequenz nicht aufgezeichnet. Ein eigener 1-Hz-Takt im Dienst würde das lösen. In AP04 bewusst nicht umgesetzt (außerhalb des Pakets); Entscheidung durch Simon offen.
  - Nullpunktabgleich und Batteriestand gibt es nur während einer Aufzeichnung, weil nur dann Verbindungen bestehen.
- **Merkposten Aufzeichnung (AP02):**
  - Bedienereignisse (Pause, Runde …) mit ihrer echten Zeit protokollieren. Sie liegen zwischen zwei Datenpunkten. Liegt ein Ereignis auf derselben ms wie ein Datenpunkt, verarbeitet `RideComputer.compute` das Ereignis zuerst (nur Stop danach).
  - Der Simulator (`Simulator.generate()`) ist die Datenquelle für den Emulator. Er erzeugt ca. 47 min Beispielfahrt mit Aussetzern.
  - `RecordingService` meldet Datenpunkte an `RecordingService.status` und schreibt sie über `RideLogFile` nach `files/rides/current.log` (Format: `core/RideLog`). Beim Beenden wird daraus `rides/<Startzeit>.log`. Bedienereignisse kommen als Intent-Aktionen (`RecordingService.pause/resume/lap/stop`) und tragen die Systemzeit. GPS-Datenpunkte tragen ebenfalls die Systemzeit beim Empfang (eine Uhr für alles). Live-Werte rechnet ein `RideComputer` im Dienst; nach Fortsetzen über `RideComputer.replay`. Die Bedienung (`RecordingPanel`) steht seit AP05 auf der letzten Datenseite (Menü).
  - Die Strecke vom Start bis zum ersten GPS-Fix fehlt, die Fahrzeit zählt aber ab Start. Bei 2 h Fahrt liegt der Fehler unter 0,02 %.

## Stufe 1: Grundfunktion (M1)

### [x] AP00 Einrichtung (S)
1. [x] Limit-Anzeige prüfen: `python3 .claude/nutzungslimit.py --pruefen`. Fehlt Python oder heißt es anders, den Befehl in `.claude/settings.json` und `CLAUDE.md` anpassen oder das Skript nach PowerShell übertragen.
2. [x] Git-Repository mit passender `.gitignore`, Android-SDK und JDK prüfen
3. [x] Gradle-Projekt mit Modulen `core` und `app`, leere schwarze Startseite

**Fertig, wenn:** `./gradlew :core:test :app:assembleDebug` läuft und die App auf dem Handy startet.

### [x] AP01 Datenmodell und Simulator (M)
1. [x] Datenpunkt, Fahrt, Runde, Pause in `core`
2. [x] Berechnungen: Distanz, Schnitt, gleitende Leistung, NP, Höhenmeter, automatische Pause
3. [x] Simulator mit Beispielfahrt samt Sensoraussetzern

**Deckt ab:** REC-2, REC-5, REC-6 · **Fertig, wenn:** Tests decken Pause, fehlende Werte und Aussetzer ab.

### [x] AP02 GPS und sichere Aufzeichnung (M)
1. [x] Berechtigungen und Vordergrunddienst
2. [x] Anhängendes Protokoll, Wiederherstellung nach Abbruch
3. [x] Start, Pause, Runde, Beenden mit einfacher Oberfläche

**Deckt ab:** REC-1, REC-3, REC-4 · **Fertig, wenn:** nach erzwungenem Beenden während der Simulation fehlen höchstens 5 Sekunden.

### [T] AP03 Bluetooth-Grundlage und Puls (M)
1. [T] Suche, Kopplung, gespeicherte Sensoren, geteilt in:
   - 1a. [T] Suche, Speichern, Benennen, Entfernen (`sensors/SensorScreen`, `SensorStore` in SharedPreferences, `SensorScanner` filtert nach Dienst 0x180D)
   - 1b. [T] Verbinden, Puls-Benachrichtigungen, Puls in den Datenpunkt (`sensors/SensorConnections`, `core/FreshValue`)
2. [x] Puls auswerten, mit Tests aus Beispielbytes (`core/HeartRateParser`)
3. [T] Automatische Wiederverbindung, „--“ nach 3 Sekunden (`core/ReconnectBackoff`, `autoConnect` nach Abbruch)

**Deckt ab:** SEN-1 bis SEN-3 · **Test Simon:** Gurt abnehmen, 1 Minute warten, wieder anlegen.

### [T] AP04 Leistung und Trittfrequenz (M)
1. [x] Leistungsdaten auswerten, einschließlich optionaler Felder (`core/CyclingPowerParser`)
2. [x] Trittfrequenz aus Kurbeldaten, Überlauf und Stillstand (`core/CadenceCalculator`, Stillstand nach 3 s ohne Umdrehung = 0)
3. [T] Nullpunktabgleich, Batteriestand, Tempo-/Trittfrequenzsensor, geteilt in:
   - 3a. [T] Leistungsmesser und Trittfrequenzsensor koppeln und verbinden, Leistung und Trittfrequenz in den Datenpunkt (Trittfrequenz: eigener Sensor vor Leistungsmesser; L/R-Balance als `Sample.leftBalancePercent`)
   - 3b. [T] Nullpunktabgleich (0x2A66) und Batteriestand (0x2A19) (`core/PowerControl`, GATT-Warteschlange in `SensorConnections`)

**Deckt ab:** SEN-4 bis SEN-6 · **Test Simon:** Werte mit der Uhr vergleichen.

### [T] AP05 Datenseiten (M)
1. [T] Felder und Seiten mit schwarzem Design, geteilt in:
   - 1a. [x] `core`: Feldkatalog mit Formatierung (fehlend = „–“), Zonen aus FTP/Maximalpuls, Steigung im `RideComputer` (`core/DataField`, `core/Zones`; Leistungszone aus 3-s-Leistung)
   - 1b. [T] Oberfläche: Seiten wischen, Raster mit 1 bis 8 Feldern, Ziffern ≥ 15 mm bei 4 Feldern, Zonen mit Farbe und Zahl, höchstens 1 Neuzeichnung pro Sekunde, feste Standardseiten (`pages/DataPages.kt`; letzte Seite = bisheriges Menü)
2. [T] Seiten belegen, FTP, Maximalpuls und Zonen einstellen, geteilt in:
   - 2a. [x] `core`: Anzeige-Einstellungen (Seiten, FTP, Maximalpuls, Zonengrenzen) mit Prüfung und Speicherformat (`core/DisplaySettings`)
   - 2b. [T] Einstellungsseite in der App, gespeichert in SharedPreferences, Datenseiten nutzen sie (`pages/SettingsScreen.kt`, Menü „Datenseiten und Zonen“)
3. [x] Sonnendesign (Schalter in „Datenseiten und Zonen“), Sperre (Feld oben rechts: Tippen sperrt, lang drücken entsperrt; gesperrt kein Wischen)
4. [T] Seiten im Kreis wischen (Wunsch Simon): vom Menü nach links zur Sparansicht, von der Sparansicht nach rechts zum Menü (`core/PageLoop`, viele virtuelle Seiten im Pager)

**Deckt ab:** ANZ-1 bis ANZ-6, AKK-1 · **Test Simon:** Ablesbarkeit draußen am Lenker.

### [T] AP06 FIT-Export und Fahrtenliste (M)
1. [x] Protokoll in FIT umwandeln, Test liest die Datei zurück (`core/FitExport`, eigener Schreiber, Test mit Garmin-SDK)
2. [T] Fahrtenliste, Teilen, Löschen (`rides/RideListScreen.kt`, Menü „Fahrten“; FIT und Kurzfassung `<Start>.fit`/`.summary` neben dem Protokoll, fehlende werden nachgebaut)

**Deckt ab:** EXP-1 bis EXP-3 · **Test Simon:** Datei auf strava.com/upload/select hochladen.

### [T] AP07 Akku und Dauerbetrieb (M)
1. [T] Sparansicht, Helligkeit nach Ereignis (Sparansicht = erste Seite, immer schwarz, 2–3 Felder; `pages/ScreenDimmer.kt`, `core/Brightness.kt`; Einstellung „Abdunkeln nach s“)
2. [T] Akkumessung je Fahrt (Akkustand als `B;`-Zeile im Protokoll, `core/BatteryUsage`: %/h zwischen erstem und letztem Prozentwechsel; Anzeige in der Fahrtenliste)
3. [T] Hinweis zur Akku-Optimierung, 3-Stunden-Lauf mit Simulator (Hinweis im Menü mit Knopf „App-Info öffnen“; Dauertest `core/LongRideTest` über 3 h; App-Simulator läuft jetzt gut 3 h)

**Deckt ab:** AKK-2, AKK-3, AKK-5, AKK-6 · **Danach Meilenstein M1.** Weiter erst, wenn Simon M1 bestanden meldet.

## Stufe 2: Karte (M2)

### [T] AP08 Offline-Karte (M)
1. [T] Kleine PMTiles-Testdatei im Flugmodus anzeigen, mit lokalen Schriften, geteilt in:
   - 1a. [T] MapLibre einbinden, Kartenseite zeigt eine kleine PMTiles-Testdatei ohne Netz, noch ohne Beschriftung (`map/MapScreen.kt`, `map/MapFiles.kt`, Menü „Karte“; Testkarte Florenz 1,7 MB in `assets/karte`, Skripte in `tools/karte`)
   - 1b. [T] Lokale Schriften und Beschriftungen (Noto Sans und Symbole aus `protomaps/basemaps-assets` unter `assets/karte`, deutsche Namen, Lizenzen in `assets/karte/LIZENZEN.txt`)
2. [T] Anleitung für den Regionsauszug in `docs/karten.md`, Import in die App (Knopf „Karte importieren“ auf der Kartenseite; Prüfung mit `core/PmTilesHeader`; Kopie nach `files/maps/karte-<Zeit>.pmtiles`)
3. [T] Position, Ausrichtung, dunkles und helles Design, OSM-Hinweis, geteilt in:
   - 3a. [x] `core`: Fahrtrichtung aus aufeinanderfolgenden Positionen, Einstellung „Karte nach Norden“ im Speicherformat (`core/HeadingTracker`, neue Richtung erst nach 10 m; `DisplaySettings.mapNorthUp`)
   - 3b. [T] Kartenseite beim Wischen vor dem Menü: Position im unteren Drittel, Norden oder Fahrtrichtung, helles Design mit dem Sonnendesign, OSM-Hinweis (`map/MapPage.kt`, `map/OfflineMap.kt`; Schalter „Karte nach Norden“ in „Datenseiten und Zonen“)

4. [T] Kartenseite: oben 60 % Karte (später Navigation), unten 40 % mit sechs Feldern in 3 Zeilen × 2, Felder einstellbar (Wunsch Simon; `DisplaySettings.mapFields`, `pages/FieldRows`, Einstellung „Kartenseite: 6 Felder“)
**Deckt ab:** KAR-1, KAR-2, AKK-4

### [T] AP09 GPX-Route (M)
1. [T] GPX lesen, auch über „Teilen“, geteilt in:
   - 1a. [x] `core`: GPX-Parser (Track- und Routenpunkte, Höhe optional), Streckenlänge und Höhenmeter je Punkt (`core/GpxRoute`)
   - 1b. [T] Import in der App: Knopf und „Teilen“/„Öffnen mit“ aus anderen Apps, Route in `files/routes/` gespeichert, Löschen (`route/RouteStore`, `route/RouteImport`, Knöpfe unter Menü → „Karte“)
   - 1c. [T] Route als deutliche Linie auf der Karte (Karten- und Wischseite; Magenta mit weißem Rand unter den Beschriftungen, `OfflineMap.showRoute`)
2. [x] Position auf der Route bestimmen. Tests mit Schleifen und doppelt befahrenen Strecken (`core/RouteMatcher`: Suchfenster um die letzte Position, sonst ganze Route)
3. [T] Abweichungswarnung, Reststrecke, Höhenprofil, geteilt in:
   - 3a. [x] `core`: Warnung über 40 m ab 5 s, Entwarnung unter 30 m (`core/OffRouteMonitor`); Felder „Reststrecke“ und „Rest-Höhenmeter“ (`DisplayContext.route`)
   - 3b. [T] Abgleich im Aufzeichnungsdienst (1 Hz, auch bei dunklem Display), Warnung als Banner, Vibration und Ton, Felder wählbar (`recording/RouteGuide`, Banner in `MainPager`; Test mit `docs/testroute-simulator.gpx`, Umweg nach etwa 10 min Simulatorfahrt, Ende-zu-Ende-Test `core/SimulatorRouteTest`)
   - 3c. [T] Höhenprofil der Route mit aktueller Position auf der Kartenseite (`core/ElevationProfile`, `map/ElevationStrip`; Streifen unten über der Karte, nur bei Routen mit Höhen)

**Deckt ab:** KAR-3 bis KAR-5 · **Danach Meilenstein M2.**

## Stufe 3: Training (M3)

### [x] AP10 Trainingslogik (S)
1. [x] ZWO lesen: Blöcke, Intervalle, Rampen (`core/Workout`, `ZwoParser`; Wiederholungen ausgerollt, Ziele als Anteil FTP, Watt über `targetWattsAt`)
2. [x] Ablaufsteuerung mit Überspringen, Wiederholen, Anhalten (`core/WorkoutRunner`: zeitgesteuert über `tick`, Ereignisse Intervallstart, Vorwarnung 5 s, Ende; ganze ZWO-Einheit im 1-Hz-Takt getestet)

**Deckt ab:** TRN-1, TRN-5 · **Fertig, wenn:** eine ganze Einheit im Simulator durchläuft.

### [T] AP11 Trainingsanzeige (M)
1. [T] Trainingsseite mit Zielbereich und Restzeit, geteilt in:
   - 1a. [x] `core`: Zielbereich (zu niedrig, im Ziel, zu hoch) mit Farbe und Symbol, Zeitformat (`core/TargetBand`)
   - 1b. [T] ZWO importieren (Menü „Training“), Einheit während der Fahrt starten und beenden (`training/WorkoutStore`, `WorkoutSession`, `TrainingScreen`; Sekundentakt im Aufzeichnungsdienst, Ende der Fahrt beendet die Einheit)
   - 1c. [T] Trainingsseite: Ziel, 3-s-Leistung, Restzeit, nächstes Intervall; erscheint als erste Seite nach der Sparansicht, solange eine Einheit läuft (`pages/TrainingPage`; Knöpfe Nochmal, Anhalten, Weiter; gesperrt ohne Bedienung)
2. [T] Ton, Vibration, Display aufhellen 5 s vor jedem Wechsel, beim Wechsel und am Ende (`recording/Signals`, gemeinsam mit der Routenwarnung)

**Deckt ab:** TRN-2 bis TRN-4

### [T] AP12 Trainingseditor (S)
1. [T] Einheiten anlegen, ändern, kopieren, geteilt in:
   - 1a. [x] `core`: Ziele in Watt und als Pulsbereich (`WorkoutStep`, Zielbereich für Puls, ZWO-Erweiterung `Watts`, `HrLow`/`HrHigh`); FTP nur noch für Ziele in % FTP nötig; Trainingsseite zeigt bei Pulsziel den Puls
   - 1b. [x] `core`: Editor-Modell mit Blöcken und Wiederholungen, Prüfung, Umwandlung von und zu `Workout`, ZWO-Schreiber (`core/WorkoutDraft`; Test: Schreiben und Zurücklesen, Import → Editor → Datei verlustfrei)
   - 1c. [T] Mehrere Einheiten (`files/workouts/<id>.zwo`, `training/WorkoutStore`): Import fügt hinzu, Liste im Menü „Training“, Einheit öffnen, starten, kopieren („… (Kopie)“), löschen mit Rückfrage
   - 1d. [T] Editor-Oberfläche: Name, Intervalle mit Art, Dauer, Ziel (W, % FTP, Puls, frei), Wiederholungsblöcke, Reihenfolge, Speichern (`training/WorkoutEditor`, Eingaben als Text in `core/WorkoutForm`, Prüfung beim Speichern)

**Deckt ab:** TRN-6 · **Danach Meilenstein M3.**

## Stufe 4: Navigation (M4)

### [T] AP13 Routing anbinden (M)
Voraussetzung auf dem Handy: BRouter-App (`btools.routingapp`, Play oder F-Droid) mit geladenen Kacheln für Oberbayern und Schwaben (`E10_N45.rd5`, `E5_N45.rd5`).
1. [T] BRouter über die Dienst-Schnittstelle ansprechen, eine Route berechnen, geteilt in:
   - 1a. [x] `core`: Anfrage als Parameterliste (`lonlats`, `profile`, `trackFormat=json`, `timode`, `maxRunningTime`) und Leser für die GeoJSON-Antwort (Punkte mit Höhe, Länge, Rohhinweise `voicehints`, Fehlertext) (`core/BRouter`, eigener kleiner JSON-Leser `core/Json`; Test mit gespeicherten Antworten)
   - 1b. [T] App: AIDL `IBRouterService` (MIT, aus BRouter übernommen), `<queries>` für `btools.routingapp`, `routing/BRouterClient` (binden, Aufruf im Hintergrund, Zeitlimit, Fehler „BRouter fehlt“, „Kacheln fehlen“); Menü „Route“ → „Mit BRouter neu berechnen“ (Start → Ziel der aktiven Route, Profil `fastbike`, Knopf „Mit BRouter“ im Menü „Karte“; Route wird als GPX gespeichert, `core/GpxWriter`)
2. [T] Abbiegehinweise in eigenes Format umwandeln: `core/TurnInstruction` (Art, Ausfahrt im Kreisverkehr, Strecke ab Start, Winkel), Zuordnung der BRouter-Befehle (abseits der Route und Luftlinie fallen weg, „Ziel erreicht“ kommt dazu), Hinweise mit der Route speichern (Begleitdatei `route.turns` neben `route.gpx` mit Punktzahl der Route; passt sie nicht, gilt die Route als ohne Hinweise; `RouteStore.turns`); Straßennamen liefert BRouter nicht, Feld bleibt `null`
3. [T] GPX-Routen mit Hinweisen versehen (Simon hat am 2026-12-18 gewählt: BRouter entlang ausgedünnter GPX-Punkte, Hinweise auf die GPX-Linie übertragen; wo BRouter abweicht, Hinweise aus der Kurvenform), geteilt in:
   - 3a. [x] `core/GpxTurnPlanner`: Wegpunkte für BRouter alle 500 m entlang der GPX, höchstens 300 (längere Routen mit größerem Abstand) ([ANNAHME])
   - 3b. [x] `core/TurnTransfer`: BRouter-Ergebnis auf die GPX-Linie übertragen: BRouter-Punkte mit `RouteMatcher` abgleichen, Abschnitte innerhalb 25 m gelten als abgedeckt ([ANNAHME]); Hinweis nur, wenn Abbiegepunkt und der Punkt danach auf der GPX liegen (keine Umwege zu Wegpunkten); Rest als nicht abgedeckte Abschnitte
   - 3c. [x] `core/GeometricTurns`: in nicht abgedeckten Abschnitten Richtungswechsel ab 40° über je 25 m vor und nach dem Punkt ([ANNAHME]), nah beieinander liegende zusammengefasst; ohne BRouter für die ganze Route
   - 3d. [T] App (`routing/RouteHints`): nach dem GPX-Import Hinweise im Hintergrund berechnen und speichern, Meldung mit Zahl der Hinweise (davon aus der Kurvenform)

**Deckt ab:** NAV-2, Grundlage für NAV-1

### [T] AP14 Abbiegehinweise (M)
1. [x] `core/TurnAnnouncer`: nächster Hinweis aus `RouteMatcher`-Fortschritt, Vorankündigung und Ansage nach Zeit bis zur Abbiegung (etwa 200 m und 50 m bei 25 km/h, [ANNAHME]: 30 s und 8 s, mindestens 50 m bzw. 20 m), jede Stufe nur einmal; Tests mit dem Simulator; Kurvenform übergeht zusammengeknäulte Abschnitte (GPS-Zittern beim Stehen)
2. [T] Anzeige mit Pfeil, Entfernung und ggf. Straßenname, Ton, Display aufhellen (wie Sperre/Sparansicht, `core/Brightness`); Hinweisleiste auf Kartenseite und Trainingsseite (NAV-5), geteilt in:
   - 2a. [T] Dienst: `RouteGuide` mit `TurnAnnouncer` und `RouteStore.turns`, nächster Hinweis im `RecordingStatus`; Signale „Abbiegung voraus“ (zwei kurze Töne) und „Jetzt abbiegen“ (ein langer Ton), Display wird hell
   - 2b. [T] Oberfläche (`nav/TurnBanner`, Texte in `core/TurnText`): Hinweisleiste mit Pfeil (eigene Vektorpfeile je `TurnType`, Kreisverkehr mit Ausfahrt), Entfernung und Straße; oben auf Karten- und Trainingsseite, nur mit Route und auf der Route

**Deckt ab:** NAV-1, NAV-5

### [T] AP15 Neuberechnung und Zielwahl (M)
1. [T] `core/RerouteController`: Auslöser ist die Abweichungswarnung (`OffRouteMonitor`, 40 m/5 s); Anfrage zurück zur Route (Wiedereinstieg vorn) oder direkt zum Ziel, je nachdem was kürzer ist ([ANNAHME]); höchstens eine Anfrage je 30 s, `maxRunningTime` 15 s (M4), geteilt in:
   - 1a. [x] `core/Reroute`: Wartezeit zwischen Anfragen, Plan (Wiedereinstieg 300 m vor der letzten Position auf der Route; direkt zum Ziel, wenn die Luftlinie zum Ziel kürzer ist als die halbe Reststrecke ab Wiedereinstieg, [ANNAHME]), neue Route = BRouter-Stück + Rest der alten Route mit ihren Hinweisen
   - 1b. [T] Dienst: bei Abweichungswarnung BRouter fragen, neue Route als aktive Route speichern (die alte GPX wird dabei ersetzt)
2. [T] Ziel durch langes Tippen auf die Karte, Profile Rennrad (`fastbike`) und Gravel (`gravel`), Wahl merken, geteilt in:
   - 2a. [T] Profil Rennrad/Gravel im Menü „Karte“ wählen (Knopf wechselt) und merken (`routing/RoutingProfile`), gilt für alle BRouter-Anfragen
   - 2b. [T] Menü „Karte“: langes Tippen → „Route hierher“ ab der aktuellen Position (laufende Fahrt oder letzte bekannte GPS-Position)

**Deckt ab:** NAV-3, NAV-4 · **Danach Meilenstein M4.**

## Nachbesserungen

### [T] AP16 Fixes aus externem Review (S)
1. [x] Beendetes `current.log` (Stop geschrieben, Umbenennen fehlgeschlagen oder Prozess beendet) vor einer neuen Fahrt archivieren, Fehler beim Umbenennen melden statt anzuhängen (`core/RideLogStore`, Test)
2. [T] Routenwechsel: eigene Temp-Datei je Vorgang, Prüfung „alte Route noch aktiv“ und Austausch unter derselben Sperre (`route/RouteStore`)
3. [T] Speicherfehler während der Fahrt und beim Beenden am Lenker anzeigen statt nur im Android-Log

## Stufe 5: Ergänzungen nach Edge-Vorbild

Aufgenommen am 2026-12-19 (Abgleich mit Garmin Edge 1060). Reihenfolge und Schritte werden vor Baubeginn verfeinert.

### [ ] AP17 Weitere Felder und automatische Runde (S)
1. [ ] `core`: IF, TSS, kJ, Kalorien, Schnitt-Trittfrequenz, Runden- und Maximalwerte (Tests)
2. [ ] Felder in der Seitenauswahl, Ersatzfelder ohne Leistungsmesser
3. [ ] Automatische Runde nach Distanz oder Position (`core`, Test)

**Deckt ab:** ANZ-2 (Ergänzung), ANZ-7, REC-7

### [ ] AP18 Erinnerungen und Alarme (S)
1. [ ] `core`: Erinnerungsplaner (Zeit/Distanz), Bereichsalarme mit Wiederholsperre (Tests)
2. [ ] Einstellungen und Anzeige mit Ton, Vibration, hellem Display

**Deckt ab:** ALM-1, ALM-2

### [ ] AP19 Anstiege und Ankunftszeit (M)
1. [ ] `core`: Anstiegserkennung aus dem Routenprofil, Fortschritt im Anstieg, Schätzung von Restfahrzeit und Ankunft, Sonnenuntergang aus Position und Datum (Tests)
2. [ ] Felder Restfahrzeit, Ankunftszeit, Zeit bis Sonnenuntergang, Warnung bei Ankunft nach Sonnenuntergang; Anstiegsseite mit Profil und Liste

**Deckt ab:** KAR-6, NAV-6, ALM-3

### [T] AP20 Akkustand SRAM AXS (S)
1. [x] `core`: Leser für die Herstellerdaten der AXS-Werbepakete (Bauteiltyp, Prozent, Spannung, Warnstufe), Tests mit aufgezeichneten Paketen von Simons Rad. Protokoll aus Vorarbeiten (z. B. `r0adkll/cassette`, `docs/protocol.md`), vor Baubeginn prüfen. (`core/AxsAdvert.kt`; Tests vorerst mit den Beispielpaketen aus `cassette` (Red AXS), Aufzeichnungen von Simons Rad fehlen noch)
2. [T] App: gefilterter BLE-Scan mit geringem Stromverbrauch während der Fahrt, Feld „AXS-Akku“, Eintrag in der Sensorliste, Warnung bei niedrigem Stand (`sensors/AxsMonitor.kt`: `AxsScanner` mit `SCAN_MODE_LOW_POWER` im Aufzeichnungsdienst, auch die Sensorsuche hört mit; letzter Stand mit Uhrzeit in den App-Einstellungen; Warnung als roter Balken unten plus Ton, einmal je Absinken)
3. [T] Zustand mit Prozentangabe aus den Prozent statt aus dem gemeldeten Statusbyte (Simons Rival meldete bei 65 % „niedrig“); abweichende Meldung des Teils steht zur Prüfung in der Sensorliste

**Deckt ab:** SEN-7 · **[T]**: braucht Aufzeichnungen und Test an Simons Cube (Rival AXS 1x13)

## Ideen für später

Nur sammeln, nicht bauen:

- Tempo aus dem Radsensor (0x2A5B, Raddaten) mit einstellbarem Radumfang. Die Daten werden schon gelesen, aber nicht genutzt; Tempo kommt bisher nur vom GPS.
- Nach einem Absturz startet die Aufzeichnung erst, wenn Simon die App öffnet (`START_NOT_STICKY`, weil Android 14+ Standortdienste nur aus der sichtbaren App erlaubt). Prüfen, ob ein automatischer Neustart ohne Bedienung möglich ist.
- Handytemperatur mit dem Akkustand protokollieren (Risiko „Handy drosselt bei Hitze“, Kapitel 7). Steht im selben Android-Signal.
- Android Lint meldet drei Fehler in älterem Code: `WrongConstant` in `SensorConnections.kt` (Rückgabe von `writeCharacteristic` mit falscher Konstante verglichen, Wert ist gleich) und `StateFlowValueCalledInComposition` in `MainActivity.kt`. Lint läuft bisher nicht im Build.
- Einheit bei manueller Fahrtpause automatisch anhalten (bisher nur über den Knopf).
- Menü → „Karte“: nach dem Routenimport die Karte auf die Route ausrichten (bisher frei verschieben).
- Zoom auf der Kartenseite während der Fahrt (z. B. zwei große Knöpfe oder Doppeltippen), ohne das Wischen zu stören.
- Hinweis „Keine Kartendaten an dieser Position“, wenn die Position außerhalb der geladenen Karte liegt (Grenzen stehen im PMTiles-Kopf). Bisher ist die Karte dann nur grau, z. B. mit der Testkarte Florenz in Bayern.
- Schreiben und `fsync` laufen auf dem Hauptthread. Falls die Oberfläche ruckelt, auf einen eigenen Thread verlegen.
- Online-/Offline-Modus (Simon, 2026-12-19): Schalter in der App, der festlegt, ob die App überhaupt ins Netz geht, unabhängig vom Flugmodus. Heute hat die `play`-Variante keine INTERNET-Berechtigung (im Manifest entfernt), kann also gar nicht online. Für den Schalter müsste sie INTERNET bekommen (Android vergibt das bei der Installation, man kann es nicht pro Fahrt entziehen); dann laufen alle Netzzugriffe durch eine zentrale Sperre, die im Offline-Modus jede Anfrage ablehnt (Test in `core`). Standard: offline. Kapitel 2 müsste die Ausnahme nennen. Nachteil: eingeschaltetes Mobilfunknetz kostet Akku.
- Sturzerkennung mit SMS-Alarm (Simon, 2026-12-19): Beschleunigungssensor und Gyroskop über `SensorManager` (keine Berechtigung nötig, ca. 50 Hz). Erkennung: harter Stoß, danach Liegen und Stillstand, dann Countdown mit lautem Ton zum Abbrechen, dann SMS mit Position an hinterlegte Kontakte. Braucht Online-Modus (kein SMS im Flugmodus) und die Berechtigung `SEND_SMS`, die Google Play nur in Ausnahmen erlaubt (eventuell nur im `github`-Flavor oder per SMS-App-Intent mit einem Tippen). Fehlalarme durch Stöße am Lenker, gerade auf Gravel.
- POIs offline (Simon, 2026-12-19): Wasser, Café, Tankstelle, Werkstatt aus OpenStreetMap vor der Fahrt mitnehmen, entweder als Ebene in der PMTiles-Datei oder als eigene kleine Datei. Anzeige auf der Karte und „voraus an der Route“ mit Entfernung. Daten von Google lassen sich nicht offline nutzen.
- Wetter (Simon, 2026-12-19): Vorhersage vor der Fahrt laden (z. B. Open-Meteo, ohne Konto und Schlüssel), stündlich entlang der Route: Wind und Gegenwindanteil, Regen, Temperatur. Im Online-Modus gelegentlich nachladen (z. B. alle 30–60 min), sonst gilt die letzte Vorhersage mit Zeitstempel. Dauerhaft online muss man dafür nicht sein. Nachteil: Position geht an einen fremden Server (Kapitel 2).
- Akku der AXS-Schalthebel: Sie senden keinen Akkustand in der Werbung (Test 2026-12-19). Möglich wäre das Auslesen der Akkutabelle im Schaltwerk (`d9050003`, ohne Kopplung, aber mit kurzer GATT-Verbindung, `cassette` §5.1); SEN-7 schließt eine Verbindung bisher aus.
- Gang der SRAM AXS über BLE (Simon, 2026-12-19): Offiziell nur über ANT+. Inoffiziell über eine eigene GATT-Verbindung zum Schaltwerk (nimmt nur eine Verbindung an, AXS-App muss zu sein; z. B. BikeCompanion, `r0adkll/cassette`). Nachgebaut, kann mit jeder SRAM-Firmware brechen. Akkustand ist schon AP20/SEN-7. Geprüft 2026-12-19: Die Werbepakete enthalten keinen Gang. Schaltereignisse und Antriebsstatus gibt das Schaltwerk nur nach einem Schlüsselaustausch (`d905ee52`) verschlüsselt heraus (`cassette` docs/protocol.md §5.4). Ohne Nachbau dieses Handshakes kein Gang. ANT+ hat der OnePlus 9 Pro vermutlich nicht [ANNAHME, ungeprüft].
