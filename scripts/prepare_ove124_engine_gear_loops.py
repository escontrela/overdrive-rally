#!/usr/bin/env python3
"""OVE-124: rebuild sustainable engine loops/transients from the preserved PO gear WAVs.

Audit summary (see catalog): the nine originals are stereo PCM16/44.1kHz, no clipping,
no leading/trailing silence. engine_idle is a short tonal recording (0.235s). gear_shift_01..06
are broadband recordings with a flat RMS envelope and only a slight pitch rise (~+20%) across
the whole file, so whole-file looping would sawtooth the pitch at every seam; a stable middle
segment is crossfade-looped instead (OVE-40 precedent). gear_shift_switch is a 0.217s transient
with abrupt start/end; gear_shift_down is 3.489s whose first ~0.9s is the noisy downshift/rev
part and whose tail is steady engine that would duplicate the gear layer, so only the transient
part is derived, with a fade-out. Originals are never modified.
"""

from __future__ import annotations

import argparse
import hashlib
import json
import math
import os
import wave
from array import array
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
SOURCE_DIR = ROOT / "src/main/resources/assets/audio/engine/gears"
OUTPUT_DIR = SOURCE_DIR / "derived"
LOOP_FADE_SECONDS = 0.020
PITCH_EXPONENT = 0.7
PITCH_MIN = 0.70
PITCH_MAX = 1.45

# name, output file name, segment (start_s, end_s), reference RPM, calibrated range
LOOPS = (
    ("engine_idle.wav", "engine-idle-loop-v1.wav", None, 1_000, [1_000, 1_500], [0.85, 1.20]),
    ("gear_shift_01.wav", "gear-1-loop-v1.wav", (0.15, 0.75), 3_100, [1_500, 6_500], [PITCH_MIN, PITCH_MAX]),
    ("gear_shift_02.wav", "gear-2-loop-v1.wav", (0.15, 0.75), 4_000, [2_500, 6_500], [PITCH_MIN, PITCH_MAX]),
    ("gear_shift_03.wav", "gear-3-loop-v1.wav", (0.55, 1.15), 4_000, [2_500, 6_500], [PITCH_MIN, PITCH_MAX]),
    ("gear_shift_04.wav", "gear-4-loop-v1.wav", (1.45, 2.05), 4_000, [2_500, 6_500], [PITCH_MIN, PITCH_MAX]),
    ("gear_shift_05.wav", "gear-5-loop-v1.wav", (2.85, 3.45), 4_000, [2_500, 6_500], [PITCH_MIN, PITCH_MAX]),
    ("gear_shift_06.wav", "gear-6-loop-v1.wav", (6.10, 6.70), 4_000, [2_500, 7_500], [PITCH_MIN, PITCH_MAX]),
)
SWITCH_SOURCE = "gear_shift_switch.wav"
SWITCH_OUTPUT = "gear-shift-switch-v1.wav"
DOWN_SOURCE = "gear_shift_down.wav"
DOWN_OUTPUT = "gear-shift-down-v1.wav"
DOWN_SEGMENT = (0.0, 0.92)
SWITCH_FADE_IN = 0.005
SWITCH_FADE_OUT = 0.015
DOWN_FADE_IN = 0.005
DOWN_FADE_OUT = 0.080


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as source:
        for block in iter(lambda: source.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def crossfade_loop(frames, fade_frames):
    """OVE-40 method: body plus one tail-to-head blend; seam step is a natural adjacent step."""
    if not frames or fade_frames < 2 or fade_frames >= len(frames) // 2:
        raise ValueError("invalid source segment or crossfade length")
    output = list(frames[fade_frames:-fade_frames])
    tail = frames[-fade_frames:]
    head = frames[:fade_frames]
    for i, (end, beginning) in enumerate(zip(tail, head)):
        amount = i / (fade_frames - 1)
        output.append(tuple(round(a * (1.0 - amount) + b * amount) for a, b in zip(end, beginning)))
    return output


def fade_transient(frames, fade_in, fade_out):
    """Cosine fades at both ends so a cut/started transient does not click."""
    out = []
    n = len(frames)
    for i, frame in enumerate(frames):
        gain = 1.0
        if fade_in > 0 and i < fade_in:
            gain *= 0.5 - 0.5 * math.cos(math.pi * i / max(fade_in - 1, 1))
        if fade_out > 0 and i >= n - fade_out:
            j = i - (n - fade_out)
            gain *= 0.5 + 0.5 * math.cos(math.pi * j / max(fade_out - 1, 1))
        out.append(tuple(round(max(-32768, min(32767, v * gain))) for v in frame))
    return out


def read_frames(path: Path):
    with wave.open(str(path), "rb") as reader:
        channels = reader.getnchannels()
        rate = reader.getframerate()
        width = reader.getsampwidth()
        comptype = reader.getcomptype()
        nframes = reader.getnframes()
        raw = reader.readframes(nframes)
    if channels != 2 or rate != 44_100 or width != 2 or comptype != "NONE":
        raise ValueError(f"{path.name} must be stereo PCM16 at 44.1 kHz")
    values = array("h")
    values.frombytes(raw)
    if os.sys.byteorder != "little":
        values.byteswap()
    frames = [tuple(values[i:i + channels]) for i in range(0, len(values), channels)]
    return frames, rate


def write_frames(path: Path, frames, rate) -> None:
    samples = array("h")
    for frame in frames:
        samples.extend(max(-32768, min(32767, int(value))) for value in frame)
    if os.sys.byteorder != "little":
        samples.byteswap()
    with wave.open(str(path), "wb") as writer:
        writer.setnchannels(2)
        writer.setsampwidth(2)
        writer.setframerate(rate)
        writer.writeframes(samples.tobytes())


def stats(frames):
    flat = [v for frame in frames for v in frame]
    peak = max(abs(v) for v in flat) / 32768.0
    rms = math.sqrt(sum((v / 32768.0) ** 2 for v in flat) / len(flat))
    clipped = sum(1 for v in flat if abs(v) >= 32767) / len(flat)
    mono = [(f[0] + f[1]) / 65536.0 for f in frames]
    steps = sorted(abs(mono[i] - mono[i - 1]) for i in range(1, len(mono)))
    median_step = steps[len(steps) // 2] if steps else 0.0
    seam_step = abs(mono[0] - mono[-1]) if mono else 0.0
    return {"peak": round(peak, 4), "rms": round(rms, 4), "clipFraction": clipped,
            "medianStep": round(median_step, 4), "seamStep": round(seam_step, 4)}


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--source-dir", type=Path, default=SOURCE_DIR)
    parser.add_argument("--output", type=Path, default=OUTPUT_DIR)
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)

    originals = {}
    for source_name, *_ in LOOPS + ((SWITCH_SOURCE,), (DOWN_SOURCE,)):
        path = args.source_dir / source_name
        frames, rate = read_frames(path)
        originals[source_name] = {
            "file": str(path.relative_to(ROOT)),
            "sha256": sha256(path),
            "bytes": path.stat().st_size,
            "durationSeconds": round(len(frames) / rate, 4),
            "stats": stats(frames),
        }

    fade = round(44_100 * LOOP_FADE_SECONDS)
    samples = []
    for source_name, output_name, segment, ref_rpm, rpm_range, pitch_range in LOOPS:
        frames, rate = read_frames(args.source_dir / source_name)
        if segment is None:
            start, end = 0, len(frames)
            seg_seconds = [0.0, round(len(frames) / rate, 4)]
        else:
            start, end = round(segment[0] * rate), round(segment[1] * rate)
            seg_seconds = list(segment)
        loop = crossfade_loop(frames[start:end], fade)
        out_path = args.output / output_name
        write_frames(out_path, loop, rate)
        samples.append({
            "kind": "loop",
            "sourceFile": str((args.source_dir / source_name).relative_to(ROOT)),
            "sourceIntervalSeconds": seg_seconds,
            "file": str(out_path.relative_to(ROOT)),
            "sha256": sha256(out_path),
            "loopFrames": len(loop),
            "durationSeconds": round(len(loop) / rate, 4),
            "referenceRpm": ref_rpm,
            "calibratedRpmRange": rpm_range,
            "pitchRange": pitch_range,
            "pitchExponent": PITCH_EXPONENT,
            "loopSeamCrossfadeMilliseconds": LOOP_FADE_SECONDS * 1000,
            "stats": stats(loop),
        })
        print(f"{output_name} duration={len(loop)/rate:.3f}s seamStep={stats(loop)['seamStep']}")

    for source_name, output_name, segment, fade_in_s, fade_out_s in (
        (SWITCH_SOURCE, SWITCH_OUTPUT, None, SWITCH_FADE_IN, SWITCH_FADE_OUT),
        (DOWN_SOURCE, DOWN_OUTPUT, DOWN_SEGMENT, DOWN_FADE_IN, DOWN_FADE_OUT),
    ):
        frames, rate = read_frames(args.source_dir / source_name)
        if segment is None:
            start, end = 0, len(frames)
            seg_seconds = [0.0, round(len(frames) / rate, 4)]
        else:
            start, end = round(segment[0] * rate), round(segment[1] * rate)
            seg_seconds = list(segment)
        transient = fade_transient(frames[start:end], round(fade_in_s * rate), round(fade_out_s * rate))
        out_path = args.output / output_name
        write_frames(out_path, transient, rate)
        samples.append({
            "kind": "transient",
            "sourceFile": str((args.source_dir / source_name).relative_to(ROOT)),
            "sourceIntervalSeconds": seg_seconds,
            "file": str(out_path.relative_to(ROOT)),
            "sha256": sha256(out_path),
            "durationSeconds": round(len(transient) / rate, 4),
            "fadeInMilliseconds": fade_in_s * 1000,
            "fadeOutMilliseconds": fade_out_s * 1000,
            "stats": stats(transient),
        })
        print(f"{output_name} duration={len(transient)/rate:.3f}s")

    catalog = {
        "issue": "OVE-124",
        "note": "Originals preserved unmodified under engine/gears/. Derived loops/transients only.",
        "originals": [originals[name] for name in originals],
        "samples": samples,
    }
    manifest = args.output / "OVE-124-engine-gear-catalog.json"
    manifest.write_text(json.dumps(catalog, indent=2) + "\n", encoding="utf-8")
    print(f"catalog={manifest}")


if __name__ == "__main__":
    main()
