# Controles y marcha atrás

Stage 1 usa el teclado compartido de `GameInput`; las pantallas nunca leen teclas directamente.

## Conducción

| Acción | Teclas | Comportamiento |
|---|---|---|
| Avanzar | `W` / `↑` | Aceleración hacia delante. Si el coche aún retrocede, primero frena ese movimiento. |
| Frenar / reversa | `S` / `↓` | Frena el avance. Desde reposo, mantener 0,35 s engrana `R`; en `R` acelera hacia atrás. |
| Girar izquierda | `A` / `←` | Dirección progresiva. |
| Girar derecha | `D` / `→` | Dirección progresiva. |
| Freno de mano | `Espacio` | Frena en ambos sentidos y nunca engrana `R`. Afloja el eje trasero: sirve para iniciar un drift, no hace falta mantenerlo para sostenerlo. |
| Control de estabilidad y tracción | `T` | Activa el modelo de conducción original de `main`, anterior a OVE-149: dirección directa, recuperación lateral exponencial y aceleración sin wheelspin. El HUD muestra solo `(T)`, blanco activo y gris apagado. Con el control apagado, `(T)` parpadea en ámbar al detectar patinaje real y vuelve a gris al recuperar agarre. |
| Drift (iniciar/sostener/recuperar) | `W`+giro, `Espacio` breve, contravolante, soltar `W` | Con peso (OVE-149): la entrada cargada o un toque de freno de mano inicia el sobreviraje; el gas lo sostiene y el contravolante (`A`/`D` opuesto al giro) lo modula —las ruedas visibles muestran el contravolante real—. Levantar el acelerador recupera de forma progresiva, sin giro instantáneo. A gas pleno en 1ª (y según carga/superficie/giro en 2ª) las ruedas motrices patinan: hay humo/huellas/chirrido por slip real, no por tecla. |
| Zoom | `Re Pág` / `Av Pág` | Aleja / acerca un nivel la cámara entre Cercana, Media, Lejana, Ultra lejana y Extrema lejana, sin repetir al mantener la tecla ni saltar en los extremos. El cambio se guarda al momento (misma preferencia que Settings) y sobrevive al reinicio; también puede elegirse como distancia inicial en Settings (`F1` en Welcome). No pausa ni altera la conducción. |
| Salir | `Esc` | Solicita volver al menú. |

## Menú principal y Hall of Fame

| Acción | Teclas | Comportamiento |
|---|---|---|
| Abrir Hall of Fame | `H` | Atajo directo desde Welcome. No tiene efecto en conducción ni en el editor de iniciales. |
| Abrir Garage | `T` | Atajo directo desde Welcome (OVE-172). En Stage 1, la misma tecla conserva su toggle de estabilidad. |
| Elegir opción | `↑` / `↓` + `Enter` | Navega Practice Track, Garage, Hall of Fame y Settings. |
| Practice Track / Settings | `Y` / `F1` | Conservan sus atajos actuales en Welcome. |
| Enfocar circuito | `↑` / `↓` | Mueve el foco por el lateral; no cambia la tabla, no escribe y no crea candidatos. |
| Consultar circuito | `Enter` | Confirma el circuito enfocado y carga su Top 10. |
| Volver a Welcome | `Esc` | Sale de la consulta. |

## Garage (OVE-172)

| Acción | Teclas / ratón | Comportamiento |
|---|---|---|
| Abrir vehículo | `←` / `→`, flechas con foco en una entrada del lateral + `Enter`, o clic en la entrada | Muestra juntas las vistas frontal y lateral de ese coche y su ficha en el panel de información (la cenital es solo de la conducción en Stage 1). Explorar no cambia el coche activo. |
| Mover el foco | `↑` / `↓` o mover el ratón | El foco (contorno cian) es distinto del vehículo abierto y del coche activo (acento ámbar y resumen `ACTIVE CAR` en el lateral). |
| Seleccionar coche | `Enter` sobre SELECT o clic en SELECT | Confirma y guarda la selección; identificado con `SELECTED`. Solo la confirmación persiste. |
| Volver | `Esc` | Vuelve a Welcome (sin botón visible). Salir sin confirmar conserva el coche activo anterior. |

El coche confirmado es el que aparece en Stage 1, con los mismos controles, motor, física, HUD, cámara, circuito y reglas para ambos coches. Astra es la opción inicial; la selección confirmada sobrevive al reinicio. La ficha muestra las dimensiones de la variante documentada y, separadas, las `Prestaciones en juego` de la simulación compartida (200 km/h, 0-100 km/h en 2,9 s, 6 marchas).

El circuito enfocado y el confirmado se muestran de forma distinta. Monza es el único circuito real visible; el nombre `MONZA` no cambia el `trackId` `practice-track-monza-v9` ni el fichero TSV. Una tabla sin marcas muestra `NO RECORDS YET`; un fallo de almacenamiento muestra `RECORDS UNAVAILABLE` y no habilita escritura. El panel de récords no muestra las opciones Practice Track ni Main Menu y no tiene navegación izquierda/derecha ni atajo `Y`: solo `Esc` vuelve a Welcome. Practice Track se inicia desde Welcome con `Y` o eligiendo su opción.

## Reglas de marcha atrás

- `S/Down` frena primero; en reposo debe mantenerse **0,35 s** para engranar `R`.
- Un rebote de colisión con velocidad negativa breve **no** se interpreta como solicitud de `R`.
- En `R`, `S/Down` acelera hacia atrás con tope de **25 km/h**. La escala del HUD sigue siendo 0,22 km/h por unidad de mundo/s.
- `W/Up` frena la reversa hasta reposo y, tras **0,20 s** de transición, recupera el avance. La velocidad nunca cambia de signo en un solo paso.
- Si `W` y `S` están pulsados a la vez, el coche frena y **no** engrana `R`.
- `Espacio` frena en ambos sentidos y **nunca** solicita `R`.
- Soltar los controles disipa el movimiento hasta reposo; en `R` la marcha puede permanecer engranada.
- La dirección usa el signo de la velocidad longitudinal: el mismo volante gira en sentido contrario al circular hacia atrás, como un coche real.
- Hierba, derrape, conos y gradas siguen aplicando las reglas existentes. La aceleración de reversa se reduce con el techo de motor de la superficie, pero nunca se anula.
- Pausa cancela solicitudes y transiciones temporales sin cambiar la marcha; reset vuelve a avance y reposo de transmisión.
- Circular en `R` no arma meta, no completa puertas/sectores y no genera récord.

## HUD

- La velocidad se muestra siempre como magnitud positiva (km/h).
- La casilla de marcha muestra `R` mientras la reversa esté engranada.
- `B` roja solo aparece mientras se mantiene el freno de mano y tiene prioridad sobre la marcha.
- Las RPM se muestran en blanco; no cambian de color por estar en `R`.

## Luces traseras

Prioridad explícita, de mayor a menor:

1. **Freno de mano:** luces rojas de frenado.
2. **`R` engranada:** luces blancas de reversa.
3. **Freno de servicio en avance:** luces rojas de frenado.
4. **Normal:** sin luces encendidas.

Por eso `S/Down` como acelerador de reversa muestra blancas, mientras que el freno de mano muestra siempre rojas. Las tres poses (`STRAIGHT`, `LEFT`, `RIGHT`) comparten exactamente la misma rejilla, alpha, pivote y geometría del coche; solo cambian las lámparas posteriores y su halo.
