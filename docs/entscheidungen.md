# Entscheidungen und Abhängigkeiten

Jede neue Abhängigkeit bekommt hier einen Satz Begründung (Lastenheft, Kapitel 5).

| Datum | Abhängigkeit / Entscheidung | Begründung |
|---|---|---|
| 2026-12-17 | Installation über Google Play (interner Test), GitHub-APK mit Selbst-Update als Rückfallweg | Gearbeitet wird in Cloud-Sitzungen ohne USB-Zugang zum Handy. Abgefragt werden nur Versionsdaten, Fahrtdaten verlassen das Gerät nicht. |
| 2026-12-17 | Pakete auf eigenem Zweig, `main` nur mit Simons Zustimmung | Jeder Push auf `main` geht ohne Freigabe von Hand als Play-Update an das Handy. |
