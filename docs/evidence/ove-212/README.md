# OVE-212 — Rebufo común

- Física de los dos participantes a 120 Hz, con la misma estela y un máximo progresivo
  de **+10 km/h**. 4,8–18 m entre centros, tolerancia lateral 1,6 m, velocidad mínima
  60 km/h, carga en 1,8 s y liberación en 12 s. No genera carga en boxes, césped,
  marcha atrás, parado o junto a un coche. No acumula varias estelas.
- La prueba de sesión en la recta principal de Monza intercambia los roles y mide
  210,002 km/h detrás frente a 200,002 km/h delante. En ambos casos, se alcanzan
  +10 km/h con el powertrain real.
- La prueba de paso en una recta con dirección real y acelerador común alcanza una
  ventaja longitudinal de 113,8 unidades con 65 unidades de separación lateral
  (sin teletransportar ni modificar directamente la velocidad durante el ensayo).
- En un duelo de verdad el piloto AI obtiene +10 km/h, pasa por DRAFT y PASS sin
  contactos en el intervalo observado; si el corredor está bloqueado, FOLLOW.
- Capturas reales de TrackScreen en Mesa OpenGL/EGL: Astra tras Impreza a 210 km/h,
  estela al 100%, en 800×600 y 1280×720 (capturas históricas del primer HUD de esta PR).
  Fixture: Monza DAY, sesión duelo, al terminar cuenta atrás colocar car centers en
  38500 y 38750 de progreso en la recta, orientación tangente, ambos inicialmente
  a 200 km/h y avanzar 240 pasos de simulación. El piloto delantero usa su IA normal.
  Render con el pipeline original y camera CERCANA.
- Java 22: **1017 tests / 183 suites**, 0 fallos, errores ni omisiones. La vuelta de
  referencia de la IA sin tráfico permanece en 71,194 s y 3,219 L. Las pruebas
  de ambos modelos de conducción verifican el techo progresivo y la igualdad bit a bit
  sin carga y en la superficie penalizada. David validó la conducción localmente.
- Ajuste del HUD solicitado después de la validación: sin tarjeta DRAFT; cifras de velocidad
  real amarillas mientras queda carga, incluso al salir de la estela, y blancas al agotarse.
  9 pruebas específicas (7 físicas existentes + 2 nuevas de HUD) pasaron compilando las
  clases originales y modificadas con ECJ/Java 21 y LibGDX 1.12.1. La suite completa Java 22
  y la nueva presentación en la aplicación quedan pendientes de la última validación en Mac.
