# OVE-111 — Marcha atrás segura y luces blancas

Evidencia de la rama `codex/ove-111-reverse-gear`, creada desde `origin/main` en el merge
`92bb7b0a617645a1f97f1145f8c1265df5cdcdae` (PR #15).

## Qué demuestra

La secuencia usa `Stage1Screen` y `Stage1Session` de producción, `GameInput` real con teclado
guionizado y framebuffers OpenGL. No es una simulación paralela ni un renderer de prueba.

| Fase | Evidencia |
|---|---|
| `01-approach` | Astra parada frente a una grada recta real del Practice Track. |
| `02-frontal-collision-stopped` | Choque frontal sostenido: distancia al centro de la grada `212.00 → 82.51`, velocidad longitudinal 0. |
| `03-reverse-engaged-white-lights` | R engranada tras 0,35 s: `reverse=true`, gear `R`, luces `REVERSE`, separación `82.51 → 89.48`. |
| `04-reverse-turn-white-lights` | Giro en R: heading `0° → 322.37°`, `-69.87 u/s`, 15,8 km/h, luces blancas. |
| `05-handbrake-red-priority` | Freno de mano con R aún engranada: luces `BRAKING` y HUD `B` roja. |
| `06-forward-returned` | W frena la reversa y vuelve a D: `reverse=false`, gear `2`, luces `NORMAL`. |

Capturas a **800×600** y **1280×720** en este directorio. El log completo está en
`OVE-111-EVIDENCE.log`.

```
OVE-111 GL_VERSION=2.1 Metal - 90.5
OVE-111 GL_RENDERER=Apple M1
OVE-111 800x600 phase=02-frontal-collision-stopped ... standDistance=82.51
OVE-111 800x600 phase=03-reverse-engaged-white-lights ... reverse=true gear=R lights=REVERSE standDistance=89.48
OVE-111 800x600 phase=04-reverse-turn-white-lights ... heading=322.37 vLong=-69.87 lights=REVERSE
OVE-111 800x600 phase=05-handbrake-red-priority ... lights=BRAKING handbrake=true
OVE-111 800x600 phase=06-forward-returned ... reverse=false gear=2 lights=NORMAL
```

## Atlas de luces blancas

El borrador de imagen IA indicado por el usuario
`/Users/davidpe/.codex/generated_images/01a21fbf-.../exec-442581ec-....png` se inspeccionó y se
**rechazó** porque no cumple el contrato de identidad fuera de las lámparas:

- 110 226 píxeles de alpha distintos frente a `astra-sprite-sheet-braking-v2.png`.
- 480 998 píxeles RGB distintos fuera de las tres máscaras de lámpara.
- Bounds visibles por celda distintos: `[198,42,526,669]`, `[187,42,534,669]`,
  `[190,42,536,669]` frente a los originales `[200,48,523,668]`, `[187,48,533,668]`,
  `[191,48,535,668]`.

Por eso la hoja de producción se genera con la transformación determinista localizada
`scripts/ComposeAstraReverseAtlas.java`, partiendo del atlas normal y usando el atlas de frenado
aprobado como máscara de intensidad. Solo cambia píxeles dentro de las mismas tres regiones de
lámpara/halo; conserva el canal alpha y todos los píxeles exteriores byte a byte. El script verifica
esas invariantes antes de escribir y se puede reproducir con:

```bash
java scripts/ComposeAstraReverseAtlas.java
```

Resultado: `src/main/resources/assets/images/vehicles/astra-sprite-sheet-reverse-v1.png`,
2172×724 RGBA, 46 507 píxeles RGB modificados, SHA-256
`6a102781e3284c5bc0205cf34bad5b6c5dcdd537dab5a76241b1dcbc58f0e226`.

`AstraReverseAtlasTest` comprueba tamaño, alpha, píxeles fuera de máscara, cambio de cada lámpara en
las tres poses, dominancia blanca, bounds y pivote compartidos.

## Comprobaciones

```text
mvn -B clean compile   -> BUILD SUCCESS
mvn -B test            -> Tests run: 607, Failures: 0, Errors: 0, Skipped: 0
```

Logs: `mvn-clean-compile.log` y `mvn-test.log`.
