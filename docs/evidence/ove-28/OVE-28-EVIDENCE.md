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

Resultados finales:

```text
mvn clean compile: BUILD SUCCESS
mvn test: 320 tests, 0 failures, 0 errors — BUILD SUCCESS
```

## Evidencia dinámica GL offscreen

Arnés: `Ove28GrassHarness.java`, FBO 800×600, 60 FPS, teclado W guionizado. Es **harness/offscreen**;
no es una captura real de ventana ni acredita smoke físico de escritorio.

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

La diferencia entre la lectura HUD redondeada y el log bruto se debe al momento de captura del frame.
La revisión visual final de legibilidad y sensación queda para TL/PO; no se declara smoke físico de
teclado/foco.
