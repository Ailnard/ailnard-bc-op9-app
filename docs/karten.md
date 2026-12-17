# Offline-Karte: Regionsauszug erstellen und importieren

Die App zeigt Vektorkarten aus **einer** PMTiles-Datei auf dem Handy (KAR-1). Ohne eigene Karte zeigt sie eine kleine Testkarte von Florenz.
Die Karte für die eigene Region schneidest du einmal am PC aus der täglichen Weltkarte von Protomaps (OpenStreetMap-Daten). Der Ausschnitt muss nicht komplett geladen werden: Das Werkzeug holt nur die Kacheln der Region.

## 1. Werkzeug `pmtiles` laden

Von <https://github.com/protomaps/go-pmtiles/releases> die neueste Version für dein System laden und entpacken:

| System | Datei (Beispiel Version 1.31.2) |
|---|---|
| Windows | `go-pmtiles_1.31.2_Windows_x86_64.zip` → `pmtiles.exe` |
| Linux | `go-pmtiles_1.31.2_Linux_x86_64.tar.gz` |
| Mac (Apple-Chip) | `go-pmtiles-1.31.2_Darwin_arm64.zip` |

## 2. Aktuellen Build wählen

Liste der täglichen Builds: <https://maps.protomaps.com/builds>. Einen Build der letzten Tage nehmen, Name `JJJJMMTT.pmtiles`.
Ältere Builds als eine Woche werden gelöscht, nur der letzte jeder Version bleibt.
Die Builds haben Kachelschema Version 4, dazu passt der Kartenstil der App (`@protomaps/basemaps` 5.7.2).

## 3. Region ausschneiden

Beispiel für Oberbayern und Schwaben (Lastenheft Kapitel 5, Rechteck großzügig): Länge 9,7–13,2° Ost, Breite 47,2–49,2° Nord.
Reihenfolge bei `--bbox`: West, Süd, Ost, Nord. Statt `20261217` das Datum des gewählten Builds einsetzen.

Zuerst nur rechnen lassen, wie groß es wird (lädt nichts):

```bash
pmtiles extract https://build.protomaps.com/20261217.pmtiles bayern-sued.pmtiles --bbox=9.7,47.2,13.2,49.2 --dry-run
```

Dann wirklich ausschneiden:

```bash
pmtiles extract https://build.protomaps.com/20261217.pmtiles bayern-sued.pmtiles --bbox=9.7,47.2,13.2,49.2
```

- Die Größe hängt vom Gebiet ab. Für dieses Rechteck geschätzt einige hundert MB bis gut 1 GB; `--dry-run` sagt es genau.
- Kleiner wird es mit `--maxzoom=14`: Jede Zoomstufe verdoppelt etwa die Größe. Die App vergrößert über die letzte Stufe hinaus, Straßen bleiben scharf, nur kleine Details fehlen dann.
- Prüfen: `pmtiles show bayern-sued.pmtiles` muss `tile type: mvt` zeigen.

## 4. Aufs Handy bringen und importieren

1. Datei aufs Handy kopieren, z. B. per USB-Kabel in den Ordner `Download` oder über Google Drive.
2. In der App: Menü → „Karte (Test)“ → „Karte importieren“ → Datei wählen.
3. Die App kopiert die Datei in ihren eigenen Speicher (Fortschrittsbalken) und prüft sie: PMTiles Version 3, Vektorkacheln, vollständig. Danach kann die Kopie im Ordner `Download` gelöscht werden.

- Ein neuer Import ersetzt die alte Karte. „Löschen“ entfernt die eigene Karte, dann erscheint wieder die Testkarte.
- Beim Deinstallieren der App ist die Karte weg und muss neu importiert werden.
- Kartendaten: © OpenStreetMap-Mitwirkende, Open Database License. Der Hinweis steht auf der Karte.

## Für Entwickler

- Stil, Schriften, Symbole und Testkarte liegen in `app/src/main/assets/karte/`, Lizenzen in `LIZENZEN.txt` daneben.
- Neu erzeugen mit den Skripten in `tools/karte/` (`stil.mjs` für den Stil, `testkarte_v4.mjs` für die Testkarte; Aufruf steht jeweils oben im Skript).
