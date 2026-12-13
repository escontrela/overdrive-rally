# OVE-132 — Evidencia: escapatorias de arena y guardarraíl

Capturas reales de GL del `Stage1Screen` de producción (terreno, arena, pianos, paneles,
gradas, valla, conos, coche y HUD), generadas con `scripts/capture_ove132_evidence.sh`
(harness `Ove132EvidenceCapture`) a 800x600 y 1280x720. Ocho escenas × dos resoluciones:

| Escena | Qué demuestra |
|---|---|
| `ove132-meta-reserved-*` | Recta de meta completa libre en ambos lados: sin arena ni valla, hierba hasta la línea blanca y las gradas de S00 como antes. |
| `ove132-s01-chicane-exterior-*` | Exterior/interior de chicane con escapatorias anchas tras el piano y valla continua con postes. |
| `ove132-s04-curve-exterior-*` | Exterior de curva cerrada: arena ancha, valla, y franja de hierba antes de la grada curva. |
| `ove132-s04-curve-interior-*` | Interior de la misma curva: arena más estrecha y valla interior. |
| `ove132-s07-cones-*` | Grupo de conos (G1) totalmente dentro de la banda de arena, sin que el borde los atraviese. |
| `ove132-s08-grandstand-*` | La valla se interrumpe ante la grada de S08 y la arena se estrecha en su frente dejando hierba. |
| `ove132-s09-uturn-exterior-*` | Exterior de la U de S09: arena, valla y grada curva al fondo con su franja de hierba. |
| `ove132-barrier-contact-*` | Contacto real conducido: el coche acelera con gas real durante el calentamiento hasta apoyar el morro en el carril (log: lateral 155, arena 1,00, velocidad 0 contra la valla). |

Método y límites honestos:

- Las escenas aparcadas colocan el coche sobre la superficie inspeccionada (paso neutro para
  que el sampler clasifique la pose; el log de `capture.log` registra lateral, fracción de
  arena/asfalto y velocidad de cada captura). No son conducción manual: el recorrido completo
  se cubre con las ocho estaciones alrededor de la vuelta más la escena conducida de contacto.
- La conducción por arena, los impactos frontal/oblicuo/a 909 u/s/marcha atrás contra la
  valla, la pausa y el reset se prueban automáticamente en
  `Stage1SandBarrierIntegrationTest` y `SandSurfaceSamplerTest` (ver commits de la rama).
- La textura mostrada es la arena amarilla fina de OVE-133 (`sand-yellow-fine-v1.png`, tile de
  96 unidades): grano fino homogéneo, sin grava ni guijarros. El borde irregular es geometría
  de `SandRunoff`, no del PNG.
