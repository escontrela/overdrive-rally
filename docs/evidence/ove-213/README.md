# OVE-213 — Carrera simple

## Flujo y comprobaciones

- Setup desde el catálogo de circuitos jugables: Monza, selección del coche real del garaje,
  DAY/NIGHT y 3/5/10 vueltas. La parrilla la forman el jugador y cinco pilotos ficticios,
  con Impreza GC8, Lancia Delta Integrale, Ford Escort RS Cosworth, Peugeot 205 T16 y Toyota Celica GT-Four.
- Clasificación y carrera completas con seis coches reales, pilotados mediante DrivingActions
  a 120 Hz, sin escribir directamente posiciones/velocidades durante la prueba.
  Clasificación: seis vueltas válidas; pole 0:58.924, resto 0:59.398–1:02.079.
  Carrera nocturna configurada a tres vueltas: todos completaron, ganador 2:52.832,
  último 2:58.768. Pruebas de llegadas simultáneas (orden por timestamp exacto), llegada
  posterior del jugador, DNF y abandono; no hay premio por clasificar o abandonar.
  En carrera y clasificación el timeout no termina una sesión con el jugador aún en pista;
  en duelo, si llega primero el rival, se conserva su instante de llegada y se sigue
  cronometrando al jugador hasta acabar sus vueltas. Reporte limitado a las vueltas
  objetivo de cada participante. Prueba real de duelo con jugador que sale después de
  finalizar el rival; ambos completan y el ganador no cambia.
- Cinco rivales con cajas propias más el jugador. Prueba específica con dos coches de depósito
  pequeño: ambos se desviaron al fork, llegaron a sus propias plazas y repusieron combustible;
  no aceptaron la plaza ajena. El rebufo mantiene el HUD amarillo anterior y se comparte
  con todos los participantes. La referencia de Training sin tráfico sigue en 71.194 s / 3.219 L.
- Señal acústica de salida: dos pitidos a 660 Hz al marcar 2 y 1, y uno de
  1000 Hz exactamente en el fotograma en que el semáforo se pone verde. Se usa
  el reloj compartido de salida en clasificación, carrera y duelo, nunca en Training
  libre. Los WAV PCM originales (0.16 s y 0.28 s) se regeneran con
  `python3 scripts/prepare-start-beeps.py`. Verificado a 30/60/120 FPS.
- Aviso de radio inglés «Last lap» al empezar la última vuelta válida pendiente: en
  clasificación, al primer cruce de cronometraje, y en carrera al completar N−1 vueltas.
  Una vez por fase, nunca durante la cuenta atrás ni por vueltas del rival. Voz original
  sintetizada offline con `bash scripts/prepare-last-lap-radio.sh` (FFmpeg/libflite).
  WAV mono PCM 16 bit, 22.05 kHz, 1.22 s; pruebas de recurso, ciclo de vida de audio
  y cruce real en clasificación y carrera de seis vehículos.
- Premios virtuales 1000/600/400/200/100/0 EUR por posición, saldo persistente visible en
  Garage, prueba de crédito idempotente al recrear el store. Si el usuario abandona,
  conserva cero premio y no se modifica su saldo, pero los rivales que completaron
  su carrera muestran el premio de su posición. Los DNF reciben cero.
- Cuatro nuevos modelos generados a partir de una hoja cenital. Los atlas, giro, luces,
  suspensión y paleta se comprobaron con las clases reales. Regeneración:
  `python3 scripts/prepare-race-classics.py docs/art/race-classics-source-v1.png src/main/resources/assets/images/vehicles`
  (Pillow y NumPy; genera además metadatos de medición, que no forman parte del arte de runtime).

## Capturas reales

Las imágenes en esta carpeta proceden de la pantalla de producción en Mesa OpenGL/EGL,
no de maquetas. El fixture `scripts/HeadlessSimpleRaceEvidence.java` usa el piloto real
también para el jugador en el ensayo determinista, para producir las estadísticas sin intervención.
QUALIFYING y RACE muestran la posición Pn/N dentro de LAPS, con su misma tipografía y
sin texto suelto en el circuito. La tabla de seis participantes (MC, LM, AV, NF, HV y
YOU resaltado en cian) se actualiza directamente según las posiciones reales de RaceScore,
con tres filas de dos columnas, letras de mayor tamaño y sin mostrar S1/S2/S3
en clasificación ni carrera. Los parciales siguen calculándose; Training libre y
One to One conservan sus sectores. El GAP de duelos continúa
si el rival ya acabó, midiendo el retraso respecto de su primera llegada.
`race-live-standings` captura la sesión real en marcha; `race-abandoned-prizes` es una
reproducción del caso de abandono sobre las cinco llegadas medidas y las dos primeras
vueltas del jugador, para verificar la columna de premios sin modificar datos reales.
El modo nocturno iluminó los seis vehículos y diez focos dentro del encuadre. El saldo mostrado
en la captura representa el premio medido del ensayo; el test de store comprueba persistencia
e idempotencia por separado.

El fixture compila junto al classpath LibGDX/LWJGL de la aplicación y lwjgl-egl 3.3.3, se lanza
con `EGL_PLATFORM=surfaceless LIBGL_ALWAYS_SOFTWARE=1` en Linux; opcionalmente recibe un destino
de salida. Las capturas son de 800×600 y 1280×720. Validación local en Mac antes de merge.

## Resultado de pruebas

**1043 tests, 0 fallos, errores u omisiones** en Linux. Compilación con ECJ 3.38 targeting
Java 21 y ejecución JUnit Platform 1.10.2 sobre el JRE disponible; los sources y pom
del juego mantienen Java 22. La ejecución Maven/Java 22 y la validación visual y de
rendimiento en el Mac de David siguen pendientes.
