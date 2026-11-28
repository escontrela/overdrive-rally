# OVE-32 — evidencia GL de VideoSettingsScreen

Las tres imágenes fueron producidas por el renderer real de
`VideoSettingsScreen`, no por un dibujo sintético. El harness crea un contexto
`Lwjgl3Application` oculto, renderiza cada pantalla en un `FrameBuffer` RGBA8888
y escribe el `Pixmap` con `PixmapIO`.

## Backend y alcance

- Backend GL: LWJGL3 real del host, contexto oculto, `-XstartOnFirstThread` en macOS.
- Backend de vídeo: `SimulatedVideoSettings`, implementando
  `VideoDisplaySettings.DisplayBackend`; no se consulta ni cambia el monitor del sistema.
- Viewport: `FitViewport` real de `ScreenBase`, mundo virtual 800×600.
- Estado mostrado: monitor simulado, catálogo de cuatro modos, modo actual,
  selección resaltada, controles y feedback `Lista actualizada.`.
- Presentación: la fuente BitmapFont usa `x` ASCII (`1920 x 1080`) para evitar
  que el glifo `×` aparezca como un cuadrado; el catálogo de dominio conserva
  sus etiquetas originales.
- El harness de referencia solicitado `docs/evidence/ove-29/Ove29HudHarness.java`
  no está presente en este checkout; se siguió el patrón FBO/`PixmapIO` de
  `docs/evidence/ove-13/Ove13Stage1QaHarness.temporary.java`.

## Capturas

| Formato | Archivo | Dimensiones |
|---|---|---:|
| 4:3 | [settings-4x3-800x600.png](captures/settings-4x3-800x600.png) | 800×600 |
| 16:9 | [settings-16x9-1280x720.png](captures/settings-16x9-1280x720.png) | 1280×720 |
| 16:10 | [settings-16x10-1280x800.png](captures/settings-16x10-1280x800.png) | 1280×800 |

## Reproducción

Desde la raíz del repositorio:

```bash
mvn -q dependency:build-classpath -Dmdep.outputFile=target/ove32-classpath.txt
CP="target/classes:$(cat target/ove32-classpath.txt)"
javac -cp "$CP" -d target/ove32-classes \
  docs/evidence/ove-32/Ove32SettingsHarness.temporary.java
java -XstartOnFirstThread -cp "target/ove32-classes:$CP" \
  Ove32SettingsHarness "$(pwd)/docs/evidence/ove-32/captures"
```

Resultado observado: `OVE32_SETTINGS_QA_DONE`, `JAVA_EXIT=0`.

La fuente temporal del harness y el log exacto están junto a esta evidencia:
`Ove32SettingsHarness.temporary.java` y `ove32-gl-capture.log`.
