# Overdrive Rally

Juego de rally 2D cenital para escritorio, construido con Java 22, LibGDX 1.12.1, LWJGL3 y Maven. Incluye una sesión de conducción de Stage 1 con pista ovalada, cámara con varios niveles de zoom, ajustes de vídeo, HUD, efectos de superficie y audio de motor/frenada.

La [guía de arquitectura](docs/architecture.md) describe las capas, el ciclo de juego, la conducción, la cámara, los ajustes, el Hall of Fame por circuito, los recursos LibGDX y las reglas para ampliar el proyecto. Los [controles](docs/controls.md) incluyen el menú principal, el selector de circuitos, la marcha atrás, sus límites y la prioridad de las luces. Las instrucciones de trabajo para agentes están en [AGENT.md](AGENT.md).

## Requisitos

- Java 22
- Maven 3.x

## Ejecutar

```bash
mvn compile exec:exec
```

## Verificar

```bash
mvn test
```

El launcher aplica `-XstartOnFirstThread` en macOS mediante `exec-maven-plugin`.

## Recursos

Los recursos de juego están en `src/main/resources/assets/`: sprites de vehículos, fondos, texturas de pista y césped, loops de motor y efectos de audio. Las notas e inventarios se mantienen en los README de cada categoría de recursos.
