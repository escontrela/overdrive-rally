# OVE-165 — Fila central de conos antes de la curva de 180° (OVE-165…OVE-169)

Evidencia real generada con `scripts/capture_ove165_evidence.sh` desde la rama
`codex/ove-165-centerline-cones`. Las capturas usan los renderers de producción (terreno,
paneles de frenada, gradas, conos y Astra) y un contexto OpenGL real (Apple M1, GL 2.1 Metal);
no son composiciones. La aplicación de captura es
`com.davidpe.overdriverally.visual.Ove165EvidenceCapture` (test sources).

## Qué se ha implementado

- `domain.track.PracticeTrackCenterlineCones`: fila determinista de 13 conos derribables
  (`CONE-CENTER-1..13`) sobre el eje de la recta S08, inmediatamente antes de la curva-180°
  S09, anexada por `PracticeTrackCones` tras los tres grupos de hombro de OVE-104 (ids y orden
  de hombro intactos; total de conos: 22).
- Anclajes derivados de la geometría autoritativa, sin coordenadas de mundo codificadas: la
  recta abre en la puerta `CP-S07-EXIT` (progreso 27 938,5), el primer panel S09 de 150 m
  (31 171,1) y la entrada de la curva (33 625,6). Cada pose sale de `pointAt`/`tangentAt` con
  lateral 0.
- Márgenes: reacción desde el inicio de la recta hasta el primer cono = 1 622,5 unidades (con
  el rumbo ya estabilizado, desviación ≤0,1° sobre la fila); último cono 650 unidades antes del
  panel de 150 m; 3 104,5 unidades hasta la entrada de la curva, con la secuencia completa
  150/100/50 y la entrada a la curva libres.
- Gálibo: semiancho de asfalto 97, semiextent del cono 6,5 → ~90,5 unidades libres a cada lado.
  La huella de colisión real de Astra (semiancho ≈17,2) pasa por el centro de cada carril sin
  tocar conos, bordes ni paneles (pruebas puras SAT + paso en la sesión real a paso fijo).
- Reutilización completa: mismos `ConePlacement`/`ConeBody`/`ConeSnapshot`, solver de impulsos,
  lanzamiento/vuelco/rodadura, `pause`/`reset` de sesión y `ConeRenderer`. Sin assets nuevos,
  sin muro permanente: un impacto central lanza el cono y apenas frena al coche.
- Sin cambios en checkpoints, cronometraje, ancho (194) ni identidad de récords
  (`practice-track-monza-v9`); la fila se publica en la misma lista `TrackDefinition.cones()`.

## Capturas (800×600 y 1280×720)

- `approach-left-*.png`: acercamiento por la recta con el coche en el carril izquierdo y los
  primeros conos ya visibles al fondo de la recta.
- `row-panorama-*.png`: la fila completa (13 conos) sobre el eje, con `GS-S08-A` a la izquierda
  del sentido de marcha.
- `row-end-before-panel-*.png`: últimos conos y el panel S09 de 150 m, con el hueco de frenada
  y entrada a la curva libre tras la fila.
- `left-lane-pass-*.png` / `right-lane-pass-*.png`: el coche completo dentro de cada carril,
  sin contacto con los conos.
- `centre-hit-airborne-*.png`: impacto central; el cono sale lanzado con la física existente.
- `reset-row-restored-*.png`: tras `Stage1Session.reset()`, la fila vuelve a su estado inicial.
- `cones.log`: tabla de la fila, márgenes calculados, pasos limpios por ambos carriles en el
  paso fijo real (`untouched=13/13`), estado del golpe y del reset.

## Verificación

- `mvn test -Dtest=PracticeTrackCenterlineConesTest,PracticeTrackConesTest,Stage1CenterlineConeIntegrationTest,Stage1ConeIntegrationTest`
  — gálibo, márgenes, identidad y comportamiento en sesión.
- Suite completa: `mvn test` (ver resultado en la PR).
