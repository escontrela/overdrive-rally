# OVE-84 track edge evidence

Real Stage 1 renderer captures produced by
`src/test/java/com/davidpe/overdriverally/visual/TrackEdgeCapture.java`.

The harness builds the production `Stage1Screen` with the real `PracticeTrack`, parks Astra on three
deterministic track positions, lets the follow camera settle for 90 frames and reads the off-screen
framebuffer with `glReadPixels`. No mock geometry or hand-drawn image is used.

| Scene | Progress | Shows |
| --- | --- | --- |
| `straight` | 55.0% | Two thin continuous white lines on the long straight |
| `transition` | 10.8% | Taper from the straight edge lines into the first red/white curve kerb |
| `curve` | 85.0% | Full red/white kerbs on both sides of a curve |

Files:

- `stage1-edges-straight-800x600.png`
- `stage1-edges-straight-1280x720.png`
- `stage1-edges-transition-800x600.png`
- `stage1-edges-transition-1280x720.png`
- `stage1-edges-curve-800x600.png`
- `stage1-edges-curve-1280x720.png`

Reproduce from the repository root:

```bash
./scripts/capture_ove84_edges.sh
```

The minimap, HUD, camera, physics and track width are unchanged. The straight lines stay inside the
same `KERB_WIDTH` lateral envelope used by the physical kerb surface, and the curve/straight block
classification closes across the finish seam.
