# OVE-87 — evidencia de pista ensanchada y paneles 150/100/50

Implementación de la raíz **OVE-87** y sus hijas **OVE-88…OVE-92** en una sola rama y una sola PR.
No hay PRs por hija ni merge automático.

* Rama: `escontrela/ove-87-ensanchar-el-practice-track-un-coche-y`
* PR única: #15 (abierta, sin fusionar)
* Implementación base: `69105f2866ea0e72b7870a9e26b2a820fb655199`; corrección HUD/capturas en commits posteriores de esta misma rama
* Base: `main` en `fb5a9e8` (merge PR #14)
* Entorno de captura: macOS, Apple M1, **GL 2.1 Metal 90.5**

## Corrección de la revisión Tech Lead (HUD)

La captura anterior `stage1-panel150-cercana-800x600.png` era inválida: se tomaba **un solo frame
después de teletransportar el coche**, así que la cámara seguía en el encuadre inicial del spawn
(coche al 35 % vertical) y el panel de 150 m aparecía recortado por la esquina inferior izquierda
y el velocímetro. En conducción real el seguidor converge a coche centrado (50 %) con anticipación
de hasta 130 unidades. Las capturas nuevas configuran la velocidad de conducción (200 km/h, la
misma calibración del HUD) y dejan converger la cámara 120 frames antes de capturar. Además, la comprobación geométrica `BrakingPanelHudClearanceTest` recorre las cuatro
distancias de cámara, anticipaciones de 0/65/130 unidades y posiciones de aproximación y paso, y
falla si una placa toca el velocímetro, el cronómetro o el minimapa.

El barrido detectó un segundo defecto latente fuera de la captura revisada: en `S09-u-turn` el
exterior izquierdo quedaba bajo el cronómetro/minimapa superiores con la cámara adelantada. Esa
zona usa ahora el interior derecho, que es césped libre, y los tres paneles 150/100/50 siguen
completos y legibles. No se cambió el eje, el ancho, la física, la frenada ni el alcance.

## Cambio geométrico

| Magnitud | Antes | Después |
| --- | --- | --- |
| Ancho de asfalto | 160 (semiancho 80) | **194 (semiancho 97)** |
| Crecimiento lateral | — | **17 por lado (34 total = un Astra visible)** |
| Eje, control points, muestreo, longitud | — | sin cambios |
| Spawn y progresos de meta/checkpoints/sectores | — | sin cambios |
| Tolerancia de puerta | 110 (80+12+18) | **127 (97+12+18), derivada en código** |
| Identidad de récords | `practice-track-monza-v2` | **`practice-track-monza-v3`** |

El fichero `practice-track-monza-v2.hof.tsv` se conserva intacto y no se migra; el óvalo legacy
`practice-track-v1.tsv` sigue también sin tocar.

## Comandos y resultados

```bash
mvn -B compile   # OK, ver mvn-compile.log
mvn -B test      # OK, 466 tests, 0 failures/errors/skips, ver mvn-test.log
./scripts/capture_ove87_evidence.sh   # 24 capturas reales, ver capture.log
java -cp target/classes:target/test-classes \
  com.davidpe.overdriverally.visual.Ove87WidthMeasure docs/evidence/ove-87 \
  | tee docs/evidence/ove-87/width-measurement.log
```

La captura "antes" se generó con el mismo `Ove87WidthCapture` compilado contra el `main` limpio
(`fb5a9e8`) en un worktree aparte; la "después" con la rama. Cámara, coche, progreso, zoom y
resoluciones son idénticos, así que la diferencia no es de encuadre.

## Medición antes/después

Zoom fijo 1,25 (1 px = 1,25 unidades de mundo). La banda medida incluye las líneas/piano, cuyo ancho
no cambia; por eso el delta es el ensanche real de asfalto y no el ancho nominal exacto.

| Escena | 800×600 antes → después | 1280×720 antes → después | Delta medido |
| --- | --- | --- | --- |
| Recta | 164,5 → 201,0 u | 164,5 → 201,0 u | **+36,5 u** |
| Chicane | 186,0 → 217,0 u | 186,0 → 217,0 u | **+31,0 u** |
| Curva | 167,0 → 199,0 u | 167,0 → 199,0 u | **+32,0 u** |

Los deltas 31–36,5 u son coherentes con el objetivo **+34 u** dentro del muestreo de píxeles y las
líneas de borde. La geometría autoritativa y sus pruebas fijan el valor exacto en 194/97.

## Capturas

### Pista ensanchada antes/después (misma cámara y coche)

* `width-before-straight-800x600.png`, `width-after-straight-800x600.png`
* `width-before-straight-1280x720.png`, `width-after-straight-1280x720.png`
* `width-before-chicane-*`, `width-after-chicane-*`
* `width-before-curve-*`, `width-after-curve-*`

### Paneles como elementos del mundo (renderer de producción)

Vista fija con el mismo zoom para 800×600 y 1280×720; se ve el orden 150 → 100 → 50 → entrada:

* `world-straight-S01-*.png` — recta inferior y aproximación a la primera chicane.
* `world-chicane-S07-*.png` — diagonal y chicane de enlace.
* `world-curve-S04-*.png` — primera curva superior izquierda.
* `world-u-turn-S09-*.png` — recta superior y U de retorno.

### En juego: aproximación y paso, todos los zooms reales

Aproximación (el panel de 150 m queda delante y completo):

`stage1-panel150-{cercana,media,lejana,ultra_lejana}-{800x600,1280x720}.png`

Paso (el mismo panel queda detrás, todavía completo y separado del HUD):

`stage1-panel150-{cercana,media,lejana,ultra_lejana}-paso-{800x600,1280x720}.png`

Son capturas reales de `Stage1Screen` con HUD de tiempos, minimapa, coche y paneles en el mismo
frame. La cámara se deja converger a velocidad de conducción antes de capturar. Las cifras se leen
erguidas en la vista cenital norte-arriba y las placas quedan fuera del asfalto, del piano y de las
tres zonas fijas del HUD. La captura revisada por el Tech Lead conserva su nombre original
(`stage1-panel150-cercana-800x600.png`) pero ahora es una aproximación válida; la versión de paso
añade `-paso-`.

## Decisiones verificadas

* **Conversión**: 0,22 km/h por unidad/s (HUD) → **16,363636 unidades de mundo por metro**. No se
  interpreta 100 unidades como 100 m ni se altera la física.
* **Colocación**: por arco con wrap desde la entrada de curva; error longitudinal ≤ 1 u en tests.
* **Aproximación útil**: desviación máxima de rumbo ≤ 12°. Por eso S02, S03 y S05 omiten sus
  distancias (caen dentro de la curva anterior) con motivo registrado, sin falsear cifras.
* **Lado**: exterior del giro por defecto, con override y comprobación del rectángulo completo
  (44 × 26 u) contra asfalto/piano de cualquier tramo; separación mínima 80 u. `S09-u-turn` usa el
  interior derecho porque el exterior izquierdo cae bajo el cronómetro/minimapa con la cámara
  adelantada; es césped libre y conserva la secuencia 150→100→50.
* **HUD**: las placas se validan contra velocímetro, cronómetro y minimapa en 800×600/1280×720
  (mismo `FitViewport` lógico), los cuatro zooms y el encuadre real de conducción. Una placa bajo
  el HUD no se acepta como evidencia.
* **Orientación**: placa y dígitos alineados a los ejes del mundo para lectura cenital; no giran con
  el rumbo del coche.
* **Recursos**: un `TrackMesh` cacheado por panel, `PolygonSpriteBatch` y textura blanca propias,
  culling por AABB, sin fuentes ni texturas por panel y sin trabajo de malla en `render()`.

## Pruebas nuevas o adaptadas

* `BrakingPanelPlannerTest`: conversión métrica, orden de zonas, sentido de giro real, secuencia
  150→100→50, omisiones con motivo, wrap en meta, footprint en césped, determinismo y validación.
* `BrakingPanelRendererTest`: meshes cacheados, culling de cámara, vértices fuera de asfalto/piano,
  ciclo de vida idempotente y fallo controlado tras `dispose()`.
* `BrakingPanelHudClearanceTest`: las 12 placas quedan completas y sin tocar velocímetro,
  cronómetro ni minimapa en los cuatro zooms, anticipaciones 0/65/130 y posiciones de aproximación
  y paso; incluye la comprobación de visibilidad completa de los encuadres de evidencia.
* Pruebas de pista/superficie/puertas/meta/Hall of Fame adaptadas al ancho 194 y tolerancia 127,
  sin sustituir a ciegas todas las constantes antiguas.
