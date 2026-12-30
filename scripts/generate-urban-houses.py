#!/usr/bin/env python3
"""Original roof variants for the Arteixo junction. No aerial raster pixels."""
from pathlib import Path
import subprocess
out=Path(__file__).resolve().parents[1]/'src/main/resources/assets/images/scenery/circuit'
body=['<svg xmlns="http://www.w3.org/2000/svg" width="256" height="1024" viewBox="0 0 256 1024">']
for v,(light,dark,edge) in enumerate([('#c87952','#a04d35','#713c2e'),('#b86347','#924b3b','#713e31'),('#929393','#686c6f','#515558'),('#bd8d66','#986448','#754f3c')]):
 body.append(f'<g transform="translate(3 {v*256+3}) scale(2.5)">')
 body.append('<rect x="7" y="12" width="91" height="84" rx="2" fill="#171c21" opacity=".34"/><rect x="3" y="6" width="92" height="86" fill="#d2c8b7" rx="2"/>')
 body.append(f'<path d="M6 9 H92 L50 49 Z M6 89 L50 49 L92 89 Z" fill="{light}" stroke="{edge}" stroke-width=".8"/><path d="M6 9 L50 49 L6 89 Z M92 9 L50 49 L92 89 Z" fill="{dark}" stroke="{edge}" stroke-width=".8"/>')
 for y in range(14,86,6):body.append(f'<path d="M8 {y} H90" stroke="{edge}" stroke-opacity=".23" stroke-width=".7"/>')
 body.append(f'<path d="M6 9 L50 49 L92 9 M6 89 L50 49 L92 89" fill="none" stroke="{edge}" stroke-width="1.8"/><rect x="48" y="43" width="4" height="13" fill="#d5b9a2"/>')
 if v!=2:body.append('<rect x="65" y="22" width="10" height="13" fill="#3c4447" stroke="#e0c3ac" stroke-width="1.2"/><rect x="26" y="63" width="6" height="9" fill="#d8cbb6" stroke="#655d54"/>')
 else:body.append('<rect x="19" y="29" width="15" height="18" fill="#61676a" stroke="#dbd6cd"/><rect x="65" y="63" width="12" height="12" fill="#51595c" stroke="#dbd6cd"/>')
 body.append('</g>')
body.append('</svg>');svg=out/'urban-houses.svg';svg.write_text('\n'.join(body))
subprocess.run(['inkscape',str(svg),'--export-filename='+str(out/'urban-houses.png')],check=True)
