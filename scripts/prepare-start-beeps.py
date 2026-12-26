#!/usr/bin/env python3
"""Generate the original two countdown tones, triggered individually by the simulation."""
from pathlib import Path
import math
import struct
import wave

RATE = 22050
OUT = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/audio/start'
OUT.mkdir(parents=True, exist_ok=True)


def beep(name, frequency, duration):
    n = round(duration * RATE)
    frames = bytearray()
    for i in range(n):
        t = i / RATE
        # Short cosine ramps avoid audible clicks and leave a clean silence between cues.
        edge = min(1.0, t / .008, (n - 1 - i) / RATE / .025)
        envelope = .5 - .5 * math.cos(math.pi * max(0, edge))
        sample = .72 * envelope * (math.sin(2 * math.pi * frequency * t)
                                   + .10 * math.sin(4 * math.pi * frequency * t))
        frames += struct.pack('<h', round(sample * 32767))
    with wave.open(str(OUT / name), 'wb') as wav:
        wav.setparams((1, 2, RATE, n, 'NONE', 'not compressed'))
        wav.writeframes(frames)


beep('countdown-v1.wav', 660, .16)
beep('green-v1.wav', 1000, .28)
