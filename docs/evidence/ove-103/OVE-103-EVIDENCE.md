# OVE-103 — Pool de marcas de hierba con recambio anticipado

Subtarea de OVE-28 dentro de OVE-14. Continúa el trabajo fusionado de OVE-28 sin reabrir una PR por
la hija. OVE-103 permanece **In Progress** hasta la revisión del Tech Lead.

## Problema corregido

El código fusionado de OVE-28 conservaba `MAX_PERSISTENT_MOTES = 512`, no tenía TTL y dejaba de
emitir al llenar el array. En recorridos largos las marcas recientes desaparecían aunque la estela
siguiera generándose.

## Implementación

`GrassTrail` usa ahora un anillo fijo y preasignado:

| Contrato | Valor |
| --- | --- |
| Capacidad | `2560` slots (`5 s × 120 FPS × 4 ruedas = 2400`, redondeado con margen) |
| High-water | `2304` slots (90 % de capacidad) |
| TTL por marca | `5,0 s` |
| Fade | lineal durante los últimos `0,5 s` |
| Partículas volátiles | sin cambios: `96` slots y `0,55 s` |
| Separación de marcas | sin cambios: `12 U` |
| Contactos | sin cambios: máscara real de `SurfaceSampler`, cuatro ruedas |
| Posición | sin cambios: coordenadas de mundo, sin seguir coche/cámara |

Decisiones:

- `moteHead` + `moteCount` describen el anillo. `mote(index)` traduce el índice lógico
  `0…moteCount()-1` (más antigua → más nueva) al índice físico, ocultando el wrap-around al renderer.
- Cada marca guarda su instante de nacimiento. La edad y el alpha se leen del reloj vivo de la
  pista; no se recorre todo el array cada frame para envejecer marcas.
- Al inicio de cada `update`, se liberan las marcas expiradas desde la cabeza. Si quedan slots
  expirados, se reutilizan antes de tocar marcas vivas.
- Al alcanzar el high-water, se libera la marca más antigua y se añade la nueva en la cola libre:
  coste O(1), sin `arraycopy`, compactación, asignaciones ni objetos GL por emisión/frame.
- El margen de 256 slots cubre ráfagas de hasta 16 emisiones por paso (4 ruedas × 4 marcas) sin
  llegar nunca al hard cap.
- `overwriteMote` reinicia posición, radio, instante de nacimiento y estado activo; el alpha nuevo
  parte de 1.
- `AstraGrassEffect` aplica `mote.alpha()` al color del pase GL existente. No se crean recursos.
- Física, partículas volátiles, contactos de rueda, separación por distancia y anclaje a mundo no se
  modificaron.

## Pruebas deterministas

Nueva `GrassTrailRingTest` (9 pruebas):

1. TTL de 5 s y fade únicamente en los últimos 0,5 s.
2. Slots expirados liberados antes de reciclar marcas vivas.
3. High-water: recambio de la más antigua antes de capacidad, conservando las nuevas.
4. Orden lógico más antigua → más nueva tras wrap-around.
5. Overwrite reinicia posición, edad, alpha y radio de rueda.
6. Emisión ≥ 3× capacidad: 7680 emisiones, conteo acotado y marcas recientes presentes.
7. `clear`/reentrada: libera slots, reinicia reloj y ancla una sesión nueva.
8. Ruta sintética estable a 30/60/120 FPS.
9. Configuración de anillo inválida rechazada.

También se actualizaron `GrassTrailTest` (emisión más allá del antiguo 512) y
`GrassTrailFrameRateTest` (TTL, marcas recientes tras expirar partículas y límite high-water).

## Verificación ejecutada

```text
$ mvn clean compile
BUILD SUCCESS
Compiling 84 source files with javac [debug target 22]

$ mvn test
Tests run: 461, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS

$ git diff --check
(exit 0, sin errores)
```

Salida focalizada de `mvn -Dtest=GrassTrailRingTest,GrassTrailFrameRateTest -Dsurefire.useFile=false test`:

```text
OVE103_FPS fps=30 motes=1084 newestY=7756,00 newestAge=0,000 oldestAge=4,967
OVE103_FPS fps=60 motes=1084 newestY=7768,00 newestAge=0,000 oldestAge=4,983
OVE103_FPS fps=120 motes=1084 newestY=7768,00 newestAge=0,008 oldestAge=4,992
Tests run: 9, Failures: 0, Errors: 0, Skipped: 0 -- GrassTrailRingTest
OVE28_FPS fps=30 car=(1613,20,-4107,45) speed=121,35 motes=259 oldestAge=2,467 particlesAfterExpiry=0 motesAfterExpiry=259 asphalt=true partial=true full=true return=true
OVE28_FPS fps=60 car=(1613,20,-4107,45) speed=121,35 motes=259 oldestAge=2,467 particlesAfterExpiry=0 motesAfterExpiry=259 asphalt=true partial=true full=true return=true
OVE28_FPS fps=120 car=(1613,20,-4107,45) speed=121,35 motes=261 oldestAge=2,475 particlesAfterExpiry=0 motesAfterExpiry=261 asphalt=true partial=true full=true return=true
Tests run: 1, Failures: 0, Errors: 0, Skipped: 0 -- GrassTrailFrameRateTest
```

La prueba de 3× capacidad usa las constantes de producción: 7680 emisiones con el high-water en 2304.
La prueba sintética a 30/60/120 FPS mantiene 1084 marcas activas y la marca más nueva a menos de
0,01 s, con todas las activas dentro del TTL de 5 s.

## Evidencia visual temporal (GL offscreen)

Arnés temporal: `src/test/java/.../infrastructure/gdx/screen/GrassPoolCapture.java`.
Script: `scripts/capture_ove103_grass_pool.sh`. Renderiza la pantalla de producción `Stage1Screen`
en un FBO de 1280×720 con una ruta guionizada que mantiene las cuatro ruedas sobre hierba. **No es un
smoke de escritorio ni valida la física**: la ruta se inyecta para poder recorrer durante 20 s a la
velocidad máxima real (650 U/S) y una fase de estrés a 1600 U/S que llena el high-water varias veces.

```text
OVE103_PHASE name=normal speed=650,0 duration=20,0 lateralSign=-1
OVE103_CAPTURE file=docs/evidence/ove-103/normal-t4s.png t=4,00 car=(207,8,-4190,8) speed=650,0 mask=15 asphalt=0,00 motes=864 particles=96 oldestAge=3,983 oldestAlpha=1,000 newestAge=0,000 newest=(237,2,-4177,8)
OVE103_CAPTURE file=docs/evidence/ove-103/normal-t10s.png t=10,00 car=(-3264,4,-3909,2) speed=650,0 mask=15 asphalt=0,00 motes=1048 particles=96 oldestAge=4,967 oldestAlpha=0,067 newestAge=0,000 newest=(-3257,3,-3884,5)
OVE103_CAPTURE file=docs/evidence/ove-103/normal-t20s.png t=20,00 car=(-6731,3,-106,0) speed=650,0 mask=15 asphalt=0,00 motes=1083 particles=96 oldestAge=4,983 oldestAlpha=0,033 newestAge=0,000 newest=(-6711,5,-124,0)
OVE103_PHASE name=stress speed=1600,0 duration=12,0 lateralSign=-1
OVE103_CAPTURE file=docs/evidence/ove-103/stress-t4s.png t=4,00 car=(-3191,7,-3839,8) speed=1600,0 mask=15 asphalt=0,00 motes=2092 particles=96 oldestAge=3,983 oldestAlpha=1,000 newestAge=0,000 newest=(-3182,6,-3813,1)
OVE103_CAPTURE file=docs/evidence/ove-103/stress-t8s.png t=8,00 car=(-6660,5,-298,5) speed=1600,0 mask=15 asphalt=0,00 motes=2304 particles=96 oldestAge=4,150 oldestAlpha=1,000 newestAge=0,000 newest=(-6637,8,-321,6)
OVE103_CAPTURE file=docs/evidence/ove-103/stress-t12s.png t=12,00 car=(-4939,3,3468,6) speed=1600,0 mask=15 asphalt=0,00 motes=2304 particles=96 oldestAge=4,067 oldestAlpha=1,000 newestAge=0,000 newest=(-4964,5,3486,9)
OVE103_GRASS_QA_DONE docs/evidence/ove-103 captures=6
```

Lectura de las capturas:

- `normal-t20s.png`: la estela sigue detrás de Astra tras 20 s; las marcas recientes están presentes.
- `normal-t10s.png`: se aprecia el fade de las marcas más antiguas (alpha 0,067) mientras las nuevas
  siguen oscuras.
- `stress-t8s.png` y `stress-t12s.png`: el conteo se estabiliza exactamente en 2304, se siguen
  creando marcas recientes y la más antigua sigue por debajo de 5 s (recambio por high-water).
- En todas las capturas `mask=15` y `asphaltFraction=0,00`: las cuatro ruedas están en hierba.

Artefactos:

```text
docs/evidence/ove-103/normal-t4s.png
docs/evidence/ove-103/normal-t10s.png
docs/evidence/ove-103/normal-t20s.png
docs/evidence/ove-103/stress-t4s.png
docs/evidence/ove-103/stress-t8s.png
docs/evidence/ove-103/stress-t12s.png
docs/evidence/ove-103/capture.log
```

Limitaciones: las capturas son offscreen y usan una ruta guionizada; no acreditan teclado/foco
físicos, sensación de conducción ni aprobación PO. La revisión visual final corresponde al Tech Lead.

## Entrega

- Rama de continuación: `escontrela/ove-28-continuation-ove-103`, creada desde `origin/main` en un
  worktree aislado; la rama/checkout OVE-99 no se tocó.
- SHA, PR de continuación y verificación posterior se registran en OVE-103/OVE-28 en Linear.
- No se abre PR por OVE-103 ni se fusiona nada. Estado pendiente de revisión Tech Lead.
