#!/usr/bin/env python3
"""Original periodic fine yellow sand, OVE-133. Python standard library only."""
import math, random, struct, zlib, pathlib
N=512
rng=random.Random(133)
# Integer spatial frequencies make the field periodic in both directions.
waves=[(rng.randint(2,18),rng.randint(2,18),rng.random()*math.tau,rng.uniform(.15,.55)) for _ in range(24)]
pixels=bytearray()
for y in range(N):
    for x in range(N):
        soft=sum(a*math.cos(math.tau*(fx*x+fy*y)/N+p) for fx,fy,p,a in waves)
        grain=rng.uniform(-2.2,2.2)
        d=soft+grain
        pixels.extend(max(0,min(255,round(v+d*k))) for v,k in [(218,1),(190,.95),(114,.8)])
def chunk(t,b):
    return struct.pack('>I',len(b))+t+b+struct.pack('>I',zlib.crc32(t+b)&0xffffffff)
def png(path,w,h,data):
    raw=b''.join(b'\0'+data[y*w*3:(y+1)*w*3] for y in range(h))
    path.write_bytes(b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',w,h,8,2,0,0,0))+chunk(b'IDAT',zlib.compress(raw,9))+chunk(b'IEND',b''))
root=pathlib.Path(__file__).resolve().parents[1]
path=root/'src/main/resources/assets/images/terrain/sand-yellow-fine-v1.png'
path.parent.mkdir(parents=True,exist_ok=True)
png(path,N,N,pixels)
# Optional contact sheet in /tmp for visual inspection; not a runtime asset.
rows=bytearray()
for y in range(N*2):
    row=pixels[(y%N)*N*3:(y%N+1)*N*3]
    rows.extend(row+row)
png(pathlib.Path('/private/tmp/ove133-sand-tiled.png'),N*2,N*2,rows)
print(path)
