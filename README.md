# ailnard-bc-op9-app

Ailnard Bikecomputer – Android-App für das OnePlus 9 Pro (Paket `io.github.ailnard.bikecomputer`). Gebaut wird komplett in GitHub Actions:
jeder Push auf `main` erzeugt ein GitHub Release und (sobald eingerichtet)
ein Update im internen Testtrack von Google Play.

## Varianten

| Variante | Verteilung | Updates |
|----------|------------|---------|
| `github` | APK im GitHub Release (`ailnard-bikecomputer.apk`) | eigener OTA-Mechanismus |
| `play`   | App-Bundle (`ailnard-bikecomputer-play-<Version>.aab`) → Play, interner Test | Google Play |

Die Play-Variante enthält keinen Update-Code und keine Installationsrechte,
weil Google Play Apps verbietet, die sich an Play vorbei selbst aktualisieren.

## Neueste Version installieren

Auf dem Handy im Browser öffnen:

https://github.com/Ailnard/ailnard-bc-op9-app/releases/latest/download/ailnard-bikecomputer.apk

(Beim ersten Mal „Unbekannte Apps installieren“ für den Browser erlauben.)

## Updates (OTA)

Ab Version 1.0.3 aktualisiert sich die App selbst: Beim Start fragt sie
`releases/latest` dieses Repos ab und vergleicht die Nummer im Tag
(`v1.0.<versionCode>`) mit der installierten Version. Ist eine neuere da,
erscheint „Jetzt installieren“: APK laden → Android-Installer → fertig.

- Beim ersten Update fragt Android einmal nach „Apps aus dieser Quelle zulassen“.
- Ab Android 12 können spätere Updates ohne Bestätigungsdialog durchlaufen,
  weil die App dann selbst als Installationsquelle eingetragen ist.
- Ablauf: Commit auf `main` → GitHub Actions → Release → App zeigt das Update.

## Einrichtung (einmalig)

Unter **Settings → Secrets and variables → Actions** zwei Repository-Secrets anlegen:

| Name | Inhalt |
|------|--------|
| `SIGNING_KEYSTORE_BASE64` | Keystore (PKCS12, Alias `op9app`) als Base64 |
| `SIGNING_PASSWORD` | Passwort von Keystore und Schlüssel |

Alle Releases müssen mit demselben Schlüssel signiert sein, sonst lässt Android
kein Update über die installierte App zu. Den Keystore sicher aufbewahren.

### Google Play (optional)

| Name | Art | Inhalt |
|------|-----|--------|
| `PLAY_SERVICE_ACCOUNT_JSON` | Secret | JSON-Schlüssel eines Service-Accounts mit Zugriff auf die App |
| `PLAY_RELEASE_STATUS` | Variable (optional) | `completed` (Standard) oder `draft` |

Das allererste App-Bundle muss von Hand in der Play Console hochgeladen werden.

## Versionierung

`versionCode` = Nummer des Workflow-Laufs, `versionName` = `1.0.<Lauf>`.
