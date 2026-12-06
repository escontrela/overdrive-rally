# OVE-93 — Gradas vacías rectas/curvas y colisiones sólidas

Evidencia real generada con `scripts/capture_ove93_evidence.sh` sobre la rama de OVE-93,
HEAD de partida `bac48c0` (OVE-87 / PR #15). Las capturas usan los renderers de producción y un
contexto OpenGL real (Apple M1, GL 2.1 Metal); no son composiciones ni imágenes de referencia.

## Qué se ha implementado

- `domain.collision`: geometría convexa pura, material, contrato `TrackObstacle`/`StaticObstacle` y
  `CollisionSolver` genérico.
- `domain.track`: `StraightGrandstand`, `CurvedGrandstand` y `PracticeTrackGrandstands`. Recta y
  curva comparten dimensiones, bounds y piezas convexas entre render y colisión. La recta principal
  S00 lleva tres grupos compactos y separados; S08 y las dos curvas se conservan.
- `Stage1Session`: resolución dentro del paso fijo 1/120, antes del snapshot y del cronometraje,
  con path resuelto por segmentos y sincronización visual tras impacto.
- `GrandstandRenderer`: meshes cacheados en chunks, filas/ asientos vacíos, pasillos, bordes,
  culling y blending restaurado; sin texturas ni personas.
- `TrackDefinition`: `obstacles()`/`grandstands()`, lista vacía compatible e identidad
  `practice-track-monza-v4`.

No se ha cambiado el eje, el ancho 194, el tuning libre, la cámara, el HUD flotante ni el
cronometraje.

## Tabla de módulos

| id | tramo | progreso | lado | footprint | margen |
| --- | --- | ---: | --- | --- | ---: |
| `GS-S00-A` | S00 recta principal | 680 | exterior sur | rectángulo 260 × 90 | 90 |
| `GS-S00-B` | S00 recta principal | 1 040 | exterior sur | rectángulo 260 × 90 | 90 |
| `GS-S00-C` | S00 recta principal | 1 400 | exterior sur | rectángulo 260 × 90 | 90 |
| `GS-S08-A` | S08 recta de retorno | 30 500 | exterior norte | rectángulo 520 × 90 | 90 |
| `GS-S04-CURVE` | S04 curva superior izquierda | 16 800 | exterior | anillo 1 140,6→1 230,6, 50° | 80 |
| `GS-S09-CURVE` | S09 U derecha | 35 000 | exterior este | anillo 1 174,6→1 264,6, 50° | 140 |

Todas tienen 6 filas y 5 pasillos. Los tres grupos de S00 ocupan 980 unidades de ancho con 100 de
césped entre ellos y caben completos en la vista más lejana real (1100 × 825 unidades de mundo a
800 × 600). `PracticeTrackGrandstands` valida cada vértice, punto medio de arista y centroide contra
asfalto/piano de toda la pista, con al menos 30 unidades extra. Las pruebas comprueban además
separación entre módulos, ausencia de barrera continua, distancia a paneles 150/100/50, spawn, meta,
checkpoints, unicidad de ids, determinismo y visibilidad conjunta en la panorámica.

## Capturas

- `panorama-s00-three-groups-{800x600,1280x720}.png`: **captura de aceptación del PO**. Cámara real
  de presentación en `ULTRA_LEJANA` centrada en los tres grupos de S00, renderers de producción y
  Astra. Se ven los tres módulos separados a la vez, sin HUD encima.
- `world-gs-s00-b-{cercana,media,lejana,ultra_lejana}-{800x600,1280x720}.png`: recta con el
  renderer de producción y Astra, cuatro zooms y dos resoluciones.
- `world-gs-s04-curve-{cercana,media,lejana,ultra_lejana}-{800x600,1280x720}.png`: curva con
  filas concéntricas, pasillos radiales y bordes.
- `stage1-gs-s00-b-{cercana,ultra_lejana}-{800x600,1280x720}.png` y
  `stage1-gs-s04-curve-{cercana,ultra_lejana}-{800x600,1280x720}.png`: Stage 1 real, con HUD
  flotante sobre el mundo.
- `crash-frontal-grandstand-{800x600,1280x720}.png`: coche en el primer rebote resuelto contra
  `GS-S00-B`, aproximándose a 909 unidades/s (200 km/h).
- `collisions.log`: casos frontal, oblicuo, esquina, muro fino a máxima velocidad y choque real
  desde `Stage1Session`.

## Extracto de `collisions.log`

```text
frontal
  pose=(-28.409903, 0.0) heading=90.0
  velocity=(-180.0, 0.0) speed=180.0
  contacts=1 iterations=1
    front-wall normal=(-1.0, 0.0) penetration=4.8446655E-4 t=0.26666936

oblique
  pose=(-12.587835, 11.211189) heading=45.0
  velocity=(-180.0, 360.0) speed=402.49225
  contacts=1 iterations=1
    front-wall normal=(-1.0, 0.0) penetration=2.1362305E-4 t=0.706311

corner
  pose=(12.99, -2.0100002) heading=0.0
  velocity=(0.0, 0.0) speed=0.0
  contacts=2 iterations=2

max-speed-thin-wall
  pose=(-28.039999, 0.0) heading=90.0
  velocity=(-181.8, 0.0) speed=181.8
  contacts=1 iterations=1

Production Stage1Session crash into the straight grandstand:
  stand=GS-S00-B approachFaceY=-4255.0 final=(1768.0, -4222.0835) speed=135.69124
  result: first resolved bounce captured; car front stayed outside the stand
```

## Verificación reproducible

```bash
mvn -B clean compile
mvn -B test
./scripts/capture_ove93_evidence.sh
```

Resultados observados en esta implementación:

- `mvn -B clean compile`: BUILD SUCCESS.
- `mvn -B test`: 503 tests, 0 failures, 0 errors.
- `./scripts/capture_ove93_evidence.sh`: 28 capturas + `collisions.log`, GL real Apple M1.
- Pruebas nuevas: `CollisionSolverTest` (12 casos, incluido marcha atrás y muro fino a 200 km/h),
  `ConvexPolygonTest`, `GrandstandTest`, `PracticeTrackGrandstandsTest`,
  `MainStraightGrandstandPanoramaTest`, `GrandstandRendererTest`,
  `Stage1CollisionIntegrationTest`.

El choque frontal real contra `GS-S00-B` termina fuera del footprint (centro y `-4222,08`, borde
de aproximación `-4255,0`) y conserva un rebote medible; el caso de muro fino a 909 unidades/s
detecta el impacto y no lo atraviesa.
