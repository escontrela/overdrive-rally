#!/usr/bin/env python3
"""Regenerate the mapped Deputacion junction approaches from the same OSM snapshot (ODbL)."""
import json, math, sys, xml.etree.ElementTree as ET
from pathlib import Path
base=Path(__file__).resolve().parents[1]
g=json.loads((base/'docs/tracks/arteixo-geodata.json').read_text());o=g['origin']
root=ET.parse(sys.argv[1]).getroot()
nodes={v.get('id'):((float(v.get('lon'))-o[1])*111195*math.cos(math.radians(o[0])),(o[0]-float(v.get('lat')))*111195) for v in root.findall('node')}
ids=set('168440685 1248146493 1248146494 1248146495 1248146496 1253580705 1253580711 1346373319 1346373323 1346373324 1346373327 1346373332 931203196 78069566'.split())
access_ids={"435950199","704650225"}
roads=[];access=[]
for w in root.findall('way'):
 if w.get('id') not in ids | access_ids:continue
 t={v.get('k'):v.get('v') for v in w.findall('tag')};pts=[[round(a,2) for a in nodes[v.get('ref')]] for v in w.findall('nd') if v.get('ref') in nodes]
 if w.get('id')=='78069566': pts=pts[9:] # local connected stretch only
 if w.get('id') in access_ids: access.append(dict(id=w.get('id'),width=6.2,points=pts))
 else: roads.append(dict(id=w.get('id'),name=t.get('name'),width=12 if t.get('lanes')=='4' else 7 if t.get('lanes')=='2' else 5,points=pts))
(base/'docs/tracks/arteixo-deputacion-junction.json').write_text(json.dumps(dict(attribution='© OpenStreetMap contributors (ODbL), https://www.openstreetmap.org/copyright',roundabout_osm_way='168432896',building_osm_ways=['171833934','169206325'],roads=roads,parking_access=access),ensure_ascii=False,indent=2)+'\n')
out='package com.davidpe.overdriverally.domain.track;\n\n/** Mapped public road approaches. © OpenStreetMap contributors, ODbL. */\nfinal class ArteixoDeputacionGeography {\n    private ArteixoDeputacionGeography(){}\n    static final float[][] ROADS={\n'
for road in roads:out+='        {'+', '.join(f'{v:.2f}f' for v in [road['width']]+[x for p in road['points'] for x in p])+'}, // OSM '+road['id']+'\n'
out+='    };\n    static final float[][] PARKING_ACCESS={\n'
for road in access:out+='        {'+', '.join(f'{v:.2f}f' for v in [road['width']]+[x for p in road['points'] for x in p])+'}, // OSM '+road['id']+'\n'
(base/'src/main/java/com/davidpe/overdriverally/domain/track/ArteixoDeputacionGeography.java').write_text(out+'    };\n}\n')
