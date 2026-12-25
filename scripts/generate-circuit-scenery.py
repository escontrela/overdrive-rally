#!/usr/bin/env python3
"""Original vector artwork for the world-space scenery atlas. Requires Inkscape to rasterise.
Every cell is drawn in a 100x100 normalized frame and restored to its physical aspect by the renderer.
"""
from pathlib import Path
import subprocess
import re

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / 'src/main/resources/assets/images/scenery/circuit'
OUT.mkdir(parents=True, exist_ok=True)
PALETTE = ['#d6a542', '#427b6b', '#a96e55', '#547a94']
CARS = ['#b2b2ad', '#566e87', '#913d3c', '#d2c3a2']

def rect(x,y,w,h,fill,rx=0,stroke=None,sw=.8):
    return f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{rx}" fill="{fill}"'+(f' stroke="{stroke}" stroke-width="{sw}"' if stroke else '')+'/>'
def path(d,fill,stroke=None,sw=.8):
    return f'<path d="{d}" fill="{fill}"'+(f' stroke="{stroke}" stroke-width="{sw}"' if stroke else '')+'/>'
def ellipse(x,y,rx,ry,c):
    return f'<ellipse cx="{x}" cy="{y}" rx="{rx}" ry="{ry}" fill="{c}"/>'
def shadow(x,y,w,h,r=5):
    return rect(x+2,y+4,w,h,'#20332745',r)+rect(x+4,y+6,w-1,h-1,'#20332723',r)

def parking(v):
    a=rect(1,2,98,96,'#3b454b',6)+rect(3,4,94,92,'#52595b',5)+rect(5,6,90,88,'#616767',3)
    # Inner aisle and two rows; twelve 52-world-unit spaces per row, on a 680-unit lot.
    cols=12
    pitch=52/680*100
    left=(100-cols*pitch)/2
    a+=rect(4,36,92,28,'#5b6264',2)
    for i in range(cols+1):
        x=left+i*pitch
        a+=rect(x,5,0.4,32,'#d7d4be')+rect(x,63,0.4,32,'#d7d4be')
    a+=rect(left,36,cols*pitch,.6,'#adada0')+rect(left,63,cols*pitch,.6,'#adada0')
    for x in (24,75):
        a+=path(f'M{x-5} 50 L{x+4} 50 L{x+1} 46 M{x+4} 50 L{x+1} 54','none','#bbbbaa',.8)
    a+=rect(4,46,3,8,'#bbbbaa',.4)+rect(93,46,3,8,'#bbbbaa',.4)
    return a

def caravan(v):
    a=shadow(5,13,87,72,8)+rect(5,13,87,72,'#afb3aa',9,'#6b7066',1.4)
    a+=rect(8,16,81,66,'url(#roof)',8)+rect(12,21,73,55,'#e1e2d6',5)
    a+=rect(11,60,74,13,PALETTE[v],3)+rect(12,20,7,33,'#7b8f91',2)
    for x in (29,64):
        a+=rect(x,29,12,22,'#acbabb',2,'#777e78')+rect(x+2,31,8,7,'#e2e8de',1)
    a+=rect(86,24,3,25,'#68797c',1)+path('M92 43 L98 49 L92 55 Z','#5a625f')
    return a

def van(v):
    a=shadow(5,10,87,76,10)+rect(5,10,87,76,CARS[v],9,'#454e50',1.2)
    a+=rect(9,14,59,68,'url(#roof)',7)+rect(13,20,49,56,'#c7cecb',4)
    a+=path('M69 14 Q88 13 91 33 L91 67 Q88 85 69 84 L74 70 L74 30 Z',PALETTE[v])
    a+=path('M69 25 L80 30 L80 70 L69 75 Z','#475b64','#293d45')
    a+=rect(86,17,5,13,'#e7e5d4',2)+rect(86,70,5,13,'#e7e5d4',2)
    a+=rect(7,17,3,12,'#b34c45',1)+rect(7,70,3,12,'#b34c45',1)
    a+=rect(32,23,12,19,'#9baca9',2)
    return a

def awning(v):
    a=shadow(3,7,94,85,2)+rect(4,8,92,84,PALETTE[v],2,'#45554a')
    a+=rect(5,8,90,11,'#e7dfbd66',1)+rect(5,82,90,10,'#182c254a',1)
    for x in (18,36,54,72,90):
        a+=rect(x,9,1,81,'#eff0d233')
    a+=rect(4,10,3,82,'#e8e4d1',1)+rect(93,10,3,82,'#e8e4d1',1)
    return a

def car(v,suv=False):
    a=shadow(8,5,78,90,12)
    a+=rect(3,20,11,18,'#252b2b',3)+rect(86,20,11,18,'#252b2b',3)
    a+=rect(3,67,11,18,'#252b2b',3)+rect(86,67,11,18,'#252b2b',3)
    a+=path('M22 4 Q50 0 78 4 Q89 9 89 24 L90 78 Q89 92 77 94 L23 94 Q12 91 10 77 L11 22 Q12 9 22 4 Z',CARS[v],'#343c3c',1.3)
    roof_top,roof_bot=(31,77) if suv else (38,66)
    a+=path(f'M23 24 L77 24 L71 {roof_top} L29 {roof_top} Z','#394f5a','#24383f')
    a+=rect(24,roof_top,52,roof_bot-roof_top,CARS[v],5,'#cbd2c72e',1)
    a+=path(f'M29 {roof_bot} L71 {roof_bot} L76 86 L24 86 Z','#40545e')
    a+=rect(16,roof_top,5,roof_bot-roof_top,'#283e45',2)+rect(79,roof_top,5,roof_bot-roof_top,'#283e45',2)
    a+=rect(16,5,17,5,'#f1e8ca',2)+rect(67,5,17,5,'#f1e8ca',2)
    a+=rect(15,87,14,5,'#e16253',1)+rect(71,87,14,5,'#e16253',1)+rect(42,91,16,3,'#cfcec4',1)
    if suv: a+=rect(20,35,3,39,'#9b9e9a',1)+rect(77,35,3,39,'#9b9e9a',1)
    return a

def spectator(v):
    a=ellipse(54,58,43,32,'#1c2b2550')+ellipse(53,50,37,29,'#25332a35')
    a+=ellipse(47,65,21,26,'#334349')+ellipse(32,52,15,29,PALETTE[v])+ellipse(63,52,15,29,PALETTE[v])
    a+=ellipse(47,54,24,29,PALETTE[v])+ellipse(47,37,18,18,'#d1ac86')
    a+=path('M31 38 Q29 18 47 17 Q65 17 64 36 Q49 30 31 38 Z', ['#624939','#37302e','#b89a6a','#5a514a'][v])
    a+=ellipse(47,33,12,11,'#d9b795')
    return a

def table(v):
    return shadow(14,24,72,52,6)+rect(10,15,80,62,'#9a815e',8,'#4e4b40')+rect(15,20,70,52,'#d2ba92',6)+rect(24,27,19,18,'#e9dfc5',3)+ellipse(66,52,8,9,'#657c64')

artists=[parking, caravan, van, awning, car, lambda v:car(v,True), spectator, table]
body=['<svg xmlns="http://www.w3.org/2000/svg" width="2048" height="1024" viewBox="0 0 2048 1024">',
      '<defs><linearGradient id="roof" x2="0" y2="1"><stop stop-color="#f0f0e2"/><stop offset="1" stop-color="#bfc7c0"/></linearGradient></defs>']
for v in range(4):
    for k, artist in enumerate(artists):
        body.append(f'<g transform="translate({k*256+3} {v*256+3}) scale(2.5)">{artist(v)}</g>')
body.append('</svg>')
svg=OUT/'circuit-scenery.svg'
art='\n'.join(body)
# SVG 1.1 uses explicit opacity rather than CSS 8-digit hex.
art=re.sub(r'(fill|stroke)="#([0-9a-fA-F]{6})([0-9a-fA-F]{2})"',
           lambda m: f'{m[1]}="#{m[2]}" {m[1]}-opacity="{int(m[3], 16)/255:.3f}"', art)
svg.write_text(art)
subprocess.run(['inkscape',str(svg),'--export-filename='+str(OUT/'circuit-scenery.png')],check=True)
