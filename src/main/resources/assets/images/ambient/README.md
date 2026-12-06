# Ambient sprites

## `bird-sprite-sheet-v1.png`

Original OVE-110 top-down bird atlas, generated deterministically by
`scripts/generate_bird_sprite_sheet.java` and committed as a production asset.

- 512 × 128 px, 8-bit RGBA with a real alpha channel.
- One row of four 128 × 128 px transparent cells, ordered as a wing cycle:
  0 fully extended, 1 mid down-stroke / swept back, 2 folded, 3 mid up-stroke / swept forward.
- The head points up in the cell so `BirdRenderer` can rotate by the flight heading with the same
  convention as Astra; no flip or per-frame trim is applied.
- The silhouette is authored from simple geometry in the generator; no art from another game is
  copied. There is no baked shadow: the ground shadow comes from the generic
  `ProjectedShadowRenderer`, so it stays on the ground while the sprite is raised.
- Visible wingspan is roughly 42 world units when the cell is drawn at
  `BirdSpriteSheet.DRAWN_CELL_WORLD` (52). The page is transparent outside the bird and the cell
  borders are alpha 0.
- `BirdSpriteSheet` uploads the single texture once, caches the four `TextureRegion`s and disposes
  it with its owner. Rendering never creates a texture, pixmap or region.

The sprite is ambient only: it is not a collider, does not alter lap timing, HUD, camera, track
geometry or driving, and at most one bird exists at a time.
