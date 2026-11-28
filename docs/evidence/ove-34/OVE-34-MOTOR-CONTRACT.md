# OVE-34 motor/transmission contract — OVE-39

## Current integrated flow

`Stage1Screen.render(delta)` reads input, advances the existing `Stage1Session` through the fixed-step callback, obtains one interpolated Astra snapshot, updates the follow camera and effects, then renders terrain, effects, Astra and the zoom-independent HUD. `Stage1Session.step` clamps frame delta, samples wheel surfaces, advances Astra at 120 Hz, then snapshots the result. Motor state must advance in this loop exactly once per fixed step. The renderer, HUD and audio adapter are consumers, never owners of RPM or gear.

Units: world speed is units/second (U/S), simulation time is seconds, engine speed is revolutions/minute (RPM), and normalized throttle/load is in [0,1]. Use only signed longitudinal speed for coupled wheel RPM; lateral drift does not drive engine revs.

## Integrated calibration

Use 1,000 RPM idle, 6,500 RPM upshift request, 6,500 RPM redline onset and 7,500 RPM hard limiter. Request a downshift below 2,500 RPM only when the next lower gear predicts no more than 7,200 RPM. Apply 0.25 s minimum shift interval and 0.16 s shift transition. During the transition, expose the source gear until the transition completes; interpolate the audio-facing RPM toward the target RPM, and scale engine force from 1.0 to 0.15 then back to 1.0. Do not alter velocity or position directly when a gear changes.

Treat these ratios as an arcade calibration, not an assertion of real vehicle gearing. Integrated ratios are `[3.20, 2.45, 1.88, 1.44, 1.10, 0.82]`, final ratio `3.70`, and `rpm = max(idleRpm, abs(vLong) * rpmPerWorldSpeed * gearRatio * finalRatio)`, clamped to the limiter. Set `rpmPerWorldSpeed = 7500 / (650 * 0.82 * 3.70) = 3.803052584`. This makes sixth reach 7,500 RPM at the existing 650 U/S asphalt ceiling, while lower gears reach the upshift threshold progressively. Ratios and forces were tuned against the existing real-driving grass-route regression rather than weakening its assertion; shifts do not assign velocity or position.

Initial normalized engine-torque curve (piecewise linear between rows):

| Engine RPM | Torque factor |
|---:|---:|
| 1,000 | 1.00 |
| 2,500 | 1.10 |
| 4,500 | 1.25 |
| 6,500 | 1.15 |
| 7,200 | 0.90 |
| 7,500 | 0.45 |

For throttle `u ∈ [0,1]`, the initial gear force is `ACCELERATION * u * (gearRatio / 3.20) * torqueFactor(rpm) * shiftFactor`, where `shiftFactor` moves linearly from `1.0` to `0.15` and back during the 0.16 s shift. This reuses the existing 220 U/S² acceleration scale, makes the force depend on gear and RPM, and yields exactly zero drive force with no throttle (no idle creep). The resulting peak-torque acceleration multipliers, before the shift factor, are:

| Gear | Gear factor | Peak-torque acceleration (U/S²) |
|---:|---:|---:|
| 1 | 1.0000 | 220.00 |
| 2 | 0.7656 | 168.44 |
| 3 | 0.5875 | 129.25 |
| 4 | 0.4500 | 99.00 |
| 5 | 0.3438 | 75.63 |
| 6 | 0.2563 | 56.38 |

These are starting arcade values, not validated vehicle telemetry. Confirm in an actual fixed-step drive timeline and tune only from measured acceleration, speed progression and shift behavior; preserve the explicit 650/420 U/S asphalt/grass ceilings.

| Gear | Ratio | RPM at 100 U/S | RPM at 650 U/S |
|---:|---:|---:|---:|
| 1 | 3.20 | 4,503 | 29,268 raw → 7,500 limited |
| 2 | 2.45 | 3,447 | 22,409 raw → 7,500 limited |
| 3 | 1.88 | 2,645 | 17,195 raw → 7,500 limited |
| 4 | 1.44 | 2,026 | 13,171 raw → 7,500 limited |
| 5 | 1.10 | 1,548 | 10,061 raw → 7,500 limited |
| 6 | 0.82 | 1,154 | 7,500 |

At 6,500 RPM, the threshold speeds are 144.35, 188.54, 245.71, 320.79, 419.94 and 563.33 U/S for gears 1–6. Each post-upshift RPM is lower than the trigger RPM; sixth reaches its threshold below the 650 U/S cap. At most one shift may begin per fixed step; cooldown prevents long-frame chains.

Treat shift threshold speed as `rpmThreshold / (rpmPerWorldSpeed * gearRatio * finalRatio)`. At 270 U/S, fourth gear is about 5,471 RPM; a 4→3 downshift predicts about 7,143 RPM and is allowed by the 7,200 guard. At 300 U/S, a 2→1 reduction predicts above 7,500 RPM (the calculation clamps to the 7,500 limiter) and is rejected by the 7,200 guard. Tests calculate through the production functions and assert safe/unsafe examples, post-upshift RPM reduction and post-downshift RPM increase.

## Force and state ownership

Transmission produces a bounded normalized drive-force multiplier from gear, RPM and throttle. Astra's single longitudinal integrator converts it to acceleration. Preserve current brake priority, handbrake lateral behavior, surface-dependent coast resistance and the 650/420 U/S asphalt/grass ceilings. Do not add coast resistance in both motor and Astra. At zero speed, the transmission reports idle and provides launch force only with throttle; it never creates creep. Brake-to-zero never reverses. Retain a nonzero idle RPM while stopped; when coasting, coupled RPM follows longitudinal wheel speed, with a clutch/arcade floor blending toward idle as speed approaches zero.

The authoritative motor state contains gear, engine RPM, throttle/load, shift source/target/progress/cooldown, and limiter state. Physics advances it in fixed steps. The presentation snapshot interpolates continuous RPM/load/progress between adjacent states; gear/shift phase remains discrete. At a gear boundary, use the current shift phase and the interpolated RPM trajectory, never interpolate integer gear or blend unrelated gear ratios. The audio adapter consumes that exact snapshot. Reset a new Stage 1 session to gear 1, zero velocity, idle RPM; pause freezes time and state.

## Acceptance map

| Root criterion | Planned owner |
|---|---|
| 1, 6: idle, gear, redline, safe shifts | OVE-39, OVE-41, OVE-42, OVE-43, OVE-44 |
| 2, 3, 5: throttle, real force, up/down shifts | OVE-41/42/44 |
| 4, 11: stable RPM audio and sample quality | OVE-40/44/46 |
| 7, 8: priorities, drift and grass | OVE-41/42/46 |
| 9, 13: synchronized HUD/audio, FPS and zoom | OVE-42/43/44/46 |
| 10: pause/focus/session lifecycle | OVE-45/46 |
| 12: audio failure degrades gracefully | OVE-44/45 |
| Tests, audiovisual evidence, one root PR | OVE-46 |

## Risks and required checks

Calculate table cells and shift thresholds from the same conversion function in a reproducible test; rounded values above are review aids, not independent constants. Preserve six-level behavior, 650/420 U/S surface caps, no velocity teleport, and 30/60/120 FPS stability. Audio suitability and seam quality require listening; spectral analysis alone is insufficient.
