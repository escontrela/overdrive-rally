# OVE-25 — Puerta de validación

Estado: **In Progress** (revisión TL/PO pendiente). No se cierra la raíz.

## Puerta de compilación y empaquetado

| Comando | Resultado |
| -- | -- |
| `mvn clean compile` | BUILD SUCCESS |
| `mvn test` | **251 tests, 0 fallos, 0 errores** |
| `mvn package` | BUILD SUCCESS (uber-jar sombreado) |
| `mvn compile exec:exec` | proceso Java de `DesktopLauncher` **vivo ~23 s**, sin excepción en log (`exec-exec.log`; `exec-exec-2.log` terminó con `Exit value: 143` = SIGTERM al limpiar) |

## Acceso a la UI de escritorio (sin resultado positivo)

- **`screencapture` capturó el escritorio sin ventana del juego**: la captura mostró el fondo de
  escritorio (paisaje), **no** la ventana Welcome ni el juego. (La comparación de píxeles frente al baseline
  no es prueba de render: el fondo pudo cambiar por el wallpaper.)
- **La UI no fue observable**: el proceso Java estuvo vivo ~23 s, pero no se observó ventana del juego.
- **No hay inyección de teclado**: `osascript` (System Events `keystroke`) **cuelga** por falta de permiso de
  Accessibility.
- **No hay visión**: el agente no inspecciona contenido visual.

**Consecuencia:** **no hay smoke real ni visual QA** desde este entorno. El smoke Y→conducir→Esc→Hall→Y con
teclado real, el foco físico y la inspección visual quedan pendientes para TL/PO con acceso de escritorio.

## Secuencia determinista (harness temporal fuera de src, seam SIN GL)

`Ove25DrivingSequenceHarness.temporary.java` conduce el `OverdriveRallyGame`/`Stage1Session`/`GameInput`
reales. **Es un seam**: teclado simulado + pantallas **falsas** que solo traducen los bordes de entrada a las
mismas transiciones que piden las pantallas reales. Y/Esc van por `game.render()` (input poll → screen →
transition/driving → endFrame). **El render de pantalla y el foco/teclado físicos NO se ejercitan.**
Log en `ove25-sequence.log`:

- **Tres ciclos Y→conducir→Esc→Hall→Y**: sesión nueva por ciclo, Astra en spawn `(450,-80)`.
- **Aceleración**: `maxVLong=650` · **Coast**: `650→585,881` · **Frenada**: `0` sin reversa.
- **Curva**: `heading 0→235,166`, `slip=-38,9`.
- **Repetibilidad 120 Hz**: `same=true` (la independencia 30/60/120 se cubre en `Stage1SessionTest`).

## Matriz raíz 1–12 → evidencia real

| # | Criterio | Evidencia (cobertura real) |
| -- | -- | -- |
| 1 | Y→parado en spawn; W acelera; techo 650 | `AstraAdvanceTest` + harness `ACCEL maxVLong=650` |
| 2 | Coast/freno→reposo sin inversión | `AstraAdvanceTest` + harness |
| 3 | Ruedas/pose en parado; heading en marcha | `AstraSteeringTest` |
| 4 | Derrape, mano, vuelta | `AstraGripTest` + harness `TURN slip=-38,9` |
| 5 | Hierba menos agarre, retorno | `SurfaceSamplerTest` + `TrackSurfaceTest` |
| 6 | Cámara norte fijo | `FollowCameraStateTest` |
| 7 | Anticipación sigue velocidad real | `FollowCameraStateTest` |
| 8 | Zoom 3 niveles, resize | `CameraDistanceTest` + `FollowCameraStateTest` |
| 9 | Opuestos/prioridades; foco/pausa | `GameInputDrivingTest` + `SessionSuspensionTest` (seam) |
| 10 | Esc→Hall; Y→sesión nueva | `Stage1DrivingIntegrationTest` + `AttractFlowTest` (por `requestTransition`) |
| 11 | Repetibilidad 30/60/120, hitch | `Stage1SessionTest` (30/60/120 + hitch) + harness (120 Hz) |
| 12 | Sin récords, sin assets por frame | inspección de código |

## Pendientes que requieren TL/PO (no fabricados)

- **Smoke real con teclado/foco físicos** (Y→conducir→Esc→Hall→Y ×3): no ejecutable desde este entorno.
- **Inspección visual** (arte/pivote, norte fijo, coche visible, terreno sin huecos, HUD legible): sin captura
  válida de la ventana del juego.
- **Vídeo/secuencia temporal** con timestamps y estados.
- **Evaluación de sensación/legibilidad del PO** — bloquea el cierre de la raíz.

No se ajustó tuning (sin medición de sensación que lo justifique).
