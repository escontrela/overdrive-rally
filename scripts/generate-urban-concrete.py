#!/usr/bin/env python3
"""Original, periodic urban concrete slab texture. No aerial or third-party pixels."""
import math,random,struct,zlib
from pathlib import Path
N=256
rng=random.Random(226)
rows=[]
for y in range(N):
    row=bytearray([0])
    for x in range(N):
        # Periodic aggregate/mottling and subtle slab separation, not a screen overlay.
        grain=rng.gauss(0,2.1)
        cloud=2.1*math.sin(2*math.pi*(x+2*y)/N)+1.4*math.cos(2*math.pi*(3*x-y)/N)
        joint=-5.0 if x%128==0 or y%128==0 else (-1.6 if x%128==1 or y%128==1 else 0)
        slab=(0,2,-1,1)[x//128+2*(y//128)]
        for base in (135,136,135):
            row.append(max(0,min(255,round(base+grain+cloud+joint+slab))))
    rows.append(row)
def chunk(tag,data):
    return struct.pack('!I',len(data))+tag+data+struct.pack('!I',zlib.crc32(tag+data)&0xffffffff)
p=Path(__file__).resolve().parents[1]/'src/main/resources/assets/images/terrain/urban-concrete-v1.png'
p.write_bytes(b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('!2I5B',N,N,8,2,0,0,0))+chunk(b'IDAT',zlib.compress(b''.join(rows),9))+chunk(b'IEND',b''))
