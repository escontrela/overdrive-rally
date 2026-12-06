# OVE-99 — Luces de freno de Astra (evidencia)

Rama: `escontrela/ove-99-luces-de-freno-de-astra-en-las-tres-poses`

Base: `aecc12b` (`origin/main`, incluye el asset de frenado y el atlas normal).

## Qué se implementó

- `Astra` conserva el flag de presentación `brakingLights`, calculado en cada paso desde
  `DrivingActions`: **freno de servicio OR freno de mano mantenido**. No depende de velocidad,
  marcha, RPM, sonido ni derrape, y no altera física, transmisión, colisiones ni pista.
- `Astra.Snapshot` y `Stage1Session.visualSnapshot()` transportan ese flag hasta el dibujo.
- `AstraSpriteSheet` precarga **una sola vez** los dos atlas, valida `2172×724` con celdas
  `724×724`, selecciona `region(pose, brakingLights)`, reutiliza el mismo `AstraSpriteLayout`
  (escala, pivote y rotación) y libera ambas texturas, también ante fallo parcial de construcción.
- `Stage1Session.reset()/pause()` limpia el flag, y una entrada nueva nunca hereda luces
  encendidas.
- No hay cargas ni creación de texturas en `render()`.

El atlas de producción y sus invariantes están documentados en
[`docs/evidence/ove-100/ATLAS-COMPOSITE.md`](../ove-100/ATLAS-COMPOSITE.md).

## Pruebas

```bash
mvn clean compile
mvn test
```

Resultado real: ver `mvn-clean-compile.log` y `mvn-test.log` en esta carpeta.
`mvn test` ejecuta 468 pruebas, 0 fallos, 0 errores. Las nuevas cubren:

- freno de servicio, freno de mano, ambos, soltar solo uno y soltar ambos;
- parado, acelerando/girando y reentrada sin estado pegado;
- las tres poses STRAIGHT/LEFT/RIGHT;
- rotaciones de mundo 0/45/90/180/270;
- atlas dual, selección normal/frenado y layout compartido;
- contrato de píxeles del atlas: alpha idéntico, cero cambios fuera de las nueve regiones de luz,
  bounds/pivote/escala originales y las nueve luces efectivamente encendidas.

## Capturas GL reales

Comando:

```bash
./scripts/capture_ove99_brake_lights.sh
```

Salida real del backend:

```text
OVE-99 GL_VERSION=2.1 Metal - 90.5
OVE-99 GL_RENDERER=Apple M1
OVE-99 evidence captures written: 24
```

El harness usa `Stage1Screen` de producción, `GameInput` real (teclas S y SPACE) y framebuffers
RGBA. La tabla siguiente resume las capturas principales; todas están en esta carpeta.

| Escenario | Luces | Pose | Zoom | Archivo |
|---|---|---|---|---|
| Cercano, comparación | ON | STRAIGHT | CERCANA | `stage1-brakes-straight-on-near-800x600.png` |
| Cercano, comparación | OFF | STRAIGHT | CERCANA | `stage1-brakes-straight-off-near-800x600.png` |
| Cercano, freno de mano | ON | LEFT | CERCANA | `stage1-brakes-left-handbrake-on-near-800x600.png` |
| Cercano | OFF | LEFT | CERCANA | `stage1-brakes-left-off-near-800x600.png` |
| Cercano | ON | RIGHT | CERCANA | `stage1-brakes-right-on-near-800x600.png` |
| Cercano | OFF | RIGHT | CERCANA | `stage1-brakes-right-off-near-800x600.png` |
| Lejano, comparación | ON | STRAIGHT | LEJANA | `stage1-brakes-straight-on-far-800x600.png` |
| Lejano, comparación | OFF | STRAIGHT | LEJANA | `stage1-brakes-straight-off-far-800x600.png` |
| Lejano | ON | LEFT | LEJANA | `stage1-brakes-left-on-far-800x600.png` |
| Lejano | ON | RIGHT | LEJANA | `stage1-brakes-right-on-far-800x600.png` |
| Rotación mundo 45° | ON | STRAIGHT | CERCANA | `stage1-brakes-straight-on-rot045-near-800x600.png` |
| Rotación mundo 90° | ON | STRAIGHT | CERCANA | `stage1-brakes-straight-on-rot090-near-800x600.png` |
| Rotación mundo 180° | ON | STRAIGHT | CERCANA | `stage1-brakes-straight-on-rot180-near-800x600.png` |
| Rotación mundo 270° | ON | STRAIGHT | CERCANA | `stage1-brakes-straight-on-rot270-near-800x600.png` |
| Parado | ON | STRAIGHT | CERCANA | `stage1-brakes-straight-on-near-800x600.png` |
| Moviéndose | ON | STRAIGHT | CERCANA | `stage1-brakes-straight-moving-on-near-800x600.png` |
| Moviéndose | OFF | STRAIGHT | CERCANA | `stage1-brakes-straight-moving-off-near-800x600.png` |
| Alta resolución | ON | STRAIGHT | CERCANA | `stage1-brakes-straight-on-near-large-1600x1200.png` |
| Alta resolución | OFF | STRAIGHT | CERCANA | `stage1-brakes-straight-off-near-large-1600x1200.png` |
| Alta resolución | ON | LEFT (mano) | CERCANA | `stage1-brakes-left-handbrake-on-near-large-1600x1200.png` |
| Alta resolución | ON | RIGHT | CERCANA | `stage1-brakes-right-on-near-large-1600x1200.png` |
| Alta resolución | ON | STRAIGHT | LEJANA | `stage1-brakes-straight-on-far-large-1600x1200.png` |
| Alta resolución | OFF | STRAIGHT | LEJANA | `stage1-brakes-straight-off-far-large-1600x1200.png` |

Recortes ampliados para revisión rápida (generados desde las capturas anteriores):

- `stage1-brakes-straight-on-near-crop.png`
- `stage1-brakes-straight-off-near-crop.png`
- `stage1-brakes-left-handbrake-on-near-crop.png`
- `stage1-brakes-right-on-near-crop.png`
- `stage1-brakes-straight-on-far-crop.png`
- `stage1-brakes-straight-on-rot045-near-crop.png`
- `stage1-brakes-straight-on-rot180-near-crop.png`

En las capturas ON se ven las dos luces traseras rojas y la tercera luz central; en OFF el coche
vuelve al sprite normal sin cambiar geometría, escala ni pivote. Las rotaciones muestran que las
luces siguen ancladas al coche.

## Entrega

Una sola PR de OVE-99 hacia `main`, **sin merge**. Pendiente de revisión TL de esta evidencia.
No se incluyen los commits aparcados de PR #16 (gradas) ni de PR #15.
