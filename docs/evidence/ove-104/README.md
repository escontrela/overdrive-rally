# OVE-104 — Conos dinámicos derribables en curvas menores

Evidencia real generada con `scripts/capture_ove104_evidence.sh` desde la rama
`escontrela/ove-87-ensanchar-el-practice-track-un-coche-y` (PR #15). Las capturas usan los
renderers de producción y un contexto OpenGL real (Apple M1, GL 2.1 Metal); no son composiciones.

## Qué se ha implementado

- `domain.collision.DynamicBody` y nuevas rutas de `CollisionSolver` para cuerpos de masa finita sin
  crear un segundo motor. Las gradas siguen siendo obstáculos estáticos de masa efectiva infinita y
  conservan su respuesta.
- `domain.track`: definición inmutable (`ConePlacement`, `PracticeTrackCones`, `ConeCurveSelector`,
  `ConeTrackPlanner`, `ConeGroupRequest`) separada del estado mutable de sesión (`ConeBody`,
  `ConeState`, `ConeSnapshot`).
- Tres grupos de tres conos en curvas menores reales, con validación de footprint completo contra
  asfalto/piano, paneles, gradas, spawn, meta, checkpoints y otros conos.
- `ConeSpriteSheet` original 256×256 RGBA (cuatro celdas de 64×64 por fila: upright, vuelo,
  volcado/reposo y rodando) y `ConeRenderer` con sombra en el suelo, sprite elevado/rotado, culling y
  ciclo de vida LibGDX completo. El cono upright es una tapa circular cenital con banda clara y
  sombra suave; no hay placa ni cuadrado opaco dentro de la celda. `ConeAtlasTest` comprueba que
  esquinas, borde de 2 px y todo el fondo fuera del radio de la silueta tienen alfa 0.
- `Stage1Session` resuelve el impulso coche↔cono dentro del paso fijo 1/120, antes del snapshot y del
  cronometraje. El primer choque lanza el cono, el aterrizaje lo vuelca y el segundo choque lo rueda
  hasta reposo. Pausa congela; reset restaura.
- Identidad de trazado `practice-track-monza-v6`; `v5`, `v4`, `v3`, `v2` y el óvalo legacy quedan
  intactos y no se migran.

No se cambian eje, ancho 194, paneles, pianos, gradas, spawn, meta/checkpoints, HUD, cronómetro,
minimapa, audio, cámara ni tuning del coche.

## Tabla de grupos

| Grupo | Curva (progreso) | Radio aprox. | Lado exterior | Progresos de los conos |
| --- | --- | ---: | --- | --- |
| `CONE-G1` | S01, primera chicane | 367 | derecho | 5 331,9 / 5 357,9 / 5 383,9 |
| `CONE-G2` | salida de S09 hacia S10 | 474 | izquierdo | 36 079,9 / 36 105,9 / 36 131,9 |
| `CONE-G3` | S07, chicane de enlace | 580 | derecho | 26 103,8 / 26 129,8 / 26 155,8 |

Cada grupo tiene 3 conos separados 26 unidades de arco. El centro queda a 135,5 del eje: 20 unidades
de césped desde el borde exterior del piano. El grupo candidato de S04 se descarta automáticamente
porque solapa `GS-S04-CURVE`.

## Capturas

- `initial-cone-g1/g2/g3-{800x600,1280x720}.png`: los tres grupos en su estado inicial con terreno,
  pianos, paneles y gradas de producción.
- `first-impact-airborne-{800x600,1280x720}.png`: primer choque con los conos en vuelo sobre su
  sombra.
- `second-impact-rolling-{800x600,1280x720}.png`: segundo choque con el cono rodando.
- `stage1-initial|airborne|rolling-{800x600,1280x720}.png`: Stage 1 real con HUD, cámara y renderers
  de producción.
- `cones.log`: estados, velocidades, altura, caso a 200 km/h y comparación coche-cono frente a
  coche-grada.

## Extracto de `cones.log`

```text
Groups: 9 cones in 3 groups
Track revision: practice-track-monza-v6

First impact from Stage1Session fixed step 1/120 s
  cone=CONE-G1-2 state=AIRBORNE height=37.058327 horizontalSpeed=302.35226 carSpeed=553.04565

Second impact
  state=ROLLING horizontalSpeed=258.25 spin=890.95135 carSpeed=397.47003

200 km/h approach (909 world units/s)
  state=AIRBORNE height=2.9333334 stepsToImpact<=40; no tunnelling

Speed after a 900 u/s impact (production solver)
  grandstand=180.0
  cone=898.0667
```

El coche conserva ≈98 % de su velocidad en el paso de impacto contra el cono y la pierde de forma
drástica contra una grada; la diferencia es la respuesta ligera buscada. El cono recibe el impulso,
vuela con altura visual y sombra independiente, aterriza, y un segundo golpe lo rueda hasta reposo.

## Verificación reproducible

```bash
mvn -B clean compile
mvn -B test
./scripts/capture_ove104_evidence.sh
java scripts/generate_cone_sprite_sheet.java   # solo si se regenera el atlas
```

Resultados de esta revisión:

- `mvn -B clean compile`: BUILD SUCCESS (ver `mvn-clean-compile.log`).
- `mvn -B test`: 550 tests, 0 failures, 0 errors (ver `mvn-test.log`).
- `./scripts/capture_ove104_evidence.sh`: 16 capturas PNG + `cones.log`, GL real Apple M1.
- Pruebas nuevas: `DynamicCollisionSolverTest`, `PracticeTrackConesTest`,
  `ConeAtlasTest`, `ConeSpriteSheetTest`, `ConeRendererTest`, `Stage1ConeIntegrationTest`.
  Se actualizan las expectativas de identidad v6 y la conservación de v5 en persistencia.

## Recursos

`ConeRenderer` es dueño del `ConeSpriteSheet`, de una textura de sombra suave y de su
`SpriteBatch`; `Stage1Screen` lo crea una vez, lo dibuja tras las gradas y antes de efectos/coche, y
lo dispone en `disposeExtra()`. `ConeSpriteSheet` libera su única textura. `ConeRendererTest` cubre
culling, dispose idempotente y fallo controlado al renderizar después de disponer. No se crean
texturas, pixmaps, listas ni snapshots en `render()`.
