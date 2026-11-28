# OVE-33 — persistencia y validación integrada

## Implementación

- Namespace exclusivo de LibGDX Preferences: `overdrive-rally.video`.
- Se guardan únicamente aplicaciones exitosas: fullscreen, modo anunciado
  (dimensiones y Hz), monitor y último tamaño lógico windowed.
- La restauración ocurre desde la composición raíz después de crear el backend.
  Consulta catálogo/monitor actual y no intenta modos ausentes, corruptos u obsoletos.
- Rechazos y excepciones conservan la preferencia previa y devuelven estado usable.
- Cosmic Aces no se consulta ni comparte almacenamiento.

## Matriz de evidencia

| Evidencia | Tipo | Resultado |
|---|---|---|
| `VideoSettingsPersistenceTest` (5 tests) | Backend simulado/memoria | roundtrip, ausente/corrupto, modo obsoleto, rechazo y no persistencia de fallo, windowed restaurado |
| `VideoSettingsStartupFeedbackTest` (3 tests) | Integración de restauración/UI | rechazo fullscreen conserva Welcome usable y entrega aviso una sola vez; éxito/ausencia no muestran error |
| `ScreenFactoryTest` startup restore (1 test) | Composición raíz | el resultado se consume solo al crear la primera Settings |
| `SettingsFlowTest` | Integración headless | Settings pausa attract, vuelve por Esc y después permite entrar en Stage1 |
| `docs/evidence/ove-32/captures/settings-4x3-800x600.png` | GL offscreen, vídeo simulado | lista, selección y feedback en 4:3 |
| `docs/evidence/ove-32/captures/settings-16x9-1280x720.png` | GL offscreen, vídeo simulado | FitViewport 16:9 |
| `docs/evidence/ove-32/captures/settings-16x10-1280x800.png` | GL offscreen, vídeo simulado | FitViewport 16:10 |
| `captures/settings-apply-4x3-800x600.png` | GL offscreen, vídeo simulado | resultado visible de aplicación exitosa |
| Smoke físico del monitor | No ejecutado | deliberadamente omitido: cambiaría el monitor real |

Las capturas offscreen usan el renderer real `VideoSettingsScreen`,
`Lwjgl3Application` oculto, `FrameBuffer` y `PixmapIO`; el backend de vídeo es
simulado y no cambia el modo del sistema.

## Reproducción de la captura de aplicación

```bash
mvn -q dependency:build-classpath -Dmdep.outputFile=target/ove33-classpath.txt
CP="target/classes:$(cat target/ove33-classpath.txt)"
javac -cp "$CP" -d target/ove33-classes \
  docs/evidence/ove-33/Ove33ApplyEvidenceHarness.temporary.java
java -XstartOnFirstThread -cp "target/ove33-classes:$CP" \
  Ove33ApplyEvidenceHarness "$(pwd)/docs/evidence/ove-33/captures"
```

Resultado esperado y observado: `OVE33_APPLY_QA_DONE`, `JAVA_EXIT=0`.
