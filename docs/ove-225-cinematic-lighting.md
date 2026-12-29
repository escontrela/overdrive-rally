# OVE-225 — Cinematic lighting (2D)
A world-only presentation pass, independent from circuit, vehicle ownership, race rules and physics.

## Rendering model
- **Color grading**: WorldColorGrade captures just the logical 4:3 world at the fitted backbuffer resolution (bounded at 1920 × 1440, preserving aspect ratio). A single GLSL pass performs luma-aware contrast, saturation and subtle cool-shadow/warm-highlight split toning. The original viewport and HUD follow. No depth attachment or frame-sized CPU transfers.
- **Subsurface scattering approximation**: TreeRenderer uses neighboring alpha-weighted texels, a green-material mask and restrained warm light transmission. The original canopy alpha and baked shadow are preserved; no color bleed outside the sprite. This is local 2D light diffusion, not a physical 3D BSSRDF.
- **Contact AO approximation**: ContactOcclusionRenderer caches oriented ground footprints of trees, raised scenery and parked vehicles, and draws a soft procedural contact mask beneath every simulated race/duel/practice car. Flat markings are excluded. This augments existing shadows, not a depth-based SSAO algorithm.
- **Volumetric light approximation**: NightLightingRenderer uses the same culled fixtures and headlight positions as the night illumination map to add local soft atmospheric halos and beams after the world is multiplied by the light map. Light is not emitted by day. No global fog or 3D ray marching.
- **Ownership**: VisualLightingProfile holds shared day/night coefficients. All render resources are scoped to TrackScreen, rebuilt only when the fitted target changes size, and disposed with it. Night light-map preparation happens before the world capture; overlays and HUD remain outside the world grade. No domain changes, no settings migration and no new assets.

## Evidence
- Linux cloud, Java 21 / ECJ; 1111/1111 JUnit tests, including four focused profile, mask and target-size checks.
- Actual Mesa EGL OpenGL rendering from the same world/camera on base 479546c and this branch: 16 matched screenshots in Monza and Spa (grid, stands, visitor zone; day/night and two view sizes), plus two real Monza duel scenes at 88 km/h with seven visible trees.
- The resize smoke check renders 800 × 600, 1280 × 720, then 800 × 600 on the same screen and checks for GL errors. Real hardware GPU performance and visual acceptance on macOS remain pending.

Reproduce with the existing EGL evidence runner and its dependencies (compile alongside HeadlessSimpleRaceEvidence and HeadlessNightEvidence):
```bash
EGL_PLATFORM=surfaceless LIBGL_ALWAYS_SOFTWARE=1 java -cp "<classes>:<resources>:<dependencies>" \
 com.badlogic.gdx.backends.lwjgl3.HeadlessCinematicLightingEvidence /tmp/ove225
EGL_PLATFORM=surfaceless LIBGL_ALWAYS_SOFTWARE=1 java -cp "<classes>:<resources>:<dependencies>" \
 com.badlogic.gdx.backends.lwjgl3.HeadlessCinematicLightingEvidence /tmp/ove225 foliage
```

Graphics are intentional sprite-world approximations. The design has no 3D scene, depth/normal information or physical volume model. The same simulation still drives every car. The HUD is drawn after postprocessing and its translucent panels naturally show the updated scene underneath.

## Asphalt and subtle film grain (follow-up)
The new original 512×512 periodic asphalt tile is generated deterministically by `scripts/generate_asphalt.py` using only the Python standard library. Multiple scales of binder and mineral grain produce small tonal variations without bright glitter. The same asset is selected by both circuit materials and reused in the pit-lane surface; the previous asphalt assets are retained. The new power-of-two asset is minified with trilinear mipmaps at distant camera levels.

AsphaltWearMesh builds a low-opacity, smoothly tapered, closed road wear strip in bounded chunks using the authoritative centerline and width. It is not a racing line, does not change grip, and draws before kerbs/paint. WorldColorGrade adds monochrome pixel-stable grain at only about one intensity level, with no animation and no effect on the HUD. A frozen-camera capture and subpixel pan of actual rendering is provided by `scripts/HeadlessAsphaltTemporalEvidence.java`.

Reproduce the surface art with `python3 scripts/generate_asphalt.py`; test the EGL evidence with the same classpath as above.

## Optional daylight directional shadows (isolated follow-up)
`SunShadowProjection` projects soft oriented caster footprints in one fixed world-space direction (+X/−Y). The presentation height estimate controls reach and penumbra; these are sprite-world approximations, not shadow maps or physical elevations. Trees, raised decorative buildings, awnings, parked cars, parasols, straight grandstands and control towers are cached from the selected circuit and drawn ahead of elevated sprites. The circular canopy mask and rounded footprint share a small texture; culling includes the extended footprint. Flat markings and spectators do not cast new shadows. Existing baked/suspension shadows are preserved, and the previous per-vehicle AO footprint is replaced (not doubled) by a subtly projected one for every actual car in daylight. At night the new solar contribution is zero and vehicle AO remains unchanged. No simulation, HUD, input or collision change.

## Optional edge antialiasing (isolated follow-up)
After the selective bloom trial was reverted for local gameplay stutter, the lightweight spatial antialiasing filter is fused directly into the already-existing `WorldColorGrade` fragment shader. No additional framebuffer, render pass, scene redraw, history buffer or CPU readback is introduced. Four diagonal luminance samples detect high-contrast edges; two further bilinear taps along the dominant edge direction run only when the local contrast exceeds a conservative threshold. Flat and low-contrast surfaces (including the asphalt patch) keep their original sample. The texel offset follows the real capped world target, including resize/HiDPI; grain and color grade run after the spatial filter and the HUD still renders separately at native resolution. This is a bounded FXAA-inspired approximation rather than temporal AA or the full reference FXAA search. `HeadlessEdgeAntialiasEvidence` checks that hard diagonal edges gain intermediate coverage pixels while flat areas and repeated fixed frames stay identical, including resizing. `HeadlessAsphaltTemporalEvidence` checks the same four circuit/zoom combinations as before. GPU cost still requires actual Mac validation.
