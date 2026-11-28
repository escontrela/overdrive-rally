# OVE-29 — Layout discreto del HUD de Stage 1

## Resultado

El HUD dejó de estar apilado sobre el centro de la carretera. La información se distribuye en
márgenes del viewport virtual 800×600:

- **Superior izquierda:** `Stage 1` y `CAMERA CERCANA/MEDIA/LEJANA`.
- **Superior derecha:** `PGUP / PGDN ZOOM` y controles compactos en dos líneas.
- **Inferior izquierda:** `SPEED <n.n> U/S`.
- **Inferior derecha:** `ESC TO EXIT`.

Se mantienen los textos semánticos, controles, unidades U/S, cámara del mundo independiente y HUD
con zoom 1. El centro jugable queda libre para Astra, carretera y meta.

## Cambios

- `src/main/java/com/davidpe/overdriverally/infrastructure/gdx/screen/Stage1HudLayout.java`
  - Anchors puros y deterministas para los siete bloques del HUD.
  - Márgenes laterales de 20 unidades virtuales.
- `src/main/java/com/davidpe/overdriverally/infrastructure/gdx/screen/ScreenBase.java`
  - Helpers `drawLeft`/`drawRight`, conservando la sombra existente y reutilizando `GlyphLayout`.
- `src/main/java/com/davidpe/overdriverally/infrastructure/gdx/screen/Stage1Screen.java`
  - Render del nuevo layout.
  - Buffers `StringBuilder` reutilizados para cámara y rapidez; no `String.format` por frame.
  - Sin recursos GL nuevos ni cambios de simulación, controles o cámara.

## Pruebas

`Stage1HudLayoutTest` cubre:

- anchors dentro de 800×600;
- separación superior/inferior y ausencia del centro jugable;
- alineación izquierda/derecha y orden vertical;
- FitViewport 800×600 y 1024×768;
- FitViewport 1280×720 y 1920×1080 con barras laterales y zoom HUD 1.

Resultados observables:

- `mvn compile`: **BUILD SUCCESS**.
- `mvn test`: **287 pruebas, 0 fallos, 0 errores — BUILD SUCCESS**.

## Evidencia visual

`Ove29HudHarness.java` renderiza el `Stage1Screen` real a FBO, sin ventana visible ni captura de
escritorio. Por tanto, las imágenes siguientes son explícitamente **evidencia GL offscreen/harness**:

- `screens/hud-4x3-800x600.png`: viewport útil 800×600.
- `screens/hud-16x9-1280x720.png`: viewport útil 960×720, barras laterales de 160 px.

El harness imprimió:

```text
captured hud-4x3-800x600 viewport=800x600
captured hud-16x9-1280x720 viewport=960x720
OVE29_HUD_QA_DONE docs/evidence/ove-29/screens
```

Las capturas muestran contraste mediante texto claro y sombra oscura sobre hierba, asfalto y meta,
sin cubrir el coche ni la zona central. No se afirma captura física de escritorio; la revisión visual
final de sensación/legibilidad queda para TL/PO.
