# OVE-204 · Pórtico de salida y parrilla

Capturas reales de `TrackScreen` en Java 22 / EGL OpenGL 4.5 Mesa llvmpipe,
a 800×600 y 1280×720. No son mockups ni validación física en Mac.

- `amber-*.jpg` / `dark-*.jpg`: el mismo coche posicionado en la pole a modo
  de fixture visual, con el estado inicial del semáforo y tras 60 pasos
  fijos de Training (0,5 s). Seis plazas permanentes, marca frontal de pole
  más larga y meta existente intacta.
- `passing-*.jpg`: el Astra parte de su spawn normal y, acelerando con
  `DrivingActions`, alcanza el pórtico sin teletransporte ni colisión. La
  sombra se dibuja bajo el coche y la viga encima.

El fixture opcional `scripts/HeadlessStartGridEvidence.java` usa el renderer
de producción con EGL surfaceless y la misma dependencia LWJGL 3.3.3 EGL que
los anteriores fixtures (sin añadir una dependencia al juego).
