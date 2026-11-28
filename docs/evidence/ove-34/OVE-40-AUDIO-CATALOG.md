# OVE-40 — catálogo de bucles del motor

## Procedencia preservada

No se han modificado ni eliminado los archivos aportados:

| Archivo | Formato | Duración | SHA-256 |
|---|---|---:|---|
| `src/main/resources/assets/audio/engine/source/gears-progression-engine-noise-original.wav` | PCM16 estéreo, 48 kHz | 17,184 s | `be810e7f359afe88804bc8a3530d775fb351124575e065223f1ba0d2bbec2c05` |
| `src/main/resources/assets/audio/engine/astra-gears-progression-v1.wav` | PCM16 estéreo, 48 kHz | 14,250 s | `27a0657423e1c710b7180551ea1796a5194d2c951893ca063c183e7c6298f51a` |

El segundo archivo conserva el recorte de preparación previo. No se elige para reproducción en runtime: contiene progresiones y caídas grabadas que podrían contradecir los cambios simulados.

## Derivados reproducibles

Receta: `scripts/prepare_ove40_engine_loops.py`. Fuente: original completo por SHA anterior. Formato de salida: PCM16 estéreo a 48 kHz. Cada muestra dura 0,480 s: se solapan 20 ms de cola con cabeza y se descarta una sola vez el tramo solapado. La receta solo crea/reemplaza los tres derivados generados y el catálogo JSON; nunca escribe sobre los WAV originales ni sobre el recorte anterior.

| Capa | Intervalo fuente (s) | Frames fuente `[inicio, fin)` | Referencia de juego | Rango RPM | Pitch permitido | SHA-256 |
|---|---:|---:|---:|---:|---:|---|
| baja | 0,50–1,00 | `[24000, 48000)` | 1.200 RPM | 1.000–3.000 | 0,82–1,25 | `b4199cff438ffed61104c37df78802c09e30901f07b7f8846cff05fb8156d29a` |
| media | 6,50–7,00 | `[312000, 336000)` | 4.000 RPM | 2.800–6.000 | 0,75–1,25 | `546386316b735f7fc9358d98feb4ea0e4bf034e5e8f60ff007e324846ba9df0e` |
| alta | 12,50–13,00 | `[600000, 624000)` | 6.500 RPM | 5.000–7.500 | 0,77–1,15 | `43bd29961ae665fa580ef94a1c8137548e9714c8ba2d74120e387d6f55c8b635` |

Los valores RPM/pitch son una calibración de juego editable, no una afirmación de equivalencia acústica del tacómetro grabado. El análisis de cruces por cero detecta tres rangos de tono aproximados; solo se usa para seleccionar candidatos, no para aprobar calidad audible.

## Revisión del golpe periódico

La captura y el comentario del PO identificaron un golpe repetido. La inspección numérica del primer catálogo mostró que el generador retenía el segmento fuente completo y añadía otra copia fundida de la cola; en cada repetición había un salto interno sincronizado en el frame 23.040. La muestra media tenía allí un salto RMS por canal de 16.057 niveles PCM. La receta se corrigió para conservar el cuerpo del segmento una sola vez y cruzar la cola con la cabeza durante 20 ms. `scripts/test_prepare_ove40_engine_loops.py` protege el orden, duración y continuidad del límite de bucle.

En las muestras regeneradas, el salto de la costura de repetición mide 33,5 (baja), 176,4 (media) y 87,0 (alta) niveles PCM RMS por canal. El mayor salto interno adyacente ahora es 495,6, 731,8 y 1.007,9 respectivamente; el salto anómalo anterior de 16.057 desapareció. Esto confirma la corrección de discontinuidad digital sincronizada, pero no sustituye escuchar los samples en el juego: la percepción de periodicidad y naturalidad sigue pendiente de revisión humana.

## Capacidad real del backend inspeccionado

Con LibGDX/LWJGL3 1.12.1 del classpath de Maven, `Sound.loop(...)` devuelve un ID de voz y `Sound.setPitch(id, pitch)`, `setVolume(id, volume)`, `pause(id)`, `resume(id)` y `stop(id)` controlan esa voz. `Music` ofrece búsqueda/posición y looping, pero no pitch. Por ello el diseño usa tres `Sound` pequeños en loop y conserva exactamente tres IDs, en vez de streaming sin control de tono o reiniciar la progresión WAV. El `OpenALLwjgl3Audio` incluido crea un pool inicial de 16 sources; OVE-34 limita el motor a 3 voces simultáneas y no depende de agotar ese pool.

Las tres muestras ocupan 276.480 bytes PCM sin comprimir en conjunto (0,48 s × 48.000 muestras/s × 2 canales × 2 bytes × 3). `Sound` decodifica cada derivado corto en memoria; el WAV de 14,25 s (2.736.044 bytes en disco) no se carga en runtime.

## Gate auditivo pendiente

La receta, intervalos, backend y tamaño están comprobados técnicamente. Esta ejecución no tiene un canal de percepción auditiva del backend, por lo que aún no certifica: naturalidad de cada repetición, clics en las costuras, pitch mínimo/máximo ni transición baja↔media↔alta. No se declara OVE-40 aceptada ni se atribuye escucha al PO/TL. Los tres WAV derivados se entregarán para reproducción y revisión humana antes de cerrar la hija y la raíz.
