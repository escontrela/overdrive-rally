# OVE-11 — evidence

Branch `escontrela/ove-11-completar-renderer-del-ovalo-con-pianos`, base OVE-9
`escontrela/ove-9-definir-configuracion-reutilizable-del` @ `97c4f02`
(commits `9954c14`, `97c4f02`; OVE-9 **Done**; OVE-9 `TrackDefinition`/`FinishLine`/`Spawn` consumed,
nothing duplicated). Local commit only; **no push, no PR, no merge, no Linear comments/state changes.**
OVE-10 checkout (`b0a5579`) and OVE-10 changes are untouched; work done in an isolated git worktree.
No OVE-8 / OVE-13 work. No asset regeneration.

## Scope implemented (OVE-11)

Extend existing `infrastructure.gdx.scenery.OvalTerrainRenderer` (no second renderer), draw order
**grass → asphalt → kerbs → finish**, car afterwards in integration. No decoration/collision/race logic.

- **Kerbs ("pianos")** on **both edges of both semicircles**, **no kerb on straights**, tangent ends.
  Radial bands **[358,370]** inner (`innerRadius - 12 .. innerRadius`) and **[530,542]** outer
  (`outerRadius .. outerRadius + 12`), width 12, **never invade 370..530**.
  Each 180° arc split into **N integer blocks**, `N = max(1, round(PI·r/32))`, `r` = representative
  track-edge radius (370 inner / 530 outer), `deltaTheta = PI/N` so the **last block closes 180°
  exactly**; adjacent blocks share boundaries (no gaps); **red/white alternation**.
  Stage 1 measured: **inner N=36** (block≈31.2–32.3), **outer N=52** (block≈32.0–32.7); both edges
  same N per edge across both arcs; inner/outer need not match (issue allows; ~32 kept). See
  `qa-measurements.txt`.
- **Checkered finish ("meta")** on `FinishLine`: **10 columns × 2 rows = 20 cells**, cell **16×8**,
  total **width = FinishLine.length = 160**, **depth 16**, **centered on `FinishLine.center()`**
  (Stage 1 `(450,0)`, **y = −8..8**), oriented along the line + crossing direction, checkered
  dark/light. **No independent coordinates**; visual depth renderer-owned (OVE-9), domain geometry
  unchanged. Drawn after kerbs.
- **Grass/asphalt preserved**; grass `Repeat`+`Linear`, world-space `TILE_SIZE=512`; asphalt keeps
  **continuous world-space UV** `(x/512, -y/512)`, `ARC_SEGMENTS=128`, inner/outer 370/530, straights
  x=±450 y=±900, **closed** mesh, 4 junctions + closure continuous. **No asset regeneration.**
- **Cached**: pure `TrackMesh` built once in constructor; GL resources created once; nothing built in
  `render`. `render` balances `begin/end` per batch in `try/finally`, called outside other batches.
- **Ownership/dispose**: renderer owns `TerrainTextures` (grass+asphalt), 3 batches, 1×1 solid pixel
  texture; **partial-constructor-failure** releases every created resource independently, **swallowing
  cleanup exceptions** so the **original construction failure is preserved** (not masked); `dispose()`
  releases **all** owned resources even if one throws, idempotent; `TerrainTextures` partial-load
  (grass released without masking asphalt failure) + dual-texture disposal hardened; render guarded
  after dispose. `create/render/resize/dispose` contract intact; `Stage1Screen` integration untouched.
  **`TrackMesh` is a `final` immutable class (not a record with array components):** constructor
  defensive-copies; public `vertices()`/`triangles()` return defensive copies; **package-private raw
  accessors** `rawVertices()`/`rawTriangles()` for renderer hot path + tests only (no per-frame
  allocation, not mutated); pure allocation-free reads `vertexX/Y/packedColor/u/v/triangleIndex`.
  `createSolidPixel` + `TerrainTextures.load` dispose the just-created `Texture` if `setWrap`/
  `setFilter` throws, preserving the original exception (non-masking pixmap disposal).
  **GL failure injection is not feasible** here (no GL context / no mocking framework; `Texture`,
  `Pixmap`, `SpriteBatch`, `PolygonSpriteBatch`, `TerrainTextures` are concrete LibGDX GL types);
  cleanup is implemented defensively and the pure `TrackMesh` immutability is unit-tested.
  **Renderer hot path is allocation-free** (cached meshes; raw accessors; no per-frame geometry).

## Constructor (OVE-9 single source)

`OvalTerrainRenderer(TrackDefinition)` primary (kerbs from `definition.track()`, finish from
`definition.finishLine()`); `OvalTerrainRenderer(OvalTrack)` kept, finish derived
`FinishLine.acrossRightStraight`. **No duplicated coordinates.**

## Technical adjustments vs issue text (justified)

1. **Kerb representative radius for N.** Issue says `N=round(πr/32)`, `r` representative of edge,
   kerb bands [358,370]/[530,542]. I compute `N` at the **track edge radius** (370/530) that the
   kerb hugs, not kerb-mid or kerb-outer. Result inner N=36/outer N=52, **block≈32 on the kerb**
   (measured 31.2–32.7 across the 12-unit band), both edges need not share N. No coordinate
   duplicated; radii derived from `track.innerRadius()/outerRadius()`. (Alternatives kerb-mid would
   give outer N=53/~31.8; equally valid; chose unambiguous track edge.)
2. **Kerb radial width 12** named `KERB_RADIAL_WIDTH`; bands derived (`innerRadius−12`, `outerRadius+12`)
   = [358,370]/[530,542], matching issue. Block size `KERB_BLOCK_SIZE=32`. Colors kerb red
   (0.86,0.10,0.12)/white (0.95) and finish dark (0.05)/light (0.96) renderer-owned (issue fixes
   red/white + checkered, not exact shades). Rendered pixels verified `(219,25,30)`, `(242,242,242)`,
   `(244,244,244)`, `(12,12,14)`.
3. **Solid rendering** for kerb/finish uses a shared owned **1×1 white pixel** + per-vertex color
   (no new art, no extra assets). `FINISH_DEPTH=16`, `FINISH_COLUMNS=10`, `FINISH_ROWS=2`.
4. **Pure geometry split** `OvalTrackGeometry` + `TrackMesh` + `KerbStrip` (package-private,
   no GL) so geometry is unit-tested without a GL context; renderer stays thin. New helper names are
   proposals per issue.
5. **UV density 512 kept**; texture is 1254×1254 scaled to 512 (not changed); no UV rescale to fix
   seams (issue explicitly disallows); grass UV unchanged. See tiling evidence.
6. **ARC_SEGMENTS=128 kept**; no change to existing asphalt construction (verified identical
   inner/outer/straights/UV; inner/outer read from `innerRadius()/outerRadius()` == prior
   `radius ± width/2`).

## Asphalt tiling verification (no regeneration)

- Raw 1254×1254 `asphalt-01.png`, scaled to 512-tile, `Repeat`. Offline **3×3 mosaic**
  `asphalt-tiling/asphalt-01-mosaic3x3.png`; numeric edge-vs-interior seam analysis in
  `qa-measurements.txt` (raw-asset edge diff ~14/11 vs interior ~10/11; small, within texture noise).
- **In-game rendered** `qa-asphalt-tiling-in-game.png` (clean left straight, no kerb/finish, 3 tiles):
  at every 512-world boundary seam **14.071/14.056 vs interior baseline 14.806** → **no seam stronger
  than interior noise; no visible seam**. Curve patch `qa-asphalt-curve.png` + full oval checked.
- **Decision: no asset change / no regeneration** (issue: only fix seam if verified; no visible seam;
  "no regenerar arte sin necesidad"). Grass 3×3 mosaic `asphalt-tiling/grass-02-mosaic3x3.png`.

## Verification outputs

- `mvn-compile.log`, `mvn-test.log` (real output; `mvn clean compile` + `mvn test`). **90 tests,
  0 failures** (17 `OvalTrackGeometryTest` + 7 `TrackMeshTest`, no-GL).
- **Geometry tests (no GL)**: four-junction + closure continuity; constant radii/width 160; straights
  1800 x=±450 (edges 370/530); UV `(x/512,-y/512)` + density 512 + continuity; kerb 4 strips; kerb
  radii [358,370]/[530,542]; no invasion of 370..530; kerb only on curves + tangent; N integer +
  `Δθ=π/N` + last block closes 180° + shared boundaries + N=round(πr/32); red/white; no kerb on
  straights; finish 20 cells 10×2; cell 16×8; total 160; depth 16; centered on domain FinishLine;
  no holes/overlap; checkered parity + 2 colors; no independent coords (custom FinishLine test);
  consistent winding; non-degenerate. (See `OvalTrackGeometryTest`.)
- **QA harness (TEMPORARY, no permanent mode)**: `Ove11QaHarness.temporary.java`, run offscreen
  LWJGL3 + FBO + `-XstartOnFirstThread`, saved here only as evidence, **not in `src`, not a product
  mode**, disposes renderer. Captures in `qa-screenshots/`:
  `qa-full-oval` (both curves + 4 junctions + kerbs + finish), 4 junctions
  `qa-junction-{top-right,top-left,bottom-left,bottom-right}`, kerb detail
  `qa-kerb-inner-detail`/`qa-kerb-outer-detail`, `qa-kerb-curve`, `qa-finish-detail`, asphalt
  tiling `qa-asphalt-tiling-in-game`/`qa-asphalt-curve`, `qa-asphalt...`.
- `qa-measurements.txt` numeric pixel verification + geometry; `qa-ascii-previews.txt`.

## Visual inspection & limitations

- Real GL renders were produced (real `mvn`-compiled classes, real LWJGL3 context, real FBO
  readback PNGs, no exceptions); **not merely absence of exceptions**. Content verified
  **objectively/numerically**: kerb red/white pixel counts + alternation, checkered 10×2 grid +
  parity, asphalt/grass presence, kerb bands, junction continuity (also geometry tests), tiling seam
  numbers, plus ASCII renderings (`qa-ascii-previews.txt`).
- **Limitation: this model has no image input** (image read returns "model does not support image
  input"). **I could not perform visual image inspection myself.** Numeric pixel checks + ASCII are
  my proxy; **the saved PNGs require human/Tech-Lead visual inspection** to confirm no subtle visual
  artifact. No seam was verified numerically, so no asset was changed. `mvn compile`/`mvn test`
  green; QA harness runs. No OVE-10 mixing; no push/PR/merge; no Linear changes.
