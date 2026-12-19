# OVE-177 — car per Training record in the Hall of Fame

Real-GL captures of the production `HallOfFameScreen` showing one record per selectable car
plus one historical record without a car, at 800×600 and 1280×720:

| Capture | Resolution |
|---|---|
| `ove177-hall-of-fame-cars-800x600.png` | 800×600 |
| `ove177-hall-of-fame-cars-1280x720.png` | 1280×720 |

Both frames show the same persisted ranking, in order:

1. `POR` — Porsche 911 Carrera — 1:21.234
2. `AST` — Astra — 1:22.001
3. `OLD` — Desconocido — 1:22.917 (historical v1 record, no car persisted)
4. `MIN` — MINI John Cooper Works — 1:23.450 (OVE-178; the long label fits the CAR column on one line)
5. `AUD` — Audi Q3 Sportback — 1:23.777

The CAR column does not overlap DRIVER or LAP TIME at either resolution.

## How the fixture was built (see `OVE-177-EVIDENCE.log`)

1. A byte-exact format-v1 Monza file is seeded (`OVERDRIVE_RALLY_HOF\t1\t…`, one three-column
   legacy row). Loading it yields an unknown-car row with its time intact, and the read alone
   leaves the file bytes unchanged.
2. Four new records are registered with the stable ids `porsche-911-carrera`, `astra`,
   `mini-john-cooper-works` (OVE-178) and `audi-q3-sportback` and saved. That legitimate
   save rewrites the file as format v2; the legacy row survives with the explicit `-`
   unknown-car marker — no time is lost and no car is inferred for it.
3. A fresh repository reload (restart/refresh) and a fresh `HallOfFameQuery` resolve the five
   persisted ids to Porsche 911 Carrera / Astra / Desconocido / MINI John Cooper Works /
   Audi Q3 Sportback, which is what the captures render.

Regenerate with:

```bash
scripts/capture_ove177_evidence.sh
```

The harness (`Ove177EvidenceCapture`) asserts the v1→v2 upgrade, the reload labels and the
ranking order before capturing; a failed assertion aborts instead of writing evidence.

## Tests

Focused suite (`TrainingHallOfFameTest`, `TrainingHallOfFameSessionTest`, `HallOfFameQueryTest`,
`LocalTrainingHallOfFameRepositoryTest`, `CarCatalogTest`, `CarSelectionFactoryTest`,
`HallOfFameCarLabelTest`, plus `ScreenFactoryTest`/`Stage1PracticeTrackIntegrationTest`/
`AttractFlowTest` wiring): 72 tests run, 0 failures (OVE-178 adds the MINI persistence test
to `CarSelectionFactoryTest` and the MINI label assertions).

Full `mvn test` (OVE-178): 869 tests run, 4 failures — exactly the four pre-existing failures
already present at the starting commit `735dea6` (845 tests, same four), with no new failures
(OVE-178 adds 10 tests: `MiniAtlasTest` ×7, MINI persistence ×1, MINI workshop-state ×2):

- `GrassTrailFrameRateTest.realDrivingTimelineIsStableAt30_60_120Fps`
- `AstraAdvanceTest.acceleratesProgressivelyTowardCeiling`
- `AstraAdvanceTest.headingIsPreservedAndVelocityDecomposedOnWorldAxes`
- `EngineTransmissionTest.upshiftInterpolatesRpmAndReducesForceWithoutChangingSpeedAtTheShiftBoundary`
