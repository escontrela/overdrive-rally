#!/usr/bin/env python3
# OSM-derived data: © OpenStreetMap contributors, ODbL.
import xml.etree.ElementTree as ET,math,heapq,json,sys
from pathlib import Path
source=Path(sys.argv[1]); output=Path(sys.argv[2])
x=ET.parse(source).getroot();nd={n.get('id'):(float(n.get('lat')),float(n.get('lon'))) for n in x.findall('node')}
ways=[(w.get('id'),{t.get('k'):t.get('v') for t in w.findall('tag')},[n.get('ref') for n in w.findall('nd')]) for w in x.findall('way')]
def m(a,b):return math.hypot((a[0]-b[0])*111195,(a[1]-b[1])*111195*math.cos(math.radians(43.31)))
# Allow mapped named connecting roads and adjacent roundabouts, choosing the route via the requested avenues.
G={}
for wid,t,ids in ways:
 name=t.get('name','');h=t.get('highway','');
 if not (any(v in name for v in ('Arsenio Iglesias','da Deputación','da Ponte','de Caión','de Fisterra')) or t.get('junction')=='roundabout'): continue
 if h not in ('primary','tertiary','primary_link','tertiary_link','secondary','secondary_link','residential'):continue
 for a,b in zip(ids,ids[1:]):
  if a in nd and b in nd:
   # both directions on the planned closed race route, still prefer physical traffic side if separated
   for c,d in ((a,b),(b,a)):G.setdefault(c,[]).append((m(nd[c],nd[d]),d,wid))
def path(a,b):
 q=[(0,a,[])];seen=set()
 while q:
  cost,cur,p=heapq.heappop(q)
  if cur==b:return p+[(cur,None)]
  if cur in seen:continue
  seen.add(cur)
  for w,d,wid in G.get(cur,[]):heapq.heappush(q,(cost+w,d,p+[(cur,wid)]))
 raise Exception((a,b))
# west straight south -> north, roundabout, Deputacion, Ponte, AC-552, south connector.
key=['371020854','371020834','272425465','11602384209','2718962104','8633473497','1585859926','1033685649','371020842','371020854']
points=[];wids=[]
for a,b in zip(key,key[1:]):
 p=path(a,b); print(a,b,round(sum(m(nd[u[0]],nd[v[0]]) for u,v in zip(p,p[1:]))),[t[1] for t in p if t[1] not in wids]);points+=p[:-1];wids.extend(t[1] for t in p if t[1])
seq=[nd[a] for a,_ in points];print('total m',sum(m(a,b) for a,b in zip(seq,seq[1:]+seq[:1])));print('ways',list(dict.fromkeys(wids)));print('coords',len(seq));
# local meters north-up, with east/south design frame. Source location reference near stadium.
origin=(43.3105,-8.508);p=[((lon-origin[1])*111195*math.cos(math.radians(origin[0])),(origin[0]-lat)*111195) for lat,lon in seq]
json.dump({'origin':origin,'points':p,'coordinates':seq,'ways':list(dict.fromkeys(wids))},open(output,'w'),indent=2)
