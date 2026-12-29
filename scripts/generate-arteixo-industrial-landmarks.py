#!/usr/bin/env python3
"""Original white industrial and inspection roofs plus truck sprite variants."""
from pathlib import Path
import subprocess
out=Path(__file__).resolve().parents[1]/'src/main/resources/assets/images/scenery/circuit'
s=['<svg xmlns="http://www.w3.org/2000/svg" width="512" height="1024" viewBox="0 0 512 1024">']
for v in range(4):
 s.append(f'<g transform="translate(0 {256*v}) scale(2.56)">')
 if v==1:
  s.append('<rect x="4" y="12" width="94" height="84" fill="#22292d" opacity=".3"/><rect x="3" y="5" width="92" height="86" fill="#a5bec5" stroke="#69868f" stroke-width="2"/><rect x="8" y="10" width="80" height="76" fill="#81abba"/>')
  for x in range(12,86,13):s.append(f'<rect x="{x}" y="14" width="7" height="65" fill="#324b58" stroke="#dae1df" stroke-width=".8"/>')
  s.append('<rect x="15" y="5" width="64" height="9" fill="#dfebe9"/><rect x="10" y="82" width="78" height="7" fill="#416772"/>')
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
s.append('</svg>');svg=out/'arteixo-industrial-landmarks.svg';svg.write_text('\n'.join(s));subprocess.run(['inkscape',str(svg),'--export-filename='+str(out/'arteixo-industrial-landmarks.png')],check=True)
