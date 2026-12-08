# OVE-117 — Hall of Fame por circuito

Evidencia de la rama `codex/ove-117-hof-circuits`, creada desde `origin/main`
(`080bcf21842b86da44c3f95aa8447276a265d70e`, merge de OVE-111).

## Qué demuestra

La captura usa `WelcomeScreen` y `HallOfFameScreen` de producción, `GameInput` real con una
entrada guionizada y framebuffers OpenGL. Los repositorios son temporales y aislados: no se leen,
crean ni modifican los récords reales del usuario. El catálogo largo es exclusivamente un fixture de
prueba; producción registra exactamente Monza.

El Hall of Fame no ofrece acciones directas para iniciar Practice Track ni para volver a Main Menu:
solo `Esc` vuelve a Welcome y el pie de ayuda muestra foco, carga y `ESC`. Practice Track se inicia
desde Welcome.

| Fase | Evidencia |
|---|---|
| `welcome-hall-of-fame-option` | Welcome con Practice Track, Hall of Fame y Settings; ayuda H/Y/F1. |
| `monza-populated` | Monza, `trackId=practice-track-monza-v6`, 10 filas y 10 registros; título MONZA. |
| `monza-empty` | Tabla vacía con `NO RECORDS YET`, distinta de error. |
| `monza-error` | `RECORDS UNAVAILABLE` + mensaje; no habilita escritura. |
| `long-selector-sidebar` | Catálogo de prueba de 12 circuitos, ventana `9-12 / 12`, foco en TEST CIRCUIT 11 y selección TEST CIRCUIT 01. Sin acciones de tabla ni atajo Y; solo ESC vuelve a Welcome. |
| `long-selector-confirmed` | `Enter` confirma TEST CIRCUIT 11 y carga su Top 10; el panel de récords no muestra Practice Track ni Main Menu y no inicia Stage 1. |

Cada fase está capturada a **800×600** y **1280×720**. El log completo está en
`OVE-117-EVIDENCE.log` y la salida de la captura en `capture.log`.

```text
OVE-117 GL_VERSION=2.1 Metal - 90.5
OVE-117 GL_RENDERER=Apple M1
OVE-117 800x600 phase=monza-populated circuit=MONZA trackId=practice-track-monza-v6 records=10 file=practice-track-monza-v6.hof.tsv shortcut=ESC
OVE-117 800x600 phase=monza-empty circuit=MONZA records=0 empty=true error=false shortcut=ESC
OVE-117 800x600 phase=monza-error circuit=MONZA records=0 empty=true error=true message=Records unavailable - local file is corrupt shortcut=ESC
OVE-117 800x600 phase=long-selector-sidebar catalog=12 focused=TEST CIRCUIT 11 selected=TEST CIRCUIT 01 window=9-12 actions=none shortcut=ESC
OVE-117 800x600 phase=long-selector-confirmed selected=TEST CIRCUIT 11 records=1 actions=none shortcut=ESC
```

## Conservación de datos

`CircuitDescriptor("monza", "MONZA", "practice-track-monza-v6")` solo cambia el nombre visible. El
`trackId`, la geometría, `practice-track-monza-v6.hof.tsv`, los TSV v2–v5 y el TSV legacy
`practice-track-v1.tsv` no se renombran ni se migran. `HallOfFameQueryTest.productionMonzaKeepsItsExistingFileAndRecords`
comprueba que una consulta deja el fichero actual byte a byte.

## Comprobaciones

```text
mvn -B clean compile   -> BUILD SUCCESS
mvn -B test            -> Tests run: 627, Failures: 0, Errors: 0, Skipped: 0
git diff --check       -> sin salida
```

Logs: `mvn-clean-compile.log` y `mvn-test.log`. Reproducir capturas:

```bash
./scripts/capture_ove117_evidence.sh
```
