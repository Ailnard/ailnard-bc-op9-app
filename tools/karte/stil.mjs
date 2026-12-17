// Erzeugt den Kartenstil (Protomaps-Basiskarte, Schema v4) für app/src/main/assets/karte/.
// Aufruf: npm i @protomaps/basemaps@5.7.2 && node stil.mjs
// Beschriftungen (type "symbol") fehlen noch, sie brauchen lokale Schriften (AP08.1b).
import { layers, namedFlavor } from "@protomaps/basemaps";
import fs from "fs";
for (const [flavor, name] of [["dark", "stil_dunkel"]]) {
  const ls = layers("karte", namedFlavor(flavor)).filter(l => l.type !== "symbol");
  const style = {
    version: 8, name,
    // KARTE ersetzt die App zur Laufzeit durch den absoluten Pfad der PMTiles-Datei.
    sources: { karte: { type: "vector", url: "pmtiles://file://KARTE", attribution: "© OpenStreetMap-Mitwirkende" } },
    layers: ls,
  };
  fs.writeFileSync(`${name}.json`, JSON.stringify(style));
}
