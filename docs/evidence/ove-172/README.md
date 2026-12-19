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
| `workshop-astra-active-*.png` | Concept-faithful garage: sidebar thumbnail cards (amber active accent), large unframed front + side views on a shared floor line over the workshop background (no top-down view — gameplay-only in Stage 1), no title/labels/footer/back button, SELECTED button |
| `workshop-porsche-explored-*.png` | Keyboard Down previews the Porsche while Astra stays active; orange SELECT CAR [ENTER] ready, technical sheet switched |
| `workshop-audi-explored-*.png` | Keyboard Down previews the third car (Audi Q3 Sportback); every dimension shows `To be confirmed` (no verified source) |
| `workshop-mini-explored-*.png` | Keyboard Down previews the fourth car (MINI John Cooper Works, OVE-178): four compact sidebar cards fit at 800x600, its long label wraps cleanly to two lines inside the card, and every dimension shows `To be confirmed` |
| `workshop-mini-selected-*.png` | Enter with the MINI sidebar row focused confirms the previewed MINI directly (harness log: saved=[mini-john-cooper-works], status "MINI John Cooper Works selected" in the gap above SELECTED) |
| `workshop-porsche-explored-mouse-*.png` | Mouse click opens the Porsche card while MINI stays active |
| `workshop-porsche-selected-*.png` | Mouse click on SELECT CAR confirms: Porsche active, status message, persisted in harness log |
| `workshop-to-be-confirmed-*.png` | Synthetic catalog car with a missing mandatory dimension shows `To be confirmed` (test-only catalog) |
| `stage1-<car>-straight-moving-*.png` | Each car driving on the same track/HUD (identical telemetry in the log) |
| `stage1-<car>-left-braking-*.png` | Left steering pose with braking lamps, same HUD/audio path |
| `stage1-mini-right-braking-*.png` | MINI right steering pose with braking lamps (mirrored turned-wheel art) |
| `stage1-<car>-reverse-*.png` | Reverse engaged, white lamps, `R` in the HUD gear box |
| `stage1-<car>-left-braking-large-1600x1200.png` | Braking close-up for lamp/pose inspection |

Identical session telemetry for all four cars (log): straight-moving speed 64.8 km/h in
gear 3, left-braking pose LEFT/BRAKING, reverse pose STRAIGHT/REVERSE — the car only
changes the drawn sprite set. The MINI's black body has low contrast on dark asphalt at
the far zoom (inherent to the supplied PO art); it reads clearly in the workshop, at the
1600x1200 close-up (red rear lamps aligned in the lamp boxes) and by its headlights/roof
silhouette on track.

## Technical sheet sources (criteria 7-8)

| Car | Documented variant | Dimensions | Wheelbase | Weight |
|---|---|---|---|---|
| Astra | Opel Astra K 5-door hatchback (2015-2021) | 4370 x 1809 x 1485 mm | 2662 mm | not shown (varies by powertrain) |
| Porsche 911 Carrera | Porsche 911 Carrera coupe (992), official Porsche technical data (Porsche Espana) | 4542 x 1852 x 1302 mm (height PASM -10 DIN) | 2450 mm | 1520 kg DIN |
| Audi Q3 Sportback | Audi Q3 Sportback (PO artwork) | To be confirmed | To be confirmed | To be confirmed |
| MINI John Cooper Works | MINI John Cooper Works three-door hatchback (PO artwork: black, red calipers/accents) | To be confirmed | To be confirmed | To be confirmed |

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
  base commit `d24fd4f` without these changes (`AstraAdvanceTest` x2,
  `EngineTransmissionTest` x1, `GrassTrailFrameRateTest` x1); they are pre-existing
  and unrelated to OVE-172 (verified in a clean worktree at `d24fd4f`).
- Porsche lighting repair: `scripts/RepairPorscheAtlasLighting.java` rebuilt all six
  Porsche sets from each set's straight cell (turned tires only, inside the front-wheel
  zones); `PorscheAtlasTest` asserts pixel invariance outside the zones and unchanged
  lamp alignment. Audi atlases: `scripts/PrepareAudiQ3Assets.java` + `AudiAtlasTest`.
MINI atlases (OVE-178): `scripts/PrepareMiniAssets.java` splits the PO combined sheet
(committed as `mini-john-cooper-works-source-sheet-v1.png`, alpha preserved) into front/side
garage cutouts and six driving atlases with measured wheel zones and rear-lamp boxes;
`MiniAtlasTest` asserts the same pixel invariants. The PO photos show the three-door hatch,
so the variant note documents the three-door John Cooper Works, not a five-door.

## Manual checks still for the PO

- Real mouse clicks in the resized desktop window (evidence uses the same
  `FitViewport.unproject` path with scripted pointer coordinates; a physical
  click-through in a live window was not performed in this environment).
- Live desktop play with sound on (engine/braking audio paths are shared and covered
  by existing tests, but not auditioned here).
- Confirming the Porsche variant assumption above if the PO photo was meant to be a
  different 911 variant than the Carrera coupe baseline used for the sheet numbers.
