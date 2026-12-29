#!/usr/bin/env python3
# Converts OSM route/footprints to the bundled local-metre dataset. ODbL attribution in output.
import json,math,xml.etree.ElementTree as ET,sys
from pathlib import Path
source=Path(sys.argv[1]); route_file=Path(sys.argv[2]); D=json.load(open(route_file));orig=D['origin'];p=D['points'];
# Arc-length resampling of road centerline, regular 12m B-spline control spacing avoids abrupt node density changes.
lens=[0]
for a,b in zip(p,p[1:]+p[:1]):lens.append(lens[-1]+math.dist(a,b))
N=round(lens[-1]/12);s=lens[-1]/N;route=[];j=0
for i in range(N):
 t=i*s
 while lens[j+1]<t:j+=1
 a=p[j];b=p[(j+1)%len(p)];f=(t-lens[j])/(lens[j+1]-lens[j]);route.append([round(a[k]+(b[k]-a[k])*f,2) for k in (0,1)])
x=ET.parse(source).getroot();nd={n.get('id'):(float(n.get('lat')),float(n.get('lon'))) for n in x.findall('node')}
def loc(p):return ((p[1]-orig[1])*111195*math.cos(math.radians(orig[0])),(orig[0]-p[0])*111195)
def rect(pts):
 best=None
 for a,b in zip(pts,pts[1:]+pts[:1]):
  if math.dist(a,b)<.5:continue
  theta=math.atan2(b[1]-a[1],b[0]-a[0]);c=math.cos(theta);s=math.sin(theta);xs=[x*c+y*s for x,y in pts];ys=[-x*s+y*c for x,y in pts];w=max(xs)-min(xs);h=max(ys)-min(ys);xx=(max(xs)+min(xs))/2;yy=(max(ys)+min(ys))/2
  if best is None or w*h<best[0]:best=(w*h,xx*c-yy*s,xx*s+yy*c,w,h,math.degrees(theta))
 return best
buildings=[];sports=[];parks=[];parking=[];river=[];streets=[]
for w in x.findall('way'):
 t={k.get('k'):k.get('v') for k in w.findall('tag')};pts=[loc(nd[k.get('ref')]) for k in w.findall('nd') if k.get('ref') in nd]
 if w.get('id')=='188822986':river=[tuple(round(v,2) for v in q) for q in pts if -400<q[1]<550]
 h=t.get('highway','')
 if h in ('primary','secondary','tertiary','unclassified','residential','service') and w.get('id') not in D['ways'] and len(pts)>1:
  # Select nearby street segments only, not the entire mapped way continuing through Arteixo.
  selected=[]
  for a,b in zip(pts,pts[1:]):
   if all(-400<z[0]<575 and -525<z[1]<650 for z in (a,b)) and min(math.dist(((a[0]+b[0])/2,(a[1]+b[1])/2),q) for q in route)<240 and math.dist(a,b)>2:
    selected.append([list(a),list(b)])
  if selected:streets.append({'id':w.get('id'),'name':t.get('name',''),'width':10 if h=='primary' else 8 if h in ('secondary','tertiary') else 5.5 if h=='residential' else 4.5,'segments':selected})
 if len(pts)<4:continue
 rr=rect(pts)
 if not rr:continue
 area,cx,cy,ww,hh,angle=rr
 if not(-350<cx<575 and -520<cy<650):continue
 if min(math.dist((cx,cy),a) for a in route)>270:continue
 name=t.get('name','');wid=w.get('id')
 if t.get('building') and area>45 and min(ww,hh)>4:
  variant=2 if t.get('building') in ('industrial','warehouse','retail','commercial') or area>1200 else 0 if area<180 else 1
  if 'Pescanova' in name:variant=3
  buildings.append({'id':wid,'name':name,'rect':list(map(lambda v:round(v,2),(cx,cy,ww,hh,angle))),'variant':variant,'area':area})
 if t.get('leisure')=='pitch' and t.get('sport')=='soccer' and area>1500:sports.append({'id':wid,'name':name,'rect':list(map(lambda v:round(v,2),(cx,cy,ww,hh,angle)))})
 if t.get('amenity')=='parking' and area>2200:parking.append({'id':wid,'rect':list(map(lambda v:round(v,2),(cx,cy,ww,hh,angle)))})
# sort by size and names (major structures first); smaller urban blocks make the surroundings recognizable.
buildings.sort(key=lambda b:(not bool(b['name']),-b['area']));buildings=buildings[:150]
print('route',len(route),'buildings',len(buildings),'sports',sports,'parkings',parking)
base=Path(__file__).resolve().parents[1];doc=base/'docs/tracks/arteixo-geodata.json';doc.write_text(json.dumps({'attribution':'© OpenStreetMap contributors (ODbL), https://www.openstreetmap.org/copyright','source_bbox':[-8.514,43.305,-8.501,43.316],'origin':orig,'mapped_route_length_metres':round(lens[-1]),'route_osm_ways':D['ways'],'centerline_local_east_south_metres':route,'buildings':buildings,'sports':sports,'parking':parking,'river_osm_way':'188822986','river_local_east_south_metres':river,'secondary_streets':streets},indent=2,ensure_ascii=False)+'\n')
J=base/'src/main/java/com/davidpe/overdriverally/domain/track/ArteixoGeography.java'
fmt=lambda v:f'{v:.2f}f'
points='\n'.join('        '+', '.join(fmt(v) for a in route[i:i+5] for v in a)+',' for i in range(0,len(route),5))
bs='\n'.join('        {'+', '.join(fmt(v) for v in b['rect'])+f', {b["variant"]}'+'},' for b in buildings)
ss='\n'.join('        {'+', '.join(fmt(v) for v in b['rect'])+'},' for b in sports)
roads='\n'.join('        {'+', '.join(fmt(v) for a in seg for v in a)+', '+fmt(r['width'])+'},' for r in streets for seg in r['segments'])
print('street segments',sum(len(r['segments']) for r in streets))
rs='\n'.join('        {'+', '.join(fmt(v) for v in a)+'},' for a in river)
ps='\n'.join('        {'+', '.join(fmt(v) for v in b['rect'])+'},' for b in parking if b['id']!='343679781')
J.write_text('''package com.davidpe.overdriverally.domain.track;

/** Local coordinates in metres (east/south) adapted from OpenStreetMap contributors, ODbL.
 * Data provenance and original mapped way IDs: docs/tracks/arteixo-geodata.json. No map raster. */
final class ArteixoGeography {
    private ArteixoGeography() {}
    static final float[] ROUTE={
'''+points+'''\n    };
    // Centre east, south, oriented width/depth in metres, rotation (screen degrees), variant.
    static final float[][] BUILDINGS={
'''+bs+'''\n    };
    static final float[][] SPORTS={
'''+ss+'''\n    };
    static final float[][] STREETS={
'''+roads+'''\n    };
    static final float[][] RIVER={
'''+rs+'''\n    };
    // Only public parking away from the adapted football-field pit apron.
    static final float[][] PARKING={
'''+ps+'''\n    };
}\n''')
