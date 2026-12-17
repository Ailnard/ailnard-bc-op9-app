#!/usr/bin/env python3
"""Nutzungslimit von Claude Code anzeigen, speichern und bewerten.

Ohne Argument:      Statuszeile. Liest JSON von Claude Code und speichert die Werte.
--pruefen:          Gibt FREI, KLEIN, ABSCHLIESSEN, STOPP oder UNBEKANNT aus.
--log AP05 start:   Schreibt den Verbrauch nach docs/verbrauch.csv (start oder ende).
"""
import json
import os
import sys
import time
from datetime import datetime
from pathlib import Path

# Schwellen in Prozent, hier anpassen: (KLEIN ab, ABSCHLIESSEN ab, STOPP ab)
SITZUNG = (50, 75, 88)   # 5-Stunden-Limit
WOCHE = (75, 85, 92)     # Wochenlimit, Rest bleibt fuer normale Chats
MAX_ALTER = 20 * 60      # aeltere Messwerte gelten als unbekannt (Sekunden)

STUFEN = ["FREI", "KLEIN", "ABSCHLIESSEN", "STOPP"]
ORDNER = Path(__file__).resolve().parent
SPEICHER = ORDNER / "nutzungslimit.json"
PROTOKOLL = ORDNER.parent / "docs" / "verbrauch.csv"


def statuszeile():
    try:
        daten = json.loads(sys.stdin.buffer.read().decode("utf-8"))
    except ValueError:
        print("Limit: keine Daten")
        return
    limits = daten.get("rate_limits") or {}
    if limits.get("five_hour") or limits.get("seven_day"):
        temp = SPEICHER.with_suffix(f".{os.getpid()}.tmp")
        temp.write_text(json.dumps({"zeit": time.time(), "limits": limits}), encoding="utf-8")
        os.replace(temp, SPEICHER)
    teile = []
    for name, feld in (("5h", "five_hour"), ("Woche", "seven_day")):
        wert = (limits.get(feld) or {}).get("used_percentage")
        teile.append(f"{name}: {wert:.0f}%" if wert is not None else f"{name}: ?")
    kontext = (daten.get("context_window") or {}).get("used_percentage")
    if kontext is not None:
        teile.append(f"Kontext: {kontext:.0f}%")
    print(" | ".join(teile))


def lesen():
    """Liefert (5h-Prozent, Wochen-Prozent, Reset-Zeit); None bei unbekannt."""
    try:
        stand = json.loads(SPEICHER.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return None, None, None
    jetzt = time.time()
    if jetzt - stand["zeit"] > MAX_ALTER:
        return None, None, None
    werte = []
    for feld in ("five_hour", "seven_day"):
        fenster = stand["limits"].get(feld) or {}
        abgelaufen = (fenster.get("resets_at") or jetzt + 1) <= jetzt
        werte.append(None if abgelaufen else fenster.get("used_percentage"))
    reset = (stand["limits"].get("five_hour") or {}).get("resets_at")
    return werte[0], werte[1], reset


def stufe(wert, schwellen):
    return sum(wert >= grenze for grenze in schwellen)


def pruefen():
    sitzung, woche, reset = lesen()
    bekannt = [stufe(w, s) for w, s in ((sitzung, SITZUNG), (woche, WOCHE)) if w is not None]
    hoechste = max(bekannt, default=0)
    # Ein hoher bekannter Wert zaehlt auch dann, wenn der andere fehlt.
    if len(bekannt) < 2 and hoechste < 2:
        ergebnis = "UNBEKANNT"
    else:
        ergebnis = STUFEN[hoechste]
    text = [ergebnis]
    text.append(f"5h: {sitzung:.0f}%" if sitzung is not None else "5h: ?")
    text.append(f"Woche: {woche:.0f}%" if woche is not None else "Woche: ?")
    if sitzung is not None and reset:
        text.append("Reset 5h: " + datetime.fromtimestamp(reset).strftime("%H:%M"))
    print(" | ".join(text))


def protokollieren(paket, phase):
    sitzung, woche, _ = lesen()
    PROTOKOLL.parent.mkdir(exist_ok=True)
    neu = not PROTOKOLL.exists()
    with PROTOKOLL.open("a", encoding="utf-8") as datei:
        if neu:
            datei.write("zeit;paket;phase;sitzung_prozent;woche_prozent\n")
        felder = [datetime.now().strftime("%Y-%m-%d %H:%M"), paket, phase]
        felder += ["" if w is None else f"{w:.1f}" for w in (sitzung, woche)]
        datei.write(";".join(felder) + "\n")
    print(f"Verbrauch notiert: {paket} {phase}")


if __name__ == "__main__":
    argumente = sys.argv[1:]
    if not argumente:
        statuszeile()
    elif argumente == ["--pruefen"]:
        pruefen()
    elif len(argumente) == 3 and argumente[0] == "--log" and argumente[2] in ("start", "ende"):
        protokollieren(argumente[1], argumente[2])
    else:
        sys.exit(__doc__)
