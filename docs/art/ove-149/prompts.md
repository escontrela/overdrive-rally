# Prompts de generación — tres sets auxiliares OVE-155 (GENERADOS)

El orquestador generó los tres PNG siguientes con la herramienta integrada de OpenAI
(`image_gen`) y los copió a `src/main/resources/assets/images/vehicles/`; la implementación los
validó por píxel (`AstraSuspensionAtlasTest`). Los tres sets base (normal/freno/reversa) **no se
tocaron**. Este fichero conserva los prompts exactos usados como registro.

Requisitos comunes a los tres sets (invariantes, sin excepción):

- Una hoja RGBA transparente de **2172×724**, exactamente **3 celdas de 724×724** en una fila.
- Orden de izquierda a derecha idéntico al atlas base: **ruedas rectas, ruedas giradas a la
  izquierda, ruedas giradas a la derecha**. Celdas iguales, rejilla regular, mismo padding
  transparente completo en cada celda.
- Cada coche mira **arriba (+Y)**, chassis **sin rotar nunca**: la orientación en juego la
  aporta el heading físico; prohibido hornear giro/heading en el arte.
- Identidad exacta del Astra original: hatchback naranja, techo blanco con marcas diagonales
  blancas en el capó, toma de aire de techo negra, faros plateados, alerón trasero negro, sin
  texto añadido. Lámparas traseras **normales apagadas** en las tres celdas (las luces las
  aportan los sets base por prioridad).
- Pivote compartido **(362, 358.5) px** en cada celda e idéntico al atlas base; contactos de
  rueda y ejes en el suelo fijos en las mismas XY que la pose de dirección equivalente del
  set base; escala idéntica entre celdas y respecto al base (largo visible de referencia
  621 px en la celda recta). Sin sombra proyectada, sin suelo, sin humo, sin escenario, sin
  líneas de rejilla ni leyendas.
- Fondo transparente verdadero. Sin halos de alfa ni deformación de identidad.

## Set 1 — ROLL_LEFT → `astra-suspension-roll-left-v1.png`

Use case precise-object-edit. Edit target is the local Astra original sprite sheet
(`astra-sprite-sheet-v1.png`, 2172x724, three 724px cells STRAIGHT/LEFT/RIGHT, visible car
x200..523 y48..668 in the straight cell, pivot x362 y358.5). Create one production PNG sprite
sheet on TRUE transparent background preserving the exact Astra identity above. The 3 cells
differ ONLY in front-wheel steering (straight, left, right, exactly as the base sheet) and
share ONE suspension state in every cell: the body is rolled/leaning toward the car's LEFT
side (outside of a right turn) — subtle but readable tilt in hood/roof geometry, side
exposure and restrained shading, tires planted with wheel contact positions fixed, chassis
heading unchanged (pointing up, never rotated). Aim for exactly 2172x3620-free output:
2172x724 with three equal 724x724 cells if supported; otherwise report the actual canvas —
do not silently deliver irregular cells. No cast shadow, ground, smoke or scenery. Normal
unlit rear lamps in all cells. Do not make a new car.

## Set 2 — ROLL_RIGHT → `astra-suspension-roll-right-v1.png`

Use case precise-object-edit. Edit target is the local Astra original sprite sheet as above.
Create one production PNG sprite sheet on TRUE transparent background preserving the exact
Astra identity. The 3 cells differ ONLY in front-wheel steering (straight, left, right) and
share ONE suspension state in every cell: the body is rolled/leaning toward the car's RIGHT
side (outside of a left turn) — subtle but readable tilt in hood/roof geometry, side exposure
and restrained shading, tires planted with fixed contacts, chassis pointing up and never
rotated. Exactly 2172x724, three equal 724x724 cells, shared pivot (362,358.5), identical
scale. Normal unlit rear lamps. No shadow/ground/smoke/scenery/text. Do not make a new car.

## Set 3 — NOSE_DIVE → `astra-suspension-nose-dive-v1.png`

Use case precise-object-edit. Edit target is the local Astra original sprite sheet as above.
Create one production PNG sprite sheet on TRUE transparent background preserving the exact
Astra identity. The 3 cells differ ONLY in front-wheel steering (straight, left, right) and
share ONE suspension state in every cell: braking nose dive — hood lowered, nose pressed
down, rear slightly lifted/compressed — subtle but clearly readable in hood/roof geometry
and shading, tires planted with fixed contacts, chassis pointing up and never rotated.
Exactly 2172x724, three equal 724x724 cells, shared pivot (362,358.5), identical scale.
Normal unlit rear lamps (brake illumination stays in the base BRAKING set). No
shadow/ground/smoke/scenery/text. Do not make a new car.

## Validación tras generar (orquestador)

Medir y reportar por hoja: dimensiones reales, alfa, bounds visibles por celda, pivote y
correspondencia de contactos con el set base. Si el canvas no es exactamente 2172x724 con
celdas iguales registradas, la hoja **no** entra en producción: registrar el bloqueo en
`manifest.json` y repetir la generación. No recortar ni repaquetar con herramientas raster
improvisadas.

## Roll shadow correction

Built-in image_gen edit; inputs: the corresponding roll atlas and original NORMAL atlas. Final instruction for each left/right roll: preserve the 2172×724 RGBA grid, three steering poses and roll geometry; remove all cast/ground shadows, bumper shadow, halos and excess side darkening; match original neutral illumination and transparency outside the car silhouette; preserve unlit lamps. The first candidate with added rear shadow was rejected. Final edited images replace the two roll atlases in assets/images/vehicles. Nose dive/braking unchanged.
