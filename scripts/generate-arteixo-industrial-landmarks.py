#!/usr/bin/env python3
"""Original white industrial and inspection roofs plus truck sprite variants."""
from pathlib import Path
import subprocess, json, math
out=Path(__file__).resolve().parents[1]/'src/main/resources/assets/images/scenery/circuit'
geodata=json.loads((Path(__file__).resolve().parents[1]/'docs/tracks/arteixo-figueiroa-junction.json').read_text())
roofs={b['variant']:b for b in geodata['buildings']}
roofs[3]=json.loads((Path(__file__).resolve().parents[1]/'docs/tracks/arteixo-fisterra-south.json').read_text())['corner']
s=['<svg xmlns="http://www.w3.org/2000/svg" width="1024" height="1024" viewBox="0 0 1024 1024">']
for v in range(4):
 s.append(f'<g transform="translate(0 {256*v}) scale(2.56)">')
 if v==1:
  s.append('<rect x="4" y="12" width="94" height="84" fill="#22292d" opacity=".3"/><rect x="3" y="5" width="92" height="86" fill="#a5bec5" stroke="#69868f" stroke-width="2"/><rect x="8" y="10" width="80" height="76" fill="#81abba"/>')
  for x in range(12,86,13):s.append(f'<rect x="{x}" y="14" width="7" height="65" fill="#324b58" stroke="#dae1df" stroke-width=".8"/>')
  s.append('<rect x="15" y="5" width="64" height="9" fill="#dfebe9"/><rect x="10" y="82" width="78" height="7" fill="#416772"/>')
 elif v>=2:
  s.append('<rect x="7" y="12" width="91" height="85" fill="#22292d" opacity=".27"/><rect x="3" y="4" width="92" height="89" rx="1" fill="#deddd4" stroke="#adada3" stroke-width="1"/><rect x="8" y="9" width="82" height="80" fill="#f3f0e2" stroke="#cecbc2"/>')
  if v==2:
   s.append('<path d="M8 9 L49 38 L90 9 M8 89 L49 60 L90 89" fill="none" stroke="#d3d0c4" stroke-width="1.3"/><rect x="43" y="40" width="13" height="14" fill="#52595b" stroke="#a9aca5"/>')
  else:
   s.append('<path d="M8 9 H90 V46 H52 V89 H8 Z" fill="#e1dfd3" stroke="#c6c2b9"/><rect x="30" y="17" width="16" height="15" fill="#4c5659"/><rect x="65" y="53" width="13" height="18" fill="#596467"/>')
 else:
  s.append('<rect x="6" y="9" width="92" height="88" fill="#22272a" opacity=".28"/><rect x="2" y="3" width="94" height="93" fill="#e2ded1" stroke="#aaa99f" stroke-width="1"/><rect x="8" y="9" width="82" height="81" fill="#666f73" stroke="#faf7e9" stroke-width="3"/>')
  for x in range(11,90,4):s.append(f'<path d="M{x} 10 V89" stroke="#dde1dc" stroke-opacity=".23" stroke-width="1"/>')
  for y in range(13,89,6):s.append(f'<path d="M10 {y} H89" stroke="#343c40" stroke-opacity=".33" stroke-width=".8"/>')
  s.append('<rect x="20" y="14" width="21" height="62" fill="#d9d8ce" stroke="#aaa99d"/><rect x="46" y="23" width="19" height="62" fill="#eeeadb" stroke="#b6ae9f"/><rect x="14" y="45" width="58" height="12" fill="#e3dfd1" stroke="#b3afa2"/><rect x="72" y="16" width="12" height="22" fill="#acb0ac" stroke="#dadbd4"/>')
  for x in (72,78):
   for y in (18,25,32):s.append(f'<rect x="{x}" y="{y}" width="4" height="4" fill="#525c60" stroke="#e2dfd3" stroke-width=".5"/>')
 s.append('</g>')
 cab=['#e1e2db','#568daa','#c18b3b','#637f58'][v]
 trailer=['#eae8df','#dcdfdf','#e8e1c8','#a6b8bf'][v]
 s.append(f'<g transform="translate(256 {256*v}) scale(2.56)"><rect x="3" y="13" width="94" height="80" rx="4" fill="#1e2425" opacity=".35"/><rect x="4" y="3" width="72" height="86" rx="3" fill="{trailer}" stroke="#73797c" stroke-width="1.5"/><path d="M7 9 H73 M7 83 H73" stroke="#a9abab" stroke-width="2"/>')
 for x in range(10,72,8):s.append(f'<path d="M{x} 8 V84" stroke="#697275" stroke-width=".65" opacity=".35"/>')
 s.append(f'<rect x="77" y="9" width="19" height="73" rx="4" fill="{cab}" stroke="#343e41" stroke-width="1.6"/><rect x="89" y="15" width="5" height="60" rx="1" fill="#354550"/><rect x="10" y="0" width="14" height="5" rx="1" fill="#1d2528"/><rect x="10" y="87" width="14" height="5" rx="1" fill="#1d2528"/><rect x="79" y="5" width="9" height="6" rx="1" fill="#1d2528"/><rect x="79" y="80" width="9" height="6" rx="1" fill="#1d2528"/><rect x="4" y="9" width="2" height="8" fill="#b53934"/><rect x="4" y="75" width="2" height="8" fill="#b53934"/></g>')
 # Independent commercial landmarks in third column; original roof design, not satellite pixels.
 s.append(f'<g transform="translate(512 {256*v}) scale(2.56)"><rect x="7" y="10" width="92" height="88" rx="2" fill="#25292d" opacity=".28"/>')
 if v==0:
  s.append('<rect x="3" y="4" width="92" height="91" fill="#45494b" stroke="#aaa99d" stroke-width="1.4"/>')
  for x in range(10,91,5):s.append(f'<path d="M{x} 8 V90" stroke="#7f8584" stroke-width=".6" opacity=".46"/>')
  for y in range(17,87,9):s.append(f'<path d="M15 {y} H85" stroke="#9c9b90" stroke-width=".6" opacity=".38"/>')
  s.append('<rect x="8" y="8" width="84" height="4" fill="#c6c1af"/><rect x="10" y="84" width="80" height="7" fill="#e8e4d7"/>')
 elif v==1:
  s.append('<rect x="3" y="4" width="92" height="91" fill="#f0ebdc" stroke="#a8a99d" stroke-width="1.4"/><rect x="8" y="9" width="82" height="13" fill="#e0ded1"/>')
  for x in range(17,85,8):
   for y in (28,46,64):s.append(f'<rect x="{x}" y="{y}" width="6.6" height="16" fill="#35464f" stroke="#99a4a7" stroke-width=".7"/>')
  s.append('<rect x="12" y="12" width="15" height="9" fill="#495458"/><rect x="75" y="82" width="11" height="5" fill="#7d898a"/>')
 else:
  # Eroski ribbed roof, covered recreation hall arched roof with ventilation strips.
  s.append('<defs><linearGradient id="roof'+str(v)+'" x1="0" x2="0" y1="0" y2="1"><stop offset="0" stop-color="#a1aeb2"/><stop offset=".45" stop-color="#fcfaf0"/><stop offset=".8" stop-color="#e4e6df"/><stop offset="1" stop-color="#9ba8aa"/></linearGradient></defs>')
  s.append(f'<rect x="3" y="4" width="92" height="91" rx="2" fill="url(#roof{v})" stroke="#8f999b" stroke-width="1.4"/>')
  for x in range(8,94,12 if v==2 else 7):
   s.append(f'<path d="M{x} 7 V92" stroke="#8d999a" stroke-width="{1.5 if v==2 else .65}" opacity=".68"/>')
   if v==3:s.append(f'<rect x="{x}" y="22" width="2.8" height="24" fill="#48575e"/><rect x="{x}" y="58" width="2.8" height="24" fill="#48575e"/>')
 s.append('</g>')
 # Blue industrial rooftops: draw the actual distinctive outline rather than a rectangular proxy.
 roof=roofs.get(v)
 s.append(f'<g transform="translate(768 {256*v}) scale(2.56)">')
 if roof:
  cx,cy,w,h,ang=roof['rect'];a=math.radians(ang);c,sn=math.cos(a),math.sin(a)
  pts=[(50+94*((x-cx)*c+(y-cy)*sn)/w,50+90*(-(x-cx)*sn+(y-cy)*c)/h) for x,y in roof['points']]
  poly=' '.join(f'{x:.2f},{y:.2f}' for x,y in pts)
  s.append(f'<polygon points="{poly}" fill="#242a2d" opacity=".3" transform="translate(2 3)"/><defs><clipPath id="industrial{v}"><polygon points="{poly}"/></clipPath></defs>')
  s.append(f'<polygon points="{poly}" fill="{["#96b6c4","#8baec1","#bd7351","#bc714c"][v]}" stroke="#71878c" stroke-width="1"/>')
  s.append(f'<g clip-path="url(#industrial{v})">')
  for x in range(5,100,12 if v==0 else 16):
   for y in range(4,100,14 if v==0 else 18):
    color=("#9cbac7" if (x+y)%3 else "#adc4cf") if v<2 else ("#d18968" if (x+y)%3 else "#bc7352")
    s.append(f'<rect x="{x}" y="{y}" width="{11 if v==0 else 15}" height="{13 if v==0 else 17}" fill="{color}" stroke="#72888e" stroke-width=".34"/>')
  if v==0:s.append('<path d="M56 0 V100" stroke="#7199aa" stroke-width="5" opacity=".6"/>')
  if v==3:s.append('<path d="M10 15 L50 49 L91 17 M11 90 L50 49 L91 88" fill="none" stroke="#855039" stroke-width="2"/><rect x="44" y="41" width="9" height="13" fill="#dbb9a2"/>')
  s.append('</g>')
 s.append('</g>')
s.append('</svg>');svg=out/'arteixo-industrial-landmarks.svg';svg.write_text('\n'.join(s));subprocess.run(['inkscape',str(svg),'--export-filename='+str(out/'arteixo-industrial-landmarks.png')],check=True)
