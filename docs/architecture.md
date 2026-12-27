# Arquitectura de Overdrive Rally

Este documento describe la arquitectura que existe hoy en el repositorio y las reglas para ampliarla. Sigue el propósito de la [guía de arquitectura de Cosmic Aces](https://github.com/escontrela/cosmic-aces/blob/main/docs/architecture.md), adaptado al juego, al código y al estado actual de Overdrive Rally. No presupone sistemas todavía no implementados.

## Visión general

Overdrive Rally es un juego de conducción 2D cenital para escritorio, construido con Java 22, LibGDX 1.12.1 y el backend LWJGL3. Maven compila, ejecuta pruebas y empaqueta la aplicación.

La arquitectura separa cuatro responsabilidades principales:

| Paquete | Responsabilidad | Ejemplos actuales |
|---|---|---|
| `boot` | Configurar y arrancar la aplicación de escritorio. | `DesktopLauncher`, `DesktopConfiguration`. |
| `application` | Coordinar el ciclo de la aplicación y las sesiones de juego. | `OverdriveRallyGame`, `TrackSession`, `AttractCycle`, `SessionSuspension`. |
| `domain` | Modelar coche, conducción, pista, superficies, vueltas, obstáculos estáticos, cuerpos dinámicos, reglas de efectos y ambiente determinista. | `Astra`, `EngineTransmission`, `PracticeTrack`, `TrackSurface`, `CheckpointLapTracker`, `Grandstand`, `CollisionSolver`, `DynamicBody`, `ConeBody`, `AmbientBirdFlock`, `GrassTrail`. |
| `infrastructure.gdx` | Adaptar LibGDX a pantallas, input, cámara, dibujo, audio, recursos y preferencias locales. | `TrackScreen`, `FollowCamera`, `PracticeTrackTerrainRenderer`, `BirdRenderer`, `ProjectedShadowRenderer`, `EngineAudio`. |

La separación es por responsabilidad, no una afirmación de que todo `domain` sea independiente de LibGDX: `Astra` y `AstraSpriteSheet` también contienen operaciones de dibujo y usan tipos gráficos de LibGDX. Las reglas de conducción y los cálculos geométricos sí se prueban sin abrir una ventana. Al extender el diseño, evita introducir nuevas dependencias de dominio en pantallas, cámara o recursos; si una clase necesita dibujar, limita esa integración a la parte gráfica explícita.

## Mapa del código

```text
src/main/java/com/davidpe/overdriverally/
├── boot/
│   ├── DesktopLauncher.java
│   └── DesktopConfiguration.java
├── application/
│   ├── OverdriveRallyGame.java
│   ├── TrackSession.java
│   ├── AttractCycle.java
│   ├── SessionSuspension.java
│   ├── menu/           MenuModel, MenuOption, MenuAction, MenuResult
│   ├── race/           TrainingHallOfFameSession, HallOfFameQuery,
│   │                   HallOfFameNavigation, TrainingNotificationCoordinator
│   ├── garage/         CarCatalog, CarDescriptor, WorkshopState,
│   │                   GamePerformance, CarSelectionStore/Saver (OVE-172)
│   └── track/          CircuitCatalog (ordered, injectable product catalog)
├── domain/
│   ├── player/       Astra, Heading, DrivingActions, DrivingTuning,
│   │                 EngineTransmission, ReverseGear, SurfaceSampler,
│   │                 layout/sprites
│   ├── collision/    Vec2, Aabb, ConvexPolygon, ObstacleMaterial,
│   │                 TrackObstacle, StaticObstacle, DynamicBody, CollisionSolver
│   ├── track/        PracticeTrack, TrackDefinition, CircuitDescriptor, TrackGate,
│   │                 Spawn, FinishLine, TrackBounds, TrackPoint, TrackSurface, BrakingZone,
│   │                 BrakingPanel, BrakingPanelPlanner, TrackDistanceScale,
│   │                 Grandstand, StraightGrandstand, CurvedGrandstand,
│   │                 PracticeTrackGrandstands, ConePlacement, PracticeTrackCones,
│   │                 ConeCurveSelector, ConeTrackPlanner, ConeGroupRequest,
│   │                 ConeBody, ConeSnapshot, ConeState, ConeSpriteSheet,
│   │                 RunoffConfig, RunoffPlanner, PracticeTrackRunoffs, SandRunoff,
│   │                 GuardBarrier, RunoffLayout, ProgressInterval,
│   │                 PitLaneConfig, PitLaneLayout, PitBuilding, PitSeparationBlock,
│   │                 PracticeTrackPitLane, ControlTowerVariant, ControlTowerPlacement,
│   │                 PracticeTrackControlTowers
│   ├── race/         LapTimer, CheckpointLapTracker, TrainingHallOfFame,
│   │                 TrainingLapRecord
│   ├── effect/       SmokeTrail, GrassTrail, TireRubberTrail, SandDustTrail,
│   │                 BrakingFeedback
│   ├── ambient/      BirdConfig, BirdAnimation, BirdFlight, AmbientBirdFlock,
│   │                 BirdSnapshot, BirdSpriteSheet
│   └── minimap/      ClosedTrackPath, StaticClosedTrackPath,
│                     MinimapProjection, MinimapWorldBounds
├── infrastructure/gdx/
    ├── screen/       bienvenida, Stage 1, ajustes, Hall of Fame, Taller,
    │                 layouts, HUD, adaptador del minimapa y efectos
    ├── scenery/      geometría, malla, texturas, renderer de pista, paneles, gradas,
    │                 boxes, torres de control, conos, pájaro ambiental y sombra proyectada genérica
    ├── audio/        sonido de motor y frenada
    ├── input/        lectura de teclado y acciones de juego
    ├── ui/           TrackMinimap reutilizable, NotificationCard
    │                   + NotificationCardState (tarjeta genérica del entrenador)
    └── *.java        composición de pantallas, cámara, vídeo,
                      resolución virtual y preferencias
└── infrastructure/persistence/
    └── LocalTrainingHallOfFameRepository.java
```

Las pruebas están en `src/test/java/com/davidpe/overdriverally/`, organizadas por la misma área que el código probado. Los recursos gráficos y de audio se guardan bajo `src/main/resources/assets/`.

## Arranque, composición y ciclo de pantallas

`DesktopLauncher` crea la configuración LWJGL3 y arranca `OverdriveRallyGame`. La configuración de escritorio controla el título, tamaño y capacidades de la ventana; el launcher es el único punto de entrada de la aplicación.

`OverdriveRallyGame` es la composición raíz de LibGDX. Crea o recibe `GameInput` y `ScreenFactory`, restaura ajustes de vídeo y cámara al iniciar y conserva la sesión activa. Las pantallas notifican transiciones mediante `ScreenTransitionRequest`; no se reemplazan ni se destruyen a sí mismas.

Las transiciones se aplican después del render del frame. El primer pedido de un frame tiene prioridad. Al cambiar de pantalla, LibGDX dispone la anterior y la raíz resetea el input compartido para impedir que una tecla mantenida se transfiera a la siguiente pantalla. La pantalla activa se dispone al cerrar el juego.

El flujo actual conecta las pantallas de bienvenida, Settings, Taller, Stage 1 y Hall of Fame. El Taller (OVE-172) pausa el ciclo de atracción igual que Settings (`restPage = null`) y vuelve a Welcome con un intervalo nuevo; solo confirma coche tras un guardado correcto a través de `ScreenFactory`. `AttractCycle` alterna las pantallas de reposo según su intervalo; cada entrada reinicia el intervalo completo y cualquier tecla de menú mantenida o pulsada lo reinicia para que la navegación del Hall of Fame no rote bajo las manos; Stage 1 detiene ese ciclo. `SessionSuspension` combina pausa de la aplicación y pérdida de foco, pausa la simulación y el audio del motor, y descarta el primer delta tras reanudarse. Esta lógica está separada de las reglas físicas.

`ScreenFactory` centraliza la construcción de pantallas y comparte entre ellas el servicio de input, el estado de distancia de cámara y los adaptadores de ajustes. No es singleton. Las dependencias se pasan por constructor, lo que permite sustituirlas en pruebas.

## Sesión de Stage 1 y conducción

### Estado y simulación

`TrackSession` es el coordinador de aplicación para una entrada a Stage 1. Posee el `Astra`, el `SurfaceSampler`, los snapshots anterior/actual de coche y motor, y los `ConeBody` de sesión con sus vistas anterior/actual. Consume un valor `DrivingActions` por paso; no lee teclado, dibuja, mueve la cámara ni accede a audio.

**OVE-194/195/199/200 — coche de práctica, rival y servicio genérico de boxes.** `TrackSession` avanza un segundo `Astra` con las mismas `DrivingActions` y el mismo paso que al jugador. En Practice Track, el rival opcional se configura y persiste desde Settings (off por defecto), y el ajuste se aplica al entrar en Training. Un único rival sigue la pista principal entre vueltas y toma el acceso a boxes solo para la última vuelta de una tanda de 2–5 vueltas válidas. `PitServiceSession` es una operación por vehículo/plaza independiente del piloto: al detenerse dentro de su plaza marcada, avanza ESPERA → ACERCAMIENTO → SERVICIO (10 s exactos de simulación fija desde OVE-203) → RETIRADA → SALIDA LIBRE; durante aproximación, servicio y retirada el coche queda retenido por acciones normales de freno de mano. El rival inicia su siguiente tanda desde la pose estacionada cuando termina la retirada; el humano puede decidir cuándo salir. Pausa no llama al paso fijo y congela el servicio, el reset rearma las plazas, y una plaza no vuelve a activarse hasta que el vehículo la abandona. `PitServiceRenderer` lee estados de solo lectura con el `ShapeRenderer` existente, dibuja mecánicos y carro de herramientas a escala cenital y no crea recursos por frame. El generador de tandas es inyectable e independiente. El piloto ajusta anticipadamente su velocidad de curva y emite solo `DrivingActions`. El minimapa muestra al jugador como triángulo ámbar y al rival como rombo cian, incluidos rivales fuera de cámara y en boxes. El rival y el jugador usan contacto OBB continuo con `CollisionSolver` a masas finitas iguales; el fantasma personal permanece no colisionable. Con el rival desactivado, no se ejecuta el solver de pareja y la física existente del jugador conserva su ruta original. El rival mantiene su tracker y cronómetro independientes.

La simulación avanza con paso fijo de 1/120 segundo y un acumulador de doble precisión. Los deltas largos se acotan; como máximo se ejecutan los pasos permitidos por frame y el exceso se descarta, sin recuperarlo en frames siguientes. Deltas no positivos o no finitos no avanzan la sesión. Pausar o reiniciar limpia el acumulador.

La vista usa interpolación entre snapshots anteriores y actuales. Posición, velocidad y ángulo de ruedas se interpolan; el rumbo toma el arco angular corto. La interpolación no modifica el estado autoritativo. El mismo snapshot visual del coche se entrega al dibujo y al seguimiento de cámara para que ambos representen la misma posición.

**OVE-93 — obstáculos estáticos.** Cada paso guarda la pose anterior, avanza Astra una sola vez y, si la definición tiene obstáculos, llama a `domain.collision.CollisionSolver` con la pose candidata y la velocidad de ese paso. El resultado corrige posición y velocidad antes de crear `currentState` y antes de avanzar `laps`; el motor no se avanza otra vez por subpasos. El tracker recibe la polilínea resuelta y sus fracciones de tiempo, no una cuerda falsa inicio→fin, por lo que un rebote dentro del paso no cruza meta o puertas de forma artificial. Tras un impacto, `previousState` se sincroniza con la pose resuelta para no interpolar el coche a través del sólido. El solver es sin estado: pausa, reset y cambio de foco no conservan contactos. Sin obstáculos, la lista vacía conserva exactamente el comportamiento anterior.

**OVE-104 — conos dinámicos.** Los conos son cuerpos de masa finita (`DynamicBody`) que comparten broad phase, SAT, detección continua e impulso con el solver de gradas. Las gradas siguen siendo `TrackObstacle` estáticos de masa efectiva infinita y conservan su respuesta. En cada paso fijo, `TrackSession` resuelve primero los sólidos estáticos, después el par coche↔cono y finalmente avanza cada `ConeBody` una sola vez; el render recibe solo vistas interpoladas. El primer impacto lanza el cono en `AIRBORNE` con velocidad vertical y rotación visual, el aterrizaje lo deja `TOPPLED`, un segundo impacto lo pasa a `ROLLING` y la fricción lo lleva a `RESTING`. `pause()` congela el estado sin restaurar posiciones; `reset()` devuelve todos los conos a su `ConePlacement` original. No se crean cuerpos ni snapshots por frame.

**OVE-110 — pájaros ambientales y sombra proyectada genérica.** `domain.ambient` separa la
configuración (`BirdConfig`), la animación (`BirdAnimation`), el vuelo mutable (`BirdFlight`), el
planificador (`AmbientBirdFlock`) y la vista de lectura (`BirdSnapshot`). `AmbientBirdFlock` se
avanza una vez por paso fijo dentro de `TrackSession`, después de coche y conos, usando solo la
posición actual de Astra como foco del cruce; no lee ni escribe física, cronómetro, puertas, HUD,
minimapa, audio, cámara o geometría. El foco del vuelo se refresca con la posición viva de Astra en
cada paso fijo, de modo que el cruce sigue el viewport de la cámara de seguimiento aunque el coche
se desplace y no queda anclado a una posición de lanzamiento obsoleta. La política por defecto lanza
el primer vuelo tras 5–10 s y separa vuelos posteriores 18–30 s después de que termine el anterior,
de modo que hay como máximo un pájaro a la vez, sin ráfagas, y los avistamientos son ocasionales
incluso en sesiones largas. La secuencia aleatoria es un splitmix64 sembrado por `BirdConfig.seed()`, así que frecuencia,
altura, velocidad, distancia, aleteo y desvío lateral son deterministas y configurables sin tocar el
renderer. La programación se mide solo en tiempo de simulación, por lo que no depende de la longitud
ni del progreso del circuito. Un vuelo cruza una recta de 850 unidades a 280–340 unidades/s con una
altura visual de 140–180 y un balanceo suave; la pose de ala sale del tiempo de simulación, no de
los FPS. Pausa congela el vuelo porque la sesión deja de avanzar; reset lo descarta y rebobina el
planificador. No se asignan objetos, texturas, pixmaps ni colecciones por paso o frame.

`infrastructure.gdx.scenery.ProjectedShadowRenderer` es el componente gráfico genérico de sombra
proyectada. No conoce pájaros, conos, pista ni HUD: recibe un `ProjectedShadowStyle` inmutable
(tamaño base, crecimiento con altura, dirección de luz, opacidad y caída) y, por cada objeto, la
posición del suelo, la altura visual y el footprint. La sombra permanece siempre en el plano del
suelo; solo su tamaño, desplazamiento en la dirección de luz y opacidad cambian con la altura. El
componente posee una textura suave y un `SpriteBatch`, guarda/restaura el estado de blending y se
libera una sola vez. `ConeRenderer` lo reutiliza para las sombras de conos (mismo aspecto que
OVE-104) y `BirdRenderer` para el pájaro, de modo que no hay lógica de sombra duplicada.
`BirdRenderer` posee además el `BirdSpriteSheet` original 512×128 RGBA (cuatro celdas de 128×128:
alas extendidas, batida descendente, plegadas y batida ascendente) y su propio `SpriteBatch`. La
pantalla dibuja primero la sombra en el pase de suelo, después efectos y coche, y finalmente el
sprite elevado del pájaro, que queda por encima de Astra y nunca modifica su profundidad de juego.

`LapTimer` es un cronómetro reutilizable del dominio: recibe tiempo de simulación y cruces validados, conserva vuelta actual, última, mejor y el estado de intento inválido. `CheckpointLapTracker` valida la meta, las puertas direccionales ordenadas del `TrackDefinition` activo y una cobertura mínima configurable del circuito (OVE-206: 85 % por defecto, antes 90 %): el primer cruce válido de meta arma CURRENT y una vuelta solo se completa tras cruzar todas las puertas en orden y la siguiente meta válida con cobertura suficiente. La cobertura acumula celdas de longitud de arco recorridas con el centro del coche sobre asfalto o piano y avance positivo; salir al césped no reinicia, congela ni penaliza el cronómetro, pero ese recorrido no añade cobertura, y la marcha atrás tampoco. Desde OVE-143 la banda de boxes (OVE-142) es una segunda ruta válida sobre el mismo intervalo canónico: dentro de ella la cobertura y el progreso salen del mapeo monotónico del `PitLaneLayout` (continuo en bifurcación y reincorporación, sin saltos ni doble conteo por unión booleana), el segmento de meta se extiende solo por el lado de boxes para cruzarla una vez en sentido correcto, y conducir por la hierba de separación no suma nada; el supersitio de boxes no altera puertas, sectores ni el porcentaje exigido. Los cruces se calculan por intersección dirigida del movimiento anterior→actual con cada segmento de puerta, y varios cruces del mismo paso se procesan por fracción temporal creciente repartiendo el delta una sola vez. Cada cruce de meta hacia delante posterior al armado cierra el intento: si falta alguna puerta o no se alcanza el porcentaje configurado de cobertura, LAST y BEST no cambian, CURRENT vuelve a cero, la secuencia de puertas se reinicia y el HUD muestra ERROR en LAST; una vuelta válida posterior limpia ERROR y continúa normalmente. `TrackSession` lo avanza por paso fijo, por lo que las pausas no cuentan. `LapTimerHud` presenta los tiempos en `m:ss.SSS` en una placa superior izquierda, muestra CURRENT, LAST y BEST desde el inicio con `--` para marcas aún ausentes o ERROR para un intento inválido, añade indicadores verticales de color y hace parpadear brevemente los registros nuevos. Usa recursos prestados y restaura el estado de la fuente. Los tiempos se reinician al crear otra sesión. OVE-206 guarda en Settings el mínimo de cobertura (70–100 % en pasos de 5, Enter para recorrer las opciones); se congela al entrar en Training para todos los coches, sin modificar la física ni las puertas ni la métrica de cobertura. Seleccionar 90 % restaura la exigencia anterior.

`SectorTiming` conserva en memoria de sesión los parciales S1 (meta→CP-S03-EXIT), S2 (CP-S03-EXIT→CP-S07-EXIT) y S3 (CP-S07-EXIT→meta), junto con el mejor válido de cada sector. `CheckpointLapTracker` localiza esos límites por los ids estables de las puertas existentes y reparte el delta con los mismos intervalos fraccionados que el cronómetro de vuelta; un cruce de límite fuera de asfalto/piano no avanza la puerta ni crea parcial. Los tiempos visibles S1/S2/S3 se congelan al cruzar cada límite y vuelven a S1 en la meta, mientras los mejores de sesión permanecen. Los candidatos de mejora solo se confirman al completar una vuelta válida; una vuelta inválida los descarta. No hay persistencia, preferencias ni entradas de Hall of Fame para parciales. `LapTimerHud` añade las tres filas debajo de CURRENT/LAST/BEST usando los mismos buffers y precisión `m:ss.SSS`; muestra `--` antes de existir el valor, el tiempo en curso del sector activo, y verde únicamente cuando un parcial completado bate estrictamente el mejor previo del mismo sector. Empates, peores tiempos y ausencia de referencia usan el blanco normal del HUD.

### Dominio del coche y la transmisión

`Astra` conserva posición, rumbo, velocidades longitudinal y lateral, ángulo de volante y estado de `EngineTransmission`. `DrivingActions` es la entrada normalizada (acelerador, freno, dirección y freno de mano); `DrivingTuning` concentra los parámetros de conducción.

`Astra` mantiene además el flag de presentación `brakingLights`, actualizado en cada paso desde las acciones mantenidas: freno de servicio OR freno de mano. No altera física, transmisión, colisiones, sonido ni derrape; viaja en `Astra.Snapshot` y en el snapshot visual interpolado de `TrackSession`, de modo que el dibujo elige la hoja normal, la de frenado o la de reversa sin depender de velocidad, marcha o RPM. `AstraSpriteSheet` precarga una sola vez los tres atlas, valida que sean 2172×724 RGBA con tres celdas 724×724 en orden STRAIGHT/LEFT/RIGHT, selecciona `region(pose, LightState)`, reutiliza exactamente el mismo `AstraSpriteLayout` (escala, pivote y rotación) y libera las tres texturas al disponer. La hoja de frenado y la de reversa son compuestos deterministas: conservan byte a byte el atlas normal fuera de las regiones locales de cada luz trasera y del tercer freno central, conservan también todo el canal alpha original y solo incorporan el núcleo brillante y el halo corto aprobados, en rojo para frenado y en blanco para reversa. La prioridad de presentación es explícita: freno de mano (rojo) &gt; marcha R engranada (blanco) &gt; freno de servicio en avance (rojo) &gt; normal. Así S/Down como acelerador de reversa no pinta rojo, pero el freno de mano siempre advierte en rojo.

`EngineTransmission` calcula marcha, RPM, carga, aceleración disponible, cambio automático y limitador. Su `Snapshot` es la salida de lectura para la interfaz y el audio; desde OVE-111 incluye `reverse`. Las magnitudes continuas se interpolan con el mismo factor que el coche; la marcha y los extremos de un cambio conservan semántica discreta. Mientras R está engranada la transmisión se mantiene en primera, no recorre marchas hacia delante, no inicia cambios y deriva las RPM de la velocidad longitudinal absoluta.

**OVE-111 — marcha atrás segura.** `domain.player.ReverseGear` es una máquina de estados pura y sin LibGDX para seleccionar avance/reversa. S/Down primero frena el avance con el freno de servicio; desde reposo debe mantenerse 0,35 s para engranar R. Un componente longitudinal negativo por rebote de colisión no se interpreta como solicitud. W/Up en R frena la reversa hasta reposo y espera 0,20 s antes de devolver el avance, de modo que la velocidad nunca se invierte en un solo paso. Freno de mano y W+S frenan en ambos sentidos y nunca solicitan R. La velocidad longitudinal conserva signo; la integración solo aplica empuje en el sentido ya no opuesto, el coast disipa ambos signos y el yaw bicycle usa el `vLong` con signo, por lo que la dirección es físicamente coherente al retroceder. La reversa acelera a 90 u/s² moderados, se limita a 25 km/h con la escala 0,22 km/h por unidad/s y reduce su aceleración con el techo de motor de superficie, sin llegar nunca a cero. `Astra.Snapshot` publica `reverseEngaged`, `handbrakeHeld` y `lightState`; el HUD muestra la magnitud positiva de velocidad y la casilla R, la B roja solo con freno de mano y las RPM en blanco. Pausa cancela solicitudes temporales conservando la marcha; reset devuelve a avance y reposo de transmisión.

**OVE-149 — conducción con peso.** `Astra.advance` integra a paso fijo yaw persistente (velocidad angular del chasis con inercia), slip lateral delantero/trasero con curva saturante y presupuesto longitudinal/lateral combinado por eje (par limitado por tracción en el eje motriz trasero con velocidad de rueda equivalente y recuperación progresiva al levantar gas; RPM desde la rueda con subida inhibida en burnout), transferencia de carga conservada desde la aceleración filtrada del paso anterior (sin dependencia circular) y pitch/roll amortiguados. El freno de mano afloja solo el trasero; el drift se sostiene con gas y se modula con contravolante real (la pose visible sale del ángulo de ruedas), y lift-off recupera sin snap. La especificación, el orden de integración y los escenarios medibles viven en [docs/driving-model-ove-149.md](driving-model-ove-149.md). La presentación usa los tres sets base existentes para dirección/luces más los tres sets auxiliares de suspensión generados y validados (ROLL_LEFT/ROLL_RIGHT/NOSE_DIVE, 3 frames STRAIGHT/LEFT/RIGHT por set, misma rejilla y pivote, sin rotación horneada: el heading siempre es el físico), seleccionando **una sola pose de carrocería por frame** y componiendo las lámparas BRAKING/REVERSE con parches locales cacheados del set base; sin assets válidos, `AstraSuspensionSheet` queda desactivado y aplican transformaciones pitch/roll sutiles. Humo, huellas y chirrido consumen slip/carga/superficie del snapshot con histéresis, conservando el WAV y volumen de frenazos aprobados. La identidad activa pasa a `practice-track-monza-v9` por el mecanismo existente, con los TSV v8 y anteriores intactos.

El audio de motor no añade voces: sigue usando los tres loops acotados y, en R, recibe carga de la acción de reversa y RPM de primera sin subir marchas hacia delante. `TrackSession` interpolación y `CollisionSolver` compartido permiten alejarse tras un contacto frontal u oblicuo con grada recta/curva o cono: corrigen penetración, no invierten un impulso de separación, no teletransportan y mantienen la respuesta normal/tangencial con velocidad negativa. La validación direccional de vueltas y sectores ya ignora cruces y cobertura en sentido inverso, por lo que circular en R no arma meta, no completa puertas ni genera récord.

`SurfaceSampler` consulta la pista en las cuatro posiciones de rueda y produce fracción de asfalto, máscara de ruedas fuera del asfalto (arena o hierba), máscara y fracción de arena (OVE-132, vía `TrackSurface.isSand` geométrico), agarre lateral, resistencia al rodar y límite del motor mezclados entre asfalto, arena e hierba con el mismo suavizado temporal. Una superficie construida sin arena conserva el comportamiento histórico asfalto/hierba. Las ruedas sobre la banda de boxes (OVE-142, vía `TrackSurface.isDrivableAsphalt`) cuentan como asfalto para agarre, resistencia y techo de motor, sin máscaras de hierba ni de arena; `isAsphaltLike` conserva su significado de pista principal para validaciones de colocación. Las reglas de agarre y conducción no deben duplicarse en los renderers; la arena no cuenta como asfalto/piano para cobertura de vueltas ni puertas, así que el cronometraje no cambia.

### Pista y superficies

`TrackDefinition` reúne la identidad versionada del trazado, un `PracticeTrack`, spawn, línea de meta y las `BrakingZone` puras: es la única configuración activa del Practice Track. `PracticeTrack` representa el eje como polilínea cerrada muestreada de la B-spline cúbica uniforme aprobada (51 puntos de control) con subdivisión adaptativa determinista (de Casteljau, tolerancia explícita de 0.25 unidades de mundo y error de cuerda ≤ 1), con ancho de asfalto 194 (semiancho 97, ampliado en OVE-87 en un coche total), bounds, longitud de arco con origen en la meta y consultas de posición, tangente, progreso y distancia lateral; `TrackGate` describe cada puerta de checkpoint con su segmento y dirección de avance. La tolerancia lateral de puerta se deriva del semiancho + piano compartido + 18 de césped (127), y la meta de `FinishLine.acrossTrack` cubre el ancho nuevo completo. `TrackSurface` clasifica asfalto y piano a partir de esa misma geometría; el muestreador decide qué contactos tiene el coche. `TrackBounds` y `TrackPoint` son datos geométricos, no objetos de pantalla.

`BrakingZone`, `BrakingPanel`, `BrakingPlan` y `BrakingPanelPlanner` son dominio puro sin LibGDX ni cámara. Una zona declara id estable, progreso de entrada, sentido de giro, lado opcional y distancias métricas; el planner convierte metros con `TrackDistanceScale` (0.22 km/h por unidad/s → 16.363636 unidades/metro), coloca por arco con wrap, exige una aproximación recta (≤ 12°), comprueba el rectángulo completo contra asfalto/piano de cualquier tramo, prueba lado exterior y alternativo, mantiene separación mínima y registra omisiones con motivo. El resultado se calcula una vez, no por frame.

La pista de Stage 1 se ensambla en `TrackScreen` a partir de la misma `TrackDefinition` que posee la sesión, y `PracticeTrackTerrainRenderer` dibuja con ella: la definición común alimenta tanto el dibujo como las consultas físicas. `PracticeTrackGeometry`, `TrackMesh` y `KerbStrip` generan geometría de presentación (banda de asfalto continua con UVs ancladas al mundo, pianos rojo/blanco solo en curvas, líneas blancas continuas y más finas en rectas, y meta a cuadros perpendicular sobre la `FinishLine` del dominio); todas derivan el semiancho de `PracticeTrack.halfWidth()`, sin un ancho alternativo en el renderer, y la clasificación recta/curva es determinista a partir de tangentes y longitud de arco, suaviza las transiciones y cierra el bucle en la meta. `TerrainMaterial` centraliza las rutas de las texturas de hierba/asfalto y el tamaño de tile UV; el renderer las carga mediante `TerrainTextures`, de modo que un circuito futuro puede cambiar materiales sin tocar `PracticeTrack`. `TerrainTextures` y el renderer cargan y dibujan los recursos de césped, asfalto y piano. Los meshes se cachean al crear la pantalla y no se crean recursos nativos en `render()`. No inferir la superficie física leyendo colores de píxeles.

`infrastructure.gdx.scenery.BrakingPanelRenderer` recibe la lista pura de `BrakingPanel` y dibuja paneles en el mundo con una cámara ortográfica, sin conocer `PracticeTrack`, el HUD ni el zoom. Cachea un `TrackMesh` por panel (placa, borde y dígitos de siete segmentos), hace culling por AABB de cámara y comparte un `PolygonSpriteBatch` y una textura blanca propios; no usa fuentes ni texturas por panel. Las placas se alinean a los ejes del mundo para que las cifras se lean erguidas en la vista cenital norte-arriba. Se dibuja después del terreno y antes del coche/efectos, y se libera en `disposeExtra()`. Los recursos se crean al construir la pantalla, nunca en `render()`.

**Gradas y obstáculos estáticos (OVE-93).** `TrackDefinition` expone `obstacles()` y
`grandstands()`; la lista de obstáculos admite una colección vacía para circuitos de prueba o sin
mobiliario. `domain.collision` es genérico y no conoce gradas, conos ni pista: `Vec2`, `Aabb`,
`ConvexPolygon` (convexo estricto, winding normalizado, ejes/bounds cacheados), `ObstacleMaterial`
(restitución y fricción en `[0,1]`), `TrackObstacle`, `StaticObstacle`, `DynamicBody` y
`CollisionSolver`. Este último usa AABB barrido, SAT OBB↔polígono convexo y OBB↔OBB, subpasos
adaptativos por espesor/desplazamiento/barrido angular, búsqueda binaria del primer impacto,
corrección con skin e iteración acotada. `DynamicBody` aporta id, footprint, pose, velocidad lineal,
velocidad angular, masa, inercia y material; el solver tiene sobrecargas para estático↔dinámico y
para un OBB móvil de masa finita↔cuerpo dinámico. Solo
aplica impulso si la velocidad relativa normal es de aproximación; la componente normal usa
restitución en `[0,1]`, la tangente se reduce como mucho por fricción sin invertirse, hay umbral de
reposo y nunca se gana energía. No cambia el heading del coche. La colocación de los tres grupos de
S00 se fija con huecos de césped visibles y una prueba
de presentación comprueba que todos sus bounds caben a la vez en el zoom más lejano real
(`CameraDistance.ULTRA_LEJANA`) a 800×600 y 1280×720. El ajuste visual posterior del PO escala todos
los módulos ~11–12 % (S00 290 × 100, S08 580 × 100 y curvas de 56° con 100 de profundidad) sin
reducir los márgenes laterales.

`domain.track.StraightGrandstand` es un rectángulo orientado y `CurvedGrandstand` una banda anular
subdividida en piezas convexas de ≤5° (error de cuerda ≈1,1 unidades) que comparten aristas
radiales; el interior de la curva queda libre. Ambos implementan `TrackObstacle`, de modo que render y colisión comparten dimensiones y
bounds. `PracticeTrackGrandstands` coloca cuatro módulos rectos (tres grupos separados y visibles
en S00 y el grupo de S08) y dos curvos en S04/S09 a partir de progreso, tangente/círculo ajustado y
margen lateral; los tres grupos de S00 caben juntos en la vista más lejana y se validan contra la
clasificación de asfalto/piano de toda la pista. El footprint físico de Astra deriva de las
dimensiones visibles de `AstraSpriteLayout` (≈33,9×64) con 0,5 de tolerancia, no del padding del
PNG.

`infrastructure.gdx.scenery.GrandstandRenderer` recibe solo la lista de `Grandstand`. Genera una
vez meshes cacheados por módulo (sombra sutil, estructura clara, filas escalonadas de asientos
vacíos, pasillos y bordes), los reparte en chunks por debajo de la capacidad del
`PolygonSpriteBatch` propio, hace culling por bounds y no conoce `PracticeTrack`, HUD ni zoom. No
crea texturas, meshes ni arrays por frame; libera batch y píxel en `dispose()` idempotente y
restaura blending. Se dibuja después de terreno/paneles y antes de efectos/coche, y se libera en
`disposeExtra()`. No hay personas ni publicidad copiada.

**Conos dinámicos (OVE-104).** `domain.track.ConePlacement` es la definición inmutable de cada
cono (id, grupo, progreso de arco, lateral, centro y orientación); `TrackDefinition.cones()` la
publica junto al resto del circuito. `PracticeTrackCones` selecciona mediante
`ConeCurveSelector` las curvas menores reales (radio y signo de giro medidos sobre el eje), prueba
combinaciones separadas y `ConeTrackPlanner` coloca tres conos por grupo en el hombro exterior con
hueco de césped. La validación recorre cada vértice y centro del footprint contra asfalto/piano,
paneles, gradas, spawn, meta, checkpoints y otros conos; una combinación insegura se descarta de
forma determinista. No hay coordenadas de pantalla ni segmentos de Monza en el planner genérico.
`ConeBody` es el estado mutable de sesión: masa 2,2, footprint cuadrado de 13 unidades, material
propio y máquina `UPRIGHT → AIRBORNE → TOPPLED/RESTING → ROLLING → RESTING`. El primer impacto usa el
impulso del solver y añade una parábola visual con gravedad; el segundo, sobre un cono caído, inicia
rodadura con fricción hasta reposo. El coche conserva casi toda su velocidad frente a una grada.
`ConeSnapshot` reutiliza objetos para interpolar posición, altura, rumbo, giro e inclinación sin
asignaciones por frame. `infrastructure.gdx.scenery.ConeRenderer` lee esas vistas, dibuja la sombra
en la proyección al suelo y eleva/rota el sprite; posee el `ConeSpriteSheet` (atlas original
256×256 RGBA con cuatro filas de estados), una textura de sombra suave y su `SpriteBatch`, y los
libera en `dispose()`. `TrackScreen` lo crea una vez, lo dibuja tras las gradas y antes de los
efectos/coche y lo libera en `disposeExtra()`.

**Fila central de conos (OVE-165).** `PracticeTrackCenterlineCones` añade tras los grupos de
hombro de OVE-104 una fila de 13 conos derribables sobre el eje (lateral 0, separación 80) en la
recta S08, anclada a la geometría autoritativa: la puerta `CP-S07-EXIT` que abre la recta, el
primer panel S09 (150 m) y la entrada de la curva de 180°. El último cono queda 650 unidades
antes del panel de 150 m, con lo que la secuencia completa de frenada y la entrada a la curva
quedan libres, y el primero deja al menos 1 400 unidades de reacción desde el inicio de la recta.
Cada pose deriva de `pointAt`/`tangentAt`; la validación comprueba footprint sobre asfalto,
corredores de al menos una anchura visible de coche a ambos lados, paneles, gradas, spawn, meta,
checkpoints y el resto de conos. Los placements se anexan a la misma lista `TrackDefinition.cones()`,
así que `ConeBody`, sesión, reset y `ConeRenderer` los reutilizan sin cambios; no se alteran
checkpoints, cronometraje, ancho ni la identidad de récords `practice-track-monza-v9`. Las
pruebas puras (`PracticeTrackCenterlineConesTest`) verifican gálibo con el footprint real de
Astra en ambos carriles y `Stage1CenterlineConeIntegrationTest` el paso limpio, el golpe y el
reset en el paso fijo real.

**Escapatorias de arena y guardarraíl (OVE-132).** `domain.track.RunoffConfig` concentra el
tuning (anchuras tras el piano, ondulación, transición de la recta reservada, distancia de la
valla en metros vía `TrackDistanceScale`, gruesos y márgenes) y `RunoffPlanner` deriva en una
sola pasada, desde el eje muestreado cada ~40 unidades, las bandas de arena (`SandRunoff`, borde
interior siempre en el borde exterior del piano) y los runs de valla (`GuardBarrier`): anchura
base 95 tras el piano, hasta 225 fuera de curvas cerradas, 75 dentro, ondulación determinista de
baja frecuencia de ±30 % por lado, mínimo 45 fuera de transiciones y suavizado de pendiente.
El clamp escanea cada rayo lateral desde el piano y se detiene en la primera obstrucción (otro
brazo a menos de 30 tras su piano, o una grada a menos de 14 del borde), de modo que un borde
deseado más allá de una grada nunca deja la banda dentro de su huella; conos y paneles se
resuelven ensanchando el borde hasta dejar la huella dentro (o estrechándolo antes si haría
falta demasiado). `PracticeTrackRunoffs` deriva la recta reservada caminando desde el progreso
0 mientras el rumbo se desvía ≤6° del de la meta —intervalo con wrap `[36444, 4320)`, 8460
unidades— y excluye ambos lados de arena y valla con transiciones suaves de 700; ese corredor
reservado aloja desde OVE-139 la vía de boxes de `PracticeTrackPitLane` (ver más abajo). El guardarraíl se coloca a 5 m del piano (81,8 unidades; centro a 190,8 del eje,
unas 2,45 anchuras de coche), con 7 de grosor y postes cada ~80, y se omite en la recta
reservada, a menos de 45 de una grada, sin margen frente a otro brazo, o en interiores de curva
con radio de desplazamiento <120 (ventana corta de curvatura más una guardia geométrica por
segmento que rechaza cuerdas sin avance en transiciones en S). Sus piezas convexas se agrupan en
chunks `StaticObstacle` de ≤8 segmentos (material restitución 0,12 / fricción 0,42) junto a las
gradas en `TrackDefinition.obstacles()`; el solver existente resuelve impactos frontales,
oblicuos, a 909 u/s y en marcha atrás sin túneles y sin rotar el rumbo.

La física de la arena vive en `DrivingTuning` (agarre lateral 3,5, resistencia 190 y techo de
motor 620, entre asfalto y hierba) y el `SurfaceSampler` mezcla las tres superficies por ruedas
con el mismo tau de transición; los efectos de hierba restan la máscara de arena para no emitir
motes verdes sobre la arena. El renderer de terreno dibuja la arena tras el piano con la textura
amarilla fina de OVE-133 (`TerrainMaterial.sandPath`, tile de 96 con UV de mundo, meshes
cacheados en chunks ≤6000 vértices y borde interior remetido bajo el piano para que la unión
nunca abra junta), y `GuardBarrierRenderer` genera sombra discreta, postes y carril claro desde
exactamente los puntos y normales de los runs. La revisión de trazado pasó a
`practice-track-monza-v7` porque la arena cambia el coste de salirse, y a
`practice-track-monza-v9` en OVE-139 porque los boxes abren una ruta válida nueva; los ficheros
v6 y v7 se conservan intactos sin migrar, como los anteriores.

**Árboles decorativos (OVE-138).** `TreeVariant` identifica las tres copas preparadas (oliva,
bosque y salvia) y `TreePlacement` comparte centro, giro y escala entre sprite y huella sólida del
tronco. `PracticeTrackTrees` publica seis grupos escasos de tres (18 árboles), con variantes y
escala deterministas. Para cada árbol comprueba el disco completo de copa, sombra horneada y margen
de 60 unidades: cada muestra debe quedar fuera de `TrackSurface.isAsphaltLike` y del
`SandRunoff.isSand` autoritativo, a al menos 110 unidades (≈6,7 m) más allá del piano, a al menos
25 unidades fuera del borde de arena interpolado en su propio progreso/lado y con 35 unidades de
despeje de los bounds de las piezas de `GuardBarrier` (OVE-145 sustituye aquí la antigua reserva
uniforme de 340, manteniendo el disco íntegro sobre hierba). Excluye la recta completa de
meta y 700 unidades de transición en ambos extremos, y mantiene despeje de gradas, paneles, conos,
puertas, spawn, meta y del corredor real de boxes (banda, casetas y bloques). Cuatro grupos se
anclan cerca (±480) para entrar en el encuadre normal de conducción y dos quedan en profundidad
(±850/±1150), con las tres variantes y el determinismo anteriores. Como las copas quedan en hierba,
los árboles por sí solos no requieren otra revisión: una vuelta válida sigue limitada al asfalto,
pianos y a la banda de boxes. `TreeRenderer` carga
las tres texturas una vez, hace culling por los bounds visuales, dibuja copas tras el coche y libera
su batch/texturas en `dispose()`. `PracticeTrackTreesTest` comprueba directamente la arena y la
valla fusionadas además del margen geométrico. Las capturas GL reales están en
`docs/evidence/ove-138/` y se regeneran con `scripts/capture_ove138_evidence.sh`. OVE-145 acerca
un subconjunto de grupos a claros seguros (±480) y protege además el corredor real de boxes.

**Vía de boxes paralela (OVE-139/OVE-142…144).** `domain.track.PitLaneConfig` concentra las
dimensiones reutilizables (centro del carril a lateral firmado −330, banda asimétrica interior
115/exterior 245, casetas de 340 × 170 con paso 414 y bloques de 150 × 24 con paso 170 en −165) y
`domain.track.PitLaneLayout` deriva una única geometría muestreada cada ~40 unidades desde el eje
autoritativo: bifurcación canónica 37600, carril pleno 38500…600 (con el wrap de la meta dentro) y
reincorporación en 1500, con rampas `smoothstep` de 900 y bordes que se estrechan en las anclas (a
ancho de pista principal en fork/merge; el borde carril/explanada `circulationLateralAtSample`
coincide con el borde exterior en las anclas, con profundidad de explanada cero, corrección del
seam OVE-144) para que render, clasificación de superficie y progreso
nunca discrepen. `isDrivable(x,y)` clasifica contra esa banda explícita —no contra la proyección
al eje principal, que deja de ser fiable hacia el infield lejano— y `canonicalProgressAt(x,y)`
mapea el arco del carril al intervalo canónico [37600, 1500] (4484 unidades; arco propio 4621) de
forma monotónica y continua en ambos extremos. `PracticeTrackPitLane` es la configuración Monza
(seis `PitBuilding` y quince `PitSeparationBlock` sólidos `TrackObstacle` publicados en
`TrackDefinition.obstacles()`; bloques solo en el tramo pleno, rampas abiertas), dentro del
corredor que OVE-132 ya reservaba sin arena ni valla y sin tocar gradas S00, spawn, meta visual ni
paneles. `TrackSurface.isPitLane/isDrivableAsphalt` exponen la banda sin cambiar el significado de
`isAsphaltLike` (árboles, conos y paneles conservan su contrato; una superficie sin boxes es
idéntica a la histórica). En Training no hay operativa de boxes: ni reparación, repostaje, parada
automática, limitador ni penalización; el tiempo corre igual. El diseño medido, el plano y la matriz
de aceptación viven en `docs/tracks/ove-139-pit-lane-design.md`.
`infrastructure.gdx.scenery.PitLaneRenderer` dibuja con culling y meshes cacheados el carril
texturizado con UV de mundo, la explanada con puestos pintados, los bloques, la meta ajedrezada
sobre el carril y las casetas modulares (cubierta, banda de color por slot, fachada y puertas) desde
exactamente la geometría física; se dibuja tras el terreno y libera batch, píxel y texturas en
`dispose()`. La vía aporta cobertura y porcentaje canónicos a través de `CheckpointLapTracker`
(OVE-143) y aparece en el minimapa como ramal atenuado sin cambiar la escala (OVE-146). Las
capturas GL reales están en `docs/evidence/ove-139/` y se regeneran con
`scripts/capture_ove139_evidence.sh`.

**Torres de control ovaladas (OVE-160–OVE-164).** `domain.track.ControlTowerVariant` describe el
arte preparado (`control-tower-oval-v1.png`, 2172×724 con canal alfa: cubierta gris, frente
curvo totalmente acristalado en el borde largo inferior de la imagen, pilares de hormigón
salientes y escalera exterior inclinada en un extremo) y las fracciones de silueta visible
(alpha > 10: 2060×623 px) de las que deriva la huella; el mate transparente con píxeles de
color a alfa ≤ 10 se limpia con `scripts/prepare_control_tower_oval_asset.java` sin tocar ningún píxel
visible. `ControlTowerPlacement` es un `TrackObstacle` inmutable con una única pieza convexa
estadio (el óvalo alargado: lados rectos y extremos semicirculares) construida una vez desde
centro, heading y dimensiones, dentro de la misma familia de contrato que `PitBuilding`:
`TrackDefinition` la publica en `obstacles()` (tras los bloques de boxes, antes de los árboles)
y `TrackDefinition.controlTowers()` la expone filtrada. `PracticeTrackControlTowers` ancla las
gemelas de Monza por progreso de arco y lateral firmado reutilizable (+260, exterior): la del
extremo de la primera chicane en progreso 2400 (341 unidades antes del panel de 150 m de S01) y
la de la salida de la Parabolica en 37200 (670 tras la puerta `CP-S09-EXIT`), ambas dentro del
intervalo de recta reservada que deriva `PracticeTrackRunoffs.metaStraightInterval` y validadas
contra asfalto/piano y la banda transitable de boxes; el borde interior de la huella queda a
lateral ≈197 (88 más allá del piano, en la misma línea de mobiliario que las gradas S00), fuera
de arena, valla, gradas, paneles, conos, puertas, spawn y meta. La rotación del sprite se
deriva de tangente y lado para que el frente acristalado mire a la recta desde cualquier lado,
y `mirrored` pone la escalera en extremos opuestos (oeste la norte, este la sur) para que las
gemelas no parezcan copias exactas. Como en OVE-138, son mobiliario sólido fuera de la ruta
válida: no cambian checkpoints, timing, colisiones en ruta ni la revisión
`practice-track-monza-v9`. `infrastructure.gdx.scenery.ControlTowerRenderer` carga cada textura
de variante una vez (validando sus píxeles), dibuja con culling por `visualBounds`, blending
restaurado y espejo por escala de batch negativa, sin recursos por frame; se dibuja en el pase
de suelo tras la valla y libera batch y texturas en `dispose()` idempotente. Las capturas GL
reales (conduciendo junto a cada torre a 800×600 y 1280×720, y la norte en los cinco niveles de
cámara) están en `docs/evidence/ove-160/` y se regeneran con
`scripts/capture_ove160_evidence.sh`.

El HUD es una capa flotante que se dibuja sobre el mundo, con cámara y viewport propios; puede superponerse a un panel según el encuadre y el zoom, y eso se considera normal. El contrato de los paneles es de mundo: no invadir asfalto ni piano, mantener el orden 150→100→50 y la distancia de arco, y no recortarse por el viewport en los encuadres verificados. `BrakingPanelPlannerTest` cubre la colocación en césped, el orden y las distancias; `BrakingPanelRendererTest` comprueba que todos los vértices cacheados quedan fuera de asfalto/piano; `BrakingPanelViewportTest` comprueba que las placas de aproximación y paso caben completas en el viewport lógico de 800 × 600 en todos los niveles de cámara (`CameraDistance.values()`). El renderer no conoce ni consulta el HUD.

## Cámara, resolución y HUD

La resolución lógica inicial es 800 × 600 (`VirtualScreenSize`). Las pantallas de menú comparten `ScreenBase`, que dispone un `FitViewport`, cámara ortográfica, `SpriteBatch` y fuentes. La ventana conserva la relación de aspecto mediante bandas cuando procede.

Stage 1 tiene dos cámaras y dos viewports independientes:

* La cámara del mundo aplica el seguimiento al coche y el nivel de zoom seleccionado. `FollowCamera` delega el cálculo continuo en `FollowCameraState` y el encuadre en `CameraFraming`.
* La cámara de HUD permanece fija para que textos e indicadores no cambien de tamaño con el zoom del mundo.

`CameraDistance` define niveles ordenados de `CERCANA` a `EXTREMA_LEJANA` (OVE-148 añade el quinto nivel), con factores 1.0, 1.125, 1.25, 1.375 y 1.5. `Re Pág` (Page Up) aleja un nivel y `Av Pág` (Page Down) acerca un nivel durante la conducción, sin pausar ni interferir con los controles del coche; los límites no hacen wrap y mantener la tecla no repite (un cambio por pulsación). `CameraDistanceState` es el único estado mutable compartido entre entradas de Stage 1. El nivel seleccionado se persiste por nombre de enum (`CameraDistanceSettingsStore`, preferencias LibGDX) como preferencia por defecto y se aplica al entrar en una carrera; desde OVE-148 todo cambio efectivo con `Re Pág`/`Av Pág` en partida guarda además por esa misma frontera (`ScreenFactory.saveCameraDistanceDefault`, inyectada en `TrackScreen`), de modo que nivel en juego, selección en Settings y siguiente entrada quedan sincronizados y sobreviven al reinicio. Si la persistencia falla en partida, el zoom de la sesión se mantiene y la preferencia anterior sigue vigente en la siguiente entrada. Al mostrar etiquetas, usar `displayName()` para convertir el identificador técnico a texto legible. La evidencia GL del nivel extremo, del ciclo de entrada y de HUD/minimapa a 800×600 y 1280×720 vive en `docs/evidence/ove-148/`.

`Stage1HudLayout` concentra la geometría de una banda compacta en la esquina inferior izquierda: velocidad con cifra dominante y unidad debajo, marcha dentro de un marco con el modo de transmisión debajo, RPM numéricas y un medidor lineal con escala continua cian/ámbar/rojo siempre visible y marcador móvil de RPM. El panel de esquinas redondeadas y el medidor usan alfa para mantener visible la pista; no se dibujan el nombre de la etapa, el nivel de cámara, los atajos ni la indicación de salida. `Stage1HudReadout` convierte la velocidad interna en unidades de mundo por segundo a una escala arcade de km/h únicamente para presentación; no altera la simulación ni su tuning. `EngineHudMeter` conserva el rango de RPM de la transmisión y marca la zona de redline. Evita crear fuentes, geometría o cadenas innecesarias cada frame; usa buffers reutilizables cuando el valor se actualiza con frecuencia.

### Tarjeta de notificaciones del entrenador (OVE-171)

`infrastructure.gdx.ui.NotificationCardState` es el estado de animación genérico y puro (sin LibGDX): recibe texto arbitrario y una `Config` opcional (total 10 s, fade-in 0,35 s, fade-out final 0,8 s y escritura 30 puntos de código Unicode/s por defecto), con `show`/`replace` que sustituye el mensaje visible reiniciando la animación, sin cola. `update(delta, active)` solo avanza conduciendo; con pausa, suspensión o modal el tiempo se congela y el mensaje no se pierde ni expira. `infrastructure.gdx.ui.NotificationCard` dibuja ese estado: fondo oscuro translúcido con borde fino y esquinas redondeadas coherentes con el resto del HUD, retrato pixel art a la izquierda (`assets/images/ui/trainer_portrait.png`, cargado una vez con filtrado nearest y liberado en `dispose()` por la pantalla propietaria) y texto a la derecha con wrapping calculado una vez sobre el mensaje completo (sin saltos al revelar caracteres), altura adaptada a las líneas y color/escala de batch y fuente restaurados tras dibujar. El widget no conoce vueltas, BEST/WORST, récords, rankings ni circuitos, y no dibuja nada cuando el estado está oculto.

`application.race.TrainingNotificationCoordinator` es el coordinador Training separado: observa el contador autoritativo de `LapTimer` una vez por frame y procesa cada vuelta válida exactamente una vez, comparando milisegundos redondeados con las referencias anteriores. La primera vuelta establece la referencia de sesión y solo se felicita si bate un récord persistido preexistente; BEST exige mejorar estrictamente la mejor vuelta anterior de la sesión, WORST superar estrictamente el peor, y los empates o intentos inválidos no anuncian nada. TRACK RECORD exige mejorar estrictamente el mejor récord persistido del circuito activo, capturado al entrar en Stage 1 (`HallOfFameQuery.bestDurationMillis`, antes de actualizar la clasificación); si no existen récords, la primera vuelta establece la referencia en memoria sin anunciar récord superado. La prioridad es TRACK RECORD &gt; BEST &gt; WORST, un solo mensaje por vuelta, y tras anunciar un récord la referencia en memoria pasa al nuevo tiempo para no reanunciarlo con vueltas peores. `reset(...)` reinicia referencias y deduplicación al cambiar de sesión/circuito. Los textos son locales y deterministas, en inglés como el resto de la UI.

`TrackScreen` observa el temporizador tras el paso de conducción, alimenta el coordinador (cuyo sumidero es el `show` genérico de la tarjeta) y dibuja la tarjeta después del minimapa, anclada en coordenadas virtuales en la esquina inferior izquierda, con ancho horizontal independiente del HUD circular situado abajo a la derecha (`Stage1HudLayout`) con márgenes respetados a 800×600 y 1280×720 y sin solapar HUD ni minimapa. La validación de vueltas, la persistencia y el diálogo de iniciales no cambian. Como el editor de iniciales vive en `HallOfFameScreen`, `ScreenFactory` conserva el estado puro entre pantallas: al abrirse el modal con un mensaje visible lo marca para preservarlo y en la siguiente entrada a Stage 1 la tarjeta reanuda su animación en lugar de expirar mientras se guarda el récord; sin modal, cada sesión nueva limpia el estado. Las capturas GL reales (vuelta real del autopiloto, texto WORST y un mensaje arbitrario a mitad de escritura y completo, en ambas resoluciones) están en `docs/evidence/ove-171/` y se regeneran con `scripts/capture_ove171_evidence.sh`.

### Minimapa reutilizable

`domain.minimap` define el contrato puro `ClosedTrackPath`: un camino cerrado inmutable de puntos en coordenadas de mundo, accesibles como primitivas, con `MinimapWorldBounds` finitos y no degenerados. `StaticClosedTrackPath` valida y copia geometrías sintéticas o externas; `MinimapProjection` normaliza mundo→panel con escala uniforme, centrado y padding, y convierte el heading del vehículo (grados horarios desde el norte) a un vector visual en coordenadas Y-arriba. Caminos con menos de tres puntos, área cero, coordenadas no finitas o puntos fuera de los bounds fallan de forma controlada.

`infrastructure.gdx.ui.TrackMinimap` es el widget gráfico reutilizable. No conoce `PracticeTrack`, `TrackScreen` ni la cámara del mundo: recibe un `ClosedTrackPath` y la pose primitiva del vehículo, y dibuja únicamente el recorrido cerrado y el marcador direccional en el viewport HUD, con fondo totalmente transparente y sin marco ni borde visibles. La silueta se dibuja en blanco con un trazo más grueso, construido con quads rellenos por segmento y uniones redondas; no usa `glLineWidth`, que en perfiles core suele quedar limitado a un píxel. La región del minimapa queda anclada a la esquina superior derecha con margen fijo; `resize()` recalcula su posición y la proyección sin recrear el renderer. `setPath()` permite cambiar de geometría conservando el widget. `setSpurPath()` adjunta además una polilínea secundaria abierta (el eje de boxes, OVE-146, adaptador `PitLaneMinimapPath`): se dibuja más fina y atenuada bajo el marcador único con la misma proyección uniforme, sin cambiar la escala del circuito principal. El widget posee un único `ShapeRenderer` dimensionado para el camino, incluidos los segmentos y las uniones del trazo, y lo libera en `dispose()`; el render reutiliza colores estáticos, la proyección y un `IntBuffer` de estado GL, sin crear objetos ni arrays por frame, y restaura el blending previo.

La integración de Stage 1 vive en `PracticeTrackMinimapPath`, un adaptador que lee directamente los samples autoritativos de `PracticeTrack.centerlineXAt/YAt` y sus bounds de asfalto, sin duplicar el trazado ni crear una segunda fuente editable. `TrackScreen` crea el adaptador y el widget una vez al construir la pantalla, actualiza el marcador con el mismo `Astra.Snapshot` interpolado que dibuja el coche y mueve la cámara, y lo dispone en `disposeExtra()`. El minimapa se dibuja después del HUD de tiempos dentro del viewport HUD, por lo que no sigue al zoom, cámara, scroll ni efectos del mundo. Un circuito futuro puede usar el mismo widget implementando `ClosedTrackPath` o aportando otro adaptador.

## Pantallas y ajustes

`WelcomeScreen`, `HallOfFameScreen`, `VideoSettingsScreen`, `WorkshopScreen` y `TrackScreen` son vistas LibGDX. `WelcomeScreen` presenta las opciones compactas Practice Track, Taller, Hall of Fame y Settings, mantiene las entradas heredadas Y/F1, añade H y T como atajos directos solo en Welcome (T conserva en Stage 1 su toggle de estabilidad) y permite navegar con flechas y Enter. El fondo `welcome-background-v1.png` y el wordmark transparente se cargan una vez por pantalla y se liberan con ella. `HallOfFameScreen` presenta un selector lateral de circuitos y el Top 10 local del circuito consultado, permite volver a Welcome únicamente con Escape y, ante un nuevo mejor tiempo elegible, ofrece el editor de tres iniciales. Usa `MenuModel` para el foco/scroll lateral, consume las acciones por flanco del `GameInput` y distingue foco de circuito (↑/↓) y circuito confirmado (Enter); el panel de récords no tiene acciones ni navegación izquierda/derecha. El fondo propio `hall-of-fame-background-v1.png`, la geometría y la fuente son propiedad de la pantalla y se liberan en `dispose()`. `VideoSettingsScreen` reutiliza el fondo de Welcome y su wordmark con paneles translúcidos separados para vídeo y cámara; su navegación sigue centralizada en `VideoSettingsMenuState`. `ScreenBase` es para pantallas de menú simples; Stage 1 extiende la misma base, pero añade recursos y un pase de mundo propio.

`VideoSettingsMenuState` mantiene selección y navegación puros: catálogo de resoluciones, modo ventana/pantalla completa, distancia inicial de cámara, aplicar, refrescar y volver. `VideoSettingsScreen` traduce acciones a operaciones sobre `VideoDisplaySettings`. Este último encapsula consulta/aplicación de modos mediante su backend, y separa persistencia a través de `VideoSettingsStore`. La preferencia de distancia tiene su propio `CameraDistanceSettingsStore`. Los adaptadores LibGDX resuelven I/O y preferencias; el estado de menú no lo hace.

Los ajustes inválidos o inaccesibles deben degradar a valores iniciales seguros cuando el adaptador lo contemple. Mantén los fallos de aplicar/restaurar visibles en el feedback del menú; no confirmes una preferencia como aplicada hasta conocer el resultado del backend.

`domain.race.TrainingLapRecord` y `TrainingHallOfFame` modelan entradas inmutables y el Top 10 ascendente por circuito. Desde OVE-177 cada récord lleva además el `carId` estable del coche conducido en esa vuelta (`null` en históricos sin persistencia de coche; el constructor histórico de cuatro argumentos se conserva y produce un récord de coche desconocido) y `withInitials` conserva ese ID al confirmar las iniciales; el orden del ranking sigue siendo solo por duración, estable en empates, con independencia del coche. El tiempo guardado se redondea a milisegundos para presentarlo como `m:ss.SSS`; los empates conservan el orden existente y una entrada nueva debe superar estrictamente el último puesto cuando la tabla está llena. `application.race.TrainingHallOfFameSession` carga una instantánea, captura únicamente el mejor tiempo de una vuelta completada y válida, mantiene el candidato elegible mientras se editan las iniciales A–Z y publica el nuevo ranking solo después de guardar correctamente. La transición de salida de Stage 1 consulta `LapTimer.completedLaps()` y `bestSeconds()`; una vuelta incompleta, inválida o marcada como ERROR no incrementa esos valores y no genera candidato.

`TrainingHallOfFameRepository` es el puerto de persistencia. `LocalTrainingHallOfFameRepository` guarda una tabla TSV versionada bajo `<user.home>/.overdrive-rally/hall-of-fame/`, con dos rutas separadas por la identidad de trazado:

* **Trazado activo** (`TrackDefinition.FIRST_CIRCUIT_ID = practice-track-monza-v9`): `practice-track-monza-v9.hof.tsv`. El nombre deriva solo de la revisión de trazado; la versión de formato (`FORMAT_VERSION = 2` desde OVE-177; la v1 histórica sigue leyéndose) vive en la cabecera del fichero, no en el nombre. OVE-87 cambió la anchura (v2→v3), OVE-93 añadió gradas sólidas y después amplió sus huellas (v3→v4→v5), OVE-104 añade conos dinámicos en los márgenes (v5→v6), OVE-132 la arena y el guardarraíl sólido (v6→v7) y OVE-139 la vía de boxes válida en Training (v7→v8) y OVE-149 el handling con peso (v8→v9), así que cada revisión cambia lo alcanzable; `practice-track-monza-v8.hof.tsv`, `practice-track-monza-v7.hof.tsv`, `practice-track-monza-v6.hof.tsv` y `practice-track-monza-v5.hof.tsv`, `practice-track-monza-v4.hof.tsv`, `practice-track-monza-v3.hof.tsv` y `practice-track-monza-v2.hof.tsv` se conservan intactos y no se migran ni se muestran.
* **Óvalo legacy** (`TrackDefinition.LEGACY_OVAL_TRACK_ID = first-circuit`): `practice-track-v1.tsv`, conservado literalmente. El juego activo nunca pide ese ID, así que sus tiempos no se migran, no se muestran y el fichero no se sobrescribe.

Revisión de trazado y versión de formato son conceptos distintos: sustituir el circuito cambia el ID (y el fichero), mientras que el esquema TSV mantiene su `FORMAT_VERSION`. Los IDs de trazado se validan con un patrón kebab-case y el path resuelto debe quedar dentro del directorio (sin `../` ni rutas absolutas). El fichero se lee una vez por sesión, tiene límite de tamaño, valida versión/filas y se sustituye mediante temporal y movimiento atómico cuando el sistema lo permite. Si la carga falla, la pantalla informa que los récords no están disponibles y el adaptador bloquea escrituras para no reemplazar datos válidos por una tabla vacía; un fallo de escritura no se reporta como guardado y no toca otros ficheros. `ScreenFactory` inyecta el repositorio (local en desktop, sustituible por una implementación en memoria en pruebas); `render()` solo lee snapshots. **OVE-177 — columna de coche y migración compatible:** la v2 añade una cuarta columna TSV con el `carId` estable en texto plano o el marcador `-` para coche desconocido; el lector acepta a la vez filas v1 de tres columnas y filas v2 de cuatro (en cabecera `1` o `2`) y trata columna ausente, vacía o `-` como desconocido, preservando cualquier otro ID aunque el catálogo actual no lo conozca. Leer nunca reescribe el fichero: solo un guardado legítimo posterior lo reescribe como v2 (temporal + movimiento atómico, como siempre), conservando tiempos, iniciales y orden de las filas legacy con su marcador de desconocido, sin inferir jamás el coche activo ni el de defecto. Un fichero corrupto o de versión no soportada sigue cargando como no escribible, así que una actualización nunca sustituye datos válidos por una tabla vacía.

La captura de iniciales pausa el ciclo `AttractCycle` hasta que el registro se guarda; una confirmación fallida conserva candidato e iniciales para reintentar. Tras guardar, la tabla vuelve a abrirse con el registro destacado y el ciclo arcade se rearma desde cero. No hay sincronización en red.

**OVE-117 — catálogo y consulta por circuito.** `domain.track.CircuitDescriptor` separa identidad de catálogo (`id`), nombre visible (`displayName`) y revisión de trazado (`trackId`). `application.track.CircuitCatalog` es un catálogo ordenado e inyectable que valida IDs y trackIds únicos; producción registra exactamente `CircuitDescriptor("monza", "MONZA", TrackDefinition.FIRST_CIRCUIT_ID)`, de modo que el nombre visible Monza no renombra `practice-track-monza-v6` ni su fichero TSV. Un catálogo de dos o más circuitos solo se inyecta en pruebas y no crea geometría, física ni circuitos jugables adicionales. Una selección desconocida cae en el primer descriptor (Monza en producción).

`application.race.HallOfFameQuery` coordina las consultas: mantiene una `TrainingHallOfFameSession` por `trackId`, selecciona/lee solo al entrar o confirmar un circuito y conserva el candidato de iniciales ligado al circuito que produjo la marca, no al último consultado. Navegar por el lateral solo cambia el foco; confirmar cambia la tabla; ninguna de las dos acciones escribe, crea candidatos ni mezcla rankings. Un trackId desconocido se rechaza en la captura en lugar de caer en Monza. Tras un guardado correcto se invalida explícitamente la sesión guardada y se recarga en la siguiente entrada, fuera de `render()`; así el fichero persistido es la fuente de verdad y no queda caché obsoleta. Los estados de tabla vacía (`NO RECORDS YET`) y de error de almacenamiento (`RECORDS UNAVAILABLE` más el mensaje del puerto) son distintos; un error nunca habilita escritura ni sustituye un fichero ilegible por una tabla vacía. Los tiempos, el Top 10, el orden, los empates y `m:ss.SSS` siguen siendo los contratos existentes.

`application.race.HallOfFameNavigation` es estado puro de presentación sobre `MenuModel`: opciones laterales con ID estable, ventana visible/scroll y foco separado de selección. El panel de récords no expone acciones ni un segundo panel de navegación; Escape vuelve a Welcome y Practice Track se inicia desde Welcome, no desde la consulta. `HallOfFameScreen` dibuja el lateral izquierdo, el título del circuito y la tabla derecha con el mismo fondo, paneles alfa, bordes redondeados y fuentes nítidas ya aprobados; reserva espacio para encabezados y estados para que no haya solapes a 800×600 ni 1280×720. Desde OVE-177 la tabla tiene columnas POS/DRIVER/CAR/LAP TIME: CAR muestra el modelo del `carId` persistido en cada registro (resuelto con `CarCatalog.labelForRecordCarId`, que usa `find`, nunca el fallback de `resolve` al coche activo/de defecto), de modo que los históricos v1 y los IDs no catalogados se rotulan exactamente «Desconocido»; el diálogo de iniciales muestra también el coche capturado junto al circuito. La pantalla recibe el `CarCatalog` del `ScreenFactory` (el constructor histórico de tres argumentos usa el catálogo de producción). `WelcomeScreen` añade la opción HALL OF FAME y la tecla H; H solo se consume en Welcome, no en Stage 1 ni en el editor de iniciales. Escape desde la consulta vuelve a Welcome y se conserva el último circuito consultado en memoria. Al salir de Stage 1 se selecciona el circuito de la sesión antes de abrir el Hall of Fame, por lo que el editor y el guardado usan su identidad de origen.

**OVE-177 — coche capturado al entrar en carrera.** `ScreenFactory.createTrackScreen` congela el coche confirmado entregado a esa pantalla (`noteRaceEntryCar`) y `captureTrainingResult` atribuye el candidato a ese ID de entrada, no al activo en el momento de la captura; las sesiones capturadas sin pantalla de Stage 1 (arneses/tests directos) conservan el comportamiento histórico de usar el coche confirmado actual. El ID queda fijado en el candidato pendiente de `TrainingHallOfFameSession`/`HallOfFameQuery`, así que sobrevive a la pausa, al editor de iniciales, a la navegación entre circuitos y a la recarga tras guardar, y solo se publica con el ranking cuando el guardado tiene éxito (un reintento conserva candidato e ID). Las capturas GL reales a 800×600 y 1280×720 —récords Porsche 911 Carrera, Astra, MINI John Cooper Works (OVE-178; su etiqueta cabe en una línea en la columna CAR) y Audi Q3 Sportback junto a un legacy v1 «Desconocido» cuya fila v1 se escribió byte a byte, se cargó sin reescribir y sobrevivió a la actualización a v2— están en `docs/evidence/ove-177/` y se regeneran con `scripts/capture_ove177_evidence.sh`.

### Taller y selección de coche (OVE-172)

`application.garage.CarCatalog` es el catálogo ordenado e inyectable de coches (producción: Astra primero, Porsche 911 Carrera después y Audi Q3 Sportback como tercer coche seleccionable y MINI John Cooper Works como cuarto (OVE-178), todos disponibles desde el inicio). `CarDescriptor` guarda solo metadatos y referencias de arte por path —ninguna textura ni estado gráfico—: nombre de pestaña, nota de variante documentada, vistas frontal/lateral del Taller y el `AstraSpriteSheet.ArtSet` cenital completo. Las dimensiones de la ficha son las de la variante documentada: **Opel Astra K 5 puertas (2015–2021)**, 4370 × 1809 × 1485 mm, batalla 2662 mm y peso omitido porque el peso en orden de marcha varía por motorización sin un valor único verificable; **Porsche 911 Carrera coupé (992)** según los datos técnicos oficiales de Porsche España, 4542 × 1852 × 1302 mm (altura PASM −10 DIN), batalla 2450 mm y 1520 kg DIN; el arte entregado conserva la carrocería gris grafito y el alerón grande de las fotos del PO (visual) y la ficha usa la variante Carrera coupé documentada. **Audi Q3 Sportback** (arte del PO, blanco con distintivo e-hybrid lateral): no hay fuente verificada de dimensiones en el repositorio, así que largo, ancho, alto, batalla y peso quedan sin confirmar en lugar de inventarlos. **MINI John Cooper Works** (arte del PO, tres puertas negro con pinzas y acentos en rojo; OVE-178): igual que el Audi, ninguna dimensión verificada de esta variante consta en el repositorio, así que largo, ancho, alto, batalla y peso quedan sin confirmar en lugar de inventarlos. Un dato obligatorio ausente se presenta como `To be confirmed`; batalla y peso solo aparecen cuando hay valor verificado.

Las prestaciones son compartidas porque los cuatro coches reutilizan la simulación exacta de Stage 1: `GamePerformance` deriva la velocidad máxima de `DrivingTuning.MAX_ENGINE_SPEED` con la escala HUD de `TrackDistanceScale` (909,1 u/s → 200 km/h), las marchas de `EngineTransmission.GEAR_COUNT` (6) y el 0–100 de un ensayo determinista registrado (sesión de producción en la recta de spawn con fracción de asfalto 1,0, gas pleno, dirección recta, paso 1/120 s y cambios automáticos: 100 km/h al paso 344, 2,866667 s → `2.9 s` en ficha). La prueba del catálogo repite el ensayo y falla si la puesta a punto cambia el resultado.

`WorkshopState` es el estado puro del Taller y distingue tres conceptos: coche confirmado activo, pestaña abierta (explorada/previsualizada) y foco. En la pantalla, ↑/↓ (y ←/→) exploran: abren la pestaña adyacente y el foco sigue a su tarjeta; mover el foco o pasar el ratón sobre una tarjeta (que previsualiza) nunca cambia el activo, y Enter confirma siempre el coche previsualizado —también con el foco en su fila lateral o en el botón SELECT CAR (`WorkshopScreen` ya no ramifica la confirmación según el elemento enfocado)—, persistiendo primero a través de `ScreenFactory.saveCarSelection`/`CarSelectionStore` (adaptador LibGDX `LibGdxCarSelectionStore`, namespace `overdrive-rally.garage`, espejo del store de cámara) y cambiando el activo en memoria solo tras el guardado correcto; Escape sale sin escribir. `ScreenFactory.restoreCarSelection()` se ejecuta al arrancar: valor ausente, obsoleto o ilegible vuelve a Astra. `OverdriveRallyGame` aplica `OPEN_WORKSHOP`/`EXIT_WORKSHOP` y pasa el coche confirmado a cada `TrackScreen`.

`WorkshopScreen` reutiliza `ScreenBase` y el viewport 800 × 600 con el fondo `workshop-background-v1.jpg`, con layout fiel al concepto aprobado conservando el estilo cian/ámbar de la app: barra lateral izquierda a filo completa (176 px) con una tarjeta compacta por coche (miniatura lateral en la tarjeta, nombre, acento ámbar en el activo, contorno cian en el enfocado; desde OVE-178 las cuatro tarjetas están compactadas para caber con el botón SELECT CAR a 800×600 y la etiqueta larga del MINI se envuelve en dos líneas a escala reducida dentro de su tarjeta); el coche explorado se muestra grande —frontal y lateral sin panel que los enmarque, sin etiquetas de vista ni título, apoyados sobre la misma línea de suelo sobre el fondo del taller—; abajo, la sección TECHNICAL DATA a todo el ancho del área principal (desde la barra lateral al borde derecho) con columnas Dimensions / Wheelbase / In-game Performance y filas etiqueta/valor alineadas. Sin resumen de coche activo redundante, sin pie de ayuda y sin botón Volver; el botón SELECT CAR naranja prominente muestra su pista `[ENTER]` junto al texto y pasa a SELECTED cuando lo explorado ya es el activo; un fallo de guardado muestra el error sin cambiar el activo. Ratón mediante `GameInput` (previsualizar con hover/clic en tarjeta, confirmar con clic en el botón). La cenital no aparece en el Taller —sigue siendo exclusiva de `TrackScreen`, que carga el `ArtSet` completo— y la pantalla libera en `disposeExtra()` el fondo y las vistas frontal/lateral (y miniaturas) de los cuatro coches.

El arte cenital se resuelve en `TrackScreen` desde el `ArtSet` del coche confirmado: `AstraSpriteSheet` y `AstraSuspensionSheet` se construyen con el conjunto de la carrocería (seis láminas, cajas de luces propias y layout medido; Astra conserva exactamente sus paths, sus tres cajas y su layout históricos como valores por defecto); la sesión, el footprint físico, la transmisión, los controles, el HUD, la cámara, el circuito, el audio, los efectos y el reinicio son los mismos para los cuatro coches: solo cambia el set de sprites dibujado. Para el Porsche, las medidas a alfa ≥ 16 son recto x 220–502, izquierda x 216–507 y derecha x 217–505 (todos y 48–668), con la misma altura visible de 621 px y por tanto la misma escala uniforme y el mismo pivote en Y; las cajas de luces inclusivas son (245, 567, 287, 606) y (436, 567, 478, 606), y las diferencias freno/reversa quedan confinadas en ellas. Los seis sets del Porsche fueron reparados contra el parpadeo de iluminación entre poses (`scripts/RepairPorscheAtlasLighting.java`): la celda recta de cada set es el cuerpo canónico y las celdas izquierda/derecha copian solo las ruedas delanteras giradas dentro de sus zonas (sin mezclar renders con distinta iluminación), quedando píxel-idénticas fuera de ellas con las cajas de luces intactas y las cotas sin cambios. El Audi Q3 Sportback se generó determinísticamente desde su única vista cenital del PO (`scripts/PrepareAudiQ3Assets.java`): escala a 621 px visibles (misma escala/pivote; cotas x 213–510, y 48–668 en las tres poses), poses de dirección sintetizadas por set desde su recta con cubrimiento de guardabarros, freno/reversa solo dentro de sus dos cajas de luces (235, 570, 316, 647) y (407, 569, 488, 647), y suspensión por transformaciones suaves (cizalla lateral en roll, compresión hacia la zaga en morro bajo) con las cajas de luces restauradas píxel-idénticas. El MINI John Cooper Works (OVE-178) se generó determinísticamente desde su hoja combinada del PO (`scripts/PrepareMiniAssets.java`; la hoja fuente se conserva en `mini-john-cooper-works-source-sheet-v1.png`, sha256 `651075a0…b5e66e8`, con alfa real: fondo alfa 0, máximo 254): split por las bandas vacías medidas (frontal x 252–733/y 61–454, lateral x 39–968/y 562–947 —la vista lateral cruza la mitad horizontal—, cenital x 1003–1479/y 31–1001 morro arriba), escala a 621 px visibles (cotas x 209–513, y 48–668 en las tres poses), ruedas delanteras medidas sobre el arte cenital (meseta de guardabarros y 156–196 en el borde x 223/498; centros (239,176) y (482,176); banda oscura del neumático a 6–26 px del borde de silueta —el cuerpo negro impide la regla de componente oscuro tocando fondo del Audi—) variando solo dentro de sus zonas y sin vaciar carrocería a transparencia, cajas de luces traseras medidas (racimos rojos x 249–272 y x 452–472, y 605–631, más 14 px de halo: (235, 591, 286, 645) y (438, 591, 486, 645)), y suspensión por las mismas transformaciones suaves del Audi con las cajas restauradas píxel-idénticas. Las capturas GL reales de los cuatro coches en Taller y en pista están en `docs/evidence/ove-172/` y se regeneran con `scripts/capture_ove172_evidence.sh`.

## Efectos visuales y audio

Las reglas y estados temporales de efectos reutilizables están en `domain.effect`: `SmokeTrail`, `GrassTrail`, `TireRubberTrail`, `SandDustTrail` y `BrakingFeedback`. Los adaptadores LibGDX `AstraSmokeEffect`, `AstraGrassEffect`, `AstraTireRubberEffect` y `AstraSandDustEffect` convierten esos estados en dibujo. `SandDustTrail` (OVE-141) es la polvareda amarilla persistente de la arena: pool fijo de 320 bocanadas ancladas al mundo, emisión por distancia (13 u) en cada rueda con contacto de arena y movimiento real —sin exigir acelerador, así que inercia, freno y reversa también levantan polvo, pero un coche parado no emite—, vida de 2,0 s con expansión 9→40 u y alfa pico 0,72 en arena oscura legible contra la banda clara; al salir de la arena cesa la emisión y la nube sigue disipándose. Es independiente del humo de motor: no lo sustituye ni comparte voces, ganancia o liberación con el audio. Las estelas y partículas tienen límites de vida/cantidad para controlar memoria; una huella persistente debe tener expiración y no crecer sin límite. OVE-111 distingue la solicitud de reversa del freno de servicio: `BrakingFeedback` recibe `reverseEngaged` y no dispara el WAV de frenada ni la goma por usar S/Down como acelerador en R; el freno de mano sigue generando la frenada real en ambos sentidos.

Stage 1 define el orden de dibujo: terreno (con la arena inmediatamente tras el piano), vía de boxes (carril, explanada, marcas, bloques y casetas, OVE-144), paneles, gradas, guardarraíl, conos (sombras y sprites), sombra de suelo del pájaro, efectos de hierba/polvo de arena/humo/goma, vehículo, copas de árboles y sprite elevado del pájaro, y luego HUD. La sombra del pájaro se dibuja antes del coche para permanecer en el suelo; el sprite se dibuja después para leerse por encima de Astra. Los efectos que siguen al coche reciben el snapshot visual y la superficie derivada de la simulación; no mueven la pista ni el mundo. Los adaptadores son dueños de los renderers que crean y se liberan al disponer la pantalla.

`EngineAudio` y `AstraBrakingAudio` viven en `infrastructure.gdx.audio`. Reciben datos de la sesión o las acciones de frenada, convierten el estado a sonido LibGDX y administran las voces/loops. La simulación produce el snapshot de motor una vez; HUD y audio consumen el mismo estado. Pausa, pérdida de foco y salida de Stage 1 deben detener o suspender el audio de esa sesión.

**OVE-124 — motor por marchas con los WAV del PO.** `EngineAudioMixer` (política pura sin LibGDX) mezcla siete capas continuas — ralentí, luego 1ª–6ª — desde el `EngineTransmission.Snapshot` autoritativo: el ralentí cubre el reposo a 1000 RPM y se funde con 1ª hasta 1500 RPM; el pitch por capa es `(RPM/referencia)^0,7` acotado a [0,70, 1,45] (referencias 3100 RPM en 1ª y 4000 RPM en 2ª–6ª, `EngineAudioMixer.referenceRpmForGear`) y la ganancia es 0,42 + 0,28·carga con suavizado, más rápido durante el cambio/cooldown. Durante un cambio aceptado las capas de origen/destino se cruzan con `shiftProgress` (al entrar ya suena la relación resultante, sin reproducir la aceleración desde cero); al soltar gas, sostener RPM o acelerar parcialmente solo cambian pitch/ganancia de la capa vigente. En R se conserva la política OVE-111: capa de 1ª reutilizada con carga de reversa, sin recorrer marchas hacia delante ni disparar transitorios. `EngineAudio` carga una sola vez los derivados de `assets/audio/engine/gears/derived/` (siete bucles, más el transitorio `gear-shift-switch-v1` para subidas y `gear-shift-down-v1` para reducciones; nueve `Sound` en total, como máximo dos capas audibles en un fundido y un transitorio por tipo) y posee su pausa/reanudación/stop/dispose; `EngineAudioMixer.consumeShiftEvent` dispara cada transitorio exactamente una vez por par (origen,destino) aceptado — una reducción rechazada por protección nunca entra en `shifting`, así que no suena — y sincroniza la base en frames inaudibles o tras stop, de modo que reanudar nunca reproduce transitorios antiguos. Fallos de carga/play degradan el audio de motor a silencio sin detener el juego.

Los frenazos se conservan intactos: `AstraBrakingAudio` sigue siendo propietario separado de `effects/car-braking-v1.wav` con su volumen 0,58 y su disparo `BrakingFeedback`; no comparte voces, ganancia ni liberación con el motor, así que una frenada fuerte o de mano suena simultánea con motor y reducción (`EngineAudioBrakingRegressionTest`). Los tres bucles OVE-40 quedan en disco sin cargar (fuente conservada), ya no son la ruta de runtime.

El contenido de audio está organizado en `assets/audio/engine/`, `assets/audio/engine/loops/`, `assets/audio/engine/gears/` (originales del PO intactos), `assets/audio/engine/gears/derived/` (bucles/transitorios derivados) y `assets/audio/effects/`; los inventarios y notas de recursos se documentan junto a los propios assets y en `assets/audio/engine/gears/derived/OVE-124-engine-gear-catalog.json`. Mantén la fuente original, los samples preparados y su catálogo identificables; no cargar/crear clips nuevos cada frame. Los derivados se regeneran con `python3 scripts/prepare_ove124_engine_gear_loops.py` (segmentos estables con crossfade de seam de 20 ms, método OVE-40; los numerados no son barridos de ralentí a corte, solo suben ≈20 % de fundamental en toda la grabación).

## Recursos y ciclo de vida LibGDX

Un objeto que crea `Texture`, `SpriteBatch`, `ShapeRenderer`, `BitmapFont`, `Sound`, `Music` u otro recurso nativo de LibGDX es responsable de liberarlo. `TrackScreen` dispone de sus sprites, renderer de pista (propietario también de las tres texturas de terreno —hierba, asfalto y arena— vía `TerrainTextures`), renderer de efectos, `ConeRenderer`, `GuardBarrierRenderer`, `BirdRenderer`, `TreeRenderer`, `ProjectedShadowRenderer` implícito y audio. `AstraSpriteSheet` posee y libera las tres texturas (normal, frenado y reversa), incluso si la construcción falla después de cargar solo una. `BirdSpriteSheet` libera su única textura; `BirdRenderer` libera el atlas, su batch y su componente de sombra; cada `ProjectedShadowRenderer` libera su textura y su batch. `ScreenBase.dispose()` libera lo que crea la base una sola vez y delega recursos adicionales al hook de la subclase.

Reglas de ciclo de vida:

1. Crear recursos gráficos/audio cuando el contexto LibGDX exista, nunca desde inicializadores estáticos.
2. Cargar recursos fuera de `render()`; reutilizarlos a lo largo de la vida de la pantalla.
3. Actualizar matrices y viewport en `resize()` sin duplicar cámaras ni sustituir el estado de simulación.
4. Liberar en `dispose()` todo recurso creado por el propietario, exactamente una vez.
5. Al transferir una referencia compartida, dejar claro quién la posee; las pantallas consumidoras no destruyen servicios globales como `GameInput`.

## Entrada

`GameInput` consulta teclado/ratón y, cuando se inicializa el backend de gdx-controllers, una muestra del Joy-Con seleccionado en el hilo de render. Adapta ambas fuentes a `DrivingActions` y acciones de menú. La muestra ocurre una vez por frame en `OverdriveRallyGame` antes de renderizar la pantalla. Las acciones por flanco sirven para zoom, confirmar o transición; las mantenidas alimentan acelerador/freno. OVE-111 conserva simultáneamente los flags de acelerador y freno cuando W y S están pulsados; la prioridad de frenado y la negativa a engranar R se resuelven en el dominio, no borrando la entrada en el adaptador. Tras cambiar de pantalla, selección, foco o reconexión, el Joy-Con espera una muestra neutra; el teclado mantiene su regla de liberación propia.

No añadas lecturas directas de teclado ni de `Controllers` a varios componentes para una misma acción. Amplía `GameInput` y pasa snapshots/acciones normalizados a quienes los necesitan. El mapa de acciones del Joy-Con y su perfil lógico L/R se guardan en la preferencia `overdrive-rally.controller`; los IDs del backend son solo de sesión. La configuración de botones valida colisiones por contexto, y la selección persistida se restaura solo cuando hay una única coincidencia individual inequívoca.

## Navegación reutilizable de menús

`application.menu.MenuModel` contiene la mecánica genérica de selección independiente de LibGDX: recibe una lista inmutable de `MenuOption` con ID estable y etiqueta, y la capacidad visible. `MenuAction` representa `UP`, `DOWN`, `CONFIRM` y `BACK`; `MenuResult` devuelve el tipo de resultado, la opción enfocada y el intervalo visible `[visibleStart, visibleEnd)`. El modelo valida IDs duplicados, admite listas vacías o de una opción, conserva el foco al reemplazar opciones por ID y mantiene el elemento enfocado dentro de la ventana cuando se desplaza o se hace wrap.

La infraestructura convierte flancos de `GameInput` en acciones del modelo y traduce el ID confirmado a una transición o acción propia de la pantalla. `WelcomeScreen` configura Practice Track, Hall of Fame y Settings; mantiene los accesos rápidos Y, H y F1. `HallOfFameNavigation` reutiliza el mismo modelo para el lateral de circuitos, con foco y selección separados y una ventana de scroll que mantiene el foco visible. `VideoSettingsMenuState` adapta el catálogo dinámico de resoluciones, distancia de cámara y acciones de pantalla a opciones estables, pero conserva la semántica de aplicar resolución y persistir cámara. `VideoSettingsScreen` renderiza los paneles y sus listas: el paginado de resoluciones es independiente de la columna de cámara/pantalla, mientras el foco global se mantiene visible. El modelo no crea ni posee recursos gráficos; las pantallas siguen siendo propietarias de fuentes, texturas, batches y formas.

## Flujo por frame de Stage 1

```text
OverdriveRallyGame.render()
  ├─ GameInput.poll()                         una muestra de entrada
  ├─ TrackScreen.render(delta)
  │   ├─ procesa salida/zoom y suspensión
  │   ├─ avance por TrackSession (paso fijo, incluido el ambiente determinista)
  │   ├─ obtiene snapshots interpolados del coche y motor y la vista del pájaro
  │   ├─ actualiza cámara, efectos y audio desde esos snapshots
  │   ├─ dibuja pista → paneles → gradas → guardarraíl → conos → sombra del pájaro →
  │   │  efectos → Astra → árboles → sprite del pájaro en el viewport del mundo
  │   ├─ dibuja HUD de velocidad/tiempos en el viewport independiente
  │   ├─ actualiza y dibuja el minimapa HUD con el mismo snapshot
  │   └─ observa la vuelta, avanza (si conduce) y dibuja la tarjeta del entrenador
  └─ endFrame(): transición solicitada, si existe
      └─ reemplaza y dispone la pantalla saliente
```

La sesión actualiza la lógica a 120 Hz máximo, independientemente de los FPS de render. No introduzcas un segundo avance de simulación en el renderer, en los efectos gráficos o en el audio.

## Pruebas y verificación

La mayoría de reglas puras se prueban con JUnit 5 sin crear ventana. Las pruebas de integración cubren pasos de sesión, interacción conducción/superficie, selección/ciclo de cámara, navegación de Settings, transiciones, framing y expiración de efectos. Hay utilidades de test LibGDX headless cuando una clase necesita un contexto mínimo. OVE-93 añade pruebas puras de geometría convexa, gradas rectas/curvas sin huecos, colocación segura y paneles, separación y visibilidad conjunta de los tres grupos de S00 en la panorámica, y del solver (frontal, oblicuo, tangencia, esquina, interior de curva, dos caras, contacto persistente, separación, máxima velocidad y muro fino), además de integración de sesión a 30/60/144 FPS y de renderer cacheado con culling y dispose. OVE-104 añade pruebas de impulso entre masas finitas, separación sin impulso, conservación de energía, estático↔dinámico y no tunneling del cuerpo pequeño a 200 km/h; colocación de conos contra toda la pista y objetos existentes; atlas con alfa; y transiciones de sesión de primer lanzamiento, aterrizaje, segundo golpe/rodadura, reposo, pausa y reset. OVE-110 añade pruebas puras del planificador (primer vuelo dentro de su ventana, un solo pájaro, separación entre vuelos, misma semilla → mismo vuelo, reset), de la animación de alas, del atlas original con cuatro siluetas distintas y alfa real, de la proyección genérica de sombra (tamaño, desplazamiento y opacidad frente a altura) y del ciclo de vida de los renderers (culling, dispose idempotente, fallo tras dispose). La integración comprueba que pausa congela y reanuda el mismo vuelo, que reset lo descarta, que la trayectoria es determinista a 30/60/120 FPS, que cada vuelo cruza el viewport vivo de la cámara de seguimiento en todos los zooms con el coche conduciendo, que la frecuencia no depende del recorrido del foco ni de la longitud de pista y que coche, conos, cronómetro y transmisión son idénticos con el pájaro activo o desactivado, incluso durante un impacto contra un cono. OVE-111 añade pruebas puras y de sesión del temporizador de solicitud, cancelación por pausa/reset, rechazo de rebote, W→avance tras transición, freno de mano y W+S, tope de 25 km/h, coast y dirección con signo, materiales de hierba, determinismo a 30/60/120 FPS, escape tras impacto frontal/oblicuo contra gradas rectas y curvas y tras un cono, y del atlas de reversa (alfa, silueta, pivote, regiones y tres poses).

OVE-117 añade pruebas puras del catálogo (Monza único, identidad `practice-track-monza-v6`, duplicados/fallback), del coordinador de consulta (dos circuitos aislados, A→B→A sin escrituras, candidato ligado al origen, error de almacenamiento seguro, conservación byte a byte del fichero Monza actual), de la navegación (una/varias/muchas opciones, scroll y paneles) y del acceso H/OPEN_HALL_OF_FAME. La evidencia GL `docs/evidence/ove-117/` usa el `WelcomeScreen` y `HallOfFameScreen` de producción con repositorios temporales y un catálogo largo solo de prueba, a 800×600 y 1280×720. OVE-124 añade pruebas del mixer por capas (ralentí, fundido de reposo, pitch comprimido/acotado, parcial/sostener/soltar gas, fundido origen→destino con `shiftProgress`, reversa en 1ª), eventos únicos de subida/reducción con sincronización de base tras pausa/stop, lifecycle acotado y fallo parcial del adaptador, recursos intactos/derivados con seams continuos, y la regresión obligatoria de frenazos simultáneos con motor y reducción; la evidencia audible/renderizada y la matriz de aceptación viven en `docs/evidence/ove-124/`. OVE-132 añade pruebas de la geometría de arena (reserva de la recta, exteriores de curva, clamp por rayo con anchuras extremas, determinismo), de la valla (distancia configurada en metros, huecos ante gradas, chunks y continuidad), del sampler de tres superficies, de la integración en sesión (arena e impactos frontal/oblicuo/a 909/marcha atrás contra la valla, pausa/reset) y de los meshes cacheados; la evidencia GL real a 800×600 y 1280×720 vive en `docs/evidence/ove-132/`. OVE-139 añade pruebas del polvo por rueda (contacto, persistencia tras salir de la arena, pool acotado, teletransporte y adapter sin GL), de la geometría de boxes (monotonía canónica con wrap, banda y bordes taperizados, despejes, grip con contacto mixto), del tracker por ambas rutas (vuelta por pista y por boxes, parada/reversa/repeticiones sin progreso, atajos por hierba sin crédito, meta extendida una sola vez), del renderer cacheado con culling y layout vacío, de los árboles cercanos (márgenes métricos por muestra, visibilidad medida en el anillo de copa y corredor de boxes libre) y del ramal del minimapa sin cambio de escala; la evidencia GL real a 800×600 y 1280×720 vive en `docs/evidence/ove-139/`.

OVE-171 añade pruebas puras del estado genérico de la tarjeta (defaults de fade/escritura, texto arbitrario, reemplazo a mitad de escritura, congelación por pausa/modal, expiración, Unicode por puntos de código y configuración inválida), del coordinador Training (primera vuelta con y sin récord previo, BEST/WORST estrictos, empates en milisegundos redondeados, prioridad y actualización de la referencia de récord, invalidación, deduplicación observando el mismo contador durante muchos frames, reset y entrega al control genérico), del layout del widget frente al HUD y el minimapa a 800×600, del retrato comprometido y de la referencia persistida por circuito de `HallOfFameQuery`; la evidencia GL real vive en `docs/evidence/ove-171/`.

OVE-172 añade pruebas puras del catálogo (orden Astra→Porsche→Audi, dimensiones de la variante documentada, `To be confirmed` ante un dato ausente —incluido todo el Audi—, rutas de arte existentes), de las prestaciones compartidas contra `DrivingTuning`, la escala HUD, `EngineTransmission.GEAR_COUNT` y el ensayo determinista 0–100 de la sesión real, del estado del Taller (explorar sin confirmar, foco distinto de pestaña abierta y de activo), de la persistencia de la selección (defecto Astra, reinicio, ID obsoleto, fallo de guardado), del puntero en `GameInput`, de los atlas del Porsche y del Audi (seis láminas 2172×724 por coche, cotas a alfa ≥ 16, invariancia píxel a píxel fuera de las zonas de rueda delantera en los seis sets, diferencias de luces confinadas a las cajas publicadas, sets de suspensión con lámparas registradas) y de la pantalla del Taller (teclado y ratón, confirmación y fallo de guardado, salida con Escape); la evidencia GL real vive en `docs/evidence/ove-172/`. OVE-178 añade el cuarto coche a ese contrato: orden Astra→Porsche→Audi→MINI en el catálogo, dimensiones del MINI todas `To be confirmed`, etiqueta de récord «MINI John Cooper Works», selección/persistencia del MINI con reinicio, flujo de teclado (Enter sobre su fila enfocada) y ratón del cuarto coche con la barra lateral ajustada a cuatro tarjetas sin solapes a 800×600, y `MiniAtlasTest` (seis láminas 2172×724, cotas a alfa ≥ 16 x 209–513/y 48–668, invariancia píxel a píxel fuera de las zonas de rueda delantera, diferencias de luces confinadas a las dos cajas publicadas, sets de suspensión con lámparas restauradas) para los atlases generados por `scripts/PrepareMiniAssets.java` desde la hoja combinada del PO conservada en el repo; la evidencia GL de `ove-172` y `ove-177` se regenera incluyendo al MINI (frontal/lateral en el Taller, poses izquierda/derecha con frenada y reversa en pista, fila MINI en el Hall of Fame). La suite completa conserva cuatro fallos preexistentes ajenos a OVE-172 (`AstraAdvanceTest` ×2, `EngineTransmissionTest` ×1 y `GrassTrailFrameRateTest` ×1, reproducidos idénticos en `d24fd4f` sin estos cambios); ningún test nuevo los agrava.

Comandos habituales:

```bash
mvn compile
mvn test
mvn compile exec:exec
```

El launcher incluye `-XstartOnFirstThread`, necesario en macOS. Los mensajes de backend gráfico/audio en entornos sin dispositivo nativo deben distinguirse de fallos de aserción: revisar el código de salida y el informe de Surefire.

## Reglas para cambios futuros

* Amplía paquetes existentes cuando la responsabilidad encaje; crea otro solo ante una necesidad concreta.
* Mantén una fuente autoritativa para cada estado: física en `TrackSession`/`Astra`, zoom en `CameraDistanceState`, y preferencias en sus stores.
* Pasa datos del dominio a la presentación; no hagas que la pantalla vuelva a calcular física o superficie por separado.
* Conserva un único paso de simulación por frame y deriva HUD/audio/efectos del mismo snapshot.
* Acota colecciones temporales y da TTL a huellas u otros elementos que permanecen en el mundo.
* No construyas recursos, fuentes, meshes o buffers nativos en `render()`.
* Añade pruebas para reglas, límites, transiciones y fallback al extender un comportamiento.
* Actualiza este documento y el mapa de `AGENT.md` cuando aparezcan, se muevan o cambien de responsabilidad paquetes o sistemas importantes.

El atajo T de Stage 1 selecciona explícitamente el modelo original anterior a OVE-149 (`Astra.advanceStable`) o el deportivo por ejes. El modelo estable conserva las ecuaciones longitudinales originales, dirección bicicleta sin memoria de yaw y recuperación lateral exponencial por superficie. El HUD muestra solo `(T)` con color de estado.

OVE-179: HUD circular de 116 unidades en la esquina inferior derecha. La tarjeta del entrenador tiene ancho preferido 320, alto mínimo 50 adaptable al texto y alineación izquierda; su tamaño no deriva del diámetro del HUD. El layout reserva separación respecto al dial.


### Fantasma personal de Practice Track (OVE-191)
`TrackSession` alimenta `PracticeGhost` con los mismos tramos de simulación y las fronteras de vuelta del cronómetro existente. El grabador solo conserva la vuelta válida más rápida de la pareja versión de circuito/coche, con muestras de posición y orientación acotadas y reproducción interpolada. `LocalPracticeGhostStore` guarda una copia versionada por pareja en `~/.overdrive-rally/practice-ghosts`, independiente del Hall of Fame. El render de Stage 1 es optativo (`G`) y no interviene en la simulación.

La neutralización compartida de GameInput solo incluye al Joy-Con mientras está seleccionado y conectado. Un backend sin selección o un mando desconectado no bloquean T, G ni los efectos del teclado; ControllerInput conserva su protección de reconexión. Settings permite saltar entre columnas con izquierda/derecha y conserva el foco de cada una.


### OVE-202 — Resumen de Training

`CheckpointLapTracker` registra `CompletedLap` al confirmar una vuelta válida con el
mismo cruce de meta y los sectores de `SectorTiming`, antes de limpiar los parciales.
`TrackSession.completedPlayerLaps()` expone una copia inmutable del historial del jugador;
el tracker del rival es independiente. `TrainingSessionSummary` calcula mejor vuelta,
media y mejora respecto a la primera sin depender de GDX. Al salir con ESC,
`OverdriveRallyGame` captura el candidato al Hall of Fame exactamente una vez y presenta
`TrainingSummaryScreen` mediante la fábrica. El informe no avanza la simulación ni
activa el ciclo attract; Enter/Esc continúa al flujo de ranking/iniciales existente.
Las flechas cambian la página de seis vueltas; todas usan la misma escala de tiempos.


### OVE-203 — Fuel y boxes de equipo

`FuelTank` posee inventario, capacidad, umbral de reserva y consumo por tiempo
simulado y carga de motor. Cada `Astra` usa uno independiente. El catálogo
`CarDescriptor` proporciona especificación de fuel y `TeamLivery`; mientras
los coches comparten el mismo powertrain se usa una configuración lúdica común
(32 L, reserva 6 L, 0,004 L/s ralentí, 0,060 L/s carga máxima). A cero se bloquea
la fuerza motriz tanto en D como en R, manteniendo freno y dirección. El sport
model limita la energía cinética no motorizada por el presupuesto de arrastre
para evitar creep numérico al detenerse; con fuel conserva la física anterior.
El piloto rival compara fuel disponible con presupuesto conservador de otra
vuelta y margen de boxes antes de la bifurcación y conserva ese motivo hasta
aparcar; su contador de vueltas sigue usando los checkpoints existentes.
`TrackSession` rellena el coche una sola vez cuando el servicio avanza de
SERVICE a RETIRING (10 s de trabajo); no altera cronómetro ni física de boxes.
La opción `fuel.infinite` se persiste en Settings y se aplica a ambos depósitos
al entrar en Training. `DrivingHud` recibe exclusivamente el snapshot del
jugador. `PitLaneRenderer` y `PitServiceRenderer` toman la misma librea de los
descriptores: franja del garaje, marca de la plaza y todas las celdas del atlas
de la cuadrilla. Las cuatro esquinas amarillas del objetivo de aparcamiento son solo pintura orientativa,
situada sobre pavimento; la aceptación de la plaza conserva su geometría.
El Subaru está en el catálogo como descriptor de rival, no
como nueva selección del garaje.

### OVE-204 — Parrilla y semáforo de salida

`StartGridLayout` deriva el pórtico y seis plazas escalonadas de la meta y
el eje del circuito. Rechaza trazados que no admitan la parrilla sobre asfalto.
Es decoración permanente, sin colisiones ni cambios de spawn, cronómetro o
identidad del trazado. `StartGridRenderer` construye geometría estática una vez:
pintura y sombra bajo los coches, pórtico estrecho encima; no posee recursos GL
ni conoce reglas de Training o Race. `TrainingStartLights` avanza en el paso
fijo y alterna ámbar/oscuro cada 0,5 s de simulación; pausa no altera fase.
El renderer lee el estado inmutable `StartLightSignal` (aspecto y número de
lámparas). La secuencia competitiva de OVE-216 usa el mismo contrato sin
modificar el parpadeo ámbar de Training libre.

### OVE-205 — Vueltas del jugador en el HUD

`TrackSession.playerLapProgress()` toma el numerador exclusivamente del
`LapTimer` del jugador, actualizado por los cruces válidos del tracker. No
mantiene un segundo contador; entradas a boxes, pausa, parciales y vueltas
inválidas no incrementan ni limpian la cuenta. Una nueva sesión empieza en
0/0. `LapProgress` representa el par completadas/total: Training devuelve n/n
sin límite; el futuro Race proporcionará un objetivo fijo n/total.
`LapTimerHud` únicamente formatea y dibuja LAPS en su propio panel (una fila
más alta), sin conocer el modo ni el tracker del rival. Hall of Fame y resumen
de ESC siguen utilizando sus fuentes existentes.

## OVE-207 — Training One to One

Training One to One es una entrada independiente del Practice Track libre. El menú Welcome
abre el estado puro `DuelSetup` (descriptor de rival, descriptor y definición del circuito
jugable, objetivo positivo de vueltas). `ScreenFactory` congela la selección al entrar, construye
la misma `TrackSession` con su política de duelo e inyecta el arte y las especificaciones de
combustible de cada coche. El resultado del duelo no se guarda en el Hall of Fame ni en el
fantasma de Training libre, cuyo flujo se conserva.

`DuelScore` posee la cuenta atrás de tres segundos simulados, el objetivo y el resultado
inmutable de la primera llegada. Ambos coches esperan en posiciones pintadas diferenciadas
y avanzan sobre el mismo reloj de paso fijo. El primer cruce en sentido válido de meta arma
cada cronómetro de vuelta ordinario; solo los cruces válidos posteriores aumentan el contador.
Cada `CheckpointLapTracker` registra además el tiempo transcurrido de sesión y el instante
exacto de la última llegada válida, incluidas las fracciones dentro del paso fijo. Se consumen
ambas trayectorias antes de decidir el resultado, independiente del orden de actualización.
ESC abandona un duelo inacabado; al finalizar se congela la simulación y se muestra el
resultado, sin registrar una marca de Training.

`TrackContactResolver` posee una sola lógica de contactos coche-estáticos, coche-conos y
coche-coche, y las trayectorias resueltas con sus fracciones temporales. No conoce pilotos,
cronómetros ni HUD. `TrackSession` avanza los coches, resuelve los contactos (incluida la
corrección conjunta de solapamientos finales) y alimenta cada trayectoria resuelta mediante
un único método de cronometraje; el fantasma opcional de Training solo observa los segmentos
del jugador. Los conos avanzan una sola vez. El rival del duelo reutiliza el piloto IA y las
reglas de boxes y combustible, pero no selecciona tandas aleatorias de Training libre. El
% de pista válida es común para ambos participantes y no introduce el reglamento futuro de Race.

### Ajustes de validación del duelo

La selección conserva el coche del Garage como valor inicial, pero `DuelSetup.Selection`
congela el coche propio, rival, circuito y vueltas de ese duelo sin persistir otra elección del
Garage. `DuelPreviewArt` obtiene miniaturas cacheadas de las cajas visibles de los sprites
rectos de los modelos reales y proyecta el trazado cerrado del circuito desde su geometría
canónica. No carga texturas de frenado/reversa ni genera nuevos coches.

`DuelConeLayout` traslada exclusivamente la fila de conos del centro de la pista al borde
despejado de la calzada, conservando el identificador, progreso y orden de la fila. La lista
de `ConeBody` de la sesión y el resolver de contactos comparten esas posiciones, que
también usa el render y recupera reset. Training libre mantiene las posiciones originales.

`DuelGap` mide el diferencial firmado desde la salida común, comparando el instante de paso
registrado por quien va por delante en el punto de progreso canónico del otro. Usa las
trayectorias resueltas del mismo paso fijo y la proyección común de `TrackSurface` (incluida
la ruta de boxes). Si aún no existe un paso comparable, o el coche sale de pista, no inventa
un tiempo. El valor positivo indica retraso del jugador; el negativo, ventaja. Es observación,
no interviene en la física, validez de vueltas ni resultado. Solo se muestra en el panel LAPS
del duelo; el Practice Track no añade filas.

`DuelReport` congela el resultado y las listas inmutables de vueltas válidas de ambos
participantes al finalizar o abandonar. La pantalla de resultado muestra un trofeo solo
cuando hay un ganador, los tiempos finales disponibles y las barras agrupadas de vueltas
en una escala común paginada con origen cero y miniaturas de los coches participantes. No rellena vueltas incompletas ni inventa tiempos de llegada.

### OVE-210: landscape and visitor zones
Monza authoring lives in `PracticeTrackScenery`: the fixed world-space parking and terrace
modules follow the annotated panorama, while small camps retain the generic fence anchoring.
`CircuitScenery.Configuration` accepts explicit zone placements and optional
`CircuitLandscape.Configuration`, independently of occupancy. `CircuitLandscape` validates
visitor paths and water against the racing surface and deterministically distributes visual
groves; visual trees/furniture do not join `TrackDefinition.obstacles()`.
`CircuitLandscapeRenderer` caches triangulated water contours, access strips and ripples and
draws before the pit lane and world furniture. The existing scenery atlas and tree renderer
draw buildings, stands and grove art. `TrackScreen` and the reusable panorama capture both
consume this configuration; physics, track identity, timing and AI remain unchanged.

### OVE-208: rival collision recovery
`TrainingRivalStint` owns the driving/box lifecycle and a `TrainingRivalRecovery` controller
for on-track driving (free Training and One to One). `TrackSession` reports the preceding
resolved static/cone/pair contacts once per fixed step; persistent low speed with a nearby
obstruction starts the brake-first escape. The controller checks the shared physical vehicle
footprint, static convex obstacles, nearby traffic and collidable cones in a rear/lateral corridor,
holds if blocked, requests ordinary reverse pedal input, backs up slowly, then requests D through
the standard throttle input. The existing `ReverseGear`, vehicle dynamics and contact solver
remain the only owners of physical state. A cooldown prevents immediate cycling. Service and
the common starting countdown never run recovery. Reverse-selected rival steps advance the same
lap clock without coverage or crossings and update the GAP trace pose without recording passages.
The player timing rules remain unchanged.

### OVE-211: session time of day and night lighting
`TimeOfDay` is an immutable presentation option independent of circuit identity and race rules.
`DuelSetup` exposes an extra Day/Night row, with DAY by default; `ScreenFactory` passes the
confirmed choice into the fresh `TrackSession`. The same session option is reusable by future
race modes. Day creates no lighting buffer, textures or renderer. At night, `CircuitLighting`
derives visual fixtures from the chosen `TrackDefinition.lightingProfile()`, route geometry,
pit buildings and the authored visitor/landscape positions. The profile is configurable per
circuit; lights are not TrackObstacles and do not change surface, IA, fuel or lap timing.
`NightLightingRenderer` creates one cached light-map framebuffer and two soft light textures,
culls static lamps by world camera and derives headlights from actual car poses and measured art.
It prepares the light map before the world pass; after the full world it multiplies the world
colors by the light map, draws emissive lamp cores and then leaves the original HUD pristine.
The screen owns and releases all night resources, and uses the same path for both cars. The
night panorama uses the very same renderer with `scripts/capture-circuit-panorama.sh /tmp/monza.png 6400 ONE_TO_ONE NIGHT`.

## OVE-212 — Rebufo común

`Slipstream` posee la geometría y la carga aerodinámica independiente de cada participante.
El reloj fijo de `TrackSession` observa ambas poses autoritativas **antes** de avanzar cualquiera:
en asfalto, sin marcha atrás, servicio de boxes, deriva grande ni contacto, un coche alineado
puede construir carga tras otro coche físico a 4,8–18 m entre centros (1,6 m de tolerancia
lateral, a partir de 60 km/h). La carga no se suma entre líderes; llega a +10 km/h en 1,8 s y
decae gradualmente en 12 s al salir de la estela para que el adelantamiento sea posible.
La decisión de tráfico de la IA puede seguir al líder para cargar y luego buscar el corredor
asfaltado libre; mantiene frenado y distancia de seguridad. No mueve la pose ni decide velocidad
por su cuenta. `Astra` aplica el techo y la asistencia de empuje a la integración normal de
avance de ambos modelos de conducción; superficies penalizadas, tracción, dirección, transmisión,
combustible y contactos siguen siendo autoritativos. Sin carga la física anterior es idéntica.
`DrivingHud` recibe un snapshot de solo lectura: muestra la velocidad física efectiva (sin sumar
por segunda vez el bonus), con las cifras amarillas mientras queda carga y blancas al agotarse.
No muestra una tarjeta separada ni publica datos del rival. La asistencia se limpia al reiniciar o contactar, no afecta al fantasma.

## OVE-213 — Carrera simple

`SimpleRaceSetup` congela coche, circuito, DAY/NIGHT y la distancia (3/5/10 vueltas) y
`RaceRivalCatalog` aporta cinco pilotos ficticios con descriptores de vehículos y paletas
independientes. El catálogo jugable compartido con One to One ofrece Monza hoy. Las
fases clasificación y carrera construyen sesiones nuevas y reutilizan el reloj fijo de
`TrackSession`. `RaceScore` recibe exclusivamente observaciones de los trackers tras todos los
contactos; en clasificación ordena la primera vuelta válida por tiempo, y en carrera congela
el instante exacto al completar el objetivo de cada participante. El primero no termina el
evento para los demás: se espera a cada llegada o al límite de tiempo y se marca DNF sin inventar
tiempos. La parrilla de carrera usa el orden de clasificación. El reloj no se duplica.

La colección de participantes controlados comparte el camino de muestreo y avance de
`SecondaryVehicle`, la lógica de piloto y la resolución de todos los pares no ordenados.
Las poses iniciales se observan juntas para calcular un `Slipstream` por coche; después se
integran los coches, se resuelven estáticos y los pares, se resuelven conos y solapes finales,
y se cronometra la trayectoria corregida de cada vehículo una sola vez. Los modos de entrenamiento
conservan el orden histórico cuando hay un solo rival. Cada rival tiene su depósito, tracker,
piloto, recuperación y un servicio de boxes exclusivo. `PracticeTrackPitStalls.createRace` asigna
las plazas físicas ya existentes, y la pintura y los mecánicos usan la misma posición y livery.

`RaceFieldArt` posee recursos de presentación por piloto (atlas, lámparas y suspensión), el
minimapa marca la parrilla completa y `NightLightingRenderer` recibe la colección de faros del
campo. El HUD sigue mostrando velocidad efectiva amarilla con rebufo propio, añade posición y
vueltas objetivo, sin mostrar los depósitos de los rivales. En carrera se aplica la densidad
`COMPETITION` que ya existía en el plan visual del circuito.

`RacePrizes` define una tabla de euros virtuales y solo premia llegadas válidas de una carrera
no abandonada. `RaceSavingsStore` separa la persistencia del renderer; su adaptador LibGDX
registra saldo e identificador de evento conjuntamente y rechaza el segundo crédito del mismo
evento, incluso al recrear el store. El Garage muestra el saldo. Training y la clasificación
no conceden premios ni modifican el Hall of Fame.

### OVE-214: coherencia física de impactos, rebotes y derrapes

- **Una física para todos.** Cada Astra (jugador o rival) posee la pose, velocidad lineal
  mundial y yaw real, integra el neumático y recibe sus acciones por el mismo reloj de
  120 Hz. Los pilotos no modifican posición ni velocidad. No hay un modo «animación de
  choque» separado del modelo de conducción.
- **RigidImpact** es una operación pura de impulso de cuerpo rígido 2D. Calcula la
  velocidad relativa en el punto de contacto, incluyendo la velocidad angular. La
  normal aplica impulsos iguales y opuestos, con masa e inercia efectivas; la fricción
  tangencial se limita por Coulomb y no deshace la separación normal ni crea energía.
  Una normal ya separándose no genera otro impulso. Para un contacto coche-barrera
  el segundo cuerpo tiene masa e inercia infinitas. Una caja orientada aproxima la
  huella actual; los conos ligeros usan ese mismo impulso con yaw restringido en el contacto horizontal;
  su propia física de lanzamiento y volteo sigue siendo un grado de libertad del prop.
- **CollisionSolver** reutiliza SAT, detección barrida y búsqueda de tiempo de impacto.
  Obtiene el brazo de palanca a partir de las características de soporte de las dos
  geometrías recortadas en la tangente de contacto: frente centrado sin giro artificial,
  contacto excéntrico con torque. Proyecta penetraciones por separado sin añadir
  velocidad. Los parámetros arcade están en DrivingTuning: masa 1150, inercia efectiva
  2 veces la caja desnuda a ritmo de carrera, con transición continua a 3 en maniobras lentas
  (resistencia efectiva de neumáticos/chasis), restitución .58 y fricción
  .22 para coche-coche. El contacto rígido con un sólido mezcla simétricamente las
  propiedades del coche y del obstáculo; la barrera tiene fricción tangencial baja (.10, metal que permite deslizar),
  y el rebote efectivo del coche en un impacto fuerte es .35. A baja velocidad
  conserva el material del obstáculo; entre 140 y 320 unidades/s se mezcla progresivamente
  con el coche, protegiendo la maniobra de parking. La restitución aumenta suavemente con la
  velocidad de cierre hasta 80 unidades/s y es prácticamente nula en reposo.
- **TrackContactResolver** aplica el resultado a cada Astra y consume solo el tiempo
  restante del paso, comprobando también un contacto con barrera nuevo tras el rebote.
  Si el recorrido anterior ya fue redirigido, los contactos siguientes usan el
  endpoint, no reejecutan el tramo original. TrackSession procesa los pares únicos y
  hace una corrección residual acotada sin repetir impulsos. Las proyecciones no
  consumen tiempo ni conceden cruces de meta.
- **Astra** mantiene el yaw del impacto y la velocidad lateral en sus dos modelos
  (asistencia T y deportivo). La asistencia recupera agarre de modo exponencial
  (0,80 s de constante de tiempo para un roce, hasta 1,65 s para un impacto fuerte;
  la reducción lateral aumenta de 76 a 92 % en modo asistido y de 43 a 80 % en
  deportivo, con hasta 35 % de pérdida transitoria de tracción asistida).
  La severidad del impulso lineal/angular determina cuánto cede la autoridad de
  la dirección y de las asistencias: tras un choque fuerte domina el momento
  angular del chasis y el neumático recupera control gradualmente. En condiciones
  normales, sin contacto, el modelo histórico es el mismo. En un bloqueo real contra
  un obstáculo sigue disponible la recuperación del piloto OVE-208; no debe ser
  necesaria para separar dos coches tras un choque ordinario.
- Pruebas: impacto frontal, alcance, contacto excéntrico, separación sin impulso,
  rotación contra barrera, conservación de momento/energía en 1000 casos, recuperación
  asistida/deportiva, incidentes de dos/seis coches en la sesión real a 30/60/120 FPS,
  continuidad de cronómetro, fuel y clasificación. Se mantienen los puntos de
  regresión anteriores al contacto de OVE-193 sin cambio; la parte posterior al choque
  se vuelve a medir con idénticos controles y tolerancias. La prueba de césped usa una
  excursión algo menos agresiva para aislar el fenómeno que prueba (césped, no choque).

**Recalibración tras validación del PO.** Se ha aumentado el dinamismo del sistema de
contactos sin introducir energía ni una animación independiente. En el mismo impacto
excéntrico reproducible (202 km/h de entrada del jugador con velocidad lateral), el
máximo yaw de ambos coches pasa de 1,21/0,64 a 2,30/1,18 rad/s; a 1 s el giro del
jugador pasa de 33,7° a 52,9°, la separación de centros de 55,64 a 83,52 unidades
y los impulsos repetidos de 38 a 2. El segundo contacto es una llegada posterior,
no una corrección de penetración. Los seis materiales sólidos reales participan en
la misma operación de impulso y conservan sus diferencias; los conos mantienen su
masa ligera. El renderer observa el derrape y las máscaras de rueda de los rivales y
reutiliza los efectos de humo, goma, arena y césped; esto es presentación, no física.
El script HeadlessImpactEvidence añade un rebote oblicuo en el guardarraíl de Monza.

**Generalización de contactos.** El núcleo matemático RigidImpact se comparte también
con la interfaz lineal de cuerpos móviles ligeros y sólidos de CollisionSolver: se
representa el caso con yaw restringido mediante inercia angular inversa cero. No hay
una segunda ecuación de rebote para conos o el player. Contacto rígido completo para
cada par de automóviles y vehículo-sólido; las masas, inercias, materiales y grados de
libertad describen el cuerpo. El contacto con un cono no borra el yaw existente del
coche. Un ensayo independiente de dos NPC con jugador distante verifica impulso real,
giro de ambos, separación y cero impactos del player. Se mantiene la misma física para
toda la parrilla sin mostrar telemetría interna al usuario.

**Geometría de la carrocería contra la valla.** Tras la observación del PO no basta
con cambiar un coeficiente de rebote. CollisionSolver proyecta solapes en la pose
real del contacto y barre la geometría ya rotada durante la fracción de tick que resta,
integrando tanto la traslación como el yaw de cada nuevo impacto. TrackContactResolver
aplica esa orientación autoritativa al Astra, no solo el vector de velocidad. Las
trazas de prueba identifican la posición local (longitudinal y lateral) del punto de
contacto y los impulsos. En Monza, aproximación oblicua a 154 km/h, primer contacto
delantero izquierdo en tick 7, contacto posterior de la trasera en tick 33, yaw del
primer golpe 3,72 rad/s que el golpe de atrás reduce a 1,51 rad/s; termina a 163,7°
con el morro hacia la pista y el centro de vuelta al asfalto (lateral −76,6). Al subir
velocidad aumenta tanto el impulso del primer contacto como el pico angular. No hay
una secuencia guionizada: emerge del barrido y la forma del coche y la valla.

**Momento angular de chasis tras el impacto.** El golpe oblicuo de referencia de
154 km/h ahora gira inicialmente a 4,93 rad/s, frente a 3,72, con golpe de trasera
en tick 23 (16 ticks, 0,133 s después del primero) y salida hacia asfalto.
En la prueba de dos coches el máximo yaw es 4,43/2,25 rad/s, con separación
111,6 u tras 1 s en la calibración anterior. Una prueba independiente con velocidad angular de 4,9 rad/s
verifica más de 60° de giro en 250 ms, con o sin control de estabilidad y con
dirección a tope en ambos sentidos (diferencia inferior a 2°). El mecanismo
es pasivo: no se añade un giro artificial. En las vallas y demás sólidos,
las caras coplanares adyacentes del mismo material forman una huella continua;
una unión de piezas no puede convertir un choque centrado en un golpe de esquina.
Las maniobras de boxes mantienen su menor respuesta angular efectiva.

**Trompo y recuperación posimpacto.** Los choques violentos recuperan la
autoridad de los neumáticos más despacio (constante de tiempo fuerte de
1,65 s, amortiguación angular inicial 0,34/s). No se regenera el agarre por
cruzar el límite del asfalto: depende del estado físico transitorio del coche.
La prueba en asfalto con un impulso angular de 5,8 rad/s verifica giro
acumulado superior a 180° en un segundo, deslizamiento superior a 100°,
escasa diferencia entre direcciones opuestas y recuperación posterior con
dirección neutra, con y sin asistencia. Los roces suaves conservan su respuesta.

**Sonido de impacto.** TrackContactResolver observa impulsos reales contra
sólidos, entre cualquier pareja de coches y con conos. Expone ImpactCue
(tipo, posición, intensidad por masa) en una colección acotada del frame;
una proyección de solape no emite un evento. TrackSession entrega y vacía
los eventos, y TrackScreen los pasa a ImpactAudio, que elige el sonido más
audible, modula volumen, tono y paneo por intensidad y distancia y limita
microcontactos. Pausa, cambio de pantalla y dispose detienen las voces.
Las dos muestras PCM originales de chapa y plástico se reproducen con
scripts/prepare-impact-sounds.py; la presentación no cambia la física.

**Restos de carrocería.** El mismo ImpactCue incorpora los identificadores de los
coches implicados, el punto real de contacto y el cambio de velocidad resuelto
de cada cuerpo. TrackScreen usa la paleta TeamLivery del catálogo de coche
seleccionado o del rival correspondiente. Los impactos fuertes contra sólidos y
entre coches (impulso normal por masa ≥95 u/s) producen un abanico de 5–14
fragmentos de cada carrocería; conos y roces no producen chapa. El
GroundMarkPool de cada vehículo reutiliza las mismas ranuras para goma y
fragmentos (384, antes 256); los fragmentos se dispersan en la dirección del
impulso, conservan parte de la dirección del movimiento, frenan, se posan a
los 0,64 s y se desvanecen hasta los 8 s. El renderer dibuja formas irregulares
con la pintura de cada coche y un canto claro, sin colisión ni daño de gameplay.
La simulación física y el cronometraje no dependen de estas marcas.

**OVE-216 · salida competitiva rojo → ámbar → verde.** El reloj compartido
`RaceStartCountdown` es la única fuente de la cuenta y del aspecto: comienza
con tres luces rojas de espera; en 1,000 s (número 2) enciende las cinco rojas
y emite el primer pitido; en 2,000 s (número 1) cambia a cinco ámbar y emite
el segundo; en 3,000 s (número 0) enciende cinco verdes y emite GO.
`DuelScore` y `RaceScore` delegan al mismo reloj; `TrackSession` impide
el avance de coches y vueltas durante rojo y ámbar. `StartCountdownCues`
deduplica cada fase y se rearma al reiniciar, no al pausar. Se conservan
los tres sonidos originales y el ámbar intermitente de Training libre.
`HeadlessStartSignalEvidence.java` captura la pantalla real en cada
pitido. Las pruebas verifican las transiciones, retención y sincronización
a 30, 60 y 120 FPS en duelo, clasificación y carrera simple.

En las últimas plazas de Monza, la cámara cercana no llega al pórtico.
`StartGridRenderer.signalFullyVisible` comprueba las cinco lentes (no la
pintura de parrilla). `StartSignalRenderer` reutiliza su paleta para un
repetidor temporal junto a la cuenta atrás únicamente si quedan fuera de
cámara, y hasta 0,75 s de tiempo de carrera tras el verde. No crea otro
reloj ni modifica la cámara. Las lentes encendidas se componen también
como emisores después de la iluminación nocturna, manteniendo sus colores.
`HeadlessRearGridStartEvidence` captura P1/P6 con cámara de jugador, de día
y de noche; el repetidor no aparece si el pórtico ya es visible.

### OVE-217 — Ambiente de evento

`CircuitScenery.Density` configura ocupación de parking, terrazas/campamentos,
porcentaje de asientos y número objetivo de grupos junto al guardarraíl.
`TrackSession.sceneryMode()` asigna COMPETITION a clasificación y carrera;
Training libre y One to One conservan la misma baja asistencia. El perfil
COMPETITION también queda disponible para futuros campeonatos. En Monza, por
ejemplo, las diez zonas de parking pasan de 4 a 22 coches por zona y los
puntos de restauración/campamentos de 2 a 6 espectadores.

`CircuitAudience` construye un plan determinista de gente cenital sobre gradas
rectas, curvas y decorativas, respetando los pasillos; busca grupos a lo largo
de los segmentos reales de valla, con separación, orientación a la pista y
huellas sobre hierba libres de obstáculos, árboles, agua, accesos, arena y
boxes. Si una zona no es segura se omite, sin inventar espectadores sobre
asfalto. El público es exclusivamente visual: no altera cuerpos de colisión,
relojes, IA ni conducción. `CircuitScenery.scene` unifica el mobiliario y la
asistencia para TrackScreen y para las panorámicas. El renderer reutiliza las
cuatro variantes de sprites de público y su atlas, y descarta los sprites
fuera de cámara; la iluminación nocturna se aplica al mismo mundo. No se crean
recursos de textura por espectador. `HeadlessAudienceEvidence` captura la
pantalla real a escala de conducción en gradas, valla y parking.
La revisión visual de OVE-217 amplía la asistencia de carrera a 30 puntos
objetivo de valla y permite grupos de 12–17 columnas y hasta cinco filas,
con un contorno irregular. Monza logra 25 grupos seguros y 873 espectadores
tras la valla (antes 16 y 350); no aumenta la asistencia de Training.

**OVE-218 (misma PR): coherencia de los selectores de hora.**
`DuelPanelScreen.drawTimeIcon` dibuja el mismo sol y la misma luna en
`DuelSetupScreen` y `SimpleRaceSetupScreen`, con el fondo de la fila
(seleccionada o no). Los modelos de configuración siguen siendo independientes;
el cambio es exclusivamente de presentación.

**OVE-219 (misma PR): idle de público.** `CircuitSceneryRenderer` cachea
para cada espectador una fase, periodo (1,8–4 s) y dirección estables.
`SpectatorIdle` limita el desplazamiento a 0,95 unidades en gradas y 2,6
en espectadores de pie; los vehículos estacionados y mobiliario no se
animan. La cámara descarta usando el límite ampliado, y TrackScreen
avanza el reloj visual solo en frames activos. No se toca el plan
inmutable ni la física; al pausar, el público conserva su pose.

### OVE-221/222/223 — Segundo circuito: Spa (Simple Race y Practice Track)

- `SpaCircuit` es la configuración del segundo trazado; las anclas de meta, checkpoints y sectores son datos de cada circuito. `PracticeTrack` conserva la geometría original de Monza, y `CheckpointLapTracker` consulta sus límites de sector en el trazado configurado.
- `PracticeTrackPitLane.Anchors` configura el fork, meseta, merge y fila de garajes. El mismo planificador construye las seis plazas; no se añade una lógica de repostaje.
- `PlayableCircuit.production()` registra los dos circuitos; `PracticeSetup` congela circuito/coche de Garage al iniciar práctica, sin modificar la selección persistente. Welcome abre el selector antes de crear `TrackSession`; `ScreenFactory` usa esa entrada para modelo/art, fuel, ghost, cronometraje, resumen y Hall of Fame. Las tablas de Monza y Spa tienen IDs de trazado y ficheros separados. One to One conserva Monza. Simple Race reutiliza TrackSession, RaceScore, IA, colisiones y premios.
- `CircuitLandscape.GroundTheme` distingue el césped de Monza del pavimento y parques pequeños de Spa; `TerrainMaterial.forCircuit()` se usa tanto en juego como panorámicas. El pavimento y mobiliario son presentación, no rutas válidas adicionales. `CircuitLighting.Profile.visitorPrecincts` añade luz de gradas, parques y accesos al perfil de Spa sin modificar Monza.

OVE-222: `TerrainMaterial.runoffDust` aporta paleta al efecto de jugador y rivales; Monza conserva su color original, Spa usa gris neutro sin alterar física ni generación de partículas.

## Comandos de conducción por participante (OVE-220)

La cadena de entrada de usuario sigue siendo teclado/Joy-Con → `GameInput.poll()` →
`DrivingActions` (muestra mantenida por frame) → `OverdriveRallyGame.advanceDriving()` →
`TrackSession.step()`. El paso legado adapta esa muestra a `DrivingCommandSource.held()`,
de modo que cada integración de 1/120 s consume un comando puro e inmutable
(`DrivingCommand(participantId, tick, actions)`). No se transmiten posiciones, velocidades ni
decisiones de colisión: el piloto decide; el coche simula.

`TrackSession.stepCommands()` recibe fuentes por ID estable (`player`, `training-rival`,
IDs de `RaceDriver` y `secondary` para el vehículo auxiliar). Las fuentes se consultan en el
hilo de simulación, una vez por tick de conducción, sin depender de LibGDX ni del FPS.
El tick empieza en cero, incluye la cuenta atrás (sin consultar fuentes durante ésta),
continúa después de las pausas y vuelve a cero en un reinicio. IDs desconocidos en el mapa
se rechazan antes de simular; un comando ausente, futuro, antiguo o dirigido a otro
participante usa neutral, nunca la última orden. `DrivingActions` conserva la saturación de
valores finitos y el rechazo de NaN/infinito.

Las fuentes explícitas sustituyen únicamente la decisión del participante correspondiente;
los demás rivales mantienen `TrainingRivalStint` y su piloto IA (tráfico, recuperación,
rebufo y estrategia de boxes). Se conserva el orden de integración y el mismo pipeline
de física, contactos, cronometraje y combustible de `TrackSession`; un piloto externo
también debe respetar el servicio de boxes y la inmovilización durante éste.
El mapa de fuentes y los comandos simulados localmente son la frontera de entrada:
no hay sockets, lobby, autoridad online ni sincronización de red implementados.

La fuente de comandos es un adaptador local y confiable, síncrono, ejecutado en el hilo de
simulación: debe devolver de inmediato un comando válido o vacío, sin bloquear, lanzar
excepciones ni efectuar I/O. Un futuro transporte deberá autenticar al participante,
validar y almacenar temporalmente las órdenes fuera de ese hilo, y entregar al simulador
solo los comandos disponibles para el tick correspondiente.
