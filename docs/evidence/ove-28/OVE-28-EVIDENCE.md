# OVE-28 — Penalización y marcas de hierba

## Implementación

- `DrivingTuning.GRASS_COAST_RESISTANCE`: **130 → 240 U/S²**.
- `DrivingTuning.GRASS_ENGINE_SPEED_LIMIT`: **420 U/S** a fracción de hierba 1.
- `SurfaceSampler` conserva la geometría autoritativa y expone, sin arrays por actualización, la
  fracción de ruedas en asfalto, máscara de contactos de hierba y límite de motor suavizado.
- `Astra.advance(...)` acepta el límite de motor de superficie: con W mantenido, si la velocidad
  supera el límite de hierba disipa hacia él; no invierte velocidad.
- `GrassTrail` separa:
  - motas persistentes, fijas en mundo, máximo 512 por sesión; al llenar el pool deja de añadir;
  - partículas volátiles, máximo 96, con dispersión determinista y vida 0,55 s.
- `AstraGrassEffect` reutiliza el `ShapeRenderer` de Stage 1 y dibuja después del terreno y antes de
  Astra. No crea recursos GL ni objetos por frame.
- `Stage1Session` limpia la superficie al crear la sesión; `Stage1Screen.hide()/disposeExtra()` limpia
  la estela al salir.

## Pruebas

`GrassTrailTest` cubre emisión por contacto/movimiento, cese, expiración volátil, persistencia,
límite, saltos sin puente, reset y entradas no finitas. `SurfaceSamplerTest` cubre máscara parcial,
límite de motor y mezcla. `AstraAdvanceTest` verifica que W mantenido en hierba disipa hacia 420 U/S.
`GrassTrailFrameRateTest` ejecuta la misma secuencia temporal a 30/60/120 FPS: asfalto, contacto
parcial, hierba completa, retorno parcial, asfalto y reposo. Compara posición/velocidad del coche,
empareja motas por proximidad y verifica que las partículas desaparecen tras más de 0,55 s reales
mientras las motas persistentes sobreviven.

Resultados finales:

```text
mvn clean compile: BUILD SUCCESS
mvn test: 320 tests, 0 failures, 0 errors — BUILD SUCCESS
```

### Comprobación reproducible 30/60/120 FPS

La prueba usa una duración común de **2,5 s**, las mismas fases/acciones y una trayectoria de contacto
determinista. Tolerancias documentadas en el test:

- posición y velocidad final: `1e-4` U/U/S;
- conteo de motas: máximo **8** de diferencia por fase de muestreo;
- posición de cada mota, emparejada por cercanía: máximo **12,5 U** (`MOTE_SPACING + 0,5`);
- expiración: vida `0,55 s` más `0,2 s`, con partículas `0` y motas persistentes intactas.

Salida de `mvn -Dtest=GrassTrailFrameRateTest -Dsurefire.useFile=false test`:

```text
OVE28_FPS fps=30 car=(450.00,0.00) speed=140.00 motes=143 particlesAfterExpiry=0 motesAfterExpiry=143
OVE28_FPS fps=60 car=(450.00,0.00) speed=140.00 motes=147 particlesAfterExpiry=0 motesAfterExpiry=147
OVE28_FPS fps=120 car=(450.00,0.00) speed=140.00 motes=150 particlesAfterExpiry=0 motesAfterExpiry=150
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

La diferencia entre la lectura HUD redondeada y el log bruto se debe al momento de captura del frame.
La revisión visual final de legibilidad y sensación queda para TL/PO; no se declara smoke físico de
teclado/foco.
