# ailnard-bc-op9-app

Ailnard Bikecomputer: Android-App für das OnePlus 9 Pro (Paket `io.github.ailnard.bikecomputer`), die das Handy am Lenker zum Fahrradcomputer macht.
Kotlin und Jetpack Compose, minSdk 31, targetSdk 36.

## Was die App kann (Stufe 1, vor Meilenstein M1)

- GPS-Aufzeichnung im Vordergrunddienst mit anhängendem Protokoll. Nach einem Absturz lässt sich die Fahrt fortsetzen.
- Bluetooth-Sensoren: Puls, Leistung (mit Nullpunktabgleich und Batteriestand), Trittfrequenz, automatische Wiederverbindung
- Datenseiten mit 1 bis 8 Feldern, Zonen aus FTP und Maximalpuls, Sonnendesign, Sperre
- Fahrtenliste mit FIT-Export (Teilen, z. B. für Strava) und Löschen
- Sparansicht, Abdunkeln nach Ereignis, Akkuverbrauch je Fahrt
- Simulator mit Beispielfahrt für den Emulator und für Tests

Anforderungen: [`LASTENHEFT.md`](LASTENHEFT.md) · Reihenfolge und Stand: [`PLAN.md`](PLAN.md) · Entscheidungen: [`docs/entscheidungen.md`](docs/entscheidungen.md) · Lokal bauen: [`docs/entwicklung.md`](docs/entwicklung.md)

## Auslieferung

Gebaut wird komplett in GitHub Actions (`.github/workflows/release.yml`). Jeder Push auf `main`, der mehr als Markdown ändert:

1. lässt die Tests in `core` laufen,
2. baut beide Varianten signiert,
3. legt ein GitHub-Release `v1.0.<Laufnummer>` an,
4. lädt das App-Bundle in den Google-Play-Track **interner Test**.

Eine Freigabe von Hand gibt es nicht.

## Varianten

| Variante | Verteilung | Updates |
|----------|------------|---------|
| `play` (Standard) | App-Bundle (`ailnard-bikecomputer-play-<Version>.aab`) → Play, interner Test | Google Play |
| `github` (Rückfallweg) | APK im GitHub-Release (`ailnard-bikecomputer.apk`) | eigener OTA-Mechanismus |

Die Play-Variante enthält keinen Update-Code und keine Installationsrechte,
weil Google Play Apps verbietet, die sich an Play vorbei selbst aktualisieren.

## GitHub-Variante installieren (Rückfallweg)

Auf dem Handy im Browser öffnen:

https://github.com/Ailnard/ailnard-bc-op9-app/releases/latest/download/ailnard-bikecomputer.apk

(Beim ersten Mal „Unbekannte Apps installieren“ für den Browser erlauben.)
Beide Varianten haben dieselbe Paket-ID. Google Play signiert in der Regel mit einem eigenen Schlüssel (Play App Signing). Dann lässt sich die GitHub-APK nicht über die Play-Version installieren und umgekehrt. Vor dem Wechsel muss die App deinstalliert werden, dabei gehen die Fahrten auf dem Handy verloren.

### Updates (OTA)

Beim Start fragt die GitHub-Variante `releases/latest` dieses Repos ab und vergleicht die Nummer im Tag
(`v1.0.<versionCode>`) mit der installierten Version. Ist eine neuere da,
erscheint „Jetzt installieren“: APK laden → Android-Installer → fertig.

- Beim ersten Update fragt Android einmal nach „Apps aus dieser Quelle zulassen“.
- Ab Android 12 können spätere Updates ohne Bestätigungsdialog durchlaufen,
  weil die App dann selbst als Installationsquelle eingetragen ist.

## Einrichtung (einmalig, erledigt)

Unter **Settings → Secrets and variables → Actions**:

| Name | Art | Inhalt |
|------|-----|--------|
| `SIGNING_KEYSTORE_BASE64` | Secret | Keystore (PKCS12, Alias `op9app`) als Base64 |
| `SIGNING_PASSWORD` | Secret | Passwort von Keystore und Schlüssel |
| `PLAY_SERVICE_ACCOUNT_JSON` | Secret | JSON-Schlüssel eines Service-Accounts mit Zugriff auf die App. Fehlt er, entfällt nur der Play-Upload. |
| `PLAY_RELEASE_STATUS` | Variable (optional) | `completed` (Standard) oder `draft` |

Alle Releases müssen mit demselben Schlüssel signiert sein, sonst lässt Android
kein Update über die installierte App zu. Den Keystore sicher aufbewahren.
Das allererste App-Bundle musste von Hand in der Play Console hochgeladen werden.

## Versionierung

`versionCode` = Nummer des Workflow-Laufs, `versionName` = `1.0.<Lauf>`. Versionen werden nie fest eingetragen.
