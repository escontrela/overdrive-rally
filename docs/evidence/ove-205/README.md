# OVE-205 · Contador LAPS

Capturas reales del HUD de `TrackScreen` a 800×600/1280×720, Java 22,
OpenGL 4.5 Mesa llvmpipe surfaceless EGL. No son mockups ni validación Mac.

- `lap-counter-*.jpg`: cuatro estados (0/0, 1/1, 2/2, 3/3), obtenidos
  de una sola sesión y de vueltas válidas completadas con `EvidenceAutopilot`.
  La cifra pertenece exclusivamente al jugador y coincide con su historial.
- `lap-counter-full-*.jpg`: pantalla completa en la tercera vuelta
  completada, con el panel de vueltas, el minimapa y el HUD circular sin solapes.

`scripts/HeadlessLapProgressEvidence.java` ejecuta la sesión y renderiza los
estados reales; `scripts/prepare_ove205_evidence.py` únicamente recorta y
compone imágenes del framebuffer. Race aún no existe: las pruebas unitarias
verifican el mismo formato con un objetivo fijo (0/5…5/5).
