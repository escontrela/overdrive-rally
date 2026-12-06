# OVE-110 — Pájaros ambientales y sombra proyectada reutilizable

Evidencia real generada con `scripts/capture_ove110_evidence.sh` desde la rama
`escontrela/ove-87-ensanchar-el-practice-track-un-coche-y` (PR #15). Las capturas usan la pantalla
de Stage 1, la cámara de seguimiento, el HUD y los renderers de producción con un contexto OpenGL
real (Apple M1, GL 2.1 Metal); no son composiciones.

## Corrección tras la prueba del usuario

El diagnóstico encontró dos causas de que el pájaro no se viera:

1. El vuelo se anclaba a la posición del coche **en el momento del lanzamiento** y luego avanzaba en
   coordenadas de mundo absolutas. Como la cámara sigue al coche, el pájaro quedaba atrás en pocos
   segundos y el cruce ocurría fuera del viewport activo.
2. La cadencia anterior (primer vuelo a 10–16 s y huecos de 26–42 s) hacía fácil perderse el único
   vuelo de una sesión corta.

Ahora el foco del vuelo se refresca con la **posición viva del coche en cada paso fijo**. La cámara
de seguimiento mantiene el coche dentro de su zona segura, así que el cruce atraviesa el viewport
actual aunque el coche se desplace; no queda anclado a una posición vieja. La cadencia es mucho más
corta: primer vuelo a 1–2,5 s y huecos de 6–10 s tras cada aterrizaje. Sigue habiendo **como máximo
un pájaro**, sin ráfagas, y el planificador solo depende del tiempo de simulación, no de la longitud
ni del progreso del circuito.

## Qué se mantiene

- `domain.ambient`: `BirdConfig`, `BirdAnimation`, `BirdFlight`, `AmbientBirdFlock`, `BirdSnapshot`
  y `BirdSpriteSheet`; sin dependencias de física, cronómetro, HUD, cámara ni reglas de pista.
- Pausa: congela el vuelo y lo reanuda en el mismo punto. Reset: descarta el vuelo y rebobina el
  planificador, igual que antes.
- `ProjectedShadowRenderer` genérico reutilizado por conos y pájaro; sin lógica de sombra duplicada.
- Orden de dibujo: sombra del pájaro en el pase de suelo, antes de efectos/coche; sprite elevado
  después del coche. La sombra permanece en el suelo y el pájaro se dibuja en `y + height`.
- Atlas original 512×128 RGBA con cuatro poses; no se cambia el arte ni el diseño.

## Capturas (800×600 y 1280×720)

Cada resolución ejecuta 45 s de conducción determinista con un piloto de centerline que mantiene el
coche en pista. Se capturan cuatro cruces consecutivos, uno por pose de ala:

- `live-crossing-1-{800x600,1280x720}.png`: alas extendidas (wing 0), coche en pista, pájaro por
  encima y sombra proyectada visible.
- `live-crossing-2-{800x600,1280x720}.png`: batida descendente (wing 1), ambos visibles.
- `live-crossing-3-{800x600,1280x720}.png`: alas plegadas (wing 2), ambos visibles.
- `live-crossing-4-{800x600,1280x720}.png`: batida ascendente (wing 3), ambos visibles.
- `birds.log`: cruces con tiempo, altura, distancia al coche, cámara, pose, sombra; resumen de
  vuelos con sprite y sombra visibles; cadencia; independencia de la longitud de pista; lifecycle.

## Extracto de `birds.log`

```text
Default config: firstDelay=1.000..2.500s gap=6.000..10.000s height=140.000..180.000
speed=280.000..340.000 distance=850.000 flap=1.600Hz
  capture 800x600 t=3.033s launch#1 wing=0 height=152.081 ... distToCar=102.107 ...
  capture 800x600 t=14.067s launch#2 wing=1 height=147.099 ... distToCar=110.831 ...
  capture 800x600 t=25.017s launch#3 wing=2 height=158.612 ... distToCar=147.064 ...
  capture 800x600 t=36.417s launch#4 wing=3 height=177.773 ... distToCar=95.509 ...
Live 800x600: flights=4 completedWithBothVisible=4 minInsideFrames=94 captures=4 (one bird at a time)
  launch#1 t=1.783s ...
  landing t=4.808s
  launch#2 t=12.675s ...
  landing t=15.233s
  launch#3 t=24.008s ...
  landing t=26.742s
  launch#4 t=35.333s ...
  launch#5 t=45.808s ...
  launch#6 t=57.450s ...
  launches in 60s of simulation: 6; moving-focus launches: 6; launch-count mismatches=0
Lifecycle: activeBeforePause=true pauseFroze=true resumeContinued=true resetCleared=true
```

`completedWithBothVisible=4` significa que los cuatro vuelos completados cruzaron el viewport con
sombra de suelo y sprite elevado visibles a la vez; `minInsideFrames=94` es el mínimo de frames
dentro del viewport para un vuelo.

## Verificación reproducible

```bash
mvn -B clean compile
mvn -B test
./scripts/capture_ove110_evidence.sh
java scripts/generate_bird_sprite_sheet.java   # solo si se regenera el atlas
```

Resultados de esta revisión:

- `mvn -B clean compile`: BUILD SUCCESS (ver `mvn-clean-compile.log`).
- `mvn -B test`: 574 tests, 0 failures, 0 errors (ver `mvn-test.log`).
- `./scripts/capture_ove110_evidence.sh`: 8 capturas PNG + `birds.log`, GL real Apple M1.
- Pruebas nuevas/actualizadas: `AmbientBirdFlockTest` (cruces repetidos en viewport y cadencia
  independiente del recorrido/longitud), `BirdViewportIntegrationTest` (cruces en todos los zooms
  con cámara de seguimiento y coche conduciendo), `BirdAnimationTest`, `BirdAtlasTest`,
  `BirdSpriteSheetTest`, `ProjectedShadowStyleTest`, `ProjectedShadowRendererTest`,
  `BirdRendererTest`, `Stage1BirdIntegrationTest`. `Stage1BirdIntegrationTest` compara una sesión
  con pájaro activo contra otra desactivada durante un impacto contra un cono y exige coche, conos,
  cronómetro, vueltas y transmisión idénticos.

## Recursos

`BirdRenderer` es dueño del `BirdSpriteSheet`, de su `SpriteBatch` y de su
`ProjectedShadowRenderer`; `Stage1Screen` lo crea una vez, dibuja la sombra antes del coche y el
sprite después, y lo libera en `disposeExtra()`. `ProjectedShadowRenderer` posee su textura suave y
su batch, guarda/restaura blending y se libera una sola vez. `BirdSpriteSheet` libera su única
textura. No se crean texturas, pixmaps, listas, snapshots ni objetos por frame.
