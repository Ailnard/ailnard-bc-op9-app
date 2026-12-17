# Radcomputer: Arbeitsregeln

Android-App als Fahrradcomputer (Kotlin, Jetpack Compose) für Simons OnePlus 9 Pro. Anforderungen: `LASTENHEFT.md`. Reihenfolge und Stand: `PLAN.md`.
Mit Simon auf Deutsch sprechen, knapp und technisch genau. Er kennt C/C++, aber Kotlin und Android nur wenig.

## Ablauf bei „weiter“

1. In `PLAN.md` den Abschnitt „Stand“ und das nächste offene Paket lesen. Aus dem Lastenheft nur die dort genannten Anforderungen und Kapitel 5 lesen, nicht die ganze Datei.
2. `git status` prüfen. Liegt angefangene Arbeit herum, zuerst diese abschließen oder zurücksetzen. Vor dem Zurücksetzen fragen.
3. Limit prüfen (siehe unten) und danach die Arbeit auswählen.
4. Schritt umsetzen, bauen, testen, committen, in `PLAN.md` abhaken. Dann erneut das Limit prüfen.
5. Nach einem fertigen Paket anhalten und den Abschlussbericht geben. Ein weiteres Paket nur, wenn Simon es ausdrücklich verlangt hat.

## Nutzungslimit

Befehl: `python3 .claude/nutzungslimit.py --pruefen`. Er läuft **vor jedem Paket und nach jedem Schritt**.

| Ausgabe | Verhalten |
|---|---|
| `FREI` | Paket der Größe S oder M beginnen |
| `KLEIN` | nur ein S-Paket oder einen einzelnen Schritt beginnen |
| `ABSCHLIESSEN` | nichts Neues. Laufenden Schritt lauffähig machen, committen, Stand schreiben, anhalten |
| `STOPP` | sofort lauffähigen Stand sichern, Stand schreiben, anhalten |
| `UNBEKANNT` | genau einen Schritt machen, danach Simon nach dem Wert aus `/usage` fragen |

Verbrauch festhalten, immer zu Beginn und am Ende eines Pakets:
`python3 .claude/nutzungslimit.py --log AP05 start` und `… --log AP05 ende`

Vor einem neuen Paket in `docs/verbrauch.csv` nachsehen, was ähnlich große Pakete gekostet haben. Reicht der Rest erfahrungsgemäß nicht, nur einzelne Schritte einplanen und das sagen.

In Cloud-Sitzungen gibt es keine Statuszeile, das Skript meldet dort `UNBEKANNT`. Nennt Simon die Werte aus `/usage`, sie in `.claude/nutzungslimit.json` eintragen (Format wie die Statuszeile sie schreibt: `zeit`, `limits.five_hour`, `limits.seven_day` mit `used_percentage` und `resets_at`).

## Haltestellen

- Ein Schritt ist erst fertig, wenn `./gradlew :core:test :app:assembleGithubDebug :app:assemblePlayDebug` fehlerfrei läuft.
- Nach jedem Schritt ein Commit: `AP05.2: Zonen einstellbar`. Nie mehr als einen Schritt ohne Commit.
- Der Hauptzweig baut immer. Pakete entstehen auf einem eigenen Zweig (z. B. `ap05`, in Cloud-Sitzungen der vorgegebene `claude/…`-Zweig) und kommen erst fertig und mit Simons Zustimmung auf `main`.
- Muss ein Schritt halbfertig bleiben: als `WIP` auf dem Paketzweig committen und in `PLAN.md` unter „Stand“ festhalten, was fehlt und welcher Befehl zuletzt fehlschlug.
- Ist ein Schritt zu groß, ihn in `PLAN.md` teilen, bevor Code entsteht.

## Auslieferung

- Jeder Push auf `main`, der mehr als Markdown ändert, startet `.github/workflows/release.yml`. Der Workflow baut beide Flavors, veröffentlicht ein GitHub-Release `v1.0.<Laufnummer>` und lädt das Play-Bundle in den Google-Play-Track **interner Test**. Simon bekommt es wenige Minuten später als Play-Update. Es gibt keine Freigabe von Hand, deshalb kommt nur gebauter und getesteter Code auf `main`.
- versionCode = Laufnummer in GitHub Actions (`app/build.gradle.kts`). Versionen nie fest eintragen.
- Paket-ID `io.github.ailnard.bikecomputer` ist endgültig und wird nie geändert. Sonst gibt es kein Update der installierten App.

## Flavors

- `play` (das nutzt Simon): ohne Selbst-Update und ohne Installationsrechte, weil Play das verbietet.
- `github`: APK zum Seitenladen mit eigenem OTA-Updater (`app/src/github/…`, GitHub-Releases-API). Nur als Rückfallweg.
- Gemeinsamer Code liegt in `app/src/main`. Flavor-spezifischer Code kommt in eine Klasse mit gleicher Schnittstelle in `app/src/github` und `app/src/play` (siehe `OtaController`).

## Lokal bauen

Braucht das Android SDK mit Platform 36, Einrichtung siehe `docs/entwicklung.md`. Release-Signatur liest `SIGNING_STORE_FILE` und `SIGNING_PASSWORD` (Alias `op9app`). Ohne diese Variablen nur Debug bauen.

Secrets in GitHub Actions, Schlüsselmaterial nie committen: `SIGNING_KEYSTORE_BASE64`, `SIGNING_PASSWORD`, `PLAY_SERVICE_ACCOUNT_JSON`.

## Sparsam arbeiten

- Gezielt suchen statt ganze Dateien zu lesen. Gradle mit `--quiet`, bei Fehlern nur den relevanten Ausschnitt.
- Keine Unteragenten ohne Auftrag.
- Scheitert derselbe Fehler dreimal, anhalten und Befund mit zwei Lösungswegen vorlegen.
- Keine Umbauten und Zusatzfunktionen außerhalb des Pakets. Einfälle kommen unter „Ideen für später“.

## Qualität

- Auswertung von Bluetooth-Daten, Berechnungen, Parser und Navigation immer mit Tests in `core`.
- Fehlende Messwerte sind `null`, nie 0.
- Nie behaupten, etwas funktioniere auf dem Handy, wenn es nur im Simulator lief. Solche Pakete bekommen `[T]` und eine kurze Testanleitung für Simon.
- Versionen und Schnittstellen von Bibliotheken in der aktuellen Dokumentation prüfen, nicht raten.
- Meilensteine gibt nur Simon frei.
- Oberfläche auf Deutsch. minSdk 31 (Lastenheft), targetSdk 36 (Vorgabe von Google Play).

## Abschlussbericht

Höchstens 10 Zeilen: was jetzt geht, was Simon testen soll, offene Punkte, Verbrauch des Pakets, nächster Schritt. Zum Schluss empfehlen, vor dem nächsten Paket `/clear` einzugeben.
