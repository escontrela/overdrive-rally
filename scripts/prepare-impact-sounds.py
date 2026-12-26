#!/usr/bin/env python3
"""Original generated rally-car impact SFX. No external recordings.
Mono 22.05 kHz signed 16-bit PCM, no normalization in the game."""
import math
import random
import wave
import struct
from pathlib import Path

OUT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/audio/effects"
RATE = 22050

def render(name, duration, seed, metal):
    rng = random.Random(seed)
    slow = fast = 0.0
    values = []
    for i in range(round(duration * RATE)):
        t = i / RATE
        n = rng.uniform(-1, 1)
        slow += .035*(n-slow)
        fast += .28*(n-fast)
        # Compressed low chassis thump, crunchy transient, resonant panels.
        thump = (.90*math.sin(2*math.pi*(92*t-52*t*t))*math.exp(-t/0.038)
                 + .42*math.sin(2*math.pi*58*t)*math.exp(-t/.063))
        crunch = (fast*.68+(n-fast)*.32)*math.exp(-t/.033)
        panel = sum(a*math.sin(2*math.pi*f*t+p)*math.exp(-t/d)
                    for a,f,d,p in [(0.23,347,.057,.1),(.14,633,.042,1.1),
                                    (.10,1081,.027,2.4),(.05,2149,.018,.8)])
        if metal:
            tail = fast*math.exp(-t/.09)*.15 + slow*math.exp(-t/.1)*.25
            raw=thump*.60+crunch*.65+panel+tail
        else:
            raw=thump*.36+crunch*.53+slow*math.exp(-t/.036)*.55
        envelope = min(1.0,t/.0015,(duration-t)/.025)
        values.append(math.tanh(raw*1.6)*max(0,envelope))
    peak=max(abs(x) for x in values)
    data=b"".join(struct.pack("<h",round(32767*.86*x/peak)) for x in values)
    with wave.open(str(OUT/name),"wb") as w:
        w.setparams((1,2,RATE,len(values),"NONE","not compressed"))
        w.writeframes(data)

OUT.mkdir(parents=True,exist_ok=True)
render("car-impact-v1.wav",.34,214,True)
render("cone-impact-v1.wav",.18,215,False)
