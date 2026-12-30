#!/usr/bin/env python3
"""Regenerate the southern Fisterra junction roof footprints and zebra crossings from OSM (ODbL)."""
import math,json,sys,xml.etree.ElementTree as ET
from pathlib import Path
base=Path(__file__).resolve().parents[1]
g=json.loads((base/'docs/tracks/arteixo-geodata.json').read_text());o=g['origin']
root=ET.parse(sys.argv[1]).getroot()
nodes={v.get('id'):((float(v.get('lon'))-o[1])*111195*math.cos(math.radians(o[0])),(o[0]-float(v.get('lat')))*111195) for v in root.findall('node')}
crosses=['4216212416','4216212412','278363358','5405349215']
corner='549693652'
special={'223338970':2,'323655016':0}
def rect(pts):
 best=None
 for a,b in zip(pts,pts[1:]+pts[:1]):
  if math.dist(a,b)<.5:continue
  t=math.atan2(b[1]-a[1],b[0]-a[0]);c=math.cos(t);s=math.sin(t)
  xs=[x*c+y*s for x,y in pts];ys=[-x*s+y*c for x,y in pts];w=max(xs)-min(xs);h=max(ys)-min(ys);xx=(max(xs)+min(xs))/2;yy=(max(ys)+min(ys))/2
  if best is None or w*h<best[0]:best=(w*h,xx*c-yy*s,xx*s+yy*c,w,h,math.degrees(t))
 return [round(x,2) for x in best[1:]]
data=dict(attribution='© OpenStreetMap contributors (ODbL), https://www.openstreetmap.org/copyright',crossings=[dict(id=id,point=[round(x,2) for x in nodes[id]]) for id in crosses],houses=[],corner=None,painted_avenue=dict(osm_ways=['560501036','863346201','204170112','934030906','934030908','1250300394'],endpoints=[[-78,546],[200.9,369.6]]),restaurant=dict(source="User reference; original approximate visual interpretation, not OSM geometry",rect=[-25.5,484.5,27.5,17.5,-29]))
for w in root.findall('way'):
 id=w.get('id');t={v.get('k'):v.get('v') for v in w.findall('tag')};pts=[[round(a,2) for a in nodes[v.get('ref')]] for v in w.findall('nd') if v.get('ref') in nodes]
 if len(pts)<4 or 'building' not in t:continue
 r=rect(pts);x,y,width,height,_=r
 if id==corner:data['corner']=dict(id=id,rect=r,points=pts[:-1]);continue
 if id in special or (-88<x<8 and 537<y<610 and min(width,height)>4 and width*height>65) or (-178<x<-125 and 537<y<581 and min(width,height)>4 and width*height>55):
  variant=special[id] if id in special else 0 if int(id)%4 else 1
  data['houses'].append(dict(id=id,rect=r,variant=variant))
data['houses'].sort(key=lambda h:(-h['rect'][2]*h['rect'][3],h['id']))
(base/'docs/tracks/arteixo-fisterra-south.json').write_text(json.dumps(data,ensure_ascii=False,indent=2)+'\n')
def fmt(a):return ', '.join(f'{v:.2f}f' for v in a)
out='package com.davidpe.overdriverally.domain.track;\n\n/** Mapped southern Fisterra crossing nodes and roof bounds. © OpenStreetMap contributors, ODbL. */\nfinal class ArteixoFisterraSouthGeography {\n    private ArteixoFisterraSouthGeography(){}\n'
for key in ('houses','crossings'):
 out+='    static final float[][] '+key.upper()+'={\n'
 for r in data[key]:
  vals=r['rect']+[r['variant']] if key=='houses' else r['point']
  out+='        {'+fmt(vals)+'}, // OSM '+r['id']+'\n'
 out+='    };\n'
out+='    static final float[][] PAINTED_AVENUE={'+', '.join('{'+fmt(x)+'}' for x in data['painted_avenue']['endpoints'])+'};\n'
out+='    static final float[] RESTAURANT={'+fmt(data['restaurant']['rect'])+'}; // original visual adaptation\n'
out+='    static final float[] CORNER={'+fmt(data['corner']['rect'])+'}; // OSM '+data['corner']['id']+'\n'
(base/'src/main/java/com/davidpe/overdriverally/domain/track/ArteixoFisterraSouthGeography.java').write_text(out+'}\n')
