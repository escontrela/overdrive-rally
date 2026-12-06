# Overdrive Rally — guía para agentes

## Producto y stack

Overdrive Rally es un juego 2D de rally en circuitos, con cámara cenital y zoom. La imagen aportada es una referencia visual de composición y legibilidad; no se deben copiar sus recursos. La base técnica replica Cosmic Aces: Java 22, LibGDX 1.12.1, LWJGL3, Maven, `FitViewport` y `OrthographicCamera` con resolución virtual de 800 × 600. Las láminas de sprites se incorporarán como assets del proyecto cuando se creen.

## Arquitectura

La guía de arquitectura detallada y actualizada es [docs/architecture.md](docs/architecture.md). Consultarla antes de añadir o mover sistemas, pantallas, recursos o lógica de Stage 1; actualizarla cuando cambien responsabilidades o flujos importantes.

El código vive bajo `com.davidpe.overdriverally` y se separa en:

```text
domain/          conceptos y reglas del rally; no depende de infrastructure
application/     coordinación global, controladores de carrera y casos de uso de récords
infrastructure/  pantallas LibGDX, input, cámara, assets, persistencia y adaptadores externos
boot/            launcher y configuración LWJGL3
```

- `domain` contiene el modelo del juego y las reglas. Algunas entidades gráficas existentes usan tipos de dibujo LibGDX; mantener esa dependencia acotada y no incorporar dependencias en pantallas, cámara o stores.
- `domain.player` contiene `Astra`, `DrivingActions`, `DrivingTuning`, `EngineTransmission`, la máquina pura `ReverseGear`, `SurfaceSampler` y el layout/hojas de sprites. La velocidad longitudinal conserva signo; `ReverseGear` solo selecciona avance/reversa con temporizadores explícitos (0,35 s desde reposo para R; 0,20 s de transición al volver a D) y nunca se infiere R de un rebote. `AstraSpriteSheet` posee los tres atlas (normal, frenado rojo y reversa blanca) y los libera juntos.
- `application` coordina estado y casos de uso; no contiene renderizado ni listeners concretos de dispositivos.
- `domain.race` contiene el temporizador, los parciales de sesión S1/S2/S3 (`SectorTiming`), la validación ordenada de vueltas por puertas direccionales (`CheckpointLapTracker`) y el ranking puro de entrenamiento. `application.race` coordina captura/confirmación de iniciales mediante un puerto de repositorio; los ficheros locales viven en `infrastructure.persistence`.
- `domain.track` define el único Practice Track activo: `TrackDefinition.FIRST_CIRCUIT` combina una identidad de trazado versionada, `PracticeTrack` (eje cerrado muestreado adaptativamente de la B-spline con tolerancia explícita, ancho 194, bounds, spawn, meta y puertas), `TrackGate`, `TrackSurface` y las `BrakingZone` puras. `BrakingPanelPlanner` y `TrackDistanceScale` calculan paneles 150/100/50 por arco sin LibGDX. Superficie, contacto de ruedas, checkpoints, cámara, renderer y carteles derivan de esa misma definición; no hay segundo circuito ni selector. El HUD es una capa flotante dibujada sobre el mundo: puede superponerse a un cartel según cámara y zoom, y eso es comportamiento normal. Las pruebas puras cubren que los paneles no invaden asfalto ni piano, conservan orden y distancias, y que los encuadres de evidencia no recortan la placa por el viewport. La identidad del trazado está separada de la versión de formato de los récords, y los ficheros legacy y de la revisión anterior se conservan sin migrar.
- `domain.collision` contiene geometría pura reutilizable (`Vec2`, `Aabb`, `ConvexPolygon`, `ObstacleMaterial`), el contrato `TrackObstacle`/`StaticObstacle`, `DynamicBody` y `CollisionSolver`, genérico para obstáculos estáticos y cuerpos de masa finita; no conoce gradas, conos, circuito, pantallas ni LibGDX. Las gradas siguen siendo obstáculos estáticos de masa efectiva infinita. `domain.track` añade `Grandstand`/`StraightGrandstand`/`CurvedGrandstand` y `PracticeTrackGrandstands`: las gradas vacías comparten dimensiones, bounds y piezas convexas entre colisión y render; hay tres grupos rectos separados y visibles a la vez en S00 (290 × 100), uno en S08 (580 × 100) y dos curvas (56° y 100 de profundidad). OVE-104 añade `ConePlacement`, `PracticeTrackCones`, `ConeCurveSelector`, `ConeTrackPlanner`, `ConeBody`, `ConeSnapshot` y `ConeSpriteSheet`: tres grupos de tres conos en hombros exteriores de curvas menores, con definición inmutable separada del estado de sesión. `TrackDefinition` expone `obstacles()` (lista vacía compatible), `grandstands()` y `cones()`; su identidad activa es `practice-track-monza-v6`, con los ficheros de récords anteriores (v5, v4, v3 y v2) conservados sin migrar. El footprint físico de Astra deriva de `AstraSpriteLayout` (≈33,9×64 visibles), no del padding del PNG.
- `domain.ambient` contiene el ambiente visual determinista: `BirdConfig` (frecuencia, altura, velocidad, distancia, aleteo y semilla), `BirdAnimation`, el vuelo mutable `BirdFlight`, el planificador `AmbientBirdFlock` (máximo un pájaro, sin ráfagas, pausa congelada y reset que rebobina) y `BirdSnapshot`/`BirdSpriteSheet`. La cadencia por defecto espera 5–10 s para el primer vuelo y 18–30 s desde el final del anterior. No conoce física, cronómetro, HUD, cámara ni reglas de pista; `Stage1Session` solo lo avanza una vez por paso fijo. El foco del vuelo se refresca con la posición viva del coche para cruzar el viewport actual de la cámara de seguimiento, y la frecuencia depende solo del tiempo de simulación, no de la longitud de pista.
- `domain.minimap` contiene el contrato puro `ClosedTrackPath`, geometrías estáticas validadas y la `MinimapProjection` uniforme mundo→panel; no depende de LibGDX ni de una pista concreta.
- `infrastructure.gdx` implementa pantallas, cámara/viewport, input y recursos gráficos. Las pantallas son propietarias de los recursos LibGDX que crean y los liberan en `dispose()`. `infrastructure.gdx.ui.TrackMinimap` es el widget reutilizable del minimapa; Stage 1 lo alimenta con un adaptador de `PracticeTrack` y el mismo snapshot interpolado del coche. `infrastructure.gdx.scenery.BrakingPanelRenderer` es el renderer reutilizable de carteles de frenada; recibe datos puros y dibuja en el mundo con culling, sin lógica de Practice Track ni HUD. `GrandstandRenderer` aplica el mismo contrato a las gradas vacías: meshes cacheados en chunks, culling, blending restaurado y sin texturas/fuentes por frame. `ConeRenderer` lee solo los snapshots interpolados de cono, dibuja sombra en el suelo y sprite elevado/rotando, cachea el atlas y libera texturas/batch en `dispose()`. `ProjectedShadowRenderer` es el componente genérico de sombra de suelo: recibe posición de suelo, altura y footprint, ajusta tamaño/desplazamiento/opacidad y lo reutilizan conos y pájaros. `BirdRenderer` separa sombra de suelo y sprite elevado (dibujado tras el coche), cachea el atlas original y libera todos sus recursos.
- `boot` ensambla y arranca la aplicación; no contiene reglas de carrera.
- Las dependencias fluyen desde infraestructura hacia aplicación y dominio. `application` puede usar LibGDX para el ciclo de vida raíz (`Game`) y una fábrica de pantallas, igual que Cosmic Aces.
- No se crean interfaces, clases, paquetes vacíos ni sistemas anticipados sin una necesidad concreta. Documentar como existente solo lo que esté implementado en el código.
- Todo recurso nativo debe respetar `create/render/resize/dispose`. Mantener cámara del mundo y HUD independientes cuando aparezca interfaz de carrera.

## Ejecución

```bash
mvn compile
mvn compile exec:exec
```

El launcher usa `-XstartOnFirstThread` en macOS mediante `exec-maven-plugin`.
