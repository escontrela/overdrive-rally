# OVE-28 — Penalización y marcas de hierba

> **Actualización OVE-103:** el pool persistente descrito abajo como 512 marcas sin reciclaje queda
> sustituido por un anillo preasignado de 2560 slots, TTL individual de 5 s, fade final de 0,5 s y
> recambio desde el high-water de 2304. La evidencia de la corrección está en
> [`docs/evidence/ove-103/OVE-103-EVIDENCE.md`](../ove-103/OVE-103-EVIDENCE.md).

## Implementación

- `DrivingTuning.GRASS_COAST_RESISTANCE`: **130 → 240 U/S²**.
- `DrivingTuning.GRASS_ENGINE_SPEED_LIMIT`: **420 U/S** a fracción de hierba 1.
- `SurfaceSampler` conserva la geometría autoritativa y expone, sin arrays por actualización, la
  fracción de ruedas en asfalto, máscara de contactos de hierba y límite de motor suavizado.
- `Astra.advance(...)` acepta el límite de motor de superficie: con W mantenido, si la velocidad
  supera el límite de hierba disipa hacia él; no invierte velocidad.
- `GrassTrail` separa:
  - motas persistentes, fijas en mundo, en un anillo preasignado de 2560 slots con TTL de 5 s,
    fade final de 0,5 s y recambio de la más antigua desde el high-water de 2304 (OVE-103);
  - partículas volátiles, máximo 96, con dispersión determinista y vida 0,55 s.
- `AstraGrassEffect` reutiliza el `ShapeRenderer` de Stage 1 y dibuja después del terreno y antes de
  Astra. No crea recursos GL ni objetos por frame.
- `Stage1Session` limpia la superficie al crear la sesión; `Stage1Screen.hide()/disposeExtra()` limpia
  la estela al salir.

## Pruebas

`GrassTrailTest` cubre emisión por contacto/movimiento, cese, expiración volátil, persistencia,
límite, saltos sin puente, reset y entradas no finitas. `SurfaceSamplerTest` cubre máscara parcial,
límite de motor y mezcla. `AstraAdvanceTest` verifica que W mantenido en hierba disipa hacia 420 U/S.
`GrassTrailFrameRateTest` ejecuta la misma secuencia temporal sobre un `Stage1Session` real a
30/60/120 FPS: 3 s de aceleración por asfalto, 1 s de frenada+giro hacia hierba y 1 s de
aceleración+giro de retorno. Usa el `Astra` inicial en el straight derecho de
`OvalTrack.FIRST_CIRCUIT`; después no inyecta posición, velocidad, rumbo ni máscara. `GrassTrail`
recibe únicamente el `visualSnapshot()` y `grassMask()` observados desde la sesión y el
`SurfaceSampler`/`TrackSurface` autoritativos. Compara posición/velocidad del coche, empareja motas
por proximidad y verifica que las partículas desaparecen tras más de 0,55 s reales mientras las
motas persistentes sobreviven.

Resultados finales:

```text
mvn clean compile: BUILD SUCCESS
mvn test: 321 tests, 0 failures, 0 errors — BUILD SUCCESS
```

### Comprobación reproducible 30/60/120 FPS

La prueba usa una duración común de **5 s** y las mismas acciones temporales. La ruta observada cruza
las máscaras asfalto `0`, parcial y hierba completa `15`, y vuelve a máscara asfalto antes del final.
Tolerancias documentadas en el test:

- posición final del coche: `3 U` por eje;
- velocidad final: `3 U/S`;
- conteo de motas: máximo **8** de diferencia por fase de muestreo;
- posición de cada mota, emparejada por cercanía: máximo **12,5 U** (`MOTE_SPACING + 0,5`);
- expiración: vida `0,55 s` más `0,2 s`, con partículas `0` y motas persistentes intactas.

Salida de `mvn -Dtest=GrassTrailFrameRateTest -Dsurefire.useFile=false test`:

```text
OVE28_FPS fps=30 car=(197.07,1346.29) speed=219.05 motes=81 particlesAfterExpiry=0 motesAfterExpiry=81
OVE28_FPS fps=60 car=(197.07,1346.29) speed=219.05 motes=83 particlesAfterExpiry=0 motesAfterExpiry=83
OVE28_FPS fps=120 car=(197.07,1346.29) speed=219.05 motes=83 particlesAfterExpiry=0 motesAfterExpiry=83
BUILD SUCCESS
```

## Evidencia dinámica GL offscreen

Arnés: `Ove28GrassHarness.java`, FBO 800×600, ejecuta `screen.render(1/fps)` a **30, 60 y 120 FPS**
con W guionizado y dos segundos por fase. Es **harness/offscreen**; no es una captura real de ventana
ni acredita smoke físico de escritorio.

Secuencia desde 650 U/S:

| Captura | Contactos | Velocidad observada | Evidencia |
| --- | --- | ---: | --- |
| `grass-partial.png` | máscara 10, fracción asfalto 0,5 | 585,8 U/S | dos ruedas sobre hierba; marcas junto al borde |
| `grass-full.png` | máscara 15, fracción asfalto 0,0 | 420,0 U/S | límite completo; cuatro líneas de motas/partículas |
| `grass-return-partial.png` | máscara 10, fracción asfalto 0,5 | 588,0 U/S | retorno; marcas antiguas permanecen fijas detrás |

Salida del arnés:

```text
grass-partial speed=584.4595 mask=10 asphaltFraction=0.5
grass-full speed=420.00668 mask=15 asphaltFraction=0.0
grass-return-partial speed=586.7047 mask=10 asphaltFraction=0.5
OVE28_GRASS_QA_DONE docs/evidence/ove-28/captures
```

Salida adicional del arnés multi-FPS (conteos de la pantalla real):

```text
fps=30 phase=grass-partial x=520.0 y=1036.605 speed=588.3421 mask=10 asphaltFraction=0.5 motes=164 particles=32
fps=30 phase=grass-full x=800.0 y=879.2842 speed=420.00778 mask=15 asphaltFraction=0.0 motes=480 particles=80
fps=30 phase=grass-return-partial x=520.0 y=1022.80994 speed=589.9804 mask=10 asphaltFraction=0.5 motes=512 particles=36
fps=60 phase=grass-partial x=520.0 y=1036.605 speed=588.3421 mask=10 asphaltFraction=0.5 motes=169 particles=33
fps=60 phase=grass-full x=800.0 y=878.9484 speed=420.00757 mask=15 asphaltFraction=0.0 motes=490 particles=76
fps=60 phase=grass-return-partial x=520.0 y=1022.8099 speed=589.9804 mask=10 asphaltFraction=0.5 motes=512 particles=33
fps=120 phase=grass-partial x=520.0 y=1036.605 speed=588.3421 mask=10 asphaltFraction=0.5 motes=171 particles=35
fps=120 phase=grass-full x=800.0 y=879.2842 speed=420.00778 mask=15 asphaltFraction=0.0 motes=491 particles=76
fps=120 phase=grass-return-partial x=520.0 y=1022.80994 speed=589.9804 mask=10 asphaltFraction=0.5 motes=512 particles=35
```

Las capturas PNG versionadas en `captures/` siguen correspondiendo a la ejecución visual GL de 60 FPS;
la ejecución multi-FPS se conserva como salida numérica del harness y no se presenta como captura
física ni como evaluación PO.

La diferencia entre las capturas GL controladas y la prueba dinámica es intencional: el arnés visual
coloca el coche en contactos concretos para mostrar marcas y legibilidad, mientras que la prueba
anterior es la que acredita la transición física real con acciones y paso fijo. Ninguna sustituye el
smoke físico de teclado/foco ni la revisión final de sensación TL/PO.
