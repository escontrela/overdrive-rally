# Evidencia OVE-138 — árboles en la hierba

Capturas GL reales (Metal, LWJGL3) generadas por `scripts/capture_ove138_evidence.sh`
(`Ove138EvidenceCapture`), sin mockups. Regenerar con:

```bash
./scripts/capture_ove138_evidence.sh
```

## Qué muestra cada captura

Todas a 800 × 600 y 1280 × 720, zoom de juego `ULTRA_LEJANA` (1,375), renderizando la
`Stage1Screen` de producción con el coche aparcado (paso neutro) en la posición indicada en
`capture.log`:

- `ove138-cluster-g1-*`, `ove138-cluster-g2-*`, `ove138-cluster-g5-*`: los tres árboles de cada
  cluster (las tres variantes: oliva, bosque y salvia) completos sobre hierba verde continua,
  con el coche aparcado en el césped entre la pista y el cluster. En G1 la esquina de asfalto es
  visible en el mismo encuadre.
- `ove138-cluster-g4-*`: exterior suroeste; los tres árboles completos (oliva, salvia y bosque)
  sobre hierba verde continua, encuadrados desde el césped al este del cluster, con el coche
  aparcado sin solapar ninguna copa. La pista queda fuera de este encuadre; la separación
  pista–árboles se ve en G1 y en el panorama, y la garantiza la geometría siguiente.
- `ove138-finish-straight-reserved-*`: recta de meta con las gradas de S00 y **ningún árbol**:
  el corredor reservado para futuros boxes está libre (árbol más cercano a 1173,6 unidades del
  punto fotografiado; ver log).
- `ove138-panorama-full-layout-*`: trazado completo con los renderers de producción de terreno,
  paneles, gradas, conos y árboles desde una cámara cenital amplia. El zoom de juego más lejano
  (1100 × 825) no puede encuadrar ~15 300 × 8 500 unidades, así que esta vista usa una cámara
  estática ancha sobre los mismos renderers; los 18 árboles se distinguen como seis clusters
  pequeños repartidos (interior, exterior y canal sur), ninguno sobre el asfalto.

## Geometría (no solo visual)

`capture.log` lista los 18 árboles con centro, variante, radio de exclusión y el lateral mínimo
muestreado sobre su perímetro: el peor vale 524,1 unidades desde el eje, por encima del umbral
del planificador (97 + 12 + 340 = 449). `PracticeTrackTreesTest` demuestra además, con muestreo
denso del disco completo (copa + sombra + 60 de margen) de cada árbol: nunca asfalto/piano,
nunca dentro de la reserva de arena/valla de OVE-132 (arena máx. documentada 292,5 más allá del
piano; valla a ~81,8) ni del corredor reservado de la recta de meta, y despeje de gradas, conos,
paneles, puertas, spawn y meta.

Nota honesta: esta rama aún no contiene la geometría de arena/valla de OVE-132 (rama separada),
así que las capturas muestran hierba continua y la exclusión de arena se garantiza por el margen
geométrico anterior, no por píxeles amarillos visibles en esta build.
