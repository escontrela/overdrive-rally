# OVE-139 — Diseño: vía de boxes, polvareda y árboles visibles (OVE-140)

Diseño previo a la implementación de OVE-141…OVE-147. Todas las medidas de
pista proceden de `TrackDefinition.FIRST_CIRCUIT` (`practice-track-monza-v7`)
sobre `main` 92dd9d7, medidas con el código actual (no con literales copiados).
La conversión a metros usa `TrackDistanceScale`: **16,3636 unidades/m**.

## 1. Geometría medida de la recta de meta

| Dato | Valor medido |
|---|---|
| Longitud del eje | 40584,1 unidades (≈2480 m) |
| Recta de meta reservada (`PracticeTrackRunoffs.metaStraightInterval`) | `[36444,1 , 4320)` con wrap, 8460 unidades (≈517 m), sin arena ni valla a ningún lado |
| Meta (progreso 0) | centro `(2808, -4056)`, dirección oeste `(-1, 0)`; segmento de `y=-4153` a `y=-3959` (±97, semiancho) |
| Spawn | progreso 39960,1 (`L-624`), `(3432, -4056)`, rumbo oeste |
| Tramo inferior | exactamente recto: `y=-4056`, tangente `(-1,0)` entre progreso ≈36584 y ≈3000 |
| Puerta `CP-S09-EXIT` | progreso 36530,7, centro `(6861, -4027)` — 86 unidades tras el inicio de la recta y **antes** del spawn |
| Paneles S01 (150/100/50) | progresos 2059 / 2878 / 3696, lateral `+141` (exterior sur) |
| Gradas S00 (3 grupos) | lateral `[+199, +299]` (exterior sur), progresos ≈535…1585 |
| Arena en la recta reservada | 0 unidades a ambos lados (verificado por muestreo) |
| Conos cerca de la recta | ninguno |

Signo lateral: positivo = izquierda del sentido de marcha = **exterior**
(sur en la recta inferior); negativo = **interior/infield** (norte).

Límite de proyección al eje: `progressAt/lateralDistanceAt` dejan de ser
fiables más allá de ≈500–700 unidades laterales hacia el infield cerca de
progreso 1000 (el brazo diagonal S06/S07 pasa a ser el más cercano). Por eso
la vía de boxes se clasificará con **polilíneas explícitas propias**
(banda alrededor de su eje muestreado), nunca solo con la proyección al eje
principal. La correspondencia de progreso en boxes se calcula sobre ese eje
propio, anclado al eje principal en bifurcación y reincorporación.

## 2. Lado elegido y plano de boxes

**Interior (infield, lateral negativo).** Motivos:

- El exterior sur ya está ocupado por las tres gradas S00 (lateral
  `[+199,+299]`); un carril de boxes exterior exigiría desplazarlas ~500
  unidades más allá, rompiendo el panorama aprobado de OVE-93 y su prueba de
  encuadre. El interior está libre (hierba, sin arena por la reserva).
- Composición de la referencia aportada (circuito principal, separación
  física, carril paralelo, entrada ensanchada, módulos alineados con zonas
  de parada delante) se conserva tal cual; solo cambia el lado respecto al
  sentido de marcha en esta recta. Si el PO prefiere el exterior, el plano
  es simétrico (cambiar el signo lateral), pero habría que mover las gradas.

Plano (sentido de marcha hacia el oeste; progreso canónico creciente):

```text
 progreso canónico:  36531        37600   38500        0(meta)   600   1500  2059
                     CP-S09 gate  fork    carril pleno  meta   pleno  merge panel150
                                                                              
 interior (norte)        casetas [====][====][====][====][====][====]  (6 módulos)
                         explanada de paradas (asfaltada, cuenta como ruta)
                         carril de boxes (asfaltado, cuenta como ruta)  lateral -330
                         separación: bloques discontinuos  lateral -165
 exterior (sur)   ───────────── [ pista principal ±97 + piano 12 ] ─────────────
                         gradas S00 [+199,+299] (sin tocar)
```

Anclas (progreso canónico, con wrap en la meta):

| Hito | Progreso | Lateral del eje de boxes |
|---|---|---|
| Bifurcación (fork) | 37600 | 0 → rampa suave (smoothstep) |
| Carril pleno desde | 38500 | −330 (900 de rampa, ≈55 m) |
| Meta | 0 (dentro del carril pleno) | −330 |
| Carril pleno hasta | 600 | −330 |
| Reincorporación (merge) | 1500 | −330 → 0 (900 de rampa) |
| Primer panel S01 (150) | 2059 | (exterior +141; sin solape: el merge termina 559 antes) |

Bandas laterales (desde el eje principal; 1 m = 16,36 unidades):

| Banda | Lateral | Ancho | ¿Ruta (cobertura)? | Superficie al muestrear ruedas |
|---|---|---|---|---|
| Pista principal + piano | `[−109, +109]` | 218 u ≈13,3 m | Sí (existente) | Asfalto (existente) |
| Franja de separación | `[−215, −109]` | 106 u ≈6,5 m | No (hierba) salvo en las rampas de entrada/salida, donde la banda de boxes se solapa con la pista | Hierba (sin cambio) |
| Carril de boxes | centro −330, `[−445, −215]` | 230 u ≈14,1 m | Sí | Asfalto (nuevo) |
| Explanada / puestos de parada | `[−575, −445]` | 130 u ≈7,9 m | Sí (es la zona transitable delante de las casetas) | Asfalto (nuevo) |
| Casetas (6 módulos) | `[−745, −575]` | 170 u ≈10,4 m de fondo; 340 u ≈20,8 m de frente, paso 414 | No (sólidos) | Obstáculos sólidos |

- Carril y explanada forman **una sola banda transitable** `[−575, −215]`
  de 360 u ≈22 m alrededor del eje de boxes (asimetría +115 / −245 respecto
  al eje −330). En las rampas la banda se desplaza con el eje y se solapa con
  la pista principal: no hay huecos ni juntas.
- Fuera de `[37600, 1500]` (con wrap) no hay boxes: la banda termina en las
  rampas y la clasificación vuelve a ser la histórica.
- Módulos: 6 casetas reutilizables de 340 × 170 (frente × fondo) con paso
  414 (hueco 74), centradas en la meta cubriendo el intervalo canónico
  `[39100, 1000]` (con wrap). Cada una es un obstáculo sólido rectangular;
  ninguna invade el carril ni la pista.
- Separación física: bloques de hormigón de 150 × 24 en lateral −165
  (centro), paso 170 (huecos de 20, impasables para el coche de 34 de ancho),
  solo donde el carril está a pleno offset (progresos 38500…600). En las
  rampas no hay bloques: la entrada/salida está abierta. Los bloques son
  obstáculos sólidos como cualquier pieza de `TrackObstacle`.

Resolución de interferencias:

- **Gradas**: exterior sur, sin tocar (boxes en interior).
- **Spawn** (39960): queda dentro del intervalo canónico de boxes pero sobre
  el eje principal; la rampa ya está a pleno offset allí (−330), así que el
  coche nace en la pista con el carril de boxes al lado, sin solape.
- **Meta**: se extiende solo a efectos de cruce (ver §3); el ajedrezado
  visual de la pista no cambia y el renderer de boxes pinta su propia
  franja de meta sobre el carril.
- **Puerta CP-S09-EXIT** (36530): queda **antes** de la bifurcación (37600):
  quien entra en boxes ya la ha cruzado en la pista. No necesita puerta
  equivalente. Ninguna otra puerta cae dentro del intervalo.
- **Paneles S01**: exteriores y desde 2059; el merge acaba en 1500.
- **Arena/valla**: la recta reservada ya excluye ambas superficies; el plano
  no estrecha ninguna escapatoria existente ni la pista principal.

No hay operativa de Training: sin reparación, repostaje, parada automática,
limitador ni penalización. El tiempo corre igual dentro que fuera.

## 3. Equivalencia de progreso, cobertura y validez de vuelta

- **Intervalo canónico** `[37600, 1500]` (wrap sobre la meta), 4484 u.
  El eje de boxes (bifurcación → carril → reincorporación) mide ≈4600 u
  (+2,6 % sobre el tramo principal, por las dos rampas).
- **Mapeo monotónico**: la posición (centro del coche) dentro de la banda de
  boxes se proyecta sobre el eje de boxes muestreado (pivote más cercano) y
  se convierte a progreso canónico interpolando linealmente el arco del eje
  de boxes entre las anclas 37600 y 1500 (wrap incluido). En las anclas
  coincide exactamente con el progreso del eje principal, así que
  entrada/salida son continuas: sin saltos ni doble conteo (la cobertura es
  una unión booleana de celdas, como hoy).
- **Cobertura**: cuenta como "en ruta" el punto sobre asfalto/piano **o**
  dentro de la banda de boxes (carril + explanada). Detenerse no avanza
  (Δ=0), retroceder no suma (Δ≤0 / dirección), repetir cruces no duplica
  (celdas booleanas), y cortar por la hierba de la franja de separación no
  suma celdas: el atajo no regala progreso. La exigencia del 90 % y el orden
  de puertas no cambian.
- **Meta equivalente**: el segmento de meta que consume
  `CheckpointLapTracker` se extiende por el lado de boxes hasta lateral
  −600 (cubre carril y explanada). Un cruce hacia adelante dentro de la
  banda cuenta una sola vez, igual que en la pista; el cruce al revés nunca
  cuenta (mismo criterio direccional). La meta principal conserva su
  segmento visual ±97.
- **Puertas/sectoras**: sin cambios. CP-S09 queda antes de la bifurcación;
  S3 (CP-S07-EXIT→meta) se completa igual cruzando la meta desde boxes; los
  límites de sector no están en la recta de meta.
- **trackId**: la ruta de boxes es una ruta válida nueva con longitud
  propia (≈+2,6 % en el tramo), así que los tiempos no deben mezclarse con
  v7: **la identidad activa pasa a `practice-track-monza-v8`** en la
  subtarea de cronometraje (OVE-143), conservando intactos
  `practice-track-monza-v7.hof.tsv` y los anteriores, sin migrar.

## 4. Contratos puros propuestos (sin LibGDX en dominio)

| Pieza | Responsabilidad |
|---|---|
| `domain.track.PitLaneConfig` | Parámetros reutilizables: offsets, anchos de banda, longitudes de rampa, dimensiones/paso de módulos, bloque de separación. Todo en unidades de mundo derivadas del eje; metros solo vía `TrackDistanceScale` si un parámetro se expresa en metros. |
| `domain.track.PitLaneLayout` | Geometría inmutable derivada del eje: eje de boxes muestreado con su progreso canónico, bordes de la banda transitable, `isDrivable(x,y)` (banda explícita) y `canonicalProgressAt(x,y)` monotónico. Muestreo cada ~40 u como la arena. |
| `domain.track.PitBuilding` | Módulo sólido `TrackObstacle` rectangular (posición/orientación/tamaño/color de identidad), con piezas convexas compartidas por colisión y render. |
| `domain.track.PracticeTrackPitLane` | Configuración Monza: anclas 37600/38500/600/1500, lateral −330, 6 módulos, bloques. Separada del mecanismo genérico (igual que `PracticeTrackRunoffs`/`PracticeTrackTrees`). |
| `TrackSurface` | Gana `isPitLane(x,y)` (banda de boxes) e `isDrivableAsphalt(x,y)` = asfalto/piano **o** banda de boxes. `isAsphaltLike` no cambia (árboles, conos y paneles conservan su contrato). La construcción sin boxes conserva el comportamiento histórico. |
| `SurfaceSampler` | Las ruedas en la banda de boxes cuentan como asfalto para agarre/resistencia/techo de motor, sin máscara de hierba ni de arena. |
| `CheckpointLapTracker` | Cobertura sobre `isDrivableAsphalt`; progreso canónico de boxes vía `PitLaneLayout`; segmento de meta extendido solo en boxes. Sin excepciones globales de superficie. |
| `TrackDefinition` | Expone `pitLane()` (layout, vacío-compatible) y los edificios/bloques dentro de `obstacles()`; `trees()`/`grandstands()` sin cambio de contrato. |
| `domain.effect.SandDustTrail` | Polvareda por rueda (ver §5): pool fijo, anclada al mundo, sin asignaciones por paso/frame. |
| `infrastructure.gdx.screen.AstraSandDustEffect` | Adapter LibGDX (como `AstraSmokeEffect`/`AstraGrassEffect`): lee `sandMask` + velocidad real, dibuja bajo el coche. |
| `infrastructure.gdx.scenery.PitLaneRenderer` | Mallas cacheadas de carril/explanada/marcas y casetas desde la misma geometría física; culling y `dispose()` como `GrandstandRenderer`. Sin texturas por frame ni personal/coches decorativos. |
| `TrackMinimap` (genérico) | Ramal/banda secundaria opcional del circuito (misma proyección uniforme, sin cambiar escala); el adaptador de Practice aporta el eje de boxes. El marcador sigue siendo único. |

## 5. Parámetros de polvareda (OVE-141)

| Parámetro | Valor inicial | Nota |
|---|---|---|
| Vida por bocanada | 2,0 s (rango OVE-141: 1,5–2,5 s) | vs 0,8 s del humo de motor |
| Radio | 9 → 40 u con la edad | expansión suave, mayor que el humo (5→14); afinado tras la primera captura GL por legibilidad |
| Alfa pico | 0,72 con desvanecimiento cuadrático | arena oscura cálida `(0,74, 0,56, 0,30)`: un tono más oscura que la textura clara de la banda para que la nube se lea sobre ella (verificado en la evidencia GL OVE-147) |
| Emisión | por rueda con `sandMask` y velocidad real > ε, **sin** exigir acelerador (inercia, freno y reversa emiten) | parado no emite; asfalto/hierba tampoco |
| Espaciado a lo largo de la rueda | 13 u | independiente de FPS/velocidad |
| Pool | 320 bocanadas fijas, reciclado de la más antigua | sin asignaciones por frame |
| Deriva | anclada al mundo; pequeña velocidad trasera inicial heredada del paso de la rueda | no sigue al coche |
| Fin de emisión al salir de arena | cesa; las bocanadas vivas siguen disipándose | respetando pausa/foco/reset; los saltos grandes reinician el tramo (sin puentes) |

El humo de motor (`SmokeTrail`) y los frenazos (`AstraBrakingAudio`) no se
tocan.

## 6. Árboles visibles (OVE-145, propuesta)

Hoy: reserva uniforme de 340 u más allá del piano y anclas a ±850/±1150;
centros a 850–1030 laterales, borde del disco a 524–866. Al zoom más cercano
(media altura visible 300 u) no se ven conduciendo.

Propuesta (a ajustar con cámara real, sin reducir seguridad):

- Sustituir la reserva uniforme de 340 por la regla geométrica ya validada
  muestra a muestra —fuera de `isAsphaltLike`, fuera de `SandRunoff.isSand`,
  fuera de los chunks de valla— más un margen métrico prudencial del borde
  del disco: objetivo inicial **6–10 m más allá del piano** (98–164 u)
  donde haya arena estrecha o valla ausente, y nunca menos que
  borde-del-disco ≥ fuera de arena + 40 u y ≥ 35 u de la valla.
- Añadir anclas laterales cercanas (±480, ±560) manteniendo las lejanas;
  mismos 6 grupos × 3, mismas variantes y determinismo. El disco completo
  (copa + sombra + margen) sigue íntegro sobre hierba verde.
- El corredor de boxes (este plano) queda protegido: ningún árbol con su
  disco dentro de la banda de boxes ni de sus márgenes (la exclusión actual
  de la recta completa ya lo cubre; se mantiene).

## 7. Matriz de aceptación (criterios por subtarea)

| # | Criterio | Subtarea | Verificación |
|---|---|---|---|
| 1 | Esquema, contratos, parámetros de polvo, matriz y decisión de trackId entregados antes de implementar | OVE-140 | Este documento + comentario Linear con evidencia |
| 2 | Polvo amarillo por contacto real de ruedas con arena, también sin acelerar/en reversa; parado no emite; persiste tras salir y se disipa; sin tocar motor/frenazos | OVE-141 | Tests de emisión/vida/pool + captura/vídeo 800×600 y 1280×720 |
| 3 | Modelo puro reutilizable de boxes integrado en superficie/colisiones; carril asfaltado; separación discontinua en accesos; edificios sólidos sin bloquear el recorrido; Monza separado del mecanismo | OVE-142 | Tests de geometría, contacto mixto, despejes y recorridos avanti/reversa |
| 4 | Boxes aporta cobertura y % canónicos sin saltos ni doble conteo; meta válida desde boxes una vez; parada/retroceso/repetición no avanzan; atajos por hierba no regalan vuelta; tiempo continuo; trackId v8 sin migrar v7 | OVE-143 | Tests de tracker: vuelta por pista y por boxes, parciales, repetidos, teletransporte |
| 5 | Módulos originales reutilizables (cubierta/fachada/puestos), render de entrada/carril/separación/salida desde la geometría física; sin operativa Training | OVE-144 | Capturas 800×600 y 1280×720 de acceso, casetas y salida |
| 6 | Árboles más visibles con cámara normal, íntegros sobre hierba, sin invadir arena/valla/boxes/señalización; distancias documentadas | OVE-145 | Tests geométricos + capturas con follow camera en ambos tamaños |
| 7 | Minimapa con el ramal sin romper escala ni duplicar marcador; cámara sin saltos en boxes; Training completo (pausa/reset/reversa/cambios/motor/frenazos) | OVE-146 | Integración Stage1 + regresión de audio |
| 8 | Compilación limpia, suite completa, evidencias reales y docs actualizadas; PR borrador sin fusionar | OVE-147 | `mvn test` + carpeta `docs/evidence/ove-139/` + PR |

## 8. Riesgos y decisiones abiertas para el PO

- **Lado de boxes (interior)**: elegido para preservar las gradas S00 tal
  cual están aprobadas. La composición de la referencia (separación física +
  carril paralelo + módulos) se mantiene; el signo lateral es un parámetro
  del planner.
- **Explanada como ruta**: cuenta como superficie transitable que suma
  cobertura (paradas delante de las casetas). Si el PO prefiere que solo el
  carril cuente, basta estrechar la banda clasificada; la geometría física
  no cambia.
- La referencia de boxes del chat no está alojada en Linear (OVE-139); este
  plano sigue su descripción escrita. No se copian logos, sprites ni textos.
