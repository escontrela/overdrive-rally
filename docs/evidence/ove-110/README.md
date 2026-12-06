# OVE-110 — Pájaros ambientales y sombra proyectada reutilizable

Evidencia real generada con `scripts/capture_ove110_evidence.sh` desde la rama
`escontrela/ove-87-ensanchar-el-practice-track-un-coche-y` (PR #15). Las capturas usan los
renderers de producción y un contexto OpenGL real (Apple M1, GL 2.1 Metal); no son composiciones.

## Qué se ha implementado

- `domain.ambient`: configuración (`BirdConfig`), animación determinista (`BirdAnimation`), vuelo
  mutable (`BirdFlight`), planificador (`AmbientBirdFlock`), vista (`BirdSnapshot`) y atlas
  (`BirdSpriteSheet`). Máximo un pájaro, sin ráfagas, misma semilla → mismo vuelo, pausa congelada
  y reset que descarta el vuelo y rebobina el planificador.
- Política por defecto: primer vuelo a los 10–16 s y huecos de 26–42 s después de cada aterrizaje;
  altura visual 130–170, velocidad 170–210, distancia 1 150 y aleteo 1,5 Hz. En 120 s de
  simulación se observan 3 vuelos separados (ver `birds.log`), suficiente para una sesión normal.
- `BirdSpriteSheet` original 512×128 RGBA con cuatro celdas de 128×128: alas extendidas, batida
  descendente, plegadas y batida ascendente. El generador es
  `scripts/generate_bird_sprite_sheet.java`; no hay sombra horneada ni fondo opaco.
- `infrastructure.gdx.scenery.ProjectedShadowRenderer` genérico: recibe posición de suelo, altura y
  footprint, y ajusta tamaño, desplazamiento en la dirección de luz y opacidad. `ConeRenderer` lo
  reutiliza para los conos y `BirdRenderer` para el pájaro; no queda lógica de sombra duplicada.
- `BirdRenderer` separa el pase de sombra (antes del coche) del sprite elevado (después del coche),
  con culling, blending restaurado y dispose idempotente. El pájaro se dibuja en `y + height`, por
  encima de Astra, mientras la sombra permanece en el suelo.
- `Stage1Session` avanza el ambiente en el mismo paso fijo 1/120, después de coche y conos, leyendo
  solo la posición actual de Astra como foco. No toca física, colisiones, cronómetro, puertas, HUD,
  minimapa, audio, cámara, geometría ni tuning.

No se cambian eje, ancho 194, paneles, pianos, gradas, conos, spawn, meta/checkpoints, HUD,
cronómetro, minimapa, audio, cámara ni tuning del coche.

## Capturas (800×600 y 1280×720)

- `stage1-bird-flap-0-{800x600,1280x720}.png`: Stage 1 real con HUD, pájaro con alas extendidas y
  su sombra en el suelo.
- `stage1-bird-flap-1-{800x600,1280x720}.png`: batida descendente.
- `stage1-bird-flap-2-{800x600,1280x720}.png`: alas plegadas.
- `world-bird-shadow-{800x600,1280x720}.png`: primer plano de mundo con terreno, pianos, paneles,
  gradas, conos, coche, pájaro elevado y sombra proyectada.
- `birds.log`: planificador determinista, vuelos en 120 s, lifecycle de pausa/reset, alturas y
  valores de proyección de sombra para pájaro y cono.

## Extracto de `birds.log`

```text
Default config: firstDelay=10.000..16.000s gap=26.000..42.000s height=130.000..170.000
speed=170.000..210.000 distance=1150.000 flap=1.500Hz
  launch#1 t=13.117s heading=157.956 height=144.210 ground=(-140.130,563.609)
  landing t=19.858s
  launch#2 t=53.325s heading=83.365 height=140.824 ground=(-558.378,-176.214)
  landing t=58.942s
  launch#3 t=96.017s heading=244.970 height=147.406 ground=(567.651,143.369)
  landing t=102.050s
  launches in 120s of simulation: 3 (one at a time)
Lifecycle: activeBeforePause=true pauseFroze=true resumeContinued=true resetCleared=true

Generic shadow projection (same ProjectedShadowRenderer for cones and bird)
  bird h=0.000 size=20.020 offset=(2.000,-1.500) alpha=0.620
  bird h=75.000 size=26.770 offset=(14.000,-10.500) alpha=0.535
  bird h=150.000 size=33.520 offset=(26.000,-19.500) alpha=0.451
  bird h=170.000 size=35.320 offset=(29.200,-21.900) alpha=0.428
  cone h=40 size=17.300 offset=(1.500,-1.500) alpha=0.235
```

## Verificación reproducible

```bash
mvn -B clean compile
mvn -B test
./scripts/capture_ove110_evidence.sh
java scripts/generate_bird_sprite_sheet.java   # solo si se regenera el atlas
```

Resultados de esta revisión:

- `mvn -B clean compile`: BUILD SUCCESS (ver `mvn-clean-compile.log`).
- `mvn -B test`: 571 tests, 0 failures, 0 errors (ver `mvn-test.log`).
- `./scripts/capture_ove110_evidence.sh`: 8 capturas PNG + `birds.log`, GL real Apple M1.
- Pruebas nuevas: `AmbientBirdFlockTest`, `BirdAnimationTest`, `BirdAtlasTest`,
  `BirdSpriteSheetTest`, `ProjectedShadowStyleTest`, `ProjectedShadowRendererTest`,
  `BirdRendererTest`, `Stage1BirdIntegrationTest`. La integración compara una sesión con pájaro
  activo contra otra desactivada durante un impacto contra un cono y exige coche, conos, cronómetro,
  vueltas y transmisión idénticos.

## Recursos

`BirdRenderer` es dueño del `BirdSpriteSheet`, de su `SpriteBatch` y de su
`ProjectedShadowRenderer`; `Stage1Screen` lo crea una vez, dibuja la sombra antes del coche y el
sprite después, y lo libera en `disposeExtra()`. `ProjectedShadowRenderer` posee su textura suave y
su batch, guarda/restaura blending y se libera una sola vez. `BirdSpriteSheet` libera su única
textura. No se crean texturas, pixmaps, listas, snapshots ni objetos por frame.
