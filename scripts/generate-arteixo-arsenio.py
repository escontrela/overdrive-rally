#!/usr/bin/env python3
"""Regenerate the Arsenio Iglesias school's and shopping precinct's mapped footprints (ODbL)."""
import json, math, sys, xml.etree.ElementTree as ET
from pathlib import Path
base=Path(__file__).resolve().parents[1]
g=json.loads((base/'docs/tracks/arteixo-geodata.json').read_text());o=g['origin']
root=ET.parse(sys.argv[1]).getroot()
nodes={v.get('id'):((float(v.get('lon'))-o[1])*111195*math.cos(math.radians(o[0])),(o[0]-float(v.get('lat')))*111195) for v in root.findall('node')}
school_ids=set('223338967 323655007 323655009 323655010 323655012 323655013 323655014'.split())
commercial={'169206496':0,'571471913':1,'169206510':2,'995002767':3}
parking=set('995002765 995002768 995002770'.split())
roads=set('32946614 88693557 88693569 217125560 331505489 32946618 560501036 342582402 342582403 342582404 342582407 636896466 636896464 188377030 344116775 759244557 952107452'.split())
def rect(pts):
 best=None
 for a,b in zip(pts,pts[1:]+pts[:1]):
  if math.dist(a,b)<.5:continue
  t=math.atan2(b[1]-a[1],b[0]-a[0]);c=math.cos(t);s=math.sin(t)
  xs=[x*c+y*s for x,y in pts];ys=[-x*s+y*c for x,y in pts];w=max(xs)-min(xs);h=max(ys)-min(ys);xx=(max(xs)+min(xs))/2;yy=(max(ys)+min(ys))/2
  if best is None or w*h<best[0]:best=(w*h,xx*c-yy*s,xx*s+yy*c,w,h,math.degrees(t))
 return [round(x,2) for x in best[1:]]
data=dict(attribution='© OpenStreetMap contributors (ODbL), https://www.openstreetmap.org/copyright',school=[],commercial=[],parking=[],roads=[],campus=[],court=[],crossings=[dict(id="4216212403",point=[round(x,2) for x in nodes["4216212403"]])])
for w in root.findall('way'):
 id=w.get('id');t={v.get('k'):v.get('v') for v in w.findall('tag')};pts=[[round(a,2) for a in nodes[v.get('ref')]] for v in w.findall('nd') if v.get('ref') in nodes]
 if id in school_ids:data['school'].append(dict(id=id,rect=rect(pts),variant=2 if id!='323655014' else 3))
 elif id in commercial:data['commercial'].append(dict(id=id,rect=rect(pts),variant=commercial[id]))
 elif id in parking:data['parking'].append(dict(id=id,points=pts[:-1],rect=rect(pts)))
 elif id in roads:
  if id=='32946618':pts=pts[:11]
  if id=='560501036':pts=pts[:12]
  data['roads'].append(dict(id=id,name=t.get('name',''),width=6.5 if id=='952107452' else 8 if t.get('highway') in ('primary','tertiary') else 5.2,points=pts))
 elif id=='343886355':data['campus']=pts[:-1]
 elif id=='223338972':data['court']=pts[:-1]
(base/'docs/tracks/arteixo-arsenio-junction.json').write_text(json.dumps(data,ensure_ascii=False,indent=2)+'\n')
def fmt(a):return ', '.join(f'{v:.2f}f' for v in a)
out='package com.davidpe.overdriverally.domain.track;\n\n/** Mapped school and commercial district. © OpenStreetMap contributors, ODbL. */\nfinal class ArteixoArsenioGeography {\n    private ArteixoArsenioGeography(){}\n'
for key in ('school','commercial','parking','roads','crossings'):
 out+='    static final float[][] '+key.upper()+'={\n'
 for r in data[key]:
  vals=(r['rect']+[r['variant']]) if key in ('school','commercial') else ([*r['rect']]+[x for p in r['points'] for x in p]) if key=='parking' else r['point'] if key=='crossings' else [r['width']]+[x for p in r['points'] for x in p]
  out+='        {'+fmt(vals)+'}, // OSM '+r['id']+'\n'
 out+='    };\n'
for key in ('campus','court'):out+='    static final float[] '+key.upper()+'={'+fmt([x for p in data[key] for x in p])+'};\n'
(base/'src/main/java/com/davidpe/overdriverally/domain/track/ArteixoArsenioGeography.java').write_text(out+'}\n')
