#!/usr/bin/env python3
"""Rebuild OVE-40 PCM16 engine loop samples from the preserved PO recording."""

from __future__ import annotations

import argparse
import hashlib
import json
import os
import wave
from array import array
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "src/main/resources/assets/audio/engine/source/gears-progression-engine-noise-original.wav"
OUTPUT = ROOT / "src/main/resources/assets/audio/engine/loops"
FADE_SECONDS = 0.020
SEGMENTS = (
    ("low", 0.50, 1.00, 1_200, 1_000, 3_000, 0.82, 1.25),
    ("mid", 6.50, 7.00, 4_000, 2_800, 6_000, 0.75, 1.25),
    ("high", 12.50, 13.00, 6_500, 5_000, 7_500, 0.77, 1.15),
)


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as source:
        for block in iter(lambda: source.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def crossfade_loop(frames: list[tuple[int, ...]], fade_frames: int) -> list[tuple[int, ...]]:
    """Crossfade the source tail into its head once, without retaining a second raw tail."""
    if not frames or fade_frames < 2 or fade_frames >= len(frames) // 2:
        raise ValueError("invalid source segment or crossfade length")
    # Keep the clean body, then append one tail-to-head blend. The result is N-fade frames;
    # the first sample after looping is adjacent to the final blended head sample. Keeping
    # frames[-fade:] before appending this blend inserts a second tail and creates a click every
    # loop period (the audible metronome reported in the OVE-34 review).
    output = list(frames[fade_frames:-fade_frames])
    tail = frames[-fade_frames:]
    head = frames[:fade_frames]
    for i, (end, beginning) in enumerate(zip(tail, head)):
        amount = i / (fade_frames - 1)
        output.append(tuple(round(a * (1.0 - amount) + b * amount)
                            for a, b in zip(end, beginning)))
    return output


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--source", type=Path, default=SOURCE)
    parser.add_argument("--output", type=Path, default=OUTPUT)
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)

    with wave.open(str(args.source), "rb") as reader:
        channels = reader.getnchannels()
        rate = reader.getframerate()
        width = reader.getsampwidth()
        comptype = reader.getcomptype()
        nframes = reader.getnframes()
        raw = reader.readframes(nframes)
    if channels != 2 or rate != 48_000 or width != 2 or comptype != "NONE":
        raise ValueError("source must be stereo PCM16 at 48 kHz")

    values = array("h")
    values.frombytes(raw)
    if os.sys.byteorder != "little":
        values.byteswap()
    frames = [tuple(values[i:i + channels]) for i in range(0, len(values), channels)]
    fade_frames = round(rate * FADE_SECONDS)
    source_hash = sha256(args.source)
    catalog = {
        "source": str(args.source.relative_to(ROOT) if args.source.is_relative_to(ROOT) else args.source),
        "sourceSha256": source_hash,
        "sourceFormat": {"channels": channels, "sampleRateHz": rate, "sampleWidthBits": width},
        "loopFadeMilliseconds": FADE_SECONDS * 1000,
        "samples": [],
    }

    for band, start_s, end_s, reference_rpm, min_rpm, max_rpm, min_pitch, max_pitch in SEGMENTS:
        start = round(start_s * rate)
        end = round(end_s * rate)
        segment = frames[start:end]
        loop_frames = crossfade_loop(segment, fade_frames)
        samples = array("h")
        for frame in loop_frames:
            samples.extend(max(-32768, min(32767, value)) for value in frame)
        if os.sys.byteorder != "little":
            samples.byteswap()
        path = args.output / f"astra-engine-{band}-loop-v1.wav"
        with wave.open(str(path), "wb") as writer:
            writer.setnchannels(channels)
            writer.setsampwidth(width)
            writer.setframerate(rate)
            writer.writeframes(samples.tobytes())
        catalog["samples"].append({
            "file": str(path.relative_to(ROOT) if path.is_relative_to(ROOT) else path),
            "sha256": sha256(path),
            "sourceIntervalSeconds": [start_s, end_s],
            "sourceFramesHalfOpen": [start, end],
            "loopFrames": len(loop_frames),
            "durationSeconds": len(loop_frames) / rate,
            "referenceRpm": reference_rpm,
            "calibratedRpmRange": [min_rpm, max_rpm],
            "pitchRange": [min_pitch, max_pitch],
            "loopSeamCrossfadeMilliseconds": FADE_SECONDS * 1000,
        })

    manifest = args.output / "OVE-40-engine-loop-catalog.json"
    manifest.write_text(json.dumps(catalog, indent=2) + "\n", encoding="utf-8")
    print(f"source sha256={source_hash}")
    for sample in catalog["samples"]:
        print(f"{sample['file']} duration={sample['durationSeconds']:.3f}s sha256={sample['sha256']}")
    print(f"catalog={manifest}")


if __name__ == "__main__":
    main()
