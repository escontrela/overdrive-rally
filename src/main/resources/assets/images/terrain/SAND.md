# Arena amarilla fina — OVE-132 / OVE-133

`sand-yellow-fine-v1.png`: textura original procedural RGB, 512×512, arena amarilla de grano fino; sin grava, guijarros ni sombras direccionales. Generación determinista: `python3 scripts/generate_yellow_sand.py` (biblioteca estándar de Python).

El campo suave usa frecuencias enteras periódicas en X/Y; el grano de baja amplitud mantiene uniforme la unión de tiles. Usar Repeat + Linear, UV ancladas al mundo. Empezar con tile de 96 unidades y ajustar visualmente con el zoom del juego. El contorno irregular corresponde a geometría, no al PNG.

Recurso preparatorio: todavía no se carga en producción. OVE-134/135 integrarán las escapatorias; excluir ambos lados de la recta completa de meta y reservar el corredor de boxes. OVE-136 dibujará el guardarraíl mediante geometría propia con colisión compartida; no necesita una textura de valla recta.
