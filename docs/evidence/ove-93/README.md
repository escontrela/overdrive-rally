# OVE-93 — Gradas vacías rectas/curvas y colisiones sólidas

Evidencia real generada con `scripts/capture_ove93_evidence.sh` sobre la rama de OVE-93,
HEAD de partida `bac48c0` (OVE-87 / PR #15). Las capturas usan los renderers de producción y un
contexto OpenGL real (Apple M1, GL 2.1 Metal); no son composiciones ni imágenes de referencia.

## Qué se ha implementado

- `domain.collision`: geometría convexa pura, material, contrato `TrackObstacle`/`StaticObstacle` y
  `CollisionSolver` genérico.
- `domain.track`: `StraightGrandstand`, `CurvedGrandstand` y `PracticeTrackGrandstands`. Recta y
  curva comparten dimensiones, bounds y piezas convexas entre render y colisión. La recta principal
  S00 lleva tres grupos separados; S08 y las dos curvas se conservan. El ajuste visual posterior del
  PO escala todos los módulos ~11–12 % (S00 290 × 100, S08 580 × 100, curvas 56° y 100 de
  profundidad) sin reducir sus márgenes de césped.
- `Stage1Session`: resolución dentro del paso fijo 1/120, antes del snapshot y del cronometraje,
  con path resuelto por segmentos y sincronización visual tras impacto.
- `GrandstandRenderer`: meshes cacheados en chunks, filas/ asientos vacíos, pasillos, bordes,
  culling y blending restaurado; sin texturas ni personas.
- `TrackDefinition`: `obstacles()`/`grandstands()`, lista vacía compatible e identidad
  `practice-track-monza-v5`.

No se ha cambiado el eje, el ancho 194, el tuning libre, la cámara, el HUD flotante ni el
cronometraje.

### Identidad de trazado

El cambio de tamaño de las gradas altera las huellas sólidas y, con ellas, el espacio recuperable y
la dificultad. Por eso la identidad activa sube de `practice-track-monza-v4` a
`practice-track-monza-v5`: los récords antiguos de obstáculos de tamaño previo no se mezclan con la
geometría nueva. Los ficheros `practice-track-monza-v4.hof.tsv`, `practice-track-monza-v3.hof.tsv` y
`practice-track-monza-v2.hof.tsv` se conservan intactos; no se migran, no se borran y no se leen desde
el juego activo.

## Tabla de módulos

| id | tramo | progreso | lado | footprint | margen |
| --- | --- | ---: | --- | --- | ---: |
| `GS-S00-A` | S00 recta principal | 680 | exterior sur | rectángulo 290 × 100 | 90 |
| `GS-S00-B` | S00 recta principal | 1 060 | exterior sur | rectángulo 290 × 100 | 90 |
| `GS-S00-C` | S00 recta principal | 1 440 | exterior sur | rectángulo 290 × 100 | 90 |
| `GS-S08-A` | S08 recta de retorno | 30 500 | exterior norte | rectángulo 580 × 100 | 90 |
| `GS-S04-CURVE` | S04 curva superior izquierda | 16 800 | exterior | anillo 1 140,6→1 240,6, 56° | 80 |
| `GS-S09-CURVE` | S09 U derecha | 35 000 | exterior este | anillo 1 174,6→1 274,6, 56° | 140 |

Todas tienen 6 filas y 5 pasillos. Los tres grupos de S00 ocupan 1 050 unidades de ancho con 90 de
césped entre ellos y caben completos en la vista más lejana real (1100 × 825 unidades de mundo a
800 × 600), con margen de 20 unidades a cada lado. `PracticeTrackGrandstands` valida cada vértice,
punto medio de arista y centroide contra asfalto/piano de toda la pista, con al menos 30 unidades
extra. Las pruebas comprueban además separación entre módulos, ausencia de barrera continua,
distancia a paneles 150/100/50, spawn, meta, checkpoints, unicidad de ids, determinismo y
visibilidad conjunta en la panorámica.

## Ajuste visual posterior del PO

Los tres grupos de S00 se venían como módulos demasiado pequeños. Se escalaron un 11,5 % en
longitud (260 → 290) y la profundidad compartida un 11,1 % (90 → 100). Para que el conjunto de tres
grupos siguiera entrando en la vista real `ULTRA_LEJANA` de 800 × 600 (1100 × 825 unidades de
mundo) con 20 unidades de margen a cada lado, el hueco de césped bajó solo de 100 a 90: el ancho
total pasa de 980 a 1 050 y el hueco sigue midiendo ≈65 px en ambas resoluciones.

Se evaluó la escala proporcional del resto: S08 pasó de 520 a 580 y las curvas de 50° a 56° con la
misma profundidad de 100. El sondeo conservador contra toda la calzada/piano confirma que siguen
despejadas, sin solaparse entre sí, sin cubrir paneles y sin acercarse a spawn, meta ni puertas.
Los márgenes laterales de 90 (S00/S08), 80 (S04) y 140 (S09) no cambian porque el borde interior se
calcula con la misma distancia al piano. No se tocaron eje, ruta, ancho, cámara, HUD, cronometraje
ni física de conducción; la colisión sigue derivándose de los mismos `Grandstand` autoritativos.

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
  stand=GS-S00-B approachFaceY=-4255.0 final=(1748.0, -4222.0835) speed=135.69124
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
- `mvn -B test`: 504 tests, 0 failures, 0 errors.
- `./scripts/capture_ove93_evidence.sh`: 28 capturas + `collisions.log`, GL real Apple M1.
- Pruebas nuevas: `CollisionSolverTest` (12 casos, incluido marcha atrás y muro fino a 200 km/h),
  `ConvexPolygonTest`, `GrandstandTest`, `PracticeTrackGrandstandsTest`,
  `MainStraightGrandstandPanoramaTest`, `GrandstandRendererTest`,
  `Stage1CollisionIntegrationTest`. La prueba de gradas incluye el ajuste visual del PO (rango
  290–300, profundidad compartida, escala proporcional de S08/curvas y márgenes intactos).

El choque frontal real contra `GS-S00-B` termina fuera del footprint (centro y `-4222,08`, borde
de aproximación `-4255,0`) y conserva un rebote medible; el caso de muro fino a 909 unidades/s
detecta el impacto y no lo atraviesa.
