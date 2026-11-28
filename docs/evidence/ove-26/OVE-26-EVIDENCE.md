# OVE-26 — Coast deceleration tuning

Branch: `escontrela/ove-14-conduccion-de-astra-por-teclado-con` (PR #2).

## Problem

Human review: releasing the accelerator felt like the car kept its speed. At the old
`COAST_RESISTANCE = 55 u/s²` the car lost only ~8.5% in the first second from 650 u/s and took
~11.8 s to rest.

## Chosen tuning (centralized in `DrivingTuning`)

| Constant | Old | New | Reason |
| --- | ---: | ---: | --- |
| `COAST_RESISTANCE` (asphalt) | 55 u/s² | **120 u/s²** | ~18.5% loss in 1 s from 650 u/s; rest ~5.4 s (inside 15–25% / 4–6 s) |
| `GRASS_COAST_RESISTANCE` | 130 u/s² | **130 u/s² (unchanged)** | Preserves grass behavior; still higher than asphalt |
| `SERVICE_BRAKE` | 450 u/s² | 450 u/s² (unchanged) | Brake stays far stronger than coast |

No geometry, effects, or other tuning changed.

## Measured curves (asphalt, domain `Astra.advance`, neutral input)

Before (`COAST_RESISTANCE = 55`), dt = 1/120:

| v0 | 0 s | 1 s | 3 s | 5 s | loss @1 s | rest | distance |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 650 | 650 | 595 | 485 | 375 | 8.5% | 11.83 s | 3838 u |
| 500 | 500 | 445 | 335 | 225 | 11.0% | 9.09 s | 2271 u |
| 300 | 300 | 245 | 135 | 25 | 18.3% | 5.46 s | 817 u |
| 100 | 100 | 45 | 0 | 0 | 55.0% | 1.83 s | 90 u |

After (`COAST_RESISTANCE = 120`), dt = 1/120:

| v0 | 0 s | 1 s | 3 s | 5 s | loss @1 s | rest | distance |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 650 | 650 | 530 | 290 | 50 | 18.5% | 5.42 s | 1758 u |
| 500 | 500 | 380 | 140 | 0 | 24.0% | 4.17 s | 1040 u |
| 300 | 300 | 180 | 0 | 0 | 40.0% | 2.50 s | 374 u |
| 100 | 100 | 0 | 0 | 0 | 100.0% | 0.83 s | 41 u |

Grass is unchanged: from 650 u/s it still loses 20% in 1 s (`GRASS_COAST_RESISTANCE = 130`).

## Frame rate

From 650 u/s, speeds at 1/3/5 s and rest are identical at 30/60/120 FPS (constant deceleration;
`Stage1Session` runs fixed 1/120 steps):

| FPS | 1 s | 3 s | 5 s | rest |
| ---: | ---: | ---: | ---: | ---: |
| 30 | 530 | 290 | 50 | 5.43 s |
| 60 | 530 | 290 | 50 | 5.42 s |
| 120 | 530 | 290 | 50 | 5.42 s |

## Tests

- `AstraCoastTest` (new): observable speeds at 0/1/3/5 s, 15–25% first-second loss, 4–6 s rest,
  monotonic and never reversing, brake stronger than coast, grass stronger than asphalt, and
  30/60/120 frame-rate independence.
- `Stage1SessionTest.coastIsDeterministicAcrossFrameRates`: the real fixed-step path gives 650→530
  after 1 s and identical trajectories at 30/60/120 FPS.
- Existing pinned values updated (`DrivingTuningTest`) and the handbrake fixture sped up so it still
  measures handbrake-vs-coast after the higher coast (`AstraGripTest`).

## Limitations

This is domain measurement, not visual/physical smoke. Human feel acceptance (is the loss
perceptible and not brake-like on screen) remains pending until the game is observed.
