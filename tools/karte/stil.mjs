// Erzeugt den Kartenstil (Protomaps-Basiskarte, Kachelschema v4) für app/src/main/assets/karte/.
// Aufruf: npm i @protomaps/basemaps@5.7.2 && node stil.mjs
// Schriften und Symbole kommen aus github.com/protomaps/basemaps-assets (fonts/, sprites/v4/)
// und liegen als Assets in der App (KAR-1). Schriftnamen ohne Leerzeichen, damit der
// asset://-Pfad keine URL-Kodierung braucht: "Noto Sans Regular" → "noto-sans-regular".
import { layers, namedFlavor } from "@protomaps/basemaps";
import fs from "fs";

// Devanagari-Schrift wird nicht mitgeliefert (nur für Namen in dieser Schrift), dafür die normale.
const fontId = name => name.startsWith("Noto Sans Devanagari") ? "noto-sans-regular"
  : name.toLowerCase().replaceAll(" ", "-");
const renameFonts = e => Array.isArray(e) ? e.map(renameFonts)
  : (e && typeof e === "object") ? Object.fromEntries(Object.entries(e).map(([k, v]) => [k, renameFonts(v)]))
  : (typeof e === "string" && e.startsWith("Noto Sans")) ? fontId(e) : e;

for (const [flavor, name] of [["dark", "stil_dunkel"], ["light", "stil_hell"]]) {
  const ls = layers("karte", namedFlavor(flavor), { lang: "de" })
    .map(l => l.layout ? { ...l, layout: renameFonts(l.layout) } : l);
  const style = {
    version: 8, name,
    glyphs: "asset://karte/fonts/{fontstack}/{range}.pbf",
    sprite: `asset://karte/sprites/${flavor}`,
    // KARTE ersetzt die App zur Laufzeit durch den absoluten Pfad der PMTiles-Datei.
    sources: { karte: { type: "vector", url: "pmtiles://file://KARTE", attribution: "© OpenStreetMap-Mitwirkende" } },
    layers: ls,
  };
  fs.writeFileSync(`${name}.json`, JSON.stringify(style));
}
