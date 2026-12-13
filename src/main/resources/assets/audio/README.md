# Audio

Efectos y música del juego.

## Efecto de frenada de Astra (OVE-47) — conservado intacto por OVE-124

* `effects/car-braking-v1.wav` — WAV PCM16 estéreo, 44.1 kHz, 2.168 s; entregado por el PO como `car-braking.wav`.
* SHA-256 de la copia integrada: `2a33e44fc9491bd8f0aed8bf5ddb60e4474cbb93864a5e53a260f4383dae614c`.
* Se carga una vez por pantalla Stage 1 y se libera al salir. No se lee el archivo durante el render.
* OVE-124 no modifica este archivo, su volumen (0.58), su disparador (`BrakingFeedback`) ni su propietario (`AstraBrakingAudio`); los frenazos se mezclan simultáneos con motor y reducción. Regresión: `EngineAudioBrakingRegressionTest`.

## Motor por marchas (OVE-124)

Originales del PO, conservados sin modificar en `engine/gears/` (PCM16 estéreo 44.1 kHz, sin clipping ni silencios):

| Archivo | Duración | SHA-256 |
|---|---:|---|
| `engine_idle.wav` | 0.235 s | `31ccd659f3a7ce703d5617c10633d0db4bc504fae0f0e483d15471b952bf6a8d` |
| `gear_shift_01.wav` | 0.837 s | `13549995f30d5929b99b20044fc5e665254ad9a663989a510adbfcae15b70026` |
| `gear_shift_02.wav` | 0.866 s | `8dc6cc25386a1323e3ecdae3fc30524a5f8db8646ce709782ee5e8033e860068` |
| `gear_shift_03.wav` | 1.705 s | `f4da2c183ded9c3a5ec1398cedd649d78d4fc024b88bcd40b5e308cfabdcce54` |
| `gear_shift_04.wav` | 3.572 s | `ecfa4c5bf26fb611fda92e16654a9585c319ee21e9c3127e0ed9de997fa16064` |
| `gear_shift_05.wav` | 6.389 s | `a4b54e31689e562bcdc98ad2dc301cbc534eb8f937a7fe30256c70f83f9cbf99` |
| `gear_shift_06.wav` | 12.830 s | `689498bbfbc49230baa7eab457b0164782ccbbf93078bf77db39168d5244445b` |
| `gear_shift_down.wav` | 3.489 s | `8d17391eeaa491cb8eff78365fb5a67c12e3877ccd9f7cb6f0d37af32e6d5a80` |
| `gear_shift_switch.wav` | 0.217 s | `f8993ceec3b4a4eaf9f4f46cc66b258c215f944f143e0397b8459ea4b556edef` |

Auditoría (OVE-125): silencios y picos ≈0,41–0,47 en las marchas, RMS ≈0,12–0,15 plano en todo el archivo; no hay cambios grabados ni silencios de padding. Los seis archivos numerados no son barridos completos de ralentí a corte: su fundamental dominante (~230–290 Hz) sube solo ≈20 % en toda la grabación. Por eso no se reproducen enteros desde cero: los derivados sostenibles están en `engine/gears/derived/` (segmento estable de 0,60 s con crossfade de seam de 20 ms, método OVE-40; el ralentí usa el archivo completo de 0,235 s, cuyo seam bruto clicaba con paso 0,138 frente a paso mediano 0,003). `gear-shift-down-v1.wav` deriva solo los primeros 0,92 s (parte ruidosa de rev-match; la cola estable de 2,6 s duplicaría la capa de marcha) con fade-out de 80 ms. `gear-shift-switch-v1.wav` es el transitorio completo con fades de 5/15 ms. Detalle reproducible en `engine/gears/derived/OVE-124-engine-gear-catalog.json`, regenerable con `python3 scripts/prepare_ove124_engine_gear_loops.py`.

Mapeo en juego (`EngineAudioMixer`): ralentí completo hasta 1000 RPM con fundido a 1ª hasta 1500 RPM; cada marcha suena con pitch `(RPM/referencia)^0.7` acotado a [0,70, 1,45] (referencias: 1ª 3100 RPM, 2ª–6ª 4000 RPM); ganancia 0,42 + 0,28·carga; en R se reutiliza la capa de 1ª (política OVE-111). `gear-shift-switch` suena una vez por subida aceptada y `gear-shift-down` una vez por reducción aceptada, sincronizados con `shiftProgress` del snapshot autoritativo compartido con el HUD. Límite conocido: el pitch se satura cerca del corte en marchas altas; la subida se reconoce por el transitorio y el cambio de capa.
