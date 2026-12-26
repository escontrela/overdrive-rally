# OVE-215 Competitive overtaking profile

`TrainingTrafficDecision` is a deterministic, shared traffic planner for every rival pilot. Its
profile is deliberately code-configured: detection 720 world units, normal following distance 170,
pass-side displacement 68, path horizon 600, and 42 units of lateral clearance for the 34-unit
vehicle footprint plus margin. A pass starts when a slower car is within the follow distance or
the ego has a meaningful closing speed. The planner tests both sides, samples the proposed corridor
against asphalt, static obstacles, and all traffic, and starts the corridor from the ego's current
lateral position. Positive lateral means left, matching `PracticeTrack.projectionAt`.

The selected side and leader's route progress are retained through the longitudinal overlap and
until the other car's rear is 86 units behind. The pilot then returns to its normal line. A blocked
route uses a 190-unit/s² follow-braking model and is reevaluated each fixed simulation step. All
outputs are `DrivingActions`; the traffic planner never moves a car or writes velocity. Contact
resolution remains owned by the shared OVE-214 physics.

These are internal reusable thresholds, not player preferences. They apply wherever `TrackSession`
supplies player and rival snapshots, including multiple rivals. The fixture tests pin the signed
closed-track distance, lateral frame, a stopped car ahead with traffic behind, and side commitment.
`findsAndUsesAnAsphaltPassCorridorInsideARealMonzaBend` scans the circuit's sampled curvature and
proves that an open asphalt lane is selected in a real bend instead of following the slower car.

## Reproducible stopped-car check

`TrainingRivalPilotTest.stoppedMonzaPassCompletesAtThirtySixtyAndOneTwentyFps` positions a seeded
real `TrackSession` rival 650 units behind a stopped player on Monza and advances through the public
session step at each display rate. It records time to clear the player's rear, rival minimum speed,
minimum center separation, and OVE-214 contacts.

| FPS | Time to clear (s) | Minimum rival speed (u/s) | Minimum center distance (u) | Contacts |
|---:|---:|---:|---:|---:|
| 30 | 2.367 | 118.3 | 58.3 | 0 |
| 60 | 2.350 | 113.9 | 58.2 | 0 |
| 120 | 2.342 | 111.7 | 58.2 | 0 |

The baseline defect is represented by the pre-change `wrapAhead` behavior: a rear car can produce
positive infinity in the future-path occupancy check and block a pass. That path has no finite
completion time in the stopped-car case when both candidate corridors contain such false blockers.
The new fixture explicitly places rear traffic in both future lateral corridors to guard against
that regression. This comparison is behavioral, not a second run of the main branch.
