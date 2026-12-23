# OVE-202 · Training summary evidence

These PNGs were rendered by the production `TrainingSummaryScreen` on Java 22,
LibGDX / LWJGL 3.3.3, OpenGL 4.5 Mesa llvmpipe using a surfaceless EGL pbuffer.
The samples are explicitly synthetic frozen report fixtures (zero, one, eight
laps and page 2), not a manually driven session nor a Mac validation. Actual
ordered checkpoint crossings and sector sums are independently tested in
`CheckpointLapTrackerTest`; the screen transition and one-time capture are
checked in `AttractFlowTest`.

`Ove202SummaryEvidenceCapture` provides the equivalent production screen
fixture at 800×600 and 1280×720 using a normal desktop LibGDX context. The
optional standalone headless capture harness is `scripts/HeadlessSummary.java`
and uses the additional LWJGL EGL binding jar (3.3.3, not a game dependency).
