# OVE-211 — reusable night lighting

Actual LibGDX TrackScreen and intermediate DuelSetupScreen captures in Linux Mesa OpenGL/EGL.
Day/Night is a session presentation setting; DAY remains default, only NIGHT allocates a fixed-size
light map and soft textures. The same renderer handles both vehicles and circuit-specific lighting
profiles, with camera culling, a dark navy ambient color, cool track lights, warm pit/visitor lights,
directional headlights and visible rear lights. The HUD is drawn after compositing the world.
No physics, timing, fuel, collision, start-light or AI rules change.

Evidence:
- Day/Night selector at 800×600 and 1280×720, grid and moving road/curve at 1280×720.
- Real configured top-down camera and game world. Moving poses are deterministic visual fixture
  positions, not injected render overlays. Both vehicles' headlights are rendered by production code.
- Visitor terraces, camp and pit lane lit; camera sees 3–12 fixtures per scene. Full Monza night
  panorama rendered at 6400 × 3448 with 167 fixtures and two cars, all decorations included.
- 1006 tests / 181 suites, 0 failures, errors or skips on Java 22; includes frame-by-frame
  matching day/night car snapshots, lap progress, fuel and GAP, reusable circuit lighting with
  safe pole bases and headlight transforms for every garage car. Seeded rival lap 71.194s / 3.219 L
  unchanged from the previous main.

Capture command:
```bash
scripts/capture-circuit-panorama.sh /tmp/monza-night.png 6400 ONE_TO_ONE NIGHT
```
The three-argument command still renders daytime. The script `scripts/HeadlessNightEvidence.java`
uses a Mesa EGL context to reproduce the 800×600 and 1280×720 fixtures; no desktop is required.
Mac local validation remains pending.
