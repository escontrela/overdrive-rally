# OVE-207 — Validación visual revisada

Capturas de pantallas productivas a 800×600 y 1280×720 mediante
`scripts/HeadlessDuelEvidence.java` (EGL, sin pantalla física). La miniatura se extrae del
sprite real y el trazado se dibuja desde la geometría del circuito. Los coches de Garage
se comprobaron uno por uno.

- `setup`: Porsche elegido, Impreza y Monza, una vuelta.
- `grid`: mismos coches en la parrilla real, cuenta atrás con fuente de alta resolución.
- `gap-behind` y `gap-ahead`: diferencial medido en duelos simulados con acciones reales,
  +0.507 s y −0.762 s respectivamente; no se inyectaron valores HUD.
- `roadside-cones`: cámara enfocada a la fila del borde, sin cambiar la posición ni la
  física de los coches; el centro de la carretera está libre.
- `result`: final real a una vuelta, rival 1:00.285 desde verde y jugador sin vuelta válida.
- `result-comparison`: duelo real de tres vueltas; el piloto de evidencia del jugador
  completó una y el rival tres, con tiempos inmutables de cada vuelta válida. Las barras agrupadas comparten
  origen cero; no se representa una barra para una vuelta parcial del perdedor.
  Las dos tarjetas muestran miniaturas reales de los modelos elegidos.

La validación de juego manual y hardware macOS sigue pendiente del PO.
