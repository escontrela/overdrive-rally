# OVE-19 — Evidencia

Estado: **In Progress** (revisión Tech Lead pendiente).

## Alcance entregado

- `domain/track/TrackSurface` — clasificación pura (sin GL) sobre `OvalTrack` autoritativo:
  asfalto y bandas de piano (kerb) cuentan como drivable; hierba exterior no. Reutiliza radio/ancho/
  rectas de `OvalTrack` sin duplicar límites ni un segundo circuito. Expone `KERB_WIDTH = 12` (OVE-11)
  compartido con `OvalTerrainRenderer` (ahora `KERB_RADIAL_WIDTH = TrackSurface.KERB_WIDTH`).
- `domain/player/SurfaceSampler` — 4 muestras locales (±WHEELBASE/2, ±TRACK_WIDTH/2) rotadas por
  rumbo y trasladadas al centro; fracción de asfalto 0/0.25/0.5/0.75/1; mezcla de agarre lateral
  (8↔2 s⁻¹) y resistencia (55↔130 u/s²); suavizado temporal con `GRIP_TRANSITION_TAU` (0.20 s).

## Pruebas puras (sin GL)

- `TrackSurfaceTest` (6): asfalto recta/curva, hierba, kerb interno/externo/más-allá, sin kerb en
  recta, bordes exactos, empalme recta-curva.
- `SurfaceSamplerTest` (8): dentro (1), fuera (0), cruce parcial (0.5), cruce diagonal (0.25/0.75),
  muestras rotadas en heading 0/90/180/270, mezcla de coeficientes, suavizado/recuperación gradual,
  curva (fracción 1).

## QA GL (visualización de las 4 muestras)

Harness temporal **fuera de `src`**: `Ove19SurfaceSamplesHarness.temporary.java`. Renderiza el
terreno real (`OvalTerrainRenderer`) y superpone las 4 muestras como cuadrados de 8×8
(verde = asfalto/kerb, rojo = hierba) + centro blanco + línea de rumbo. Ejecutado con
`java -XstartOnFirstThread` (FBO offscreen, ventana invisible).

Escenarios capturados (ruta `docs/evidence/ove-19/`):

- `ove19-samples-asphalt.png` — spawn (450, −80) heading 0: 4 verdes (dentro).
- `ove19-samples-edge.png` — (530, 0) heading 0 sobre el borde exterior: 2 verdes / 2 rojas (cruce parcial).
- `ove19-samples-kerb.png` — (0, 1416) heading 0, ruedas delanteras sobre el kerb exterior de la
  curva superior: 4 verdes (kerb = asfalto).

Nota: este agente no admite entrada de imagen, por lo que las capturas quedan para inspección visual
del Tech Lead; se verificó la ejecución real del harness (salida `captured ...` y PNG 900×675 ~1.2 MB).
