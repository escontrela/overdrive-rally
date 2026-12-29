#!/usr/bin/env python3
"""Extract the Ponte/Fisterra junction and nearby individual roofs from the OSM snapshot (ODbL)."""
import json,math,sys,xml.etree.ElementTree as ET
from pathlib import Path
src=Path(sys.argv[1]);base=Path(__file__).resolve().parents[1]
g=json.loads((base/'docs/tracks/arteixo-geodata.json').read_text());o=g['origin']
root=ET.parse(src).getroot()
nodes={n.get('id'):((float(n.get('lon'))-o[1])*111195*math.cos(math.radians(o[0])),(o[0]-float(n.get('lat')))*111195) for n in root.findall('node')}
roads=[];houses=[]
# Original roads that connect to or continue from the roundabout, including the opposite carriageway.
ids={'145146094','145146096','145146098','266321123','931203185','931203192','931203194','175512564','175512629','560501051'}
def rect(pts):
 best=None
 for a,b in zip(pts,pts[1:]+pts[:1]):
  if math.dist(a,b)<.5:continue
  t=math.atan2(b[1]-a[1],b[0]-a[0]);c=math.cos(t);s=math.sin(t)
  xs=[x*c+y*s for x,y in pts];ys=[-x*s+y*c for x,y in pts];w=max(xs)-min(xs);h=max(ys)-min(ys);xx=(max(xs)+min(xs))/2;yy=(max(ys)+min(ys))/2
  if best is None or w*h<best[0]:best=(w*h,xx*c-yy*s,xx*s+yy*c,w,h,math.degrees(t))
 return best
for w in root.findall('way'):
 wid=w.get('id');t={v.get('k'):v.get('v') for v in w.findall('tag')};pts=[nodes[n.get('ref')] for n in w.findall('nd') if n.get('ref') in nodes]
 if wid in ids and wid!='145146098':
  roads.append(dict(id=wid,name=t.get('name',''),width=6.8 if t.get('highway') in ('primary','primary_link') else 5.2,points=[[round(p,2) for p in v] for v in pts]))
 if len(pts)<4 or 'building' not in t:continue
 rr=rect(pts)
 if not rr:continue
 area,x,y,width,height,angle=rr
 if area<35 or min(width,height)<4 or not(271<x<420 and 175<y<355):continue
 houses.append(dict(id=wid,rect=[round(v,2) for v in (x,y,width,height,angle)],variant=0 if wid in ('549695404','549695406','549695407','549695403','549695416','549695415') else 2 if wid in ('224495982','547940233','549695419') else 1 if int(wid)%3 else 3))
houses.sort(key=lambda h:(-h['rect'][2]*h['rect'][3],h['id']))
data=dict(attribution='© OpenStreetMap contributors (ODbL), https://www.openstreetmap.org/copyright',roundabout_osm_way='145146098',roads=roads,houses=houses)
(base/'docs/tracks/arteixo-ponte-junction.json').write_text(json.dumps(data,ensure_ascii=False,indent=2)+'\n')
def fmt(a):return ', '.join(f'{v:.2f}f' for v in a)
out='''package com.davidpe.overdriverally.domain.track;

/** Source-linked junction geometry in local east/south metres, © OpenStreetMap contributors (ODbL). */
final class ArteixoPonteGeography {
    private ArteixoPonteGeography() {}
    // Lane width followed by local polyline coordinates.
    static final float[][] ROADS={
'''+''.join('        {'+fmt([r['width']]+[v for p in r['points'] for v in p])+'}, // OSM '+r['id']+'\n' for r in roads)+'''    };
    static final float[][] HOUSES={
'''+''.join('        {'+fmt(h['rect'])+', '+str(h['variant'])+'}, // OSM '+h['id']+'\n' for h in houses)+'''    };
}
'''
(base/'src/main/java/com/davidpe/overdriverally/domain/track/ArteixoPonteGeography.java').write_text(out)
print(len(roads),'roads',len(houses),'houses')
