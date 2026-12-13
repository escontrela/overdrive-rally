# OVE-149 — Astra: conducción con peso y arte de suspensión

Tarea principal: https://linear.app/overdrive-rally/issue/OVE-149/conduccion-con-peso-patinaje-drift-con-contravolante-y-suspension

## Entrega de arte: matriz exacta de seis sets (decisión final PO)
Total: **seis sets × 3 frames = 18 imágenes**, todos 2172×724 RGBA con celdas 724×724 en el orden del atlas base — centro/ruedas rectas, ruedas a izquierda, ruedas a derecha — mirando **+Y sin rotación horneada** (la orientación la produce siempre el heading físico al dibujar):

| Set | Fichero | Rol | Estado |
|---|---|---|---|
| NORMAL | `astra-sprite-sheet-v1.png` | base: dirección + lámparas normales | producción activa |
| BRAKING | `astra-sprite-sheet-braking-v1.png` | base: dirección + freno rojo | producción activa |
| REVERSE | `astra-sprite-sheet-reverse-v1.png` | base: dirección + reversa blanca | producción activa |
| ROLL_LEFT | `astra-suspension-roll-left-v1.png` | carrocería alabeada a la izquierda en sus 3 poses | **generado y validado** |
| ROLL_RIGHT | `astra-suspension-roll-right-v1.png` | carrocería alabeada a la derecha en sus 3 poses | **generado y validado** |
| NOSE_DIVE | `astra-suspension-nose-dive-v1.png` | morro bajo por frenada en sus 3 poses | **generado y validado** |

Los candidatos previos de 15 poses (971×1619 / 997×1577, sin registrar) fueron retirados y eliminados; no quedan en assets. No existe ninguna tarea de poses por intensidad leve/media/fuerte: cada set auxiliar es exactamente un estado de carrocería × las tres poses de dirección. `image_gen` **no está disponible** en la sesión de implementación (verificado en el catálogo de herramientas); los tres sets auxiliares deben generarlos el orquestador con los prompts exactos de `prompts.md`. El renderer ya está listo para los seis sets: mientras falten los PNG auxiliares, se usa el fallback de transformaciones sutiles sin inventar recursos.

Las hojas base de frenada/reversa difieren de la normal solo en píxeles de lámpara (validado por `AstraBrakingAtlasTest`/`AstraReverseAtlasTest`).

## Contrato de integración
Los seis sets comparten: 2172×724, tres celdas 724×724, pivote PNG (362,358.5), largo visible base 621px→64u, identidad naranja/blanco del Astra original, fondo transparente y contactos de rueda en las mismas XY por pose de dirección. No centrar cada pose por sus bounds: produciría saltos de carrocería y ruedas.
La dirección visible sale del ángulo real de ruedas (incluido el contravolante en drift); nunca se infiere de yaw o slip.
Las luces son una dimensión separada de los tres sets base; se conserva la prioridad freno de mano > reversa > freno de servicio. Los sets auxiliares llevan lámparas normales: cuando pitch/roll físicos dominan se dibuja **una sola pose auxiliar** por frame (sin overlay alfa de dos coches) y las lámparas encendidas se componen con parches locales cacheados del set base BRAKING/REVERSE sobre las carcasas traseras; el heading de dibujo es siempre el heading físico interpolado.
Si un set auxiliar no está presente o no valida, el renderer degrada al set base + transformaciones pitch/roll sutiles (escorzo/inclinación sobre el pivote fijo), sin cambiar huella, cámara ni partículas en el suelo.

## Plan TL
### OVE-150 — Especificar modelo arcade, parámetros y escenarios de aceptación
Dependencias: ninguna.

Auditar Astra.advance/stepLongitudinal/yawDeltaDegrees, DrivingTuning, EngineTransmission, SurfaceSampler, Stage1Session e interpolación. Documentar estado actual y diagrama de integración por paso fijo; decidir masas relativas, batalla, reparto de carga/propulsión configurable, unidades y límites de fuerzas/inercia. Definir curva de neumático simplificada y presupuesto combinado, estabilidad a baja velocidad y en reversa. Fijar objetivos medibles mediante escenarios: salida recta 1ª/2ª, círculo a gas constante, entrada frenando, recuperación con contravolante, lift-off, freno mano, mixto asfalto/arena/hierba, alta velocidad sin excitación, pausa/reset/impacto. Registrar baseline y criterios de diversión para PO; números iniciales explícitamente tuning, no supuesta simulación real. Entregar documento técnico con dependencias y telemetría mínima, sin clases vacías ni subsistemas anticipados.

### OVE-151 — Modelar agarre delantero/trasero e inercia de giro con saturación
Dependencias: OVE-150.

Sustituir progresivamente damping lateral global+yaw cinemático por respuesta por ejes, slip lateral delantero/trasero y velocidad angular del chasis persistente. Fuerzas saturadas por carga y superficie, capacidad longitudinal/lateral compartida, curva continua desde adherencia hasta deslizamiento; mantener robustez al pasar por velocidad cero/reversa. Actualizar velocidad mundial y yaw una vez por paso, con límites de energía y sin alinear mágicamente velocidad y rumbo. Reutilizar tuning y contacto por rueda. Pruebas necesarias: recta neutra estable, izquierda/derecha simétricas, transición baja/alta velocidad, valores finitos, determinismo con distintos frames sobre paso fijo, límites de fuerza y reversa. No introducir colisión rotacional nueva sin diseño específico.

### OVE-152 — Transferencia de carga y suspensión amortiguada longitudinal/lateral
Dependencias: OVE-150, OVE-151.

Calcular aceleración longitudinal y lateral desde dinámica real, filtrada y acotada; reparto de carga delantero/trasero e interior/exterior con suma de cargas conservada y mínimos positivos. Evitar la dependencia circular fuerza→carga→fuerza mediante orden de integración documentado. Estado pitch/roll y velocidades de retorno amortiguadas; morro bajo al frenar, alto al acelerar, balanceo hacia exterior. Frenar aumenta capacidad frontal disponible por carga pero consume presupuesto longitudinal; no regalar grip. No oscilación ni pérdida de adherencia solo por velocidad constante. Excitación por piano/bache solo con fuente explícita y controlada; no pérdida de contacto aleatoria. Pruebas: signos, conservación, retorno sin explosión, estabilidad recta, frenada moderada vs fuerte girando, pausa/reset y discontinuidades/teleport.

### OVE-153 — Tracción limitada, patinaje motriz y coordinación RPM/cambios
Dependencias: OVE-151, OVE-152.

Aplicar demanda de fuerza/par desde EngineTransmission a ejes motrices configurados y limitarla por tracción disponible. Introducir velocidad de rueda/eje equivalente y slip longitudinal con denominador robusto cerca de cero. Exceso de par genera wheelspin y menor avance; calibrar para ser perceptible en 1ª y posible en 2ª bajo gas, carga y giro adecuados. En adherencia, velocidad de rueda converge a carrocería; al levantar gas el slip se recupera progresivamente. RPM y audio responden a rueda equivalente sin disparar cambios repetidos ni subir seis marchas en burnout; histéresis/cooldown y límite existentes preservados o adaptados con justificación. Reversa limitada y freno de servicio mantienen semántica. Pruebas de salida seca/arena, gas parcial/pleno, recta/curva, transición de marcha con slip y recuperación; no disparar por temporizador de marcha.

### OVE-154 — Drift sostenible y recuperación mediante contravolante con teclado
Dependencias: OVE-152, OVE-153.

Integrar sobreviraje por reparto de tracción/agarre, inercia de yaw y transferencia de carga. El jugador inicia por gas/freno mano/entrada con carga, sostiene con gas y modula con contravolante. Giro del volante representa ruedas frontales independientemente del ángulo de deriva del coche; soltar gas o corregir no debe provocar snap ni giro instantáneo. Añadir asistencia arcade suave/configurable basada en slip y yaw, con límites y sin autodirección que elimine control. Conservar respuesta progresiva de teclado y prioridad de acciones simultáneas. Aceptación jugable: arco sostenido izquierda/derecha sin freno mano continuo, transición de sentido, recuperación reduciendo slip, trompo posible al excederse, curvas normales sin drift obligatorio. Evidencia con entradas registradas y gráficos de slip/yaw/velocidad, umbrales de aceptación fijados tras tuning PO.

### OVE-155 — Preparar y validar atlas del Astra para suspensión, dirección y luces
Dependencias: OVE-150.

Decisión final PO (seis sets): los tres sets base existentes (NORMAL/BRAKING/REVERSE) se conservan intactos para dirección y luces. Se añaden exactamente tres sets auxiliares nuevos — ROLL_LEFT, ROLL_RIGHT y NOSE_DIVE — cada uno con exactamente 3 frames en el orden del atlas base (STRAIGHT/LEFT/RIGHT), 2172×724 RGBA, pivote común (362,358.5), largo base 621px→64u, orientación +Y sin rotación horneada e identidad naranja/blanca original; brake rojo y reverse blanco cambian solo lámparas en los sets base. Sin estados de heading rotado: la orientación la produce el heading físico. Los tres PNG auxiliares fueron generados por el orquestador con image_gen integrado, copiados a `assets/images/vehicles/` y validados (`AstraSuspensionAtlasTest`: 2172×724 RGBA, siluetas registradas frente a las poses base, ruedas variables por dirección, alabeo distinto y lámparas apagadas); los prompts exactos quedan en `prompts.md`. Manifest con la matriz exacta en `manifest.json`. Revisión visual a tamaño de juego 34×64u en cinco zooms y ambas resoluciones queda como pendiente de observación PO (OVE-159).

### OVE-156 — Integrar animación de carrocería desde suspensión y dirección reales
Dependencias: OVE-152, OVE-154, OVE-155.

`AstraSpriteSheet` carga los tres sets base; `AstraSuspensionSheet` carga los tres sets auxiliares generados (desactivado sin lanzar solo si faltaran) y la pantalla los libera en `dispose()`. Desacoplar SteeringPose, set de suspensión seleccionado y LightState en el snapshot interpolado, sin texturas por frame: se dibuja **exactamente una pose de carrocería por frame** —la base, o la auxiliar dominante (dive/roll-l/r por pitch/roll físicos con bandas e histéresis) para la misma pose de dirección—, sin overlay alfa de dos coches; si la pose auxiliar coincide con luces de freno/reversa, parches locales cacheados del set base componen las lámparas sobre las carcasas traseras; el squat sin set conserva la transformación sutil. La rotación del sprite es siempre el heading físico interpolado — nunca se elige un sprite de carrocería rotado — y pivote de suelo, colisión y partículas no se mueven. Dirección visible muestra el contravolante real en pleno drift; prioridades de luces freno mano>reversa>freno respetadas. Pruebas de selección/lifecycle/atlas (`AstraSuspensionSheetTest`, `AstraSuspensionAtlasTest`); capturas en 800×600/1280×720 como pendiente de observación PO.

### OVE-157 — Conectar humo, huellas y audio de neumáticos al deslizamiento
Dependencias: OVE-153, OVE-154.

Consumir slip longitudinal/lateral por eje o rueda, carga y superficie de la simulación para emitir humo de goma, marcas y chirrido con intensidad gradual e histéresis. Patinaje sin freno también produce feedback; no emitir en reposo sin rueda girando ni por tecla aislada. Distinguir goma sobre asfalto de polvareda arena y hierba; pooling, TTL y límites de voces existentes. Conservar WAV/volumen/ruta de frenazos ya aprobados y coexistencia motor+frenos+reducción; prevenir duplicar transitorios al añadir chirrido sostenido. Coordinar engine RPM con tarea wheelspin, sin multiplicar capas sin límite. Probar patinaje recto, drift, recuperación, arena, reversa, pausa/focus y dispose parcial; evidencia audible y visual. Si hace falta nuevo WAV, registrar requisito y procedencia antes de reemplazar nada.

### OVE-158 — Integrar dinámica en sesión, colisiones y compatibilidad de récords
Dependencias: OVE-154, OVE-156, OVE-157.

Revisar Stage1Session a paso fijo y CollisionSolver: resolver contacto no añade energía/yaw espurio, no atraviesa gradas/vallas/boxes ni congela la nueva inercia. Sincronizar snapshots de yaw, slip, suspensión y motor al pausar/resetear/reubicar sin estelas fantasma. Preservar reversa y límites, grip por rueda mixto, training/boxes, porcentaje/cobertura/meta y sectores. Decidir revisión de identidad de competición/física para evitar comparar récords de handling anterior: preferir mecanismo existente con documentación y TSV anteriores intactos; no migración silenciosa. Escenarios frontal/oblicuo/marcha atrás/alta velocidad y superficies mixtas; registrar regresiones relevantes.

### OVE-159 — Afinar conducción, validar recursos y preparar entrega para revisión PO
Dependencias: OVE-158.

Matriz final reproducible: launch 1ª/2ª, aceleración parcial, curva normal, drift izquierda/derecha con contravolante, entrada frenando, exceso de freno+giro, lift-off, trompo y recuperación, pianos si existen, reversa, mixto arena/hierba, boxes e impactos. Medir velocidad/slip/yaw/carga, frame time, partículas/voces/allocations; ajustar sin ocultar fallos físicos con sprites. Revisar los seis sets (tres base + tres auxiliares generados) y combinaciones a tamaño real en cinco niveles de cámara, 800×600 y 1280×720, vídeo controlable y audio simultáneo con frenazos conservados. Ejecutar suite pertinente/completa una vez al cierre tras pasar específicas. Actualizar architecture/controls/AGENT y catálogo de recursos; rama única y PR borrador. No fusionar hasta aprobación funcional y visual PO; marcar raíz terminada solo después de todos los hijos.


## Estado y alcance
Implementación autorizada por el PO en el chat (sustituye cualquier texto anterior que pidiera esperar). Arte según la matriz final de seis sets: tres base activos y tres auxiliares generados por el orquestador, copiados a assets y validados por píxel; el renderer selecciona una sola pose por frame y compone las lámparas con parches locales del set base. Candidatos anteriores de 15 poses retirados y eliminados; ningún PNG mal alineado entra en producción. La especificación verificable vive en `manifest.json` y los prompts de generación en `prompts.md`. La validación visual/jugable en juego se deja como revisión PO pendiente: no se declara aprobada sin observarla.
