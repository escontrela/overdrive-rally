#!/usr/bin/env python3
"""OVE-124 audible evidence: offline render of the shipped derived assets through a faithful
port of EngineAudioMixer (same gains, pitch compression/clamps, smoothing, rest fade, shift
crossfade and once-per-accepted-shift events; brake overlay at its untouched 0.58 volume).
This is NOT an in-game capture; the timeline log pairs every audible segment with the
gear/RPM/load snapshot that drives it (the same values the HUD shows)."""

from __future__ import annotations

import math
import wave
from array import array
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
DERIVED = ROOT / "src/main/resources/assets/audio/engine/gears/derived"
BRAKE = ROOT / "src/main/resources/assets/audio/effects/car-braking-v1.wav"
OUT_DIR = ROOT / "docs/evidence/ove-124"
SR = 44_100
BLOCK = SR // 60
MIN_GAIN, THROTTLE_GAIN = 0.42, 0.28
SMOOTHING, SHIFT_SMOOTHING = 0.065, 0.025
REFS = [3100, 4000, 4000, 4000, 4000, 4000]
SWITCH_VOL, DOWN_VOL, BRAKE_VOL = 0.55, 0.50, 0.58


def load(path: Path):
    with wave.open(str(path), "rb") as reader:
        raw = reader.readframes(reader.getnframes())
    values = array("h")
    values.frombytes(raw)
    return [(values[i] / 32768.0, values[i + 1] / 32768.0) for i in range(0, len(values) - 1, 2)]


class Mixer:
    def __init__(self):
        self.pitch = [1.0] * 7
        self.volume = [0.0] * 7
        self.synced, self.handled = False, None

    def event(self, shifting, frm, to, audible):
        if not audible or not self.synced:
            self.synced = True
            self.handled = (frm, to) if shifting else None
            return None
        if not shifting:
            self.handled = None
            return None
        if self.handled == (frm, to):
            return None
        self.handled = (frm, to)
        return "switch" if to > frm else "down" if to < frm else None

    def update(self, rpm, load, gear, shifting, frm, to, progress, reverse, dt):
        rpm = max(1000.0, min(7500.0, rpm))
        load = max(0.0, min(1.0, load))
        dt = min(max(dt, 0.0), 0.1)
        rest = max(0.0, min(1.0, (1500 - rpm) / 500.0))
        weights = [0.0] * 7
        if reverse:
            weights[1] = 1.0
        elif shifting and frm != to:
            weights[frm] += math.cos(progress * math.pi / 2)
            weights[to] += math.sin(progress * math.pi / 2)
        else:
            weights[max(1, min(6, gear))] = 1.0
        targets = [rest] + [weights[g] * (1 - rest) for g in range(1, 7)]
        gain = MIN_GAIN + THROTTLE_GAIN * load
        power = math.sqrt(sum(w * w for w in targets))
        if power > 0:
            targets = [w * gain / power for w in targets]
        vol_smooth = SHIFT_SMOOTHING if shifting else SMOOTHING
        pa = 1 - math.exp(-dt / SMOOTHING) if dt > 0 else 0.0
        va = 1 - math.exp(-dt / vol_smooth) if dt > 0 else 0.0
        idle_pitch = max(0.85, min(1.20, (rpm / 1000) ** 0.7))
        self.pitch[0] += (idle_pitch - self.pitch[0]) * pa
        for g in range(1, 7):
            target = max(0.70, min(1.45, (rpm / REFS[g - 1]) ** 0.7))
            self.pitch[g] += (target - self.pitch[g]) * pa
        for i in range(7):
            self.volume[i] += (targets[i] - self.volume[i]) * va


def phase(duration, label, rpm0, rpm1, load, gear, shifting=False, frm=None, to=None, audible=True, brake=False):
    return dict(duration=duration, label=label, rpm0=rpm0, rpm1=rpm1, load=load, gear=gear,
                shifting=shifting, frm=frm if frm is not None else gear,
                to=to if to is not None else gear, audible=audible, brake=brake)


TIMELINE = [
    phase(2.0, "idle 20s-class rest (preview truncated)", 1000, 1000, 0.0, 1),
    phase(2.2, "launch accel gear1", 1200, 6500, 1.0, 1),
    phase(0.16, "upshift 1->2 + switch", 6500, 4977, 1.0, 1, True, 1, 2),
    phase(1.8, "accel gear2", 4977, 6500, 1.0, 2),
    phase(0.16, "upshift 2->3 + switch", 6500, 4988, 1.0, 2, True, 2, 3),
    phase(1.8, "accel gear3", 4988, 6500, 1.0, 3),
    phase(0.16, "upshift 3->4 + switch", 6500, 4979, 1.0, 3, True, 3, 4),
    phase(1.8, "accel gear4", 4979, 6500, 1.0, 4),
    phase(0.16, "upshift 4->5 + switch", 6500, 4965, 1.0, 4, True, 4, 5),
    phase(1.8, "accel gear5", 4965, 6500, 1.0, 5),
    phase(0.16, "upshift 5->6 + switch", 6500, 4845, 1.0, 5, True, 5, 6),
    phase(2.0, "accel+sustained gear6 near limiter", 4845, 7200, 1.0, 6),
    phase(1.5, "partial throttle sustained gear6 load0.35", 7200, 5200, 0.35, 6),
    phase(1.2, "coast decel gear6 load0 -> downshift 6->5 + brake cue starts", 5200, 2400, 0.0, 6, brake=True),
    phase(0.16, "downshift 6->5 + down transient (brake overlapping)", 2400, 3354, 0.0, 6, True, 6, 5),
    phase(1.4, "braking decel gear5 load0 -> downshift 5->4", 3354, 2400, 0.0, 5),
    phase(0.16, "downshift 5->4 + down transient (brake tail overlapping)", 2400, 3264, 0.0, 5, True, 5, 4),
    phase(1.0, "braking decel gear4 load0 -> downshift 4->3", 3264, 2400, 0.0, 4),
    phase(0.16, "downshift 4->3 + down transient", 2400, 3265, 0.0, 4, True, 4, 3),
    phase(1.0, "braking decel gear3 load0 -> downshift 3->2", 3265, 2400, 0.0, 3),
    phase(0.16, "downshift 3->2 + down transient", 2400, 3266, 0.0, 3, True, 3, 2),
    phase(1.0, "braking decel gear2 load0 -> downshift 2->1", 3266, 2400, 0.0, 2),
    phase(0.16, "downshift 2->1 + down transient", 2400, 3135, 0.0, 2, True, 2, 1),
    phase(1.6, "braking to rest gear1, rpm falls to idle", 3135, 1000, 0.0, 1),
    phase(2.0, "return to idle", 1000, 1000, 0.0, 1),
    phase(0.8, "pause/focus loss (silence, no events)", 1000, 1000, 0.0, 1, audible=False),
    phase(1.2, "relaunch after resume gear1 accel", 1000, 4200, 1.0, 1),
    phase(0.16, "upshift 1->2 after resume (fresh event)", 4200, 3215, 1.0, 1, True, 1, 2),
    phase(1.5, "gear2 sustained partial then gas released", 3215, 2800, 0.3, 2),
]


def main() -> None:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    layers = [load(DERIVED / "engine-idle-loop-v1.wav")]
    layers += [load(DERIVED / f"gear-{g}-loop-v1.wav") for g in range(1, 7)]
    switch = load(DERIVED / "gear-shift-switch-v1.wav")
    down = load(DERIVED / "gear-shift-down-v1.wav")
    brake = load(BRAKE)

    mixer = Mixer()
    phases = [0.0] * 7
    voices = []  # (samples, pos, volume)
    out = []
    log = ["OVE-124 offline audible preview (port of EngineAudioMixer on shipped derived assets)",
           "t_s phase gear rpm load idleVol gearVol pitch events"]
    t = 0.0
    for item in TIMELINE:
        blocks = max(1, round(item["duration"] * 60))
        brake_started = False
        for block in range(blocks):
            frac = block / max(blocks - 1, 1)
            rpm = item["rpm0"] + (item["rpm1"] - item["rpm0"]) * frac
            progress = frac if item["shifting"] else 0.0
            mixer.update(rpm, item["load"], item["gear"], item["shifting"],
                         item["frm"], item["to"], progress, False, 1 / 60)
            event = mixer.event(item["shifting"], item["frm"], item["to"], item["audible"])
            if event == "switch":
                voices.append([switch, 0.0, SWITCH_VOL])
            elif event == "down":
                voices = [v for v in voices if v[0] is not switch]
                voices.append([down, 0.0, DOWN_VOL])
            if item["brake"] and not brake_started and block == blocks // 2:
                voices.append([brake, 0.0, BRAKE_VOL])
                brake_started = True
                event = (event or "") + "+brakeCue"
            if block % 30 == 0 or event:
                log.append(f"{t:6.2f} {item['label']} gear={item['to'] if item['shifting'] else item['gear']} "
                           f"rpm={rpm:.0f} load={item['load']} idleV={mixer.volume[0]:.2f} "
                           f"gearV={[round(v, 2) for v in mixer.volume[1:]]} "
                           f"pitch={[round(p, 2) for p in mixer.pitch]} event={event or '-'}")
            for _ in range(BLOCK):
                if not item["audible"]:
                    out.append((0.0, 0.0))
                    continue
                left = right = 0.0
                for i, samples in enumerate(layers):
                    vol = mixer.volume[i]
                    if vol < 0.001:
                        continue
                    pos = phases[i]
                    idx = int(pos) % len(samples)
                    nxt = samples[(idx + 1) % len(samples)]
                    frac_pos = pos - int(pos)
                    left += vol * (samples[idx][0] * (1 - frac_pos) + nxt[0] * frac_pos)
                    right += vol * (samples[idx][1] * (1 - frac_pos) + nxt[1] * frac_pos)
                    phases[i] += mixer.pitch[i]
                for voice in voices:
                    samples, pos, vol = voice
                    if pos < len(samples):
                        idx = int(pos)
                        left += vol * samples[idx][0]
                        right += vol * samples[idx][1]
                        voice[1] += 1.0
                out.append((left, right))
            t += 1 / 60
        voices = [v for v in voices if v[0] is brake and v[1] < len(v[0])] if item["label"].endswith("brake overlapping)") else voices

    peak = max(max(abs(l), abs(r)) for l, r in out) or 1.0
    scale = 0.95 / peak if peak > 0.95 else 1.0
    log.append(f"duration={len(out)/SR:.2f}s peakBeforeNormalize={peak:.3f} scale={scale:.3f}")
    samples = array("h")
    for left, right in out:
        samples.append(max(-32768, min(32767, round(left * scale * 32767))))
        samples.append(max(-32768, min(32767, round(right * scale * 32767))))
    wav_path = OUT_DIR / "ove-124-audio-preview.wav"
    with wave.open(str(wav_path), "wb") as writer:
        writer.setnchannels(2)
        writer.setsampwidth(2)
        writer.setframerate(SR)
        writer.writeframes(samples.tobytes())
    (OUT_DIR / "ove-124-preview-timeline.log").write_text("\n".join(log) + "\n", encoding="utf-8")
    print(f"wrote {wav_path} duration={len(out)/SR:.2f}s peak={peak:.3f} scale={scale:.3f}")
    print("\n".join(log))


if __name__ == "__main__":
    main()
