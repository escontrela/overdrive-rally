# OVE-139 — Evidencia (polvareda, árboles visibles, vía de boxes)

Capturas GL reales de la pantalla de producción (`Stage1Screen`) con la cámara de seguimiento a
800×600 y 1280×720, generadas por `Ove139EvidenceCapture` (`scripts/capture_ove139_evidence.sh`).
Sin geometría simulada: el polvo, los árboles y los boxes son los renderers de producción sobre
sesiones conducidas con el paso fijo habitual.

| Escena | Qué demuestra |
|---|---|
| `ove139-dust-birth` | Nube amarilla naciendo en las ruedas sobre arena al conducir por la banda (persecución por la banda; `sandMask=15`, ~114 bocanadas vivas) |
| `ove139-dust-dissipation` | Tras volver al asfalto la emisión cesa (`sandMask=0`) y la nube queda detrás disipándose (~93 bocanadas vivas residuales) |
| `ove139-trees-normal` | Grupo cercano desde el eje con cámara normal (LEJANA): copa entrando en cuadro sin invadir arena/valla (borde de copa más cercano a 314 u del eje) |
| `ove139-pit-entry` | Bifurcación en la recta de meta: el carril se abre hacia el interior sin bloques en la boca |
| `ove139-pit-buildings` | Recorrido de boxes junto a la meta: explanada con puestos, bandas de color de las casetas, meta ajedrezada en el carril, bloques de separación con la pista principal al lado |
| `ove139-pit-exit` | Rampa de reincorporación: el carril se funde con la recta principal antes de los paneles S01 |

Parámetros finales de la polvareda (afinados tras la primera captura por legibilidad contra la
arena clara): vida 2,0 s, radio 9→40 u, alfa pico 0,72, color arena oscura
`(0,74, 0,56, 0,30)`, emisión por rueda en arena con cualquier movimiento real (también inercia,
freno y reversa; parado no emite). Los troncos/copas visibles respetan los márgenes por muestra
de OVE-145 (hierba ≥110 u tras el piano, arena +25 u, valla 35 u, corredor de boxes libre).

El plano, las anclas canónicas (fork 37600, pleno 38500…600, merge 1500) y la matriz de
aceptación viven en `docs/tracks/ove-139-pit-lane-design.md`; los contratos en
`docs/architecture.md`.
