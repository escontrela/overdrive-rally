# OVE-27 — Estela de humo al acelerar Astra

## Resultado

Al mantener W/flecha arriba y desplazar Astra, nace una estela de humo suave detrás del coche.
Cada bocanada queda anclada al mundo en el punto en que se emitió, se expande y se desvanece, y
deja de emitirse al soltar el acelerador, frenar, pausar, perder foco o salir de Stage 1. El humo se
dibuja entre el terreno y el coche, con la misma cámara de mundo, así que no tapa al Astra.

## Implementación

| Archivo | Papel |
| --- | --- |
| `src/main/java/com/davidpe/overdriverally/domain/effect/SmokeTrail.java` | Modelo puro (sin LibGDX): pool acotado, muestreo por distancia, posiciones de mundo, alpha/radio por edad, reset. |
| `src/main/java/com/davidpe/overdriverally/infrastructure/gdx/screen/AstraSmokeEffect.java` | Adaptador GL: gatillo de emisión, punto trasero según rumbo, pase `Filled` con blending. No posee recursos nativos. |
| `src/main/java/com/davidpe/overdriverally/infrastructure/gdx/screen/Stage1Screen.java` | Posee un único `ShapeRenderer`, actualiza la estela y la dibuja entre terreno y coche; la limpia en `hide()`/`disposeExtra()`. |
| `src/test/java/com/davidpe/overdriverally/domain/effect/SmokeTrailTest.java` | 10 pruebas del modelo. |
| `src/test/java/com/davidpe/overdriverally/infrastructure/gdx/screen/AstraSmokeEffectTest.java` | 6 pruebas del gatillo/punto de emisión sin abrir GL. |
| `docs/evidence/ove-27/Ove27SmokeHarness.java` | Arnés GL offscreen temporal (no lo compila Maven). |

## Gatillo

```text
emitir = throttle > 0 && brake == 0 && !handbrake && speed > REST_EPSILON
```

Además, el frame de salida (Esc) no emite. La suspensión (pausa/pérdida de foco) neutraliza
`DrivingActions`, así que el gatillo se apaga sin lógica extra. Al cesar el gatillo no se crean
bocanadas nuevas: las existentes siguen envejeciendo y desaparecen.

## Punto de emisión y dibujo

- Centro visible de Astra menos `forward * (visibleLength(STRAIGHT) / 2)` = **32 u** por detrás del
  centro, con `forward = (sin(heading), cos(heading))`; vale para las tres poses y ambas cámaras.
- Orden del frame: terreno → humo → sprite del coche → HUD. El coche queda por encima.

## Pool y muestreo

| Parámetro | Valor |
| --- | --- |
| `MAX_SAMPLES` | 64 (reutiliza la más antigua al saturar) |
| `SAMPLE_SPACING` | 10 u |
| `SAMPLE_LIFETIME_SECONDS` | 0,8 s |
| `BASE_PEAK_ALPHA` | 0,38 (fade cuadrático) |
| Radio | 5 → 14 u con la edad |
| Color | `(0.90, 0.92, 0.94)` |
| Frame máximo integrado | 0,10 s |
| Máx. muestras por frame | 8 |
| Salto máximo continuo | 200 u (un salto mayor reinicia el tramo, sin puente) |

El muestreo es por distancia recorrida: a cualquier FPS o velocidad se emite una bocanada cada 10 u.
No hay asignaciones por frame: el pool, el punto de emisión y el `ShapeRenderer` se crean una vez.

## Medición GL offscreen

Arnés: `Ove27SmokeHarness`, teclado guionizado, `Stage1Screen` real, FBO 800×600, 60 FPS, cámara
Cercana. Los conteos son bocanadas vivas tras el frame capturado.

| Captura | Tiempo | Velocidad | Muestras | Emitiendo |
| --- | ---: | ---: | ---: | --- |
| reposo | 0,00 s | 0,0 u/s | 0 | no |
| acelerando | 0,25 s | 56,8 u/s | 1 | sí |
| acelerando | 0,50 s | 115,5 u/s | 4 | sí |
| acelerando | 0,90 s | 207,2 u/s | 9 | sí |
| acelerando | 1,20 s | 276,8 u/s | 15 | sí |
| soltar +0,10 s | 1,30 s | 265,7 u/s | 14 | no |
| soltar +0,50 s | 1,70 s | 215,7 u/s | 7 | no |
| soltar +1,00 s | 2,20 s | 153,7 u/s | 0 | no |
| frenando +0,20 s | — | 168,9 u/s | 11 | no |

Lectura: la estela crece solo mientras hay empuje y movimiento; al soltar o frenar `emitting=false`
y el conteo solo baja hasta 0.

### Nota de ajuste (medición, no intuición)

El primer valor (alpha 0,20, radio 2,5–8, color 0,80–0,86) **no se percibía** en la captura offscreen
a 800×600. Un pase de diagnóstico con rojo opaco (temporal, revertido) confirmó que el pase GL y la
posición trasera eran correctos. El valor final (alpha 0,38, radio 5–14, color 0,90–0,94) se ve como
una pluma suave y deja legibles coche y carretera.

## Evidencia visual

- `screens/smoke-00-rest.png` — reposo, sin estela.
- `screens/smoke-04-accel-120s.png` — estela visible acelerando.
- `screens/smoke-05-release-010s.png` — sin emisión nueva, estela desvaneciéndose.
- `screens/smoke-07-release-100s.png` — estela extinguida.
- `screens/smoke-08-braking.png` — frenando, `emitting=false`.
- `screens/_zoom-accel-120s.png` y `screens/_zoom-release-010s.png` — recortes 4×.

## Pruebas

- `SmokeTrailTest` (10): emisión, cese, coche parado, fade/expiración, anclaje al mundo, pool
  acotado, `clear()` con tramo nuevo, salto grande sin puente, espaciado estable a 30/60/120 FPS y
  rechazo de puntos no finitos.
- `AstraSmokeEffectTest` (6): gatillo (acelerador/freno/mano/velocidad/null), punto trasero según
  rumbo, `update`+`reset`, no emisión, snapshot nulo y validación de argumentos.
- `mvn compile`: OK.
- `mvn test`: **276 pruebas, 0 fallos, 0 errores** (antes 260; +16).

## Límites honestos

- La evidencia visual es **GL offscreen** con teclado guionizado, no una partida física de escritorio.
- El smoke físico de escritorio (Y → conducir → Esc → Hall → Y ×3) sigue bloqueado en esta sesión:
  no hay inyección de teclado (`osascript` se cuelga; Accessibility no concedido) y la captura de la
  ventana del juego no está disponible.
- La aceptación de sensación/legibilidad por PO/TL queda pendiente.
- OVE-27 queda **In Progress**; no se mergea PR #2 ni se cierra OVE-14.
