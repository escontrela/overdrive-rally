# OVE-13 — evidence (integrate scenario, Astra and cameras into Stage 1)

Branch `escontrela/ove-13-integrar-escenario-astra-y-camaras-en`, built in an isolated git worktree.

Base / integration (no refs or `main` altered):
- base OVE-11 `7dfa7e5241a2992f5e1aea5e27569971764413cd` (already contains OVE-9 `97c4f02`).
- cherry-picked OVE-10 `b0a5579c3f521f3649a278c5a29ce5d92c96aba0` → local `653ad52`.
- cherry-picked OVE-12 `b846115d87b9043a94652e774bc77610fcbcbfcc` → local `f8ebdeb`.
- local implementation commit (this delivery) on top.

Local commit only; **no push, no PR, no merge, no Linear writes/state changes.** OVE-8 / OVE-13 left open
for Tech Lead review as instructed.

## Files

Changed:
- `src/main/java/com/davidpe/overdriverally/infrastructure/gdx/screen/Stage1Screen.java` (132 insertions / 35 deletions).

Added (evidence, temporary harness sources are NOT in `src`, no permanent QA mode):
- `docs/evidence/ove-13/Ove13Stage1QaHarness.temporary.java` (Stage 1 captures + oval QA + numeric checks).
- `docs/evidence/ove-13/Ove13FlowSmokeHarness.temporary.java` (full composition-root flow smoke).
- `docs/evidence/ove-13/*.png` (real offscreen GL captures).
- 5 log files: `stage1-qa.log`, `flow-smoke.log`, `mvn-clean-compile.log`, `mvn-test.log`,
  `mvn-package.log`.

## Tech Lead decision implemented (as decided in Linear)

- `ScreenBase` keeps owning the single `SpriteBatch` and the HUD text/fonts.
- `Stage1Screen` adds only the world camera + world `FitViewport` and its own resources
  (`AstraSpriteSheet`, `OvalTerrainRenderer`) plus the domain `Astra` model.
- Per frame: clear once → world viewport/camera → terrain (renderer owns its batches) → reuse the
  existing batch for Astra and close it → HUD viewport/camera → discreet help + level. `beginFrame()`
  is **never** called after the world (it would clear the scene). No duplicated batch/fonts; no
  `ScreenBase` resource is disposed by `Stage1Screen` (`disposeExtra()` releases only renderer+sprites,
  with safe partial-construction cleanup).
- Input poll stays in the composition root; AttractCycle rest kept; Y→Stage1→Esc→Hall→Y kept; car
  immobile/STRAIGHT/spawn+orientation from shared `TrackDefinition.FIRST_CIRCUIT`; OVE-12 camera state,
  OVE-12 framing, OVE-11 renderer, OVE-10 scale. No driving, no scope change, no permanent mode.

## Build verification (real results)

- `mvn clean compile` → **BUILD SUCCESS** (see `mvn-clean-compile.log`).
- `mvn test` → **BUILD SUCCESS, Tests run: 136, Failures: 0, Errors: 0, Skipped: 0** (see `mvn-test.log`).
  Includes previous suites GameInputTest (15), AttractFlowTest (10), AttractCycleTest (17),
  CameraDistance/CameraDistanceState/CameraFraming/ScreenFactory, OvalTrack/TrackDefinition,
  Astra/AstraSpriteLayout, OvalTrackGeometry/TrackMesh.
- `mvn package` → **BUILD SUCCESS** (shaded `target/overdrive-rally-0.0.1-SNAPSHOT.jar`, 28 310 888 B)
  (see `mvn-package.log`).

## Desktop smoke — real rendering, scripted keyboard

`mvn compile exec:exec` (the real LWJGL3 desktop app) was attempted and **failed** in this SSH/headless
macOS session while the display was asleep: `glfwGetPrimaryMonitor()` returned 0 and window creation
threw `NullPointerException` in `GLFW.glfwGetMonitorPos`. **No successful `mvn compile exec:exec` is
claimed.** After waking the display with `caffeinate -u`, `glfwGetPrimaryMonitor()` returned a real
monitor, and the two temporary GL smoke harnesses below (run directly with `java -XstartOnFirstThread`,
not through Maven) rendered through the real composition root and produced the captures. Because
OS-level key injection is not possible from this session, interactive keys are driven through the
documented `GameInput.KeyState` test seam (the same seam the unit tests use) while the rendering is
real GL.

`Ove13FlowSmokeHarness` drives the REAL `OverdriveRallyGame` + `ScreenFactory` + `Stage1Screen`
through the real render loop (`flow-smoke.log`):
- Welcome first frame; **Y → Stage 1** (createStage1Screen #1).
- **PageUp** Cercana→Media→Lejana; **PageUp at extreme stays Lejana** (no wrap).
- **>10 s idle inside Stage 1** (660 frames @ ~60 fps): screen stays Stage1, no attract rotation.
- **Esc → Hall of Fame**; **Y → Stage 1 re-enter with zoom preserved** (Lejana).
- Two more full cycles (Esc→Hall→Y→Stage1) → `totalStage1Created=3`.
- Clean close (`game.dispose()`), no exceptions, no retained resources.

`Ove13Stage1QaHarness` drives the real `Stage1Screen.render/resize` and `OvalTerrainRenderer`
(`stage1-qa.log`): level assertions all OK; hold/no-repeat and release/repress verified (held PageUp
changes once; repress after release advances).

## Captures (real offscreen GL, FBO readback)

- `stage1-cercana-800x600.png`, `stage1-media-800x600.png`, `stage1-lejana-800x600.png` (+ extreme/back/held/repress).
- `stage1-resize-4x3-1024x768.png` (uniform scale, no bars).
- `stage1-resize-wide-1280x720.png` (16:9 letterbox).
- `qa-full-oval.png`, `qa-junction-top-right.png`, `qa-junction-bottom-left.png`, `qa-kerb-finish-detail.png`
  (full oval / junctions / kerbs+finish, temporary QA only).

Numeric pixel checks (real, in `stage1-qa.log`):
- **CAR_ALONE** (Astra STRAIGHT, spawn 450,-80, Cercana framing 800×600): bbox **34×64 px**, center
  **(400.0, 210.0)** = 50% horizontal / 35% vertical, exactly the OVE-10 scale (≈64×34 world) and the
  OVE-12 framing. 1 world unit = 1 px at Cercana zoom 1.
- **LETTERBOX** wide 1280×720: left/right 160 px side bars are the clear color (28800/28800 sampled),
  center 960 px contains content (86386/86400 sampled). Letterbox confirmed.

**Visual review (Tech Lead):** `stage1-cercana-800x600.png`, `stage1-resize-wide-1280x720.png` and
`qa-full-oval.png` were visually inspected and confirmed.

## Ownership / dispose / per-frame allocation (code review)

- `Stage1Screen` has **no `new` in `render()`** — all allocations are field initializers or constructor
  (sprites, renderer, car, camera, viewport created once). No geometry/texture rebuilt or loaded per frame.
- `Stage1Screen.disposeExtra()` releases **only** its own `renderer` and `sprites` (never
  `ScreenBase`'s batch/fonts); both disposals guarded to collect-and-rethrow, and the constructor
  releases already-created resources on partial failure (cleanup exceptions swallowed, original
  failure preserved).
- The single shared batch is reused for Astra (world projection) and HUD (text projection); the
  renderer owns and balances its own three batches.
- **No steering**: `Stage1Screen` never references `steerLeft/steerRight/straightenWheels` or
  arrow/WASD keys; `GameInput.TRACKED_KEYS` is only {Y, Esc, PageUp, PageDown}. The car is `final` and
  only drawn — immobile by construction.

## Criterion → evidence matrix (OVE-8 criteria 1–10, covered jointly)

| # | Criterion | Evidence |
| -- | -- | -- |
| 1 | Y abre Stage 1; primer frame Astra detenido tras meta, morro arriba, pose recta | flow-smoke (Y→Stage1 first frame), flow-02-stage1-cercana.png, Astra STRAIGHT/nose +Y from spawn, CAR_ALONE 34×64 center 400,210 |
| 2 | Geometría rectas+curvas, 4 empalmes, ancho 160 | OvalTrackGeometryTest (17) + TrackDefinitionTest (14) + qa-full-oval/qa-junction-*.png |
| 3 | Hierba/asfalto escala, pianos alternan, meta cruza ancho | OvalTerrainRenderer (OVE-11) + OvalTrackGeometryTest + qa-kerb-finish-detail.png |
| 4 | Astra tamaño visible 64×34, márgenes sin desplazar spawn | AstraSpriteLayoutTest (12) + CAR_ALONE bbox 34×64 center (400,210) |
| 5 | Teclas conducción/espera/cámara dejan Astra inmóvil; sin resultados | code (no steering, no writes) + flow-smoke idle >10s sin rotación |
| 6 | PageUp/PageDown 3 niveles acotados, encuadre, meta visible, se conserva | flow-smoke level assertions + CameraDistanceStateTest (7)/CameraDistanceTest (6)/CameraFramingTest (7) + zoom preservado al reentrar |
| 7 | Resize mantiene proporciones coche/escenario/HUD | stage1-resize-*.png + LETTERBOX numeric + CameraFramingTest letterbox test |
| 8 | Esc sale a Hall; Y reconstruye misma escena/spawn/nivel | flow-smoke 3 ciclos, zoom Lejana preservado, totalStage1Created=3 |
| 9 | Config/geometría/spawn/meta reutilizables en dominio | TrackDefinition.FIRST_CIRCUIT consumed (spawn + renderer), TrackDefinitionTest (14) |
| 10 | Texturas/batches/recursos liberados; sin reconstruir por frame | code review (no `new` en render, disposeExtra own-only), flow-smoke clean close |

## Limitations (documented, not simulated as real)

- This environment is a headless macOS SSH session: the display was asleep, so the initial desktop
  launch and harness runs failed with `glfwGetMonitorPos` NPE until `caffeinate -u` woke the display.
  Real GL rendering then worked and produced the PNGs above.
- OS-level keyboard injection is not possible here; interactive keys are driven through the documented
  `GameInput.KeyState` seam (same seam as the unit tests), while rendering and the full
  composition-root loop are real. Real held/release/repress semantics are also covered by
  `GameInputTest` (15 tests).
- No permanent QA mode was added; the two harnesses are temporary, saved under `docs/evidence/ove-13`
  only, and are not compiled into `src`.
