# OVE-124 — evidencia de integración de audio de motor por marchas

Rama: `codex/ove-124-engine-audio-integration` (base `53f1398 feat: gears`, que solo añade los nueve WAV del PO).
Sin cambios en física ni tuning (`EngineTransmission`, `Astra`, `DrivingTuning` intactos).

## Auditoría OVE-125 (los nueve WAV, analizados, no solo inventariados)

Todos: PCM16 estéreo 44.1 kHz, sin clipping (fracción < 1e-4, en la práctica 0), sin silencios de cabecera/cola, RMS plano (sin transitorios grabados de cambio en los numerados).

| Archivo | Duración | Pico | RMS | Lectura |
|---|---:|---:|---:|---|
| `engine_idle.wav` | 0.235 s | 0.335 | 0.144 | Tonal estable (centroide ≈520 Hz); seam bruto a clic (paso 0.138 vs mediano 0.003) → bucle derivado con crossfade |
| `gear_shift_01.wav` | 0.837 s | 0.447 | 0.144 | Banda ancha (centroide ≈3.5 kHz), fundamental dominante ≈237→291 Hz en todo el archivo |
| `gear_shift_02.wav` | 0.866 s | 0.412 | 0.124 | Ídem ≈248→291 Hz |
| `gear_shift_03.wav` | 1.705 s | 0.415 | 0.140 | Ídem ≈226→291 Hz |
| `gear_shift_04.wav` | 3.572 s | 0.454 | 0.134 | Ídem ≈215→312 Hz |
| `gear_shift_05.wav` | 6.389 s | 0.443 | 0.134 | Ídem ≈226→~300 Hz (armónico 592) |
| `gear_shift_06.wav` | 12.830 s | 0.469 | 0.134 | Ídem ≈237→280 Hz |
| `gear_shift_down.wav` | 3.489 s | 0.463 | 0.139 | 0–0.9 s ruidoso (rev-match, centroide 4–5 kHz), después estable tonal ≈269→248 Hz: la cola duplicaría la capa de marcha |
| `gear_shift_switch.wav` | 0.217 s | 0.432 | 0.139 | Transitorio corto sin padding, extremos abruptos → derivado con fades 5/15 ms |

Conclusión: los numerados **no son barridos de ralentí a corte** (su fundamental sube ≈20 % en toda la grabación; un barrido real subiría ≈6,5×). Reproducirlos enteros desde cero por marcha reiniciaría la progresión al cambiar. Por eso se derivan segmentos sostenibles con crossfade de seam (método OVE-40) y el pitch lo pone el RPM autoritativo. Originales intactos (SHA-256 verificados en `EngineGearAudioResourceTest` y en `assets/audio/README.md`); derivados y catálogo en `engine/gears/derived/OVE-124-engine-gear-catalog.json`, regenerables con `python3 scripts/prepare_ove124_engine_gear_loops.py`.

## Diseño aplicado

- `EngineAudioMixer`: ralentí (1000 RPM, fundido a 1ª hasta 1500 RPM), capas 1ª–6ª con pitch `(RPM/ref)^0.7` acotado [0.70, 1.45] (refs 3100/4000), ganancia 0.42+0.28·carga, fundido origen→destino con `shiftProgress`, reversa en capa 1ª (OVE-111). Archivos: `src/main/java/com/davidpe/overdriverally/infrastructure/gdx/audio/EngineAudioMixer.java`.
- `EngineAudio`: 9 `Sound` cargados una vez (7 bucles + switch + down), voces acotadas, pausa/reanudación/stop/dispose completos, fallo parcial → silencio de motor sin afectar al juego. Transitorios: una vez por cambio aceptado (`consumeShiftEvent`); reducción rechazada nunca entra en `shifting` y no suena; pausa/foco/stop sincronizan la base sin reproducir transitorios viejos.
- Frenazos (requisito expreso PO): `AstraBrakingAudio`, `car-braking-v1.wav`, volumen 0.58 y disparador `BrakingFeedback` sin tocar; propietario separado, no comparte voces ni liberación con el motor. Regresión ejecutada: `EngineAudioBrakingRegressionTest`.

## Evidencia audible

- `ove-124-audio-preview.wav` (29.43 s, estéreo 44.1 kHz, pico 0.486 sin normalizar, SHA-256 `b1bca767afbd9159c078a9f4fb072298b120a3196d5ca8d5c2bf69e7609afa54`): render offline **no capturado en juego** que aplica el puerto fiel del mixer a los mismos derivados enviados; regenerable con `python3 scripts/render_ove124_audio_preview.py` junto a `ove-124-preview-timeline.log` (gear/RPM/carga/volúmenes/pitch/evento por segmento, mismos valores que muestra el HUD). Secuencia: ralentí, salida, subidas 1→6 con `switch`, sostenido cerca del limitador, gas parcial, reducciones 6→5→4→3→2→1 con `down` y cue de frenada simultánea desde 16.33 s, retorno a ralentí, pausa (silencio), relanzamiento.
- Escucha interactiva en juego: **no verificada por el agente** (sin reproducción auditiva humana en este entorno). El smoke `mvn -o compile exec:exec` (`game-smoke.log`) arrancó la aplicación sin excepciones visibles en el log, pero no entró en Stage 1, así que no acredita la carga de audio en pantalla. Queda pendiente la revisión auditiva del PO antes de cerrar OVE-131.

## Comandos y resultados

- `mvn -o compile` → BUILD SUCCESS (`mvn-compile.log`).
- `mvn -o test` → **Tests run: 640, Failures: 0, Errors: 0** (`mvn-test.log`). Audio: `EngineAudioMixerTest` 8, `EngineAudioTest` 8, `EngineAudioBrakingRegressionTest` 2, `EngineGearAudioResourceTest` 3, `AstraBrakingAudioTest` 1, `AstraBrakingAudioResourceTest` 1.
- `python3 scripts/prepare_ove124_engine_gear_loops.py` → derivados + catálogo (seam de derivados ≤ 0.051 frente a paso mediano ≈0.016–0.020 en capas ruidosas; ralentí derivado 0.008 vs 0.138 bruto).
- `python3 scripts/render_ove124_audio_preview.py` → preview + timeline.

## Matriz de aceptación (OVE-124 raíz)

| # | Criterio | Estado | Evidencia |
|---|---|---|---|
| 1 | Ralentí estable 20 s | Verificado por diseño+derivado; escucha pendiente PO | Bucle derivado sin clic (test de seam), preview 0–2 s |
| 2 | 1ª→6ª con correspondencia HUD | Verificado en tests/preview | Mismo snapshot HUD/audio; preview 4.2–12.1 s |
| 3 | RPM sostenidas, parcial, soltar gas sin reinicios | Verificado | `EngineAudioMixerTest` sostenido/parcial; preview 14.2–15.7 s y 28.4 s |
| 4 | Subidas/reducciones rápidas: un transitorio por evento | Verificado | `EngineAudioTest` eventos únicos y retrigger acotado |
| 5 | Frenada a reposo, salida, R→D, pausa/foco, navegación | Verificado salvo escucha en juego | Tests de lifecycle/reversa/pausa; preview 16.9–22 s y pausa 22.3–23.1 s |
| 6 | Carga única, voces acotadas, liberación, fallo tolerante | Verificado | `EngineAudioTest` (fallo parcial, source exhaustion, dispose idempotente) |
| 7 | Evidencia audiovisual + matriz + SHA; compilar y probar | Parcial: preview offline + logs; falta captura/escucha en juego | Este directorio; SHA en el comentario de Linear del commit |
| PO | Frenazos conservados y simultáneos | Verificado en regresión | `EngineAudioBrakingRegressionTest`, preview 16.33 s |
