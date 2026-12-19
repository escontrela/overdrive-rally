# OVE-172 evidence — Workshop and car selection

Real-GL captures (Apple M1, Metal/OpenGL 2.1) regenerated with:

```bash
scripts/capture_ove172_evidence.sh
```

The harness (`Ove172EvidenceCapture`, test sources only) drives the production
`WelcomeScreen`, `WorkshopScreen` and `Stage1Screen` through scripted keyboard/pointer
input into the real `GameInput`, rendering to framebuffers at 800x600 and 1280x720
(plus 1600x1200 braking close-ups). Log: `ove172-evidence.log`.

## Captures

| File (per resolution unless noted) | What it proves |
|---|---|
| `welcome-workshop-option-*.png` | Main menu has the **GARAGE** entry, focused; existing entries preserved and no bottom help/shortcut text |
| `workshop-astra-active-*.png` | Astra sidebar entry open and active (amber accent + ACTIVE CAR summary), SELECTED, large front + side views on a shared floor line (no top-down view — that stays gameplay-only in Stage 1) without per-view labels + info panel |
| `workshop-porsche-explored-*.png` | Mouse click opens the Porsche sidebar entry while Astra stays active; SELECT ready, sheet switched, no VOLVER button or footer help |
| `workshop-porsche-selected-*.png` | Mouse click on SELECT confirms: Porsche active, status message, persisted in harness log |
| `workshop-to-be-confirmed-*.png` | Synthetic catalog car with a missing mandatory dimension shows `To be confirmed` (test-only catalog) |
| `stage1-<car>-straight-moving-*.png` | Each car driving on the same track/HUD (identical telemetry in the log) |
| `stage1-<car>-left-braking-*.png` | Left steering pose with braking lamps, same HUD/audio path |
| `stage1-<car>-reverse-*.png` | Reverse engaged, white lamps, `R` in the HUD gear box |
| `stage1-<car>-left-braking-large-1600x1200.png` | Braking close-up for lamp/pose inspection |

Identical session telemetry for both cars (log): straight-moving speed 64.8 km/h in
gear 3, left-braking pose LEFT/BRAKING, reverse pose STRAIGHT/REVERSE — the car only
changes the drawn sprite set.

## Technical sheet sources (criteria 7-8)

| Car | Documented variant | Dimensions | Wheelbase | Weight |
|---|---|---|---|---|
| Astra | Opel Astra K 5-door hatchback (2015-2021) | 4370 x 1809 x 1485 mm | 2662 mm | not shown (varies by powertrain) |
| Porsche 911 Carrera | Porsche 911 Carrera coupe (992), official Porsche technical data (Porsche Espana) | 4542 x 1852 x 1302 mm (height PASM -10 DIN) | 2450 mm | 1520 kg DIN |

The PO artwork keeps the graphite body and large rear wing of the reference photos;
the wing is visual only and the sheet values are the documented Carrera coupe baseline.
In-game performance is shared (same simulation): 200 km/h, 0-100 km/h in 2.9 s
(measured trial: production session on the asphalt spawn straight, full throttle,
1/120 s steps, reached 100 km/h at step 344 = 2.866667 s), 6 forward gears.

## Automated verification

- `mvn test`: all OVE-172 tests pass (catalog/sheet data, missing-value formatting,
  deterministic 0-100 re-trial, workshop state, factory persistence incl. restart and
  stale-id fallback, mouse edges in `GameInput`, Porsche atlas pixel contract, workshop
  screen keyboard/mouse/confirm flows, root transitions).
- The full suite still reports 4 failures that reproduce identically on the clean
  base commit `ed7a62e` without these changes (`AstraAdvanceTest` x2,
  `EngineTransmissionTest` x1, `GrassTrailFrameRateTest` x1); they are pre-existing
  and unrelated to OVE-172 (verified by stashing this change and re-running).

## Manual checks still for the PO

- Real mouse clicks in the resized desktop window (evidence uses the same
  `FitViewport.unproject` path with scripted pointer coordinates; a physical
  click-through in a live window was not performed in this environment).
- Live desktop play with sound on (engine/braking audio paths are shared and covered
  by existing tests, but not auditioned here).
- Confirming the Porsche variant assumption above if the PO photo was meant to be a
  different 911 variant than the Carrera coupe baseline used for the sheet numbers.
