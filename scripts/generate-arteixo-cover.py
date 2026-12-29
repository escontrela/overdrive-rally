#!/usr/bin/env python3
"""Adapt OSM land-use polygons to terrain materials, keeping source IDs and geometry.
No aerial imagery is used. Generated material geometry is licensed ODbL with attribution.
"""
import json, math, sys, xml.etree.ElementTree as ET
from pathlib import Path
src, target = map(Path, sys.argv[1:3])
d=json.loads(target.read_text())
o=d['origin']
root=ET.parse(src).getroot()
nodes={n.get('id'):((float(n.get('lon'))-o[1])*111195*math.cos(math.radians(o[0])),(o[0]-float(n.get('lat')))*111195) for n in root.findall('node')}
areas=[]
def material(t):
    lu=t.get('landuse'); natural=t.get('natural'); leisure=t.get('leisure'); amenity=t.get('amenity'); surface=t.get('surface')
    if 'building' in t:return None
    if lu in ('forest','meadow','farmland') or natural in ('wood','grassland'):return (0,'GREEN')
    if leisure=='park':return (1,'GREEN')
    if lu=='brownfield':return (2,'EARTH')
    if lu in ('residential','retail','industrial'):return (3,'PAVING' if lu=='residential' else 'YARD')
    if amenity in ('school','fire_station','vehicle_inspection') or leisure=='sports_centre':return (4,'PAVING')
    if amenity=='parking' or surface in ('asphalt','concrete'):return (5,'PAVING' if surface=='concrete' else 'YARD')
    if lu=='grass':return (6,'GREEN')
    return None
for w in root.findall('way'):
    t={a.get('k'):a.get('v') for a in w.findall('tag')}
    m=material(t)
    if not m:continue
    refs=[n.get('ref') for n in w.findall('nd')]
    if len(refs)<4 or refs[0]!=refs[-1] or any(r not in nodes for r in refs):continue
    pts=[nodes[r] for r in refs[:-1]]
    if max(p[0] for p in pts)<-530 or min(p[0] for p in pts)>600 or max(p[1] for p in pts)<-680 or min(p[1] for p in pts)>750:continue
    # Remove sub-metre duplicates and tiny polygons; source outline stays recognizable.
    clean=[]
    for p in pts:
        if not clean or math.dist(clean[-1],p)>0.5:clean.append(p)
    if len(clean)<3:continue
    if math.dist(clean[0],clean[-1])<.5:clean.pop()
    area=abs(sum(a[0]*b[1]-b[0]*a[1] for a,b in zip(clean,clean[1:]+clean[:1])))/2
    if area<20:continue
    areas.append(dict(id=w.get('id'),name=t.get('name',''),priority=m[0],kind=m[1],area=round(area,1),points=[[round(v,2) for v in p] for p in clean]))
areas.sort(key=lambda a:(a['priority'],-a['area'],a['id']))
d['land_cover']=areas
target.write_text(json.dumps(d,indent=2,ensure_ascii=False)+'\n')
out=target.parents[2]/'src/main/java/com/davidpe/overdriverally/domain/track/ArteixoLandCover.java'
lines=[]
for a in areas:
    values=', '.join(f'{v:.2f}f' for p in a['points'] for v in p)
    lines.append(f'        cover(CircuitLandscape.CoverKind.{a["kind"]}, {values}), // OSM {a["id"]}')
out.write_text('''package com.davidpe.overdriverally.domain.track;

import java.util.ArrayList;
import java.util.List;

/** Mapped local-metre land cover, © OpenStreetMap contributors (ODbL).
 * Ordered from broad land use to precise parking/surface/green-island outlines.
 * This is presentation only; the track and pit meshes are drawn over it. */
final class ArteixoLandCover {
    private ArteixoLandCover() {}
    static List<CircuitLandscape.Cover> mapped() {
        return List.of(
'''+',\n'.join(l.split(' // ')[0].removesuffix(',')+' /* '+l.split(' // ')[1]+' */' for l in lines)+'''
        );
    }
    private static CircuitLandscape.Cover cover(CircuitLandscape.CoverKind kind,float... coordinates) {
        var points=new ArrayList<TrackPoint>();
        for(int i=0;i<coordinates.length;i+=2)
            points.add(ArteixoCircuit.point(coordinates[i],coordinates[i+1]));
        return new CircuitLandscape.Cover(kind,points);
    }
}
''')
print(len(areas),'mapped polygons',sum(len(a['points']) for a in areas),'vertices')
