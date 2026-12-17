# ailnard-bc-op9-app

Android-App für das OnePlus 9 Pro. Gebaut wird komplett in GitHub Actions:
jeder Push auf `main` erzeugt eine signierte APK und ein GitHub Release.

## Neueste Version installieren

Auf dem Handy im Browser öffnen:

https://github.com/Ailnard/ailnard-bc-op9-app/releases/latest/download/op9-app.apk

(Beim ersten Mal „Unbekannte Apps installieren“ für den Browser erlauben.)

## Einrichtung (einmalig)

Unter **Settings → Secrets and variables → Actions** zwei Repository-Secrets anlegen:

| Name | Inhalt |
|------|--------|
| `SIGNING_KEYSTORE_BASE64` | Keystore (PKCS12, Alias `op9app`) als Base64 |
| `SIGNING_PASSWORD` | Passwort von Keystore und Schlüssel |

Alle Releases müssen mit demselben Schlüssel signiert sein, sonst lässt Android
kein Update über die installierte App zu. Den Keystore sicher aufbewahren.

## Versionierung

`versionCode` = Nummer des Workflow-Laufs, `versionName` = `1.0.<Lauf>`.
