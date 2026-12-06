# OVE-80 sector HUD evidence

Real Stage 1 renderer captures produced by
`src/test/java/com/davidpe/overdriverally/visual/Stage1SectorHudCapture.java`.

The harness does not inject sector times. It first drives the production `Stage1Session` with a
deterministic pure-pursuit autopilot for 8,400 fixed 60 Hz frames (about 140 s) until:

- one complete valid lap has been recorded;
- S1 and S2 of the next lap have completed strictly faster than their session bests;
- S3 is active.

It then builds the production `Stage1Screen`, lets the follow camera settle for 120 frames and reads
the off-screen framebuffer with `glReadPixels`. No mock, hand-drawn image or synthetic HUD state is
used.

Observed evidence state:

```text
laps=1 last=1:17.219 best=1:17.219
S1=0:27.134 (green, session best 0:28.525)
S2=0:25.330 (green, session best 0:25.340)
S3=0:07.343 (active, normal white)
```

The state demonstrates the strict-improvement rule: S1 and S2 are green because they beat their own
previous session best; the active S3 is white. The minimap, transparent background and orange marker
remain unchanged.

| File | HUD layout |
| --- | --- |
| `stage1-sectors-800x600.png` | 4:3 (800 × 600 logical) |
| `stage1-sectors-1280x720.png` | 16:9 (pillarboxed 800 × 600 gameplay area) |

Reproduce from the repository root:

```bash
./scripts/capture_ove80_sectors.sh
```
