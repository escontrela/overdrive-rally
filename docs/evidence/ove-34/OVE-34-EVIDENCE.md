# OVE-34 implementation evidence

## Scope and checkout

- Repository: `escontrela/overdrive-rally`.
- Implementation branch: `escontrela/ove-34-motor-automatico-rpm-audio`.
- Base: `main` at `181ce4c` (OVE-28 grass effects merged from PR #4).
- One branch and one eventual PR for root OVE-34; no child PRs and no merge to `main` from this delivery.
- Root OVE-34 remains gated by OVE-14 acceptance. Human listening and physical desktop acceptance are still required; this evidence does not close either gate.

## Implemented areas

| Area | Implementation/evidence |
|---|---|
| OVE-39 contract | `OVE-34-MOTOR-CONTRACT.md` documents actual ratios, RPM thresholds, torque curve, force multipliers, ownership, acceptance map and risks. |
| OVE-40 audio prep | `scripts/prepare_ove40_engine_loops.py`, the three derived loops and `OVE-40-engine-loop-catalog.json`; source files remain preserved. |
| OVE-41 motor/transmission | `EngineTransmission` is owned by Astra; shifts alter available longitudinal force and do not directly teleport position or velocity. |
| OVE-42 fixed step/snapshot | `Stage1Session` advances the motor with its 120 Hz simulation and exposes an interpolated snapshot for presentation. |
| OVE-43 HUD | `Stage1Screen` reads the shared snapshot for gear/RPM text and a bounded 1,000–7,500 RPM meter, red from 6,500 RPM. It stays in the HUD viewport at all world zooms. |
| OVE-44/45 audio runtime/lifecycle | `EngineAudioMixer` controls three bounded loop voices; `EngineAudio` owns their load, pause, resume, stop and disposal. Device/load failures degrade to silence. |
| OVE-46 regression/evidence | Full Maven results, Python loop-builder regression, and 36 actual Stage 1 renderer FBO captures below. |

## Reproducible checks

The final code verification run produced:

```text
mvn clean compile: BUILD SUCCESS (55 source files)
mvn test: BUILD SUCCESS (339 tests, 0 failures, 0 errors, 0 skipped)
git diff --check: clean
python3 -m unittest scripts/test_prepare_ove40_engine_loops.py: 1 test, OK
```

`GrassTrailFrameRateTest` still runs its original real-driving route assertions unchanged. The measured traces match at 30/60/120 render FPS; the car crosses asphalt, grass and returns to asphalt with the persistent motes intact. The trace output includes the motor gear/RPM at 3 s and 4 s.

Audio fake-backend regressions additionally verify reverse high→low layer crossfades and repeated suspension requests without duplicate pause calls. Physical output and focus acceptance remain open below.

## Renderer captures and visual review

`Ove34HudHarness.java` renders the actual `Stage1Screen` through LibGDX/LWJGL3 into FBOs. This is renderer evidence, not a desktop capture. It generated 36 PNGs under `screens/`: idle (1,000 RPM), accelerating (4,074 RPM), shift (6,467 RPM, 1→2 transition), and high RPM (6,956 RPM, sixth gear) at each of the three camera zooms and at 800×600, 1280×720 and 1280×800.

The PO's visual check found the initial RPM meter too close to the labels. The final layout moves speed and engine text apart and keeps the meter below both. The idle and high-RPM captures were visually inspected after this adjustment; the text and bar no longer overlap. HUD positions remain fixed as world zoom changes.

Representative final captures:

- `screens/hud-idle-cercana-1280x800.png`
- `screens/hud-redline-cercana-1280x720.png`
- `screens/hud-shift-lejana-1280x800.png`

## Audio-loop finding and correction

The PO reported a synchronous metronome-like impact. Numeric inspection found a generation defect: the first recipe retained the entire source segment, including its tail, and appended another copy of the tail-to-head crossfade. That produced an internal, synchronized jump at frame 23,040 on every 0.5 s loop repetition. The medium sample's RMS jump there was 16,057 PCM levels per channel.

The recipe now keeps the segment body once and overlaps the tail with the head over 20 ms. The regression test checks the resulting loop length and head/tail continuity. The regenerated 0.480 s loop seams measure 33.5 PCM levels (low), 176.4 (mid), and 87.0 (high); the largest internal sample-to-sample jumps are 495.6, 731.8 and 1,007.9 respectively. The exact old synchronized jump is absent. Original and prepared source WAVs retain their hashes listed in `OVE-40-AUDIO-CATALOG.md`.

This verifies a digital discontinuity was removed, but not that the result sounds natural: listening to the loops in-game, pitch extremes and layer transitions remains pending human review. There is no audio capture or claim of audition in this evidence.

## Remaining acceptance gates

- Human listening: idle, held RPM, throttle release, upshift/drop, downshift/rise, loop seam and high/low pitch quality.
- Physical keyboard/focus/pause and desktop sound output; FBO captures and fake-backend tests do not replace these.
- Root OVE-14 human acceptance remains blocked and must stay linked as a dependency.
- Final TL review of the complete diff and one root PR remains before any child or root issue can be marked Done.
