// Baut die Testkarte app/src/main/assets/karte/testkarte.pmtiles.
// Quelle: Protomaps-Beispiel Florenz (Schema v3, ODbL), Ausschnitt Altstadt, Zoom 11–15:
//   pmtiles extract 'protomaps(vector)ODbL_firenze.pmtiles' s2.pmtiles --bbox=11.240,43.760,11.270,43.778 --minzoom=11 --maxzoom=15
// Dieses Skript schreibt die Attribute auf Schema v4 um (pmap:kind → kind, pmap:level → is_tunnel/is_bridge),
// damit der aktuelle Stil passt:
//   npm i pmtiles @mapbox/vector-tile pbf@3 vt-pbf && node testkarte_v4.mjs s2.pmtiles test.mbtiles
//   pmtiles convert test.mbtiles testkarte.pmtiles
import {PMTiles} from 'pmtiles'; import fs from 'fs'; import zlib from 'zlib'; import {VectorTile} from '@mapbox/vector-tile'; import Pbf from 'pbf'; import vtpbf from 'vt-pbf';
import {DatabaseSync} from 'node:sqlite';
class Src{constructor(p){this.fd=fs.openSync(p,'r')}getKey(){return 'k'}async getBytes(o,l){const b=Buffer.alloc(l);fs.readSync(this.fd,b,0,l,o);return{data:b.buffer.slice(b.byteOffset,b.byteOffset+l)}}}
const [inp,out]=process.argv.slice(2); const pm=new PMTiles(new Src(inp)); const h=await pm.getHeader(); const meta=await pm.getMetadata();
function props(p){ const o={}; for (const [k,v] of Object.entries(p)) {
  if (k==='pmap:level') { if (v<0) o.is_tunnel=true; if (v>0) o.is_bridge=true; }
  else if (k==='pmap:link') { if (v) o.is_link=true; }
  else if (k.startsWith('pmap:pgf:')) continue;
  else o[k.startsWith('pmap:')?k.slice(5):k]=v; } return o; }
fs.rmSync(out,{force:true}); const db=new DatabaseSync(out);
db.exec("CREATE TABLE metadata(name text,value text); CREATE TABLE tiles(zoom_level integer,tile_column integer,tile_row integer,tile_data blob);");
const m=db.prepare("INSERT INTO metadata VALUES(?,?)");
for (const [k,v] of Object.entries({name:'Testkarte Florenz',format:'pbf',minzoom:h.minZoom,maxzoom:h.maxZoom,
  bounds:[h.minLon,h.minLat,h.maxLon,h.maxLat].join(','),center:[h.centerLon,h.centerLat,15].join(','),attribution:meta.attribution,
  json:JSON.stringify({vector_layers:meta.vector_layers})})) m.run(k,String(v));
const ins=db.prepare("INSERT INTO tiles VALUES(?,?,?,?)"); let n=0;
for (let z=h.minZoom; z<=h.maxZoom; z++) { const s=2**z;
  const x0=Math.floor((h.minLon+180)/360*s), x1=Math.floor((h.maxLon+180)/360*s);
  const ty=lat=>{const r=lat*Math.PI/180;return Math.floor((1-Math.log(Math.tan(r)+1/Math.cos(r))/Math.PI)/2*s)};
  for (let x=x0;x<=x1;x++) for (let y=ty(h.maxLat);y<=ty(h.minLat);y++) {
    const t=await pm.getZxy(z,x,y); if(!t) continue;
    const vt=new VectorTile(new Pbf(new Uint8Array(t.data))); const layers={};
    for (const [name,L] of Object.entries(vt.layers)) layers[name]={ name, version:2, extent:L.extent, length:L.length,
      feature:i=>{ const f=L.feature(i); return { id:f.id, type:f.type, properties:props(f.properties), loadGeometry:()=>f.loadGeometry() }; } };
    ins.run(z,x,s-1-y,zlib.gzipSync(Buffer.from(vtpbf.fromVectorTileJs({layers})))); n++; } }
db.close(); console.log('Kacheln', n);
