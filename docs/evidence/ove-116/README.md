# OVE-116 — reducir la frecuencia del pájaro ambiental

Base: `origin/main` en `92bb7b0`.

## Cambio

`BirdConfig.defaults()` pasa de una cadencia inicial de 1–2,5 s y huecos de 6–10 s a:

* primer vuelo: **5–10 s** de simulación;
* vuelos posteriores: **18–30 s** desde que termina el vuelo anterior.

No cambia nada más del pájaro: sigue habiendo un único pájaro activo, el planificador es
determinista con splitmix64 y semilla fija, no hay ráfagas, el foco se refresca con la posición
viva del coche, pausa congela el vuelo y reset lo descarta y rebobina. Sprite, animación, altura,
sombra, trayectoria, cámara, circuito, HUD y conducción quedan intactos.

La evidencia histórica de OVE-110 conserva la cadencia que tenía entonces; este documento y
`docs/architecture.md` describen la política activa después de OVE-116.

## Verificación

```bash
mvn -B clean compile
mvn -B test
```

* `mvn-clean-compile.log`: `BUILD SUCCESS`, 128 fuentes compiladas.
* `mvn-test.log`: `Tests run: 575, Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS`.
* `OVE116_CADENCE first=7.592s launches=7 gaps=22.950..26.817s` demuestra la nueva cadencia
  determinista en una sesión simulada de 180 s.

Las pruebas actualizadas comprueban los valores por defecto, el primer vuelo dentro de 5–10 s,
todos los huecos dentro de 18–30 s, variación determinista, ausencia de vuelos simultáneos y que
los cruces siguen ocurriendo sobre el viewport vivo en una sesión más larga.
