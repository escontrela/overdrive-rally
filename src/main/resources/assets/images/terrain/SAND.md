# Arena amarilla fina — OVE-132 / OVE-133

`sand-yellow-fine-v1.png`: textura original procedural RGB, 512×512, arena amarilla de grano fino; sin grava, guijarros ni sombras direccionales. Generación determinista: `python3 scripts/generate_yellow_sand.py` (biblioteca estándar de Python).

El campo suave usa frecuencias enteras periódicas en X/Y; el grano de baja amplitud mantiene uniforme la unión de tiles. Usar Repeat + Linear, UV ancladas al mundo. Empezar con tile de 96 unidades y ajustar visualmente con el zoom del juego. El contorno irregular corresponde a geometría, no al PNG.

Estado (OVE-132/135): la textura ya se carga en producción. `TerrainMaterial.RALLY_FINE` la referencia como `sandPath` con `sandTileSize = 96` unidades de mundo, `TerrainTextures` la carga una vez con Repeat/Linear y `PracticeTrackTerrainRenderer` la dibuja solo dentro de las bandas de `SandRunoff` (nunca sobre la recta de meta reservada). El guardarraíl es geometría procedural con colisión compartida; no necesita una textura de valla recta.
