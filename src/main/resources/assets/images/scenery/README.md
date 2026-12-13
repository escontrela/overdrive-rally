# Árboles cenitales — OVE-138

Tres sprites originales de copa caduca, generados para Overdrive Rally y reducidos a 512 × 512 px con canal alfa:

- `tree-broadleaf-olive-v1.png`: copa amplia verde oliva.
- `tree-broadleaf-forest-v1.png`: copa compacta verde oscuro.
- `tree-broadleaf-sage-v1.png`: copa asimétrica verde salvia claro.

Integrados en el juego (OVE-138): `TreeRenderer` carga cada PNG una vez (512 × 512, lineal, sin repetir) y `PracticeTrackTrees` coloca 18 árboles en seis clusters escasos alternando las tres variantes, solo en claros de **hierba verde**. La copa, la sombra horneada en el propio PNG y el margen de 60 unidades (`TreePlacement.exclusionRadius()`) permanecen fuera del asfalto, los pianos, la reserva de arena amarilla y la valla de OVE-132 (≥340 unidades más allá del piano para todo el disco visible), del corredor reservado de la recta de meta y de gradas, conos, paneles y puertas; el tronco sólido de 18 × 18 comparte huella de colisión con el render. Si se regeneran los PNG, hay que revalidar las fracciones de radio visible de `TreeVariant` (`PracticeTrackTreesTest` las compara con el alfa real).

La referencia facilitada por el PO inspiró el estilo cenital y la composición; estas imágenes no son recortes de esa referencia.
