# Practice Track — contrato geométrico del trazado

Este documento define el trazado que sustituye al óvalo activo del Practice Track. Hay un único
circuito de pruebas: no se añade selector ni se conserva el óvalo como opción. El óvalo queda
sustituido a todos los efectos (dibujo, superficie, pianos, spawn, meta y checkpoints).

Estado: contrato de forma aprobado en OVE-64, implementado en la rama de OVE-63, ampliado en
OVE-72 con un único factor uniforme de escala de recorrido (`ROUTE_SCALE = 2,6`), ajustado en
OVE-73 para cerrar algunas curvas sin alterar ese factor, y ensanchado en OVE-87 de 160 a 194
unidades (un coche visible más, 17 por lado) sin tocar eje, longitud, muestreo, radios, spawn ni
progresos de meta/checkpoints/sectores. OVE-87 añade además paneles de frenada 150/100/50 m como
elementos del mundo. OVE-93 añade seis módulos de gradas vacías en el césped (tres grupos separados
en S00, uno en S08 y dos curvas) y un solver genérico de colisión para obstáculos estáticos, sin
tocar eje, ancho 194, física libre, cámara, HUD ni cronometraje. OVE-104 añade tres grupos de tres
conos dinámicos en hombros exteriores de curvas menores, sin mover eje, ancho, paneles, pianos,
gradas, spawn, meta ni checkpoints; los conos pueden alterar una vuelta, así que la identidad activa
pasa a `practice-track-monza-v6` y v5 se conserva intacta. El código de juego consume estos datos:
`PracticeTrack` evalúa el eje con subdivisión adaptativa, `TrackDefinition.FIRST_CIRCUIT` es la
única configuración activa y superficie, contacto de ruedas, renderer, checkpoints y récords
derivan de la misma definición. El óvalo queda sustituido a todos los efectos y su fichero de
récords se conserva sin migrar.

Los planos de evidencia están en `docs/tracks/plans/`:

* `practice-track-plan-annotated.svg` — eje, ancho de asfalto, pianos, sectores, meta, spawn y checkpoints.
* `practice-track-plan-clean.svg` — solo la silueta con asfalto y pianos, para comparar con la referencia.
* `practice-track-detail-S01.svg`, `-S03.svg`, `-S04-S05.svg`, `-S07.svg`, `-S09.svg` — acercamientos.

Los datos numéricos del eje están en `practice-track-geometry.json`.

## Referencia y orientación

Se usa el diagrama superior completo de la referencia del PO (circuito de Monza), adaptado de forma
jugable. No se reproduce la imagen como textura ni se copian edificios, etiquetas o publicidad, y no
se usa el anillo gris auxiliar ni el esquema inferior recortado.

Convenciones:

* Norte arriba, este a la derecha (`+X` del mundo hacia el este, `+Y` hacia el norte).
* La recta de meta está en la parte inferior del plano y se conduce hacia el oeste.
* La recta superior se conduce hacia el este.
* La U de retorno está en el extremo derecho y devuelve al oeste.
* El césped queda en el interior; el trazado no se cruza consigo mismo.

El sentido de conducción produce un lazo **horario** visto con `+Y` hacia arriba: el interior queda a
la derecha del sentido de avance. Área firmada del eje: ≈ −4,76 × 10⁷ unidades² de mundo.

## Sistemas de coordenadas

### Plano de diseño (1000 × 600)

Origen arriba a la izquierda, `u` hacia la derecha y `v` hacia abajo. Se usa solo para diseñar y
para los planos; no es una unidad de juego ni una medida real.

### Mundo del juego

Transformación uniforme con el factor de recorrido `ROUTE_SCALE = 2,6` (OVE-72):

```text
x = 6 × 2,6 × (u − 500) = 15,6 × (u − 500)
y = 6 × 2,6 × (300 − v) = 15,6 × (300 − v)
```

El factor es uniforme en ambos ejes: la silueta, el orden y el sentido de los sectores no cambian;
solo crece la longitud del recorrido. Desde OVE-87 el asfalto mide 194 unidades de ancho
(semiancho 97) y el piano 12 por lado; el eje y la longitud no cambian. El coche visible mide
≈ 34 de ancho, por lo que el ensanche total es exactamente un coche (160 + 34 = 194), repartido
17 por lado. El coche, la física y la cámara no cambian de escala. Con el mismo coche y la misma
conducción la vuelta sigue en ≈ 65 s.

## Construcción del eje

El eje es una **B-spline cúbica uniforme y cerrada** definida por un polígono de control de 51
puntos (en `practice-track-geometry.json`, `controlPointsDesign`). Es una curva C², por lo que las
tangentes son compartidas en todas las uniones y no hay vértices angulares ni cúspides por
construcción. Las rectas S00 y S08 se generan con puntos de control colineales, de modo que son
exactamente rectas en su tramo central.

Cada segmento de curva entre los puntos de control `P[i]` y `P[i+1]` es la Bézier cúbica:

```text
c0 = (P[i−1] + 4·P[i]   + P[i+1]) / 6
c1 = (4·P[i]  + 2·P[i+1]) / 6
c2 = (2·P[i]  + 4·P[i+1]) / 6
c3 = (P[i]    + 4·P[i+1] + P[i+2]) / 6
```

con índices circulares (el punto final coincide con el inicial, sin duplicar segmento de longitud
cero). Esta fórmula más el polígono de control permiten reproducir el eje completo.

La discretización es adaptativa en la implementación y se valida con error de cuerda máximo
≤ 1 unidad de mundo (muy inferior al piano de 12).

### Ajustes respecto a la tabla de anchors del TL

Los anchors A00–A30 son guía de forma, no vértices. Para cumplir radios y separación se hicieron
estos ajustes, documentados para revisión:

* Se añadieron puntos colineales en S00, S08 y S10 para mantener las rectas planas.
* S01 (primera chicane) se retocó: los anchors originales producían un radio mínimo de ~111
  unidades de mundo (medida OVE-64, antes del factor 2,6), por debajo del objetivo de 120. La
  chicane se alargó localmente conservando el doble cambio de dirección (norte y contracurva sur).
* S07 (chicane de enlace) se retocó por el mismo motivo y para que la salida quede tangente a la
  recta superior.
* S04 y S05 se separaron con un enlace corto explícito: se añadieron puntos en la primera curva
  superior, en el enlace casi horizontal y en la segunda curva, para que no se lean como una
  semicircunferencia uniforme.
* La U derecha se muestrea sobre el semicírculo exacto de centro diseño (940, 500) y radio 60,
  cada 15°.

## Sectores

Longitud de arco medida **desde la meta** sobre el eje, en unidades de mundo (total ≈ 40 632,2).
El muestreo interno del eje se rota para que la muestra más próxima a la meta sea el índice 0 con
arco 0; la meta es exactamente un punto de la curva (unión de segmentos en (680, 560) de diseño),
así que no hay offset residual. Los IDs de sector no dependen de ese origen.

| Sector | Descripción | Inicio (mundo) | Arco (mundo) |
| --- | --- | --- | --- |
| S00 | Recta principal inferior, meta hacia el oeste | (2808.0, −4056.0) | 0,0 |
| S01 | Primera chicane: norte y contracurva sur, recupera oeste | (−1703.7, −3988.1) | 4514,0 |
| S02 | Barrido amplio inferior izquierdo, oeste a norte | (−3404.1, −3896.3) | 6591,7 |
| S03 | Ascenso por el brazo izquierdo con segunda chicane | (−5935.2, −3681.6) | 9307,1 |
| S04 | Primera curva superior izquierda, gira a derechas al este | (−6850.1, 1089.0) | 14179,7 |
| S05 | Enlace corto y segunda curva a derechas hacia sureste | (−6469.2, 3993.0) | 17545,2 |
| S06 | Diagonal larga de retorno | (−4643.8, 2513.5) | 20181,8 |
| S07 | Chicane de enlace al final de la diagonal | (−999.6, −1465.0) | 25630,8 |
| S08 | Recta superior de retorno hacia el este | (1178.7, −2123.6) | 27939,1 |
| S09 | U de 180° en el extremo derecho, este-sur-oeste | (6863.2, −2192.1) | 33625,6 |
| S10 | Cierre continuo sobre la recta inferior hasta meta | (6860.9, −4026.5) | 36531,1 |

## Ajuste OVE-73 — curvas más cerradas

OVE-73 retoca únicamente puntos de control alrededor de las curvas del lado izquierdo, la zona
superior y la transición desde la diagonal. El cambio conserva la B-spline C², por lo que las
curvas siguen enlazándose suavemente sin vértices. Como comprobación local de radio mínimo, los
giros más cerrados del trazado pasan aproximadamente de 441 a 370 unidades de mundo en la
chicane inferior, de 1 371 a 1 093 en el barrido izquierdo, de 1 349 a 1 015 en el brazo izquierdo,
de 667 a 532 en los enlaces superiores y de 745 a 585 al salir de la diagonal. El radio mínimo
global queda en 370,1, por encima del contrato geométrico. El resto de sistemas del coche y el
ancho de pista no cambian.

La longitud nueva del eje es ≈ 40 584,6 unidades: −0,12% frente a los 40 632,2 de OVE-72 y dentro
del margen de ±2% acordado. `practice-track-geometry.json` contiene el polígono y los inicios de
sector recalculados.

La numeración de sectores es propia del producto (S00…S10); no se usan nombres reales de curvas ni
se sectoriza por cuadrantes X/Y.

## Dimensiones y validaciones

| Magnitud | Valor |
| --- | --- |
| Bounds del eje en mundo | x ∈ [−7329.7, 7789.3]; y ∈ [−4295.5, 4033.6] |
| Longitud del eje | ≈ 40 584,6 |
| Ancho de asfalto | 194 (semiancho 97) |
| Coche visible de referencia | ≈ 64 de largo × ≈ 34 de ancho |
| Piano | 12 por lado |
| Radio mínimo del eje | ≈ 370,1 (objetivo ≥ 120, holgado) |
| Separación mínima entre tramos no vecinos | ≈ 737,4 centro a centro (objetivo > 258) |
| Intersecciones del eje | 0 |

La separación mínima se comprobó sobre muestras del eje recorrido completo, descartando pares a
menos de 300 unidades de arco entre sí (tramos vecinos que enlazan). 737,4 > 194 + 24 + 40 = 258,
así que el césped libre entre pianos es de al menos ≈ 479,4 unidades en el punto más apretado. Para
el interior del lazo, la banda entre S00 y S08 es de 1872 centro a centro, muy por encima del
mínimo. El eje, los radios y las intersecciones no cambian respecto a OVE-73: solo crece la banda
lateral.

### U derecha

Centro de diseño (940, 500), radio 60 → mundo (6864, −3120) con radio 936. Entrada (940, 440) →
(6864, −2184); vértice extremo (1000, 500) → (7800, −3120); salida (940, 560) → (6864, −4056), con
tangente al oeste que continúa hacia la meta. Radio interior del asfalto: 936 − 97 = 839, sin
colapso.

## Meta, spawn y sentido

| Elemento | Diseño | Mundo |
| --- | --- | --- |
| Meta (centro) | (680, 560) | (2808.0, −4056.0) |
| Puerta de meta | — | de (2808.0, −4153.0) a (2808.0, −3959.0), vertical (194 de ancho) |
| Dirección de cruce | — | (−1.0, 0.0), hacia el oeste |
| Spawn | (720, 560) | (3432.0, −4056.0), 624 antes de la meta |
| Heading del coche | — | 270° (`Heading.WEST`), mirando al oeste |

`Heading` mide en grados horarios desde `+Y` (norte): 0° norte, 90° este, 180° sur, 270° oeste.

## Puertas de progreso (checkpoints)

IDs estables, normales de avance en mundo y tolerancia lateral explícita de 127 unidades (asfalto
97 + piano 12 + 18 de césped recuperable). La tolerancia se deriva en código del semiancho
autoritativo y del ancho de piano compartido, no de una constante duplicada. Las puertas son
perpendiculares al eje local y miden 254 unidades (2 × 127); los centros y normales no cambian.

| ID | Mundo (centro) | Normal de avance |
| --- | --- | --- |
| CP-S01-EXIT | (−3404.1, −3896.3) | (−0.8205, −0.5716) |
| CP-S03-ENTRY | (−6429.9, −630.7) | (−0.1414, 0.9899) |
| CP-S03-EXIT | (−6850.1, 1089.0) | (−0.1939, 0.9810) |
| CP-S04-EXIT | (−6469.2, 3993.0) | (0.9867, 0.1624) |
| CP-S05-EXIT | (−4643.8, 2513.5) | (0.4417, −0.8971) |
| CP-S07-ENTRY | (−999.6, −1465.0) | (0.8294, −0.5587) |
| CP-S07-EXIT | (1178.7, −2123.6) | (0.9892, −0.1464) |
| CP-S08-EXIT | (6863.2, −2192.1) | (0.9984, −0.0561) |
| CP-S09-EXIT | (6860.9, −4026.5) | (−0.9974, −0.0724) |

Política de vuelta:

* La meta no es checkpoint de sector intermedio.
* El primer cruce de meta inicia el cronómetro.
* Los cruces posteriores cierran el intento: la vuelta solo es válida tras cruzar todas las puertas
  en orden y cubrir al menos el 90% del circuito sobre asfalto/piano en el sentido de marcha.
* Una excursión breve al césped no invalida por sí sola: se puede reentrar y continuar los
  checkpoints pendientes, pero el tramo fuera de pista no cuenta para la cobertura.
* Marcha atrás, rebotes sobre la meta o atajos que omitan checkpoints o dejen más de un 10% del
  trazado sin cubrir no completan una vuelta válida. Al cruzar la meta con cobertura insuficiente,
  LAST muestra ERROR, se conservan LAST/BEST válidos y el cronómetro reinicia para la siguiente vuelta.

## Paneles de distancia de frenada (OVE-87)

Los paneles 150/100/50 son elementos del mundo colocados en el césped, no HUD. El dominio
`BrakingZone` describe cada aproximación (id, progreso de entrada de la curva, sentido de giro,
lado opcional y distancias); `BrakingPanelPlanner` calcula posiciones y orientaciones una sola vez
usando la misma geometría autoritativa. `infrastructure.gdx.scenery.BrakingPanelRenderer` dibuja
la lista resultante con la cámara del mundo, con meshes cacheados y culling por bounds.

### Conversión de metros

La velocidad del HUD está calibrada a **0,22 km/h por unidad de mundo/s** (el límite de asfalto de
909,1 unidades/s se muestra como 200 km/h). La conversión se centraliza en
`TrackDistanceScale`:

```text
unidades de mundo por metro = 3,6 / 0,22 = 16,363636…
s_panel = wrap(s_entrada − d × 16,363636, longitud)
```

No se interpreta ninguna distancia de 100 unidades como 100 metros y no se altera la física ni la
velocidad para acomodar un cartel. La distancia es siempre de arco, nunca euclídea, e incluye el
cierre circular de la meta.

### Zonas y tabla de frenada

Las entradas usan los inicios de sector ya documentados, no coordenadas nuevas. La política de
aproximación útil exige que la desviación máxima de rumbo entre el panel y la entrada no supere
12°; una distancia que cae dentro de la curva anterior se omite con motivo, sin inventar la cifra.
La separación mínima entre paneles es 80 unidades de arco. El lado inicial es el exterior del
giro; si el rectángulo completo (44 × 26 unidades, alineado a los ejes del mundo) invade asfalto o
piano, se prueba el lado contrario y se registra una omisión si tampoco cabe. El HUD es una capa
flotante sobre el mundo: puede tapar parcialmente un panel según cámara y zoom, y eso es
comportamiento normal, no un motivo para cambiar el lado del cartel. La revisión válida se centra
en que el panel esté en césped, fuera de asfalto/piano, en orden y a la distancia correcta, y en que
no lo recorte el propio viewport en los encuadres de evidencia.

| Zona | Entrada s | Giro | 150 m | 100 m | 50 m | Lado / motivo |
| --- | --- | --- | --- | --- | --- | --- |
| S01-chicane | 4 514,0 | derecha | sí | sí | sí | exterior izquierdo |
| S02-lower-sweep | 6 591,7 | derecha | no | no | no | aproximación no recta: cae en S01 |
| S03-arm-chicane | 9 307,1 | derecha | no | no | no | aproximación no recta: cae en S02 |
| S04-upper-left | 14 179,7 | izquierda | sí | sí | sí | exterior derecho |
| S05-linked-upper | 17 545,2 | derecha | no | no | no | aproximación no recta: cae en S04 |
| S07-link-chicane | 25 630,8 | izquierda | sí | sí | sí | exterior derecho |
| S09-u-turn | 33 625,6 | derecha | sí | sí | sí | exterior izquierdo |

Las zonas S06 (diagonal), S08 (recta superior) y S10 (recta de cierre) no son entradas de curva y
no generan paneles. En las zonas con secuencia completa, el orden de avance es siempre
150 → 100 → 50 → entrada. Los errores longitudinales son ≤ 1 unidad de mundo en las pruebas.

### Orientación y tamaño

La cámara es cenital con norte arriba. Por eso la placa y las cifras se alinean a los ejes del
mundo (texto legible en pantalla), en vez de girar con el rumbo del coche, que dejaría los números
de lado en la vista cenital. La placa mide 44 unidades en horizontal y 26 en vertical, con borde
oscuro fino y dígitos negros de siete segmentos; no se usa fuente ni textura por panel. Se dibuja
después del terreno y antes del coche/efectos. El HUD flotante puede tapar la placa según cámara y
zoom; esa superposición es aceptada y no altera la colocación en el mundo. La evidencia real de
aproximación y paso, a 800×600 y 1280×720 en los cuatro zooms, está en `docs/evidence/ove-87/`.

## Gradas vacías y colisiones sólidas (OVE-93)

Las gradas son módulos de entrenamiento sin espectadores ni publicidad, inspirados solo en la
composición de las referencias del PO: estructura gris clara, filas escalonadas de asientos vacíos,
pasillos y bordes. No copian personas, marcas ni recursos de la imagen. Se colocan en el césped
exterior y no alteran el eje ni el ancho de 194.

### Modelo y contrato

`domain.collision` define el contrato genérico de obstáculos estáticos: `Vec2`, `Aabb`,
`ConvexPolygon` (convexo estricto, winding normalizado, ejes y bounds cacheados),
`ObstacleMaterial` (restitución y fricción en `[0,1]`), `TrackObstacle` y `StaticObstacle`. Cualquier
objeto estático rectangular o poligonal puede consumir el mismo contrato; el solver no conoce las
gradas ni el circuito.

`domain.track.StraightGrandstand` y `CurvedGrandstand` implementan `TrackObstacle` y comparten el
mismo contrato de render y colisión. La recta es un rectángulo orientado (`length × depth`); la
curva es una banda anular entre `innerRadius` y `outerRadius`, con ángulo inicial y barrido,
subdividida en piezas convexas de como máximo 5° que comparten sus aristas radiales (error de cuerda
≈1,1 unidades frente a los ≈34 del coche). La curva no se representa como un disco sólido: su
interior queda libre. Las piezas, bounds y espesor mínimo se calculan una vez.

`TrackDefinition.FIRST_CIRCUIT` expone `obstacles()` (lista vacía compatible con circuitos de
pruebas) y `grandstands()` (los módulos filtrados para el renderer). El footprint físico de Astra
deriva de las dimensiones visibles de `AstraSpriteLayout` (≈33,9 × 64 unidades), no del padding
transparente del PNG, con una tolerancia de 0,5 unidades; es un OBB orientado, no un punto ni un
círculo enorme.

### Tabla de módulos

Progreso de arco desde la meta; lateral positivo = exterior del lazo (izquierda del sentido de
marcha). «Margen» es el hueco entre el borde exterior del piano y el borde interior del módulo.

| id | tramo | progreso | lado | longitud / radio | profundidad | radio interior→exterior | barrido | margen |
| --- | --- | ---: | --- | ---: | ---: | ---: | ---: | ---: |
| `GS-S00-A` | S00, recta principal | 680,0 | exterior (sur) | 290 | 100 | — | — | 90 |
| `GS-S00-B` | S00, recta principal | 1 060,0 | exterior (sur) | 290 | 100 | — | — | 90 |
| `GS-S00-C` | S00, recta principal | 1 440,0 | exterior (sur) | 290 | 100 | — | — | 90 |
| `GS-S08-A` | S08, recta de retorno | 30 500,0 | exterior (norte) | 580 | 100 | — | — | 90 |
| `GS-S04-CURVE` | S04, curva superior izquierda | 16 800,0 | exterior | arco | 100 | 1 140,6 → 1 240,6 | 56° | 80 |
| `GS-S09-CURVE` | S09, U derecha | 35 000,0 | exterior (este) | arco | 100 | 1 174,6 → 1 274,6 | 56° | 140 |

Todas las gradas tienen 6 filas y 5 pasillos. El ajuste visual posterior del PO escala todos los
módulos ~11–12 % manteniendo su jerarquía (S00 290, S08 580, curvas 56°). Los tres grupos de S00 son
módulos de 290 separados por 90 unidades de césped: ocupan en conjunto 1 050 unidades de ancho,
caben completos en la vista más lejana (1100 × 825 unidades de mundo a 800 × 600) con margen de 20
unidades a cada lado y se ven simultáneamente en la panorámica de evidencia. La orientación recta
sale de la tangente autoritativa; la curva usa un círculo ajustado a tres muestras del eje y un
radio conservador que cubre la variación real del tramo. La configuración es determinista y se
valida contra toda la calzada/piano (no solo el eje local), no solo contra el progreso nominal.

### Seguridad y colocación

`PracticeTrackGrandstands.create(track)` comprueba cada vértice, punto medio de arista y centroide
de cada pieza contra `TrackSurface`. Se exige al menos 30 unidades adicionales sobre el borde
exterior del piano; los márgenes reales de la tabla son mayores. Las pruebas comprueban además que
ningún módulo cubre un panel 150/100/50, que las gradas no se solapan, que los tres grupos de S00
dejan 90 unidades de césped entre sí, que caben juntos en la vista más lejana y que no se forma una
barrera continua alrededor del circuito. Spawn, meta, puertas y escapatorias quedan lejos de las
gradas: la distancia mínima entre piano y grada es de 80–140 unidades más el ancho del módulo,
suficiente para volver a pista sin encerrar el coche.

### Colisión y cronometraje

`domain.collision.CollisionSolver` resuelve un paso fijo de 1/120 contra el OBB del coche y las
piezas convexas. La fase ancha usa AABB barrido; la fina usa SAT con el mínimo vector de traslación.
La detección continua subdivide según el menor espesor del coche/obstáculo, el desplazamiento y el
barrido angular, con búsqueda binaria del primer impacto; así no hay tunneling a 200 km/h (909
unidades/s), ni siquiera contra un muro de 1 unidad. Los contactos se ordenan por id, se corrigen
con un skin pequeño y se iteran de forma acotada.

La respuesta usa la normal del obstáculo hacia el coche. Solo aplica impulso si `vn = v·n < 0`:
`v' = v - (1+e)·vn·n`, con `e ∈ [0,1]`, y reduce la tangente como máximo
`friction·(1+e)·|vn|` sin invertirla. Un umbral de reposo evita rebotes perpetuos y nunca se añade
energía. No se cambia el heading ni se inventa torque.

`Stage1Session` guarda la pose anterior, avanza Astra una sola vez, resuelve el paso y aplica
posición/velocidad antes de crear el snapshot y avanzar el cronometraje. No hay un segundo avance de
motor por subpasos. El tracker recibe los segmentos resueltos con sus fracciones de tiempo, no la
cuerda falsa inicio→fin, de modo que un rebote dentro del paso no cruza meta/puertas de forma
artificial. En un paso con impacto el snapshot visual se sincroniza con la pose resuelta para no
interpolar a través del sólido. Pausa/reset no conservan contactos porque el solver es sin estado.

Los obstáculos cambian la dificultad (espacio recuperable). OVE-93 subió la identidad a v5 tras
ampliar las huellas de las gradas y OVE-104 la sube a `practice-track-monza-v6` al añadir conos
dinámicos. Los ficheros `practice-track-monza-v5.hof.tsv`, `practice-track-monza-v4.hof.tsv` y
`practice-track-monza-v3.hof.tsv` se conservan intactos y no se migran ni se comparan; tampoco se
toca el óvalo legacy.

La evidencia real está en `docs/evidence/ove-93/`: capturas a 800×600 y 1280×720 de recta y curva
en los cuatro zooms, la panorámica `panorama-s00-three-groups-*` que muestra los tres grupos de S00
a la vez, capturas de Stage 1, choque frontal contra grada y `collisions.log` con casos frontal,
oblicuo, esquina y máxima velocidad.

## Conos dinámicos (OVE-104)

### Modelo y contrato

`domain.collision.DynamicBody` es un cuerpo puro de masa finita con id, footprint OBB, pose,
velocidad lineal/angular, masa, inercia y material. `CollisionSolver` comparte con el caso estático
la broad phase AABB, SAT, detección continua y respuesta; añade impulso entre masas relativas y
mantiene las gradas como `TrackObstacle` de masa efectiva infinita. La normal apunta del cono al
coche, solo se aplica impulso si la velocidad relativa se acerca y nunca se añade energía. La
detección continua usa el menor espesor de ambos cuerpos, por lo que el footprint de 13 unidades no
atraviesa el coche ni una pared fina a 909 unidades/s.

`domain.track.ConePlacement` es la definición inmutable (id, grupo, progreso de arco, lateral,
centro y orientación). `TrackDefinition.cones()` publica los placements junto al resto del
circuito. El estado mutable vive en `ConeBody`, dentro de `Stage1Session`; render y colisión leen el
mismo footprint y el renderer solo consume `ConeSnapshot` interpolados.

### Selección y tabla de grupos

`ConeCurveSelector` mide el cambio de rumbo firmado sobre una ventana de 30 unidades de arco,
descarta radios fuera de 250–1 150 y devuelve mínimos locales separados. `PracticeTrackCones`
prueba combinaciones de tres curvas de radio creciente y `ConeTrackPlanner` valida el footprint
completo de cada cono contra asfalto/piano, paneles, gradas, spawn, meta, checkpoints y los demás
conos. La combinación publicada es:

| Grupo | Curva (progreso) | Radio aprox. | Lado exterior | Conos (progreso) | Separación |
| --- | --- | ---: | --- | --- | ---: |
| `CONE-G1` | S01, primera chicane | 367 | derecho (lateral −135,5) | 5 331,9 / 5 357,9 / 5 383,9 | 26 |
| `CONE-G2` | salida de S09 hacia S10 | 474 | izquierdo (lateral +135,5) | 36 079,9 / 36 105,9 / 36 131,9 | 26 |
| `CONE-G3` | S07, chicane de enlace | 580 | derecho (lateral −135,5) | 26 103,8 / 26 129,8 / 26 155,8 | 26 |

Cada cono tiene base de 13 × 13 unidades y sprite de 18 unidades; el centro queda a 135,5 del eje,
es decir, 20 unidades de césped desde el borde exterior del piano. El grupo de S04 se descarta
automáticamente porque su footprint solapa `GS-S04-CURVE`; no se publica una colocación insegura.

### Estados y física

`ConeBody` usa masa 2,2, inercia 0,16 y material de restitución 0,25/fricción 0,45. La máquina es
`UPRIGHT → AIRBORNE → TOPPLED/RESTING → ROLLING → RESTING`:

* Primer choque upright: el impulso del solver se limita a 330 unidades/s horizontales y añade una
  velocidad vertical de 140–340 con gravedad visual de 760; el sprite se eleva sobre su sombra y
  gira. El coche, de masa efectiva 1 150, apenas pierde velocidad.
* Aterrizaje: altura 0, estado `TOPPLED`, se conserva una fracción pequeña de la velocidad y la
  fricción de suelo lo lleva a `RESTING`.
* Segundo choque sobre un cono caído: estado `ROLLING`, impulso limitado a 260, giro visible y
  fricción de 210 unidades/s² hasta `RESTING`. No vuelve a su posición inicial.
* `pause()` vacía el acumulador y sincroniza la interpolación sin restaurar conos; `reset()` sí
  devuelve todos los conos a su placement original.

Todo ocurre dentro del paso fijo 1/120, antes del snapshot visual y del cronometraje. No se crean
cuerpos, listas ni snapshots por frame.

### Sprite y render

`ConeSpriteSheet` carga una sola textura RGBA de 256 × 256 con cuatro celdas de 64 × 64 por fila:
upright, en vuelo, volcado/reposo y rodando. El estado upright es un cono cenital circular con tapa
naranja, banda clara y sombra suave, sin placa cuadrada ni fondo opaco dentro de la celda; el alfa
se mantiene a 0 en esquinas y fuera de la silueta. `ConeRenderer` dibuja primero todas las sombras
en la proyección al suelo y después los sprites elevados/rotados, con culling por cámara. El atlas,
la sombra y el `SpriteBatch` se crean una vez y se liberan en `dispose()`; no se carga nada en
`render()`.

La evidencia real está en `docs/evidence/ove-104/`: grupos iniciales, vuelo del primer impacto,
rodadura del segundo, capturas de Stage 1 a 800×600 y 1280×720, y `cones.log`.

### Fila central antes de la curva de 180° (OVE-165)

`PracticeTrackCenterlineCones` añade 13 conos derribables (`CONE-CENTER-1..13`, grupo
`CONE-CENTER`) sobre el eje de la recta S08, separados 80 unidades de arco (progresos
29 561,1–30 521,1), reutilizando `ConePlacement`/`ConeBody`, el solver, el reset de sesión y
`ConeRenderer` sin cambios. Los anclajes derivan de la geometría autoritativa: la recta abre en
`CP-S07-EXIT` (progreso 27 938,5) y la fila deja 1 622,5 unidades de reacción hasta el primer
cono, ya con el rumbo estabilizado (desviación ≤0,1° sobre la fila); el último cono termina 650
unidades antes del panel S09 de
150 m (progreso 31 171,1), así que quedan libres la secuencia 150/100/50 y las 3 104,5 unidades
hasta la entrada de la curva de 180° (33 625,6) para frenar y girar. A cada lado quedan unas
90,5 unidades entre el borde del cono y el borde del asfalto (semiancho 97 menos el semiextent
6,5): el coche completo (huella de colisión de semiancho ≈17,2) pasa por el centro de cualquiera
de los dos carriles sin tocar conos, bordes ni paneles, y un impacto central lanza el cono con
la física existente sin detenerlo. No cambian checkpoints, cronometraje, ancho 194 ni la
identidad `practice-track-monza-v9`. La evidencia real está en `docs/evidence/ove-165/`
(aplicación `Ove165EvidenceCapture`, script `scripts/capture_ove165_evidence.sh`).

## Escapatorias de arena y guardarraíl (OVE-132)

`RunoffPlanner` deriva del eje dos bandas de arena por lado (muestras cada ~40 unidades): el
borde interior es siempre el borde exterior del piano y el exterior varía con la curvatura
(95 unidades tras el piano en recta, hasta 225 fuera de curvas cerradas y 75 dentro), con una
ondulación determinista de baja frecuencia de hasta ±30 % y mínimo de 45 cuando la banda está
presente fuera de las transiciones. Cada borde candidato se recorta además contra el resto del
circuito: ningún punto del borde queda a menos de 30 unidades tras el piano de otro brazo,
las gradas quedan al menos 14 unidades fuera del borde de arena (45 para la valla), y conos y
paneles nunca quedan cortados por el borde (se ensancha hasta dejarlos dentro o se estrecha
antes de su huella). La recta completa de la meta — derivada caminando desde el progreso 0
mientras el rumbo se desvía ≤6° del de la meta: progreso `[36444, 4320)` con wrap, 8460
unidades — queda reservada en ambos lados para futuros boxes, sin arena ni valla, con
transiciones suaves de 700 unidades a cada extremo.

El guardarraíl metálico claro sigue el circuito a 5 m del piano (81,8 unidades vía
`TrackDistanceScale`; centro del carril a 190,8 del eje, unas 2,45 anchuras de coche de
escapatoria), con 7 unidades de grosor y postes cada ~80. Deja huecos en la recta reservada,
ante las gradas cuya huella quedaría a menos de 45 unidades y donde el radio interior de la
curva dejaría el carril con radio <120 (con una guardia geométrica por segmento que rechaza
cuerdas sin avance sobre la tangente en transiciones en S). Las mismas esquinas de cada
segmento forman las piezas convexas que consume `CollisionSolver` en chunks de ≤8 segmentos.

La arena es superficie física propia (`DrivingTuning`: agarre lateral 3,5, resistencia al
rodar 190 y techo de motor 620, entre asfalto y hierba), clasificada geométricamente por
`SandRunoff.isSand` en `SurfaceSampler`. No cuenta como asfalto/piano para la cobertura de
vueltas ni para las puertas, así que cronometraje, sectores, récords, HUD y audio (incluidos
los frenazos intactos) se conservan. Como la escapatoria cambia el coste de salirse, la
identidad activa pasa a `practice-track-monza-v7` (fichero v6 conservado sin migrar).

## Comparación con la referencia

Rasgos confirmados sobre los planos:

1. Dos rectas paralelas largas en el lado derecho (S00 y S08) separadas por césped visible.
2. U de retorno solo en el extremo derecho (S09), entrada al este y salida al oeste.
3. Brazo alto y estrecho en la zona izquierda (S03/S04).
4. Dos curvas superiores distintas (S04 y S05) con enlace corto entre ellas.
5. Diagonal larga de retorno (S06) distinta de ambas rectas.

## Identidad de trazado y récords

OVE-87 cambió la dificultad al ensanchar la calzada, OVE-93 la volvió a cambiar al añadir gradas
sólidas en el césped y después ampliar sus huellas, OVE-104 añade conos dinámicos que pueden
alterar una vuelta y OVE-132 añade la arena y el guardarraíl sólido. Por eso la revisión activa
de identidad es **`practice-track-monza-v7`**. El Hall of Fame usa un fichero por revisión
(`practice-track-monza-v7.hof.tsv`) con el mismo `FORMAT_VERSION = 1`; los ficheros anteriores
`practice-track-monza-v6.hof.tsv`, `practice-track-monza-v5.hof.tsv`,
`practice-track-monza-v4.hof.tsv`, `practice-track-monza-v3.hof.tsv` y
`practice-track-monza-v2.hof.tsv` se conservan intactos y no se migran ni se comparan con las marcas
nuevas. El óvalo legacy `practice-track-v1.tsv` sigue también sin tocar. No se añaden pantallas ni se
cambia el formato de persistencia.

## Regeneración

Los planos se generan desde el polígono de control del JSON con la fórmula Bézier de arriba y una
muestra densa por segmento; el asfalto y el piano se dibujan como bandas de ancho constante 194 y
12 (mundo) alrededor del eje. Las métricas de radio, separación e intersecciones se calculan sobre
esas muestras, no solo sobre los anchors. Los paneles de frenada se generan por arco desde las
entradas de la tabla anterior, no desde coordenadas copiadas de una imagen.

En el juego, `PracticeTrack` no usa un número fijo de muestras por segmento: cada Bézier cúbica se
subdivide recursiva y determinísticamente por de Casteljau hasta que sus dos puntos de control
quedan a ≤ 0.25 unidades de mundo de la cuerda (el error real curva-cuerda es como máximo 3/4 de
esa distancia, ≤ 0.1875, por debajo del límite de 1 del contrato). La recursión está acotada a
profundidad 14 y a un máximo de muestras; si no alcanza la tolerancia, falla en vez de devolver una
polilínea con error mayor.

El encuadre de los dos planos generales añade 40 unidades de diseño de margen alrededor de los
bounds del eje: cubre el borde exterior de asfalto+piano (5,9 por lado con el factor 2,6) y deja
espacio para etiquetas, flecha norte, meta y spawn. Las láminas de detalle usan ventanas propias
ampliadas por el mismo motivo. Los overview se dibujan en el marco de diseño, así que el eje no
cambia de forma y solo el ancho dibujado de asfalto/piano se divide por `ROUTE_SCALE`.

El overview anotado usa marcadores cortos sobre la pista y una leyenda ordenada separada del
trazado, dentro de las bandas vacías del canvas cuadrado: círculos de color numerados para los
sectores (0–10) y cuadrados negros numerados para los checkpoints (1–9), con la lista completa de
IDs en la leyenda inferior junto a los símbolos de meta y spawn. No se escribe texto encima de la
pista. Los marcadores se colocan desplazados hacia el exterior y se verifica que no se solapan
entre sí (separación mínima entre marcadores > suma de radios) ni con el asfalto (separación mínima
al eje > 15,33 + radio).

El viewBox es **cuadrado** (se amplía el lado corto, centrado) y el eje se emite como `<path>`
directos, sin `<defs>/<use>`. Es un requisito del renderizador de evidencia: `qlmanage` produce
miniaturas cuadradas y, con un SVG apaisado, escala por alto y recorta el ancho, ocultando la U
del extremo derecho. Con lienzo cuadrado la forma completa cabe en un solo overview. Los PNG de
evidencia se generan con `qlmanage -t -s 1200` sobre el SVG commiteado y se inspeccionan
visualmente; no se usa la lámina de detalle como sustituto del overview.
