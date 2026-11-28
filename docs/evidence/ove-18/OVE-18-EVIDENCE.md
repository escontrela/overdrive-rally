# OVE-18 — Evidencia

Estado: **In Progress** (revisión Tech Lead pendiente).

## Alcance entregado

- `Astra.advance` integra dirección progresiva y rumbo por bicicleta (sobre OVE-17).
- Ruedas: aproximación/retorno a objetivo a `STEERING_RESPONSE_DEGREES_PER_SECOND` (180°/s).
- Rumbo: `yawRate = (vLong / WHEELBASE) * tan(effectiveWheelAngle)`, convención horaria, con
  reducción continua `1/(1+(|vLong|/300)²)`; a `vLong=0` solo cambian ruedas/pose, no el heading.
- La velocidad de mundo **no** se rota con el heading (se preserva la inercia/derrape).
- Pose derivada del ángulo real de ruedas con zona muerta ±2°.
- Render desde snapshot: `Astra.drawPose(...)` estático + `Astra.Snapshot.draw(...)`; sin mutar la
  entidad física ni duplicar Astra; conserva `AstraSpriteLayout`/pivote/ownership.

## Pruebas puras (sin GL)

`AstraSteeringTest` (7 tests): izquierda/derecha a heading 0/90/180/270, parado, transición/retorno
de ruedas y poses, autoridad reducida a alta velocidad, wrap de heading, conversión LibGDX `-heading`
e inercia (la velocidad no rota con el heading).

## QA GL (tres poses rotadas sobre cruz de pivote)

Harness temporal **fuera de `src`**: `Ove18PivotRotationHarness.temporary.java` (no compilado por
Maven; se guarda solo como evidencia). Usa `Astra.drawPose(...)` real sobre FBO offscreen con una
ventana LWJGL3 invisible de 64×64 y escribe PNG.

Comando real ejecutado:

```bash
# compilar (classpath mínimo de LibGDX + target/classes)
javac -cp "<gdx:gdx-backend-lwjgl3:gdx-jnigen-loader>:target/classes" \
      -d /tmp/ove18-harness /tmp/ove18-harness/Ove18PivotRotationHarness.java

# ejecutar (macOS Apple Silicon, natives arm64)
java -XstartOnFirstThread -cp "<runtime-classpath>" \
     Ove18PivotRotationHarness "$(pwd)/docs/evidence/ove-18"
```

Resultado (verificado con `sips` dimensiones 1560×480 y >800 colores muestreados):

- `ove18-poses-rotated-45deg.png` — poses STRAIGHT / LEFT / RIGHT, cada una rotada −45° sobre su
  cruz de pivote (amarilla).
- `ove18-straight-rotations.png` — pose STRAIGHT a 0° / −45° / −90° sobre la cruz, mostrando que la
  rotación ocurre alrededor del pivote compartido sin desplazarlo.

Nota: este agente no tiene entrada de imagen; las capturas se generaron con el harness real y quedan
en la ruta de arriba para revisión visual del Tech Lead.
