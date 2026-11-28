# OVE-25 — Puerta de validación

Estado: **In Progress** (revisión TL/PO pendiente). No se cierra la raíz.

## Puerta de compilación y empaquetado

| Comando | Resultado |
| -- | -- |
| `mvn clean compile` | BUILD SUCCESS |
| `mvn test` | **251 tests, 0 fallos, 0 errores** |
| `mvn package` | BUILD SUCCESS (uber-jar sombreado `target/overdrive-rally-0.0.1-SNAPSHOT.jar`) |
| `mvn compile exec:exec` | proceso Java de `DesktopLauncher` **vivo tras 20 s**, sin excepción en el log. **No se observó ventana** (el agente no tiene visión ni inyección de teclado). |

Logs en `docs/evidence/ove-25/`: `mvn-clean-compile.log`, `mvn-test.log`, `mvn-package.log`, `exec-exec.log`.

## Secuencia determinista (harness temporal fuera de src, seam SIN GL)

`Ove25DrivingSequenceHarness.temporary.java` conduce el `OverdriveRallyGame`/`Stage1Session`/`GameInput`
reales. **Es un seam**: teclado simulado + pantallas **falsas** que solo traducen los bordes de entrada
a las mismas transiciones que piden las pantallas reales (Y→`START_STAGE_ONE`, Esc→`EXIT_STAGE_ONE`,
Esc primero salta simulación). Y/Esc van por `game.render()` (input poll → screen → transition/driving →
endFrame). **El render de pantalla y el foco/teclado físicos NO se ejercitan.** Log en `ove25-sequence.log`:

- **Tres ciclos Y→conducir→Esc→Hall→Y**: cada ciclo crea una **sesión nueva** (identityHashCode distinto),
  Astra en spawn `(450,-80)`, `v=0`, `heading=0`, `wheel=0`.
- **Aceleración**: `maxVLong=650,000` (techo).
- **Coast**: `650 → 585,881`.
- **Frenada**: `vLong=0` (sin reversa).
- **Curva**: `heading 0 → 235,166` (supera 180°), `slip=-38,916`, posición cambió.
- **Repetibilidad a 120 Hz**: `same=true` (misma secuencia dos veces → mismo heading/posición final, tol 1e-3).
  La independencia 30/60/120 FPS se cubre en `Stage1SessionTest`, **no** en este harness.

## Matriz raíz 1–12 → evidencia real

| # | Criterio | Evidencia (cobertura real) |
| -- | -- | -- |
| 1 | Y→parado en spawn; W acelera; techo 650 | `AstraAdvanceTest` (techo) + harness `ACCEL maxVLong=650` |
| 2 | Coast/freno→reposo sin inversión | `AstraAdvanceTest` + harness `COAST`/`BRAKE=0` |
| 3 | Ruedas/pose en parado; heading en marcha | `AstraSteeringTest` |
| 4 | Derrape, mano, vuelta | `AstraGripTest` + harness `TURN slip=-38,9` |
| 5 | Hierba menos agarre, retorno | `SurfaceSamplerTest` + `TrackSurfaceTest` |
| 6 | Cámara norte fijo con retraso/anticipación | `FollowCameraStateTest` |
| 7 | Anticipación sigue velocidad real | `FollowCameraStateTest` |
| 8 | Zoom 3 niveles, resize 4:3/16:9 | `CameraDistanceTest` + `FollowCameraStateTest` |
| 9 | Opuestos/prioridades; foco/pausa | `GameInputDrivingTest` + `SessionSuspensionTest` (seam; el foco físico NO se prueba) |
| 10 | Esc→Hall; Y→sesión nueva | `Stage1DrivingIntegrationTest` (sesión fresca por Y) + `AttractFlowTest` (orden Y/Esc). La traducción tecla→transición de las pantallas reales NO se prueba (requiere GL) |
| 11 | Repetibilidad 30/60/120, hitch acotado | `Stage1SessionTest.constantInputIsDeterministicAcrossFrameRates` (30/60/120, a nivel de sesión) + `Stage1SessionTest.hitchIsClampedAndBounded`. El harness solo demuestra repetibilidad a 120 Hz |
| 12 | Sin récords/resultados, sin assets por frame | inspección de código (sin escrituras de resultados) |

## Pendientes que requieren TL/PO (no fabricados)

- **Smoke real de escritorio** con teclado físico e **inyección de teclas** y **foco real del SO**.
  Los tests/harness usan seam y **no** sustituyen el listener físico.
- **Inspección visual**: arte/pivote, norte fijo, coche desplazándose visible en el viewport, terreno sin
  huecos, HUD legible. (No se observó ventana.)
- **Vídeo/secuencia temporal** con timestamps y estados (pos/heading/vx/vy/slip/cámara): aceleración a techo,
  coast/frenada a cero, dos curvas 180°, vuelta completa SIN mano, misma maniobra CON mano y recuperación,
  salida parcial/total a hierba y retorno, zoom en marcha, resize 4:3/16:9.
- **Evaluación de sensación/legibilidad del PO** — bloquea el cierre de la raíz.

No se ajustó tuning (sin medición de sensación que lo justifique).
