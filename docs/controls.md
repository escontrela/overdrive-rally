# Controles y marcha atrás

Stage 1 usa el teclado compartido de `GameInput`; las pantallas nunca leen teclas directamente.

## Joy-Con individuales (Nintendo Switch 1)

Conecta un Joy-Con L o R al escritorio y abre **Settings → Joy-Con / Controles**. La fila
«Joy-Con» recorre los dispositivos individuales detectados y la opción sin mando; los pares
combinados no se pueden seleccionar. El mando activo se recuerda por lado lógico (L/R) y nombre
reportado, no por el identificador efímero del backend. Si la coincidencia guardada no es única,
se requiere una elección explícita. En macOS, abre **Ajustes del Sistema → Bluetooth**, pon el Joy-Con en modo de
emparejamiento manteniendo pulsado el botón SYNC interior hasta que parpadeen sus luces y conecta
el dispositivo que aparezca; después selecciónalo en los ajustes del juego. Apple documenta el
flujo para accesorios Bluetooth y el botón SYNC interior se describe en [Macworld](https://www.macworld.com/article/672481/how-to-use-nintendo-switch-controller-with-mac-connect-joy-cons-to-macos.html).
Teclado y ratón siguen disponibles en todo momento.

En la página de controles, `↑`/`↓` enfocan una fila, `←`/`→` cambian el valor y `Enter` confirma o
captura un botón del Joy-Con. Se pueden ajustar zona muerta, intercambio e inversión de ejes,
reasignar acciones, restaurar valores predeterminados y volver con `Esc`. Los conflictos de botones
se rechazan dentro de cada contexto (conducción o menú); aceleración y confirmar pueden compartir
botón porque nunca se ejecutan juntos. Los ajustes se guardan bajo preferencias propias de Rally.

El stick izquierdo navega menús y dirige; los botones aceleran, frenan, activan freno de mano,
control de estabilidad y tracción, y zoom. La asignación inicial se deriva del mapping semántico que
exponga el backend y usa índices de reserva cuando falte un mapping. Tras seleccionar, cambiar de
pantalla, recuperar foco o reconectar, el Joy-Con debe quedar neutro antes de volver a actuar.
Durante Stage 1 aparece el dial de conducción normal y no se dibuja el icono del mando. El pequeño
icono L/R solo aparece en Welcome, Settings, Garage y Hall of Fame cuando el Joy-Con seleccionado
está conectado y ya superó ese estado neutro; no desaparece por usar el teclado.

La validación de esta entrega usa dispositivos simulados. Falta probar Joy-Con Switch 1 L y R en
hardware real bajo macOS; no se declara compatibilidad física verificada todavía.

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
| Fantasma de tu mejor vuelta | `G` | Muestra u oculta en Practice Track la mejor vuelta válida de este coche y circuito. No colisiona. Si todavía no hay una vuelta grabada, no aparece. |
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

Settings: izquierda/derecha cambian entre resoluciones y opciones de la columna derecha, recordando el foco de cada columna. Arriba/abajo recorren las filas; Enter selecciona la fila (la resolución se aplica al confirmar Aplicar); Escape vuelve.
