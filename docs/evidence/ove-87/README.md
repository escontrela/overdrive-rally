# OVE-87 — evidencia de pista ensanchada y paneles 150/100/50

Implementación de la raíz **OVE-87** y sus hijas **OVE-88…OVE-92** en una sola rama y una sola PR.
No hay PRs por hija ni merge automático.

* Rama: `escontrela/ove-87-ensanchar-el-practice-track-un-coche-y`
* Commit de implementación: `69105f2866ea0e72b7870a9e26b2a820fb655199`
* Base: `main` en `fb5a9e8` (merge PR #14)
* Entorno de captura: macOS, Apple M1, **GL 2.1 Metal 90.5**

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
mvn -B test      # OK, 464 tests, 0 failures/errors/skips, ver mvn-test.log
./scripts/capture_ove87_evidence.sh   # 16 capturas reales, ver capture.log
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

### En juego, todos los zooms reales

`stage1-panel150-{cercana,media,lejana,ultra_lejana}-{800x600,1280x720}.png`

El Stage 1 real comparte frame con HUD de tiempos, minimapa, coche y paneles. Las cifras se leen
erguidas en la vista cenital norte-arriba.

## Decisiones verificadas

* **Conversión**: 0,22 km/h por unidad/s (HUD) → **16,363636 unidades de mundo por metro**. No se
  interpreta 100 unidades como 100 m ni se altera la física.
* **Colocación**: por arco con wrap desde la entrada de curva; error longitudinal ≤ 1 u en tests.
* **Aproximación útil**: desviación máxima de rumbo ≤ 12°. Por eso S02, S03 y S05 omiten sus
  distancias (caen dentro de la curva anterior) con motivo registrado, sin falsear cifras.
* **Lado**: exterior del giro por defecto, con override y comprobación del rectángulo completo
  (44 × 26 u) contra asfalto/piano de cualquier tramo; separación mínima 80 u.
* **Orientación**: placa y dígitos alineados a los ejes del mundo para lectura cenital; no giran con
  el rumbo del coche.
* **Recursos**: un `TrackMesh` cacheado por panel, `PolygonSpriteBatch` y textura blanca propias,
  culling por AABB, sin fuentes ni texturas por panel y sin trabajo de malla en `render()`.

## Pruebas nuevas o adaptadas

* `BrakingPanelPlannerTest`: conversión métrica, orden de zonas, sentido de giro real, secuencia
  150→100→50, omisiones con motivo, wrap en meta, footprint en césped, determinismo y validación.
* `BrakingPanelRendererTest`: meshes cacheados, culling de cámara, vértices fuera de asfalto/piano,
  ciclo de vida idempotente y fallo controlado tras `dispose()`.
* Pruebas de pista/superficie/puertas/meta/Hall of Fame adaptadas al ancho 194 y tolerancia 127,
  sin sustituir a ciegas todas las constantes antiguas.
