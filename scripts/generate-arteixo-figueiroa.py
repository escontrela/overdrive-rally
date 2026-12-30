#!/usr/bin/env python3
"""Regenerate the Figueiroa/Prensa roundabout and irregular industrial footprints from OSM (ODbL)."""
import math,json,sys,xml.etree.ElementTree as ET
from pathlib import Path
base=Path(__file__).resolve().parents[1]
g=json.loads((base/'docs/tracks/arteixo-geodata.json').read_text());o=g['origin']
root=ET.parse(sys.argv[1]).getroot()
nodes={v.get('id'):((float(v.get('lon'))-o[1])*111195*math.cos(math.radians(o[0])),(o[0]-float(v.get('lat')))*111195) for v in root.findall('node')}
roads=set('25041418 25041430 78069552 1248146510 1248146511 1248146512 1248146513 1273138035 1346373330 1355802210 1355802211 858702797 858702798'.split())
paths=set('330230231 858702799 858702800 858702801 952103050 952103051 1497857336'.split())
buildings={'174914914':0,'169206152':1,'329690536':2}
rectangles={b['id']:b['rect'] for b in g['buildings']}
data=dict(attribution='© OpenStreetMap contributors (ODbL), https://www.openstreetmap.org/copyright',roundabout_osm_way='78069562',island_osm_way='1248146514',roads=[],paths=[],buildings=[])
for w in root.findall('way'):
 id=w.get('id');t={v.get('k'):v.get('v') for v in w.findall('tag')};pts=[[round(a,2) for a in nodes[v.get('ref')]] for v in w.findall('nd') if v.get('ref') in nodes]
 if id in roads:
  if id=='78069552':pts=pts[:3]
  if id=='25041430':pts=pts[:7]
  data['roads'].append(dict(id=id,name=t.get('name',''),width=5.5 if t.get('oneway')=='yes' else 8.5,points=pts))
 elif id in paths:data['paths'].append(dict(id=id,width=2.8 if t.get('highway')=='cycleway' else 2.0,points=pts))
 elif id in buildings:data['buildings'].append(dict(id=id,rect=rectangles[id],points=pts[:-1],variant=buildings[id]))
(base/'docs/tracks/arteixo-figueiroa-junction.json').write_text(json.dumps(data,ensure_ascii=False,indent=2)+'\n')
def fmt(a):return ', '.join(f'{v:.2f}f' for v in a)
out='package com.davidpe.overdriverally.domain.track;\n\n/** Mapped Figueiroa/Prensa approaches and roof bounds. © OpenStreetMap contributors, ODbL. */\nfinal class ArteixoFigueiroaGeography {\n    private ArteixoFigueiroaGeography(){}\n'
for key in ('roads','paths','buildings'):
 out+='    static final float[][] '+key.upper()+'={\n'
 for r in data[key]:
  vals=r['rect']+[r['variant']] if key=='buildings' else [r['width']]+[x for p in r['points'] for x in p]
  out+='        {'+fmt(vals)+'}, // OSM '+r['id']+'\n'
 out+='    };\n'
(base/'src/main/java/com/davidpe/overdriverally/domain/track/ArteixoFigueiroaGeography.java').write_text(out+'}\n')
