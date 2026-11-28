# OVE-25 — Puerta de validación

Estado: **In Progress** (revisión TL/PO pendiente). No se cierra la raíz.

## Puerta de compilación y empaquetado

| Comando | Resultado |
| -- | -- |
| `mvn clean compile` | BUILD SUCCESS |
| `mvn test` | **251 tests, 0 fallos, 0 errores** |
| `mvn package` | BUILD SUCCESS (uber-jar sombreado `target/overdrive-rally-0.0.1-SNAPSHOT.jar`) |
| `mvn compile exec:exec` | proceso Java de `DesktopLauncher` vivo tras 20 s, sin excepción en el log |

Logs en `docs/evidence/ove-25/`: `mvn-clean-compile.log`, `mvn-test.log`, `mvn-package.log`, `exec-exec.log`.

## Secuencia determinista (harness temporal fuera de src, sin GL)

`Ove25DrivingSequenceHarness.temporary.java` conduce el `OverdriveRallyGame`/`Stage1Session`/`GameInput`
reales con teclado simulado. Log en `ove25-sequence.log`. Resultados objetivos:

- **Tres ciclos Y→conducir→Esc→Hall→Y**: cada ciclo crea una **sesión nueva** (identityHashCode distinto),
  Astra en spawn `(450,-80)`, `v=0`, `heading=0`, `wheel=0`.
- **Aceleración**: `maxVLong=650,000` (techo).
- **Coast**: `650 → 585,881` (desacelera).
- **Frenada**: `vLong=0` (sin reversa).
- **Curva**: `heading 0 → 235,166` (supera 180°), `slip=-38,916` (derrape observado), posición cambió.
- **Determinismo**: `same=true` (misma secuencia dos veces → mismo heading/posición final, tol 1e-3).

## Matriz raíz 1–12 → evidencia

| # | Criterio | Evidencia |
| -- | -- | -- |
| 1 | Y→parado en spawn; W acelera; techo 650 | harness (`ACCEL maxVLong=650`) + `AstraAdvanceTest` |
| 2 | Coast/freno→reposo sin inversión | harness (`COAST`, `BRAKE=0`) + `AstraAdvanceTest` |
| 3 | Ruedas/pose en parado; heading en marcha | `AstraSteeringTest` |
| 4 | Derrape, mano, vuelta | harness (`TURN slip=-38,9`) + `AstraGripTest` |
| 5 | Hierba menos agarre, retorno | `SurfaceSamplerTest` + `TrackSurfaceTest` |
| 6 | Cámara norte fijo con retraso/anticipación | `FollowCameraStateTest` |
| 7 | Anticipación sigue velocidad real, sin rotación de mapa | `FollowCameraStateTest` |
| 8 | Zoom 3 niveles, resize 4:3/16:9 | `CameraDistanceTest` + `FollowCameraStateTest` |
| 9 | Opuestos/prioridades; foco/pausa sin teclas pegadas | `GameInputDrivingTest` + `SessionSuspensionTest` |
| 10 | Esc→Hall; Y→sesión nueva | harness (3 ciclos) + `Stage1DrivingIntegrationTest` |
| 11 | Repetibilidad 30/60/120, hitch acotado | harness (`DETERMINISM`) + `Stage1SessionTest` |
| 12 | Sin récords/resultados, sin assets por frame | inspección de código (sin escrituras de resultados) |

## Pendientes que requieren TL/PO (no fabricados)

- **Smoke real de escritorio** con interacción/teclado físico y **foco real del SO** (el harness y los tests
  usan seam; no sustituyen el listener físico). No se observó ventana ni se inyectaron teclas.
- **Inspección visual**: arte/pivote, norte fijo, coche desplazándose visible en el viewport, terreno sin
  huecos, HUD legible.
- **Vídeo/secuencia temporal** con timestamps y estados (pos/heading/vx/vy/slip/cámara): aceleración a techo,
  coast/frenada a cero, dos curvas 180°, vuelta completa SIN mano, misma maniobra CON mano y recuperación,
  salida parcial/total a hierba y retorno, zoom en marcha, resize 4:3/16:9.
- **Evaluación de sensación/legibilidad del PO** — bloquea el cierre de la raíz.

No se ajustó tuning (sin medición de sensación que lo justifique).
