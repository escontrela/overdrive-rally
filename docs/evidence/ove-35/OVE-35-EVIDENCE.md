# OVE-35 — Configurar en Settings la distancia inicial de cámara de Stage 1

## Implementación

Se reutilizan `CameraDistance` y `CameraDistanceState` sin duplicar niveles. Se añade persistencia
mediante `CameraDistanceSettingsStore`/`LibGdxCameraDistanceSettingsStore` (namespace
`overdrive-rally.camera`). `ScreenFactory` carga el valor por defecto al arrancar y lo aplica con
`resetTo(...)` al crear una sesión nueva de Stage 1. Page Up/Page Down siguen mutando solo el estado
de sesión y no persisten.

Settings muestra los tres niveles como filas seleccionables bajo `DISTANCIA INICIAL`, en una columna
fija a la derecha de la lista de resoluciones paginada. El cursor `>` marca la fila navegada y
`[ACTUAL]` identifica el default persistido; al activar una fila se guarda inmediatamente. Las
cinco acciones de pantalla también permanecen visibles en esa columna aunque el catálogo tenga más
de diez modos o esté vacío. Valores ausentes/corruptos resuelven a `CERCANA`.

## Pruebas

`ScreenFactoryTest` cubre:
- carga por defecto persistida;
- aplicación a nueva sesión;
- Page Up/Page Down no persiste;
- nueva sesión vuelve al default guardado;
- invalid store fallback.

Resultados:
- `mvn clean compile`: BUILD SUCCESS
- `mvn test`: 313 pruebas, 0 fallos, 0 errores

## Evidencia visual (GL offscreen, no captura real de escritorio)

Arnés: `Ove35CameraHarness.java`, FBO, sin ventana visible. Usa un catálogo simulado de 23 modos,
navega por teclado simulado hasta cada nivel y confirma con Enter antes de capturar; las capturas de
Settings muestran el cursor sobre cada nivel y el mensaje de guardado. Stage 1 se captura en:
- `screens/settings-camera-cercana.png`
- `screens/settings-camera-media.png`
- `screens/settings-camera-lejana.png`
- `screens/stage1-cercana-800x600.png` y `stage1-cercana-1280x720.png`
- `screens/stage1-media-800x600.png` y `stage1-media-1280x720.png`
- `screens/stage1-lejana-800x600.png` y `stage1-lejana-1280x720.png`

Salida del arnés:
```
captured settings-camera-cercana 800x600
captured settings-camera-media 800x600
captured settings-camera-lejana 800x600
captured stage1-cercana-800x600 800x600 cameraZoom=1.0
captured stage1-cercana-1280x720 1280x720 cameraZoom=1.0
captured stage1-media-800x600 800x600 cameraZoom=1.125
captured stage1-media-1280x720 1280x720 cameraZoom=1.125
captured stage1-lejana-800x600 800x600 cameraZoom=1.25
captured stage1-lejana-1280x720 1280x720 cameraZoom=1.25
OVE35_CAMERA_QA_DONE docs/evidence/ove-35/screens
```

Las capturas son GL offscreen, no ventana real. No acreditan teclado físico/foco ni smoke de escritorio.
