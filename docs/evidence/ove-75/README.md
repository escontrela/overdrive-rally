# OVE-75 minimap evidence

Real Stage 1 renderer captures produced by `src/test/java/com/davidpe/overdriverally/visual/Stage1MinimapCapture.java`.
The harness boots LWJGL3, builds the production `Stage1Screen` with the real Practice Track,
drives it for 90 fixed 60 Hz frames and reads each off-screen framebuffer with `glReadPixels`.
No mock or hand-drawn image is used. The minimap has a fully transparent background and no visible
frame: only the white, slightly thicker circuit silhouette and the orange directional car marker are
drawn over the gameplay view.

| File | HUD layout |
| --- | --- |
| `stage1-minimap-800x600.png` | 4:3 (800 × 600 logical) |
| `stage1-minimap-1280x720.png` | 16:9 (pillarboxed 800 × 600 gameplay area) |

Reproduce from the repository root:

```bash
./scripts/capture_ove75_minimap.sh
```

The harness sets `HdpiUtils` to `Pixels` while drawing into the off-screen framebuffer so the PNG
dimensions match the requested logical resolution on HiDPI displays.
