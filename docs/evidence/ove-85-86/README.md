# OVE-85/OVE-86 fine terrain material evidence

Real Stage 1 renderer captures produced by
`src/test/java/com/davidpe/overdriverally/visual/TrackEdgeCapture.java`. The harness builds the
production `Stage1Screen` with the real `PracticeTrack`, lets the follow camera settle and reads the
off-screen framebuffer with `glReadPixels`. No screenshot is fabricated and no mock renderer is used.

## Material

`TerrainMaterial.RALLY_FINE` selects:

- `assets/images/terrain/grass-rally-fine-v1.png`
- `assets/images/terrain/asphalt-rally-fine-v1.png`
- UV tile size `512` world units

The legacy `grass-02.png` and `asphalt-01.png` remain in the tree, untouched and available. The
renderer accepts any `TerrainMaterial`, so future circuits can change grass/asphalt paths and tile
size without coupling textures to `PracticeTrack`.

## NPOT / GL confirmation

`capture.log` is the real output of the LWJGL3 run:

```text
TERRAIN GL_VERSION=2.1 Metal - 90.5
TERRAIN GL_RENDERER=Apple M1
TERRAIN grass ... size=1254x1254 wrap=Repeat filter=Linear glError=0
TERRAIN asphalt ... size=1254x1254 wrap=Repeat filter=Linear glError=0
```

Both 1254×1254 non-power-of-two textures load under LibGDX/OpenGL with `Repeat` wrapping and
`Linear` filtering, and OpenGL reports no error. No resizing or asset post-processing was applied.

## Visual checks

| Scene | Files |
| --- | --- |
| Long straight | `stage1-edges-straight-800x600.png`, `stage1-edges-straight-1280x720.png` |
| Straight→curve transition | `stage1-edges-transition-800x600.png`, `stage1-edges-transition-1280x720.png` |
| Curve | `stage1-edges-curve-800x600.png`, `stage1-edges-curve-1280x720.png` |

Both resolutions were inspected for grass/asphalt seams, texture scale, tiling direction, edge
alignment, kerbs and HUD overlap. No visible seam or scale mismatch was observed.

Reproduce from the repository root:

```bash
./scripts/capture_ove85_86_materials.sh
```
