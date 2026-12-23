# OVE-203 · Combustible, HUD y libreas de boxes

These screenshots are from the production `TrackScreen` and
`VideoSettingsScreen` on Java 22, OpenGL 4.5 Mesa llvmpipe using a surfaceless
EGL pbuffer. They are visual fixtures, not a manually piloted desktop session
or Mac validation. Audio is unavailable in this headless context.

- `hud-detail-*.jpg` crops the actual circular HUD at each resolution (2×
  nearest-neighbour for readability). The four tank states are generated using
  the normal fuel inventory and simulation API: full, reserve, empty and
  infinite. Zero fuel shows no RPM and the reserve is amber.
- `boxes-*.jpg` crops the actual serviceable garage and its crew, using all
  four selectable car descriptors. Each stripe, crew atlas and garage trim
  shares the same livery. The fifth panel is the **actual training rival**
  after its deterministic early fuel stop, parked and serviced by the normal
  pilot and session; its fuel remains absent from the HUD.
- `parking-guide-*.jpg` shows the yellow four-corner parking target in each box before parking, placed fully on the paved apron even near the taper. These are only visual guides; the service acceptance area has not changed.
- `hud-normal-*.jpg` and `settings-infinite-*.jpg` preserve an entire
  rendered screen at the stated resolution.

`scripts/HeadlessFuelEvidence.java` is the reproducible optional EGL
capture harness (LWJGL EGL binding jar 3.3.3; no extra game dependency).
`scripts/prepare_ove203_evidence.py` composes the labelled crops from those raw
PNG captures and encodes the evidence JPGs; it does not draw game elements.

## Calibration

The common lúdica powertrain has a 32 L tank, 6 L reserve,
0.004 L/s idle and 0.060 L/s at full load. Seed 2's
first measured Impreza valid lap remains 71.156 s; fuel used from session
entry through the lap crossing, including pit egress, is 3.217 L (previously 5.343 L).
The pit service work phase is now 10 s (plus 1 s each for crew approach and withdrawal).
The AI uses a conservative one-lap-and-pit route budget at a reachable
fork, not the HUD reserve threshold alone.
