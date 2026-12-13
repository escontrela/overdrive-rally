# OVE-148 — Evidencia (nivel de cámara Extrema lejana, ciclo en partida y seam de boxes)

Capturas GL reales de las pantallas de producción a 800×600 y 1280×720, generadas por
`Ove148EvidenceCapture` (`scripts/capture_ove148_evidence.sh`). Sin geometría simulada: el
ciclo de cámara se condujo con pulsaciones `Re Pág`/`Av Pág` reales sobre `Stage1Screen`
(registro completo en `capture.log`) y los seams de boxes son el renderer de producción sobre
la geometría física vigente.

| Escena | Qué demuestra |
|---|---|
| `ove148-settings-extrema` | Settings con las cinco filas de cámara; `EXTREMA LEJANA [ACTUAL]` restaurado desde el store persistido, sin solape con la columna de pantalla |
| `ove148-gameplay-extrema` | Partida en `EXTREMA_LEJANA` (zoom 1,5) tras el ciclo de entrada: HUD de velocidad/marcha/RPM, tiempos y minimapa intactos y sin cambio de escala al alejar |
| `ove148-pit-fork-seam` | Boca de bifurcación (coche en el eje principal a +50 del fork, cámara Media): la sección de la banda coincide con la principal, sin escalón cuadrado |
| `ove148-pit-merge-seam` | Rampa de reincorporación (coche parado en el eje de boxes 250 antes del merge, cámara Media): la explanada gris se estrecha progresivamente hasta cero en el merge y enlaza con la recta sin borde cuadrado ni desplazamiento de líneas |

Ciclo de entrada verificado en el harness (cada cambio efectivo guarda por la misma frontera
que Settings; un guardado por cambio, ninguno al no cambiar):

- `Re Pág` ×4: Cercana → Media → Lejana → Ultra lejana → **Extrema lejana**; otra pulsación y
  mantener la tecla pulsada 3 frames más no repiten ni hacen wrap.
- `Av Pág`: Extrema → Ultra; ambas teclas en el mismo frame se cancelan sin cambio.
- `Av Pág` ×2 y `Re Pág` ×3 terminan de nuevo en Extrema lejana (zoom de cámara 1,500), con
  la lista de guardados exactamente `[MEDIA, LEJANA, ULTRA_LEJANA, EXTREMA_LEJANA,
  ULTRA_LEJANA, LEJANA, MEDIA, LEJANA, ULTRA_LEJANA, EXTREMA_LEJANA]`.

Corrección del seam (OVE-144, reaperturada tras la inspección de OVE-147): en los anclas,
ambos bordes de la banda de boxes se estrechan a la semianchura principal (±97 u) y el borde
carril/explanada coincide con el borde exterior, así que la sección en fork/merge es
exactamente la principal (194 u) y la profundidad de explanada es cero allí, creciendo con
las rampas. Las capturas anteriores de `docs/evidence/ove-139/` se regeneraron con la misma
geometría corregida.
