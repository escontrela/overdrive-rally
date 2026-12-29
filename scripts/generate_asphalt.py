#!/usr/bin/env python3
"""Original seamless dry asphalt tile. Python stdlib only, deterministic, no external artwork."""
import math
import pathlib
import random
import struct
import zlib

SIZE = 512
SEED = 225
rng = random.Random(SEED)

# Periodic smoothly interpolated value fields: binder patches, worn aggregates, fine mineral grit.
def field(cells):
    grid = [[rng.uniform(-1, 1) for _ in range(cells)] for _ in range(cells)]
    def sample(x, y):
        gx, gy = x * cells / SIZE, y * cells / SIZE
        ix, iy = int(gx), int(gy)
        fx, fy = gx - ix, gy - iy
        fx, fy = fx*fx*(3-2*fx), fy*fy*(3-2*fy)
        a = grid[iy % cells][ix % cells]
        b = grid[iy % cells][(ix+1) % cells]
        c = grid[(iy+1) % cells][ix % cells]
        d = grid[(iy+1) % cells][(ix+1) % cells]
        return ((a*(1-fx)+b*fx)*(1-fy)+(c*(1-fx)+d*fx)*fy)
    return sample

patches, binder, gravel, grit = (field(n) for n in (5, 19, 103, 191))
pixels = bytearray()
for y in range(SIZE):
    for x in range(SIZE):
        # Aggregate mineral grains are irregular in size and contrast, not salt-and-pepper noise.
        macro = 3.8*patches(x,y) + 2.2*binder(x,y)
        grains = 4.4*gravel(x,y) + 2.8*grit(x,y)
        mineral = rng.uniform(-4.8, 4.8)
        fleck = rng.random()
        if fleck < .12:
            mineral += rng.uniform(4, 15)
        elif fleck > .94:
            mineral -= rng.uniform(3, 10)
        value = round(76 + macro + grains + mineral)
        pixels.append(max(0, min(255, value)))

# Compact indexed PNG with consistent neutral-grey colour (small warm mineral offset).
# Exact integer bytes, no dependency on image libraries or external assets.
palette = bytes(channel for v in range(256) for channel in (
    min(255,v+1), v, max(0,v-1)))
def chunk(kind, data):
    return struct.pack('>I',len(data)) + kind + data + struct.pack('>I',zlib.crc32(kind+data)&0xffffffff)
raw = b''.join(b'\0'+pixels[y*SIZE:(y+1)*SIZE] for y in range(SIZE))
path=pathlib.Path(__file__).resolve().parents[1]/'src/main/resources/assets/images/terrain/asphalt-rally-dry-v2.png'
path.write_bytes(b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',SIZE,SIZE,8,3,0,0,0))
                 +chunk(b'PLTE',palette)+chunk(b'IDAT',zlib.compress(raw,9))+chunk(b'IEND',b''))
print(path)
