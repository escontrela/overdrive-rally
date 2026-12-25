# OVE-209 — Circuit scenery in Training

Eight reusable exterior zones in Monza: four camper/awning groups, two bar terraces with wooden kiosks, hexagonal umbrellas and table seating, and two marked public car parks (680 × 272 world units, 24 bays each).
The Training profiles populate two people per camp or bar and four of twenty-four spaces per car park,
using four original colour variants. The future competition profile can populate more slots without
changing the assets or placement algorithm. No competition mode is introduced by this change.

- `TrackDefinition.sceneryConfiguration()` is immutable circuit data; legacy definitions opt
  out. `PracticeTrackScenery` contains Monza-specific anchors, sides and mode densities.
- `CircuitScenery` plans the complete zone behind an actual guard-barrier point and rejects
  footprints touching asphalt, kerbs, sand, pits, existing furniture, tree canopies or another zone.
  `SceneryPlacement` is never a collision obstacle; no change to physical or timing identity.
- `CircuitSceneryRenderer` uses one cached atlas, existing batch and precomputed world bounds.
  No new texture/pixmap/placement generated per rendered frame. Empty circuits allocate no atlas.
- Original vector art is reproducible with `python scripts/generate-circuit-scenery.py`
  (Inkscape exports the runtime PNG; source SVG is included).

Evidence uses the existing real TrackScreen in a Mesa EGL pbuffer, with the player positioned on
the legal centreline at each site and the ordinary follow-camera. The captured images are from
the game renderer, not from a mockup. Local macOS validation is still required.

The pit entry also paints an 80 km/h red-ring speed sign before the white limit line. Both are
planned from the actual separated circulation strip by `PitLaneSpeedMarking`; each circuit can
set its own value through `PitLaneConfig.speedLimitKmh()`. Empty pit lanes produce no sign.
The existing cached pit paint meshes draw it before vehicles, with no speed governor or penalty.
Reproduce the two pit-entry captures using the evidence harness with an output directory and
the optional second argument `pit`.

## Whole circuit panoramas

Run from the repository (Java 22 and Maven):

    scripts/capture-circuit-panorama.sh /tmp/monza-panorama.png 6400 FREE_TRAINING

The optional width defaults to 6400 and the mode to FREE_TRAINING (ONE_TO_ONE also supported).
On macOS this uses a hidden desktop window, and on Linux without a display it uses the EGL
off-screen harness. Neither path captures the gameplay HUD. The result is a full-resolution PNG,
fitted to the terrain, collision furniture, trees and all configured decorations. The developer
tool reuses the actual terrain, pit, grandstand, sign, scenery, cone, start-grid, tower, tree, bird
and car renderers and checks that all authored scenery fits. The current CLI defaults to Monza;
to prepare a future circuit call the same `CircuitPanoramaCapture.capture(definition,mode,width)`
with its authoritative `TrackDefinition`. No new renderer is needed. The capture returns a Pixmap
owned by the caller.
