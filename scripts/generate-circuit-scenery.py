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

def terrace(v):
    a=rect(1,2,98,96,'#878472',5)+rect(3,4,94,92,'#c7b28a',4)
    for i in range(5,96,10):
        a+=rect(i,5,.3,90,'#a8977550')
    for j in range(5,96,12):
        a+=rect(4,j,92,.42,'#e3cfaa66')
    a+=rect(4,4,92,2,'#d7c6a3',1)+rect(4,94,92,2,'#a09070',1)
    return a

def bar(v):
    a=shadow(5,9,89,85,4)+rect(5,9,89,85,'#60483a',4)
    a+=rect(8,12,83,60,'#8e6d4e',2,'#5e4937',1)
    # Planked wood roof, raised ridge and three framed bays.
    for y in range(16,71,7):
        a+=rect(9,y,81,1.3,'#55432e55')
    for x in (11,37,64,87):
        a+=rect(x,13,2.1,58,'#6d503a')
    a+=rect(10,12,80,3,'#b99568')+rect(10,66,80,5,'#72503a')
    a+=rect(7,74,86,13,'#b58d64',2,'#69503c',1)
    for x in range(12,89,9):
        a+=rect(x,77,1.2,8,'#6f543c')
    a+=rect(5,87,89,5,PALETTE[v],1)
    # Painted bar sign with a stylised beer-mug pictogram, no tiny unreadable font.
    a+=rect(39,30,22,25,'#ede1c5',2,'#644b33',1)
    a+=rect(44,37,10,14,'#c99239',2,'#855a29',.7)
    a+=rect(53,38,5,8,'none',1,'#855a29',1.3)
    a+=rect(43,34,12,5,'#fff6dc',2)
    return a

def parasol(v):
    from math import cos,sin,pi
    # Six distinct canopy panels with a rim, a central hub and a diagonal ground shadow.
    pts=[(50+42*cos(-pi/2+k*pi/3),47+42*sin(-pi/2+k*pi/3)) for k in range(6)]
    coords=lambda ps:' '.join(f'{x:.2f},{y:.2f}' for x,y in ps)
    a=f'<polygon points="{coords([(x+5,y+7) for x,y in pts])}" fill="#24342955"/>'
    a+=f'<polygon points="{coords(pts)}" fill="#e2dec8" stroke="{PALETTE[v]}" stroke-width="2.8"/>'
    for k in range(6):
        a+=f'<polygon points="{coords([(50,47),pts[k],pts[(k+1)%6]])}" fill="{PALETTE[v] if k%2==0 else "#eee7d4"}" stroke="#847d6b66" stroke-width=".55"/>'
    a+=ellipse(50,47,3,3,'#a49d84')+ellipse(49,46,1.3,1.3,'#f3edc8')
    return a

def patio_table(v):
    a=ellipse(54,55,43,43,'#23332a36')
    for x,y,w,h in ((40,4,20,19),(40,77,20,19),(4,40,19,20),(77,40,19,20)):
        a+=rect(x,y,w,h,PALETTE[v],4,'#625848',1)
    a+=ellipse(50,50,27,27,'#6f5e48')+ellipse(50,49,24,24,'#c6a97d')
    a+=ellipse(43,42,6,6,'#eee8d8')+ellipse(58,57,6,6,'#d2d7c8')
    a+=rect(54,39,7,10,'#c98e48',2)
    return a

def building(v):
    roof=['#697d87','#a79b83','#7a8578','#a77c63'][v]
    a=shadow(4,8,90,82,3)+rect(4,8,90,82,'#554f42',3)
    a+=rect(7,11,84,76,roof,2,'#d7d4be',1)
    a+=path('M7 11 L50 49 L91 11 M7 87 L50 49 L91 87','none','#38494b',1.8)
    a+=rect(48.5,26,3,47,'#d6d3bd',1)
    for x in (20,68):
        a+=rect(x,36,13,16,'#aab8bc',1,'#596869')+rect(x+3,39,7,10,'#d6ded7',1)
    a+=rect(75,63,11,14,'#525e63',1)
    return a

def grandstand(v):
    a=shadow(3,8,94,84,2)+rect(3,8,94,84,'#424d52',2)
    a+=rect(5,11,90,76,'#89969b',1)
    for y in range(15,86,10):
        a+=rect(7,y,86,6,'#7694b0' if v%2==0 else '#91a5a9',1)+rect(7,y+6,86,1.3,'#53636b')
    for x in (31,64):
        a+=rect(x,11,5,76,'#c0c6bd')
    a+=rect(5,85,90,3,'#e1e2d7')
    return a

def industrial_hall(v):
    roof=['#9caaa8','#b45b47','#bac0bb','#7895a5'][v]
    a=shadow(3,6,92,86,1)+rect(3,6,92,86,'#5b6262',1)
    a+=rect(6,9,86,80,roof,1,'#e1ded1',1)
    for y in range(12,89,10):
        a+=rect(7,y,84,1.3,'#454e5066')+rect(7,y+1.3,84,1,'#ffffff39')
    a+=rect(9,43,82,10,'#4e646877')+rect(9,44,82,4,'#c7e0e1aa')
    for x in (20,48,76):
        a+=rect(x,16,10,19,'#63737a',1,'#e4e6d9',.6)+rect(x,65,10,12,'#8e9da1',1,'#e4e6d9',.5)
        a+=rect(x,88,10,4,'#323c40')
    return a

artists=[parking, caravan, van, awning, car, lambda v:car(v,True), spectator, table,
         terrace, bar, parasol, patio_table, building, grandstand]
body=['<svg xmlns="http://www.w3.org/2000/svg" width="3584" height="1024" viewBox="0 0 3584 1024">',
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

# A separate optional atlas preserves every existing cell and will only load in an urban scene.
body=['<svg xmlns="http://www.w3.org/2000/svg" width="256" height="1024" viewBox="0 0 256 1024">']
for v in range(4):
    body.append(f'<g transform="translate(3 {v*256+3}) scale(2.5)">{industrial_hall(v)}</g>')
body.append('</svg>')
svg=OUT/'industrial-halls.svg'
art=re.sub(r'(fill|stroke)="#([0-9a-fA-F]{6})([0-9a-fA-F]{2})"',lambda m: f'{m[1]}="#{m[2]}" {m[1]}-opacity="{int(m[3],16)/255:.3f}"', '\n'.join(body))
svg.write_text(art)
subprocess.run(['inkscape',str(svg),'--export-filename='+str(OUT/'industrial-halls.png')],check=True)
