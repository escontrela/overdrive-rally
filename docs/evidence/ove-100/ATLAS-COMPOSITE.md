# OVE-100 — Atlas de frenado compuesto

## Resultado

El atlas de producción es `src/main/resources/assets/images/vehicles/astra-sprite-sheet-braking-v1.png`.
Se construye de forma determinista desde:

- original exacto: `astra-sprite-sheet-v1.png`
- fuente generada aprobada por PO: `astra-sprite-sheet-braking-v2.png`

El atlas normal **no se modifica**. La hoja de frenado conserva el coche original byte a byte
fuera de las regiones locales de las tres luces y conserva el canal alpha original en todos los
píxeles.

```text
original   4faf7a6d6937cbe408857f796a3d2553409091c7b34faaaa0685b421fb65f4b1
v2 fuente  ac4c61a815954aed43aa670ee6637cceb7432de879755f5c9caab88778217301
producción 65b8924a4dc9a5748e626ba926202a4a96895140a1c292ee9b6a9f3959e0ca08
```

Formato: `2172×724`, RGBA 8-bit, tres celdas `724×724` en orden **STRAIGHT / LEFT / RIGHT**.

## Reproducir

```bash
java scripts/ComposeAstraBrakingAtlas.java
mvn -Dtest=AstraBrakingAtlasTest test
```

## Máscaras locales permitidas

Coordenadas en píxeles de celda (origen arriba-izquierda, y hacia abajo, límites inclusivos).
Son las mismas para las tres poses: el arte de las luces se desplaza solo unos píxeles entre
celdas y estas cajas cubren el núcleo y el halo corto de la v2.

| Región | x0 | y0 | x1 | y1 |
|---|---:|---:|---:|---:|
| Luz trasera izquierda | 215 | 533 | 318 | 645 |
| Luz trasera derecha | 402 | 531 | 510 | 643 |
| Tercera luz central | 318 | 531 | 406 | 583 |

Cada celda aplica las mismas cajas con desplazamiento horizontal `0`, `724` y `1448`.

Dentro de cada caja solo se mezcla el píxel de la v2 cuando la diferencia máxima de canal RGB
supera `LOW = 6`. La mezcla alcanza el color v2 con `HIGH = 36` mediante `smoothstep`, lo que
incluye el halo suave sin crear un borde rectangular. Por debajo de `LOW` se conserva el píxel
original exacto. El alpha de salida es siempre el alpha original.

## Invariantes verificados

- `alphaDiff = 0` en las tres celdas: el canal alpha es idéntico al original.
- `0` píxeles cambiados fuera de las nueve cajas permitidas (tres luces × tres poses).
- Píxeles visibles (alpha ≥ 8) idénticos: `176737 / 178125 / 177708` en STRAIGHT/LEFT/RIGHT.
- Bounds visibles medidos idénticos a `AstraSpriteLayout.measured()`:
  - STRAIGHT `x[200,523] y[48,668]`
  - LEFT `x[187,533] y[48,668]`
  - RIGHT `x[191,535] y[48,668]`
- Diff RGB real dentro de las cajas: `20 627`, `20 303`, `20 968` píxeles por celda
  (`61 898` en total). Todas las nueve regiones de luz cambian.
- No se redimensiona ni se repinta el coche: geometría, escala y pivote siguen siendo los del
  atlas original.

La prueba automática `AstraBrakingAtlasTest` comprueba estos invariantes en cada `mvn test`.
