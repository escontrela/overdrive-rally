# OVE-208 — rival recovery after persistent contact

Validation on Java 22, Linux, using the actual 120 Hz TrackSession and existing ReverseGear.
Full suite: 1001 tests / 178 suites, 0 failures, errors or skips; baseline 992 tests.

- Real pair contact on Monza near the Parabolica approach (progress 33800), Training One to One:
  103 resolved contacts, starts recovery at tick 122 and returns to normal with D engaged at tick
  578. No pose edits during the manoeuvre and no step displacement greater than 30 world units.
- Free Training static obstacle: 103 resolved static contacts, recovery at tick 141 and rejoin at 596.
- Controller + actual Astra/ReverseGear: 85.21 world units of retreat, peak 32.25 world units/s
  (about 7.1 km/h at the current HUD scale), then ordinary D.
- Rear wall, rear vehicle and an approaching blocker during R cause braking/holding; transient
  contact, normal braking and start countdown do not request reverse.
- Actual spun-rival fixture crosses both finish and a checkpoint in R in the geometric forward
  direction: no lap/gate credit; elapsed clock advances and normal D crossings resume. GAP trace
  accepts no new rival passage while reversing. Player timing remains unchanged.
- Identical seeded solo rival lap and fuel on the integrated baseline and candidate: 71.194 s,
  3.219 L. All existing collision, fuel, boxes and driving regression tests also pass.

Reproduce:
```bash
mvn -Dtest=TrainingRivalRecoveryTest,DuelGapTest,TrainingRivalCollisionTest,TrainingRivalPilotTest test
mvn clean test
```
Manual Mac validation still requested before integration (try catching the rival at a bend).
