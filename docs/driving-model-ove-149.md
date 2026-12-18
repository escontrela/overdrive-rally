# OVE-149 — Modelo de conducción arcade con peso (especificación y telemetría)

Tarea principal: OVE-149. Este documento es la especificación verificable de OVE-150 y la
referencia de ajuste de OVE-159. Todos los números son **puntos de tuning arcade para
calibración del PO**, no equivalencias físicas ni promesas de tiempos por vuelta.

## 1. Baseline auditado (antes de OVE-149)

- `Astra.advance`: descomponía la velocidad mundial en ejes del chasis, aplicaba reglas
  longitudinales exactas (motor/freno/coast/marcha atrás) y **amortiguaba la componente
  lateral global** con `exp(-grip·dt)`; el heading seguía el modelo cinemático bicycle
  `(vLong/L)·tan(δ efectivo)` sin estado angular propio.
- `EngineTransmission` derivaba RPM/marcha solo de la velocidad de carrocería; el par se
  aplicaba sin límite de tracción.
- No existía transferencia de carga, suspensión ni patinaje motriz: a gas pleno la
  aceleración era siempre la nominal (220 u/s² en 1ª) y el drift solo podía insinuarse con
  el factor global de freno de mano.

## 2. Estado del modelo nuevo (`Astra`, paso fijo 1/120 s)

Estado autoritativo por paso: posición, heading, velocidad mundial, ángulo de ruedas,
**yaw rate persistente** ω (rad/s, positivo horario), aceleraciones filtradas, fracciones de
carga conservadas (delantera/trasera e izquierda/derecha), pitch/roll amortiguados con sus
velocidades, exceso de velocidad de rueda motriz y ratios de slip por eje.

Orden de integración documentado (una sola vez por paso, sin circularidad fuerza↔carga):

```text
1 wheels → target        2 decompose (heading viejo)     3 ReverseGear (vLong pre-paso)
4 loads ← filtered accel del paso anterior (lag de 1 paso)
5 slip angles por eje ← atan(vLatEje/|vLong|) − steer·sign(vLong)   (continuo en reversa)
  fuerzas saturadas x/sqrt(1+(x/cap)^2), presupuesto combinado por eje:
  par motriz limitado al resto elíptico tras Fy; demanda de freno escala ambos caps;
  freno de mano solo afloja el eje trasero (factor suavizado existente)
6 yaw persistente (momento a·FyF − b·FyR, amortiguación, asistencia suave acotada si el
  trasero satura) + vLong/vLat una vez; freno/coast/techo conservan caminos exactos
7 reconstruir velocidad mundial con heading VIEJO + posición semi-implícita una vez
8 exceso de rueda (demanda no transmitida − recuperación), filtered accel y pitch/roll
  amortiguados para el siguiente paso y para presentación
```

Claves de comportamiento:

- **Presupuesto combinado**: en el eje motriz, `sqrt(Fx²+Fy²) ≤ cap·carga·superficie`; frenar
  consume presupuesto lateral (`BRAKE_BUDGET_CONSUMPTION`) a cambio de transferir carga
  delante. La frenada moderada ayuda a entrar; freno+giro excesivos saturan.
- **Tracción/wheelspin**: el par demandado (salida de `EngineTransmission`) se limita al
  resto elíptico del eje motriz trasero. El exceso acelera la rueda equivalente; al levantar
  gas el exceso decae de forma progresiva. Nunca por temporizador de marcha.
- **RPM sin marchas fantasma**: el RPM sigue la velocidad de rueda equivalente (peso
  `SPIN_RPM_WEIGHT`); con slip ratio > `SPIN_UPSHIFT_HOLD_RATIO` se inhibe la subida de
  marcha. Cooldown, duración de cambio y guarda de reducción no cambian.
- **Reversa robusta**: slip continuo vía `atan(vLat/|vLong|)` con término de rueda
  `sign(vLong)·δ` y denominador acotado; recta en reversa sin deriva y steering invertido
  sostenido (tests en `AstraDynamicsTest`/`AstraReverseTest`). Asistencia extra de
  amortiguación solo en reversa (la marcha atrás abierta es inestabilizante).
- **Carga conservada**: fracciones de eje y de lado suman 1 por construcción, con mínimos
  positivos; velocidad constante en recta no genera oscilación (aceleración neta ≈ 0) ni
  pérdida de agarre.
- **Suspensión**: muelles de pitch/roll críticamente amortiguados hacia objetivos desde la
  aceleración filtrada (morro bajo al frenar, alto al acelerar —presentación—, balanceo al
  exterior). Sin excitación aleatoria; sin realimentación instantánea a las fuerzas.

## 3. Control de estabilidad y tracción (`T`, Stage 1)

El modo deportivo sigue siendo el predeterminado. Al activar `T`, `Astra.advanceStable` ejecuta el modelo original de `main` anterior a OVE-149: dirección bicicleta directa (25°, referencia 300 u/s), amortiguación lateral exponencial con el agarre de la superficie y reglas longitudinales originales sin presupuesto de tracción ni wheelspin. Se conservan frenada, freno de mano, reversa y límites por superficie. No es una corrección sobre la física deportiva: usa las ecuaciones anteriores. Se limpia la memoria de derrape/suspensión del modelo deportivo para evitar arrastrarla al alternar. El HUD muestra exclusivamente `(T)` en verde activo o gris apagado dentro del panel original.

## 4. Parámetros (sliders PO, en `DrivingTuning`)

| Parámetro | Valor | Efecto principal |
|---|---|---|
| `MAX_STEERING_DEGREES` / `STEERING_REDUCTION_REFERENCE_SPEED` | 32° / 800 u/s | Más autoridad de giro, especialmente a velocidad alta; afinado tras la revisión de conducción por subviraje fuerte |
| `MAX_LATERAL_ACCEL` | 800 u/s² | Eleva la capacidad lateral en curva; el eje trasero conserva un presupuesto longitudinal independiente (ratio 0.50) para mantener wheelspin a gas pleno en 1ª |
| `FRONT/REAR_CORNERING_STIFFNESS` | 1500 / 950 | La trasera cede antes que la delantera para que el coche rote hacia el interior de la curva; aumenta el sobreviraje disponible bajo potencia |
| `YAW_INERTIA_SCALE` / `YAW_DAMPING` | 900 / 1.8 | Inercia y memoria de giro; el yaw persiste tras soltar el volante |
| `DRIFT_ASSIST_GAIN` / `MAX_ACCEL` | 0.6 / 1.4 rad/s² | Asistencia arcade suave acotada; nunca autodirige |
| `BRAKE_BUDGET_CONSUMPTION` | 0.45 | Cuánto consume frenar del presupuesto lateral |
| `LONG/LAT_LOAD_TRANSFER_GAIN` | 0.00040 / 0.00050 | Transferencia por u/s² filtrado (suma conservada) |
| `SPIN_BUILD_RATE` / `SPIN_RECOVERY_RATE` | 2.2 / 3.0 1/s | Construcción/recuperación progresiva del patinaje |
| `SPIN_RPM_WEIGHT` / `SPIN_UPSHIFT_HOLD_RATIO` | 0.75 / 0.16 | RPM con rueda en vacío sin subir marchas fantasma |
| `PITCH/ROLL_SPRING_STIFFNESS`, `*_DAMPING` | 128 / 20 | Retorno amortiguado sin oscilación |
| `BODY_POSE_ENTER/EXIT` | 0.38 / 0.24 | Bandas del set auxiliar de suspensión |

Superficies: la escala de agarre deriva del `lateralGrip` ya mezclado por `SurfaceSampler`
(asfalto 8, arena 3.5, hierba 2 → escala 1 / 0.44 / 0.25) sobre los mismos caps y rigideces;
freno de mano multiplica rigidez y capacidad **traseras** por su factor suavizado (0.25).

## 5. Escenarios de aceptación (deterministas, `AstraDynamicsTest`)

| Escenario | Criterio medible |
|---|---|
| Salida recta 1ª gas pleno | slip ratio trasero > 0.05; aceleración corporal limitada al cap trasero (200·dt el primer paso) |
| Gas parcial (0.35) | sin patinaje apreciable ( \|ratio\| < 0.05) |
| 2ª / curvas / arena | el slip aparece solo si demanda > resto elíptico (carga, superficie, Fy); en arena supera al asfalto |
| Levantar gas en burnout | recuperación progresiva a grip; sin subir marchas por slip |
| Frenada entrando | carga delantera ↑ y pitch de morro bajo (norm < −0.05); suma de cargas = 1 |
| Aceleración / recta constante | squat al acelerar; sin oscilación de pitch en recta |
| Drift con gas + contravolante | slip sostenido > 10° sin freno de mano continuo |
| Lift-off / corrección | el slip decae sin snap; sin autodirección |
| Simetría izquierda/derecha | headings especulares |
| Reversa recta / steering invertido | lateral < 5 u/s y heading < 2° en recta; arco neto opuesto sostenido |
| Determinismo | entradas idénticas a paso fijo → estado idéntico bit a bit |

Los umbrales de diversión (sensación al mando y lectura visual de los seis sets en los cinco
niveles de cámara) quedan **pendientes de revisión PO**: este documento fija las medidas, no
aprueba la sensación.

## 6. Telemetría (`Astra.Snapshot`, interpolada en `Stage1Session`)

`yawRateRadPerSecond`, `pitchNorm`, `rollNorm`, `frontSlipRad`, `rearSlipRad`,
`rearSlipRatio` (rueda motriz), `wheelSpeed`, `loadFrontFraction`, `loadLeftFraction`, más
los clásicos velocidad/slipAngle/marcha/RPM. Los efectos consumen slip/carga/superficie de
este snapshot; la física no lee presentación.

## 7. Arte asociado (OVE-155/156, matriz de seis sets)

Sets base NORMAL/BRAKING/REVERSE (dirección+luces, activos) + auxiliares ROLL_LEFT/
ROLL_RIGHT/NOSE_DIVE generados por el orquestador (3 frames cada uno, mismo orden/pivote,
sin rotación horneada; validados por `AstraSuspensionAtlasTest`). El renderer selecciona
**una sola pose de carrocería por frame** —base o auxiliar dominante por pitch/roll físicos
(bandas 0.38/0.24)— sin overlay de dos coches, y compone las lámparas BRAKING/REVERSE con
parches locales cacheados del set base sobre las carcasas traseras; sin assets válidos
degrada a transformaciones sutiles (ruta de seguridad). Ver
`docs/art/ove-149/manifest.json` y `prompts.md`.

## 8. Identidad de competición (OVE-158)

El cambio de handling sube la revisión activa a `practice-track-monza-v9` por el mecanismo
existente (`TrackDefinition.FIRST_CIRCUIT_ID`). Los TSV v8 y anteriores quedan intactos, sin
migración ni comparación; `FORMAT_VERSION` no cambia. Training, boxes, cobertura, puertas y
sectores no cambian de reglas.

## Sombra dinámica de suspensión

La sesión sigue calculando `rollNorm` y `pitchNorm`. Stage 1 proyecta una sombra suave bajo el coche: el alabeo desplaza ligeramente la sombra hacia el lado que baja, y la altura longitudinal inferida del pitch varía su extensión y opacidad. Las curvas dibujan la carrocería con el sprite base original; la frenada conserva la pose auxiliar `NOSE_DIVE`. El rumbo y los puntos de contacto de las ruedas siguen gobernados por la física. Los dos atlas de alabeo permanecen como recursos históricos, pero ya no se seleccionan durante la partida.


## OVE-170 — recuperación direccional rápida sin T

En modo deportivo, entre 450 y 800 u/s (99–176 km/h) entra progresivamente una amortiguación del exceso de yaw respecto al giro de la velocidad, con recuperación de pequeños ángulos de deriva. Ambas transiciones usan smoothstep; no dependen de la marcha, evitando saltos al cambiar. La ganancia de yaw es 4/s y la de recuperación de slip 2/s. Se conserva el modelo por ejes y su presupuesto de agarre.

La ayuda se retira entre 8° y 24° de deriva, se escala por superficie y recuperación del freno de mano, y se desactiva inmediatamente al mantener este último. El modo T sigue su ruta independiente. Una corrección de 0,3 durante 0,2 s a 850 u/s seguida de 1,5 s de recuperación pasa de 6,82° de deriva final y 0,346 rad/s de yaw residual a 1,14° y 0,042 rad/s, simétricamente a ambos lados. La revisión de tacto final corresponde al jugador.


### Ajuste de drift y contravolante deportivo

La entrada comprometida en curva libera hasta un 12% de la capacidad lateral trasera. La ganancia entra entre 80 y 200 u/s y se retira entre 450 y 700 u/s, preservando la recuperación rápida de OVE-170. Se activa progresivamente por encima del 30% de ángulo de rueda. Cuando las ruedas apuntan hacia la velocidad lateral (contravolante real), su respuesta física aumenta hasta un 20%, progresivamente entre 4° y 16° de deriva y con la misma ventana de velocidad. Las poses siguen el ángulo real de ruedas; no se rota el sprite artificialmente. El modo T usa su implementación independiente.
