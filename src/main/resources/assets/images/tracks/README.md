# Track prop sprites

## `cone-sprite-sheet-v1.png`

Original OVE-104 cone atlas, generated deterministically by
`scripts/generate_cone_sprite_sheet.java` and committed as a production asset.

- 256 × 256 px, 8-bit RGBA with a real alpha channel.
- 4 columns × 4 rows of 64 × 64 px cells.
- Row 0: upright. Row 1: airborne / in flight. Row 2: toppled / resting. Row 3: rolling.
- `ConeSpriteSheet` loads the single texture, caches the regions and disposes it with its owner.
- World footprint: 13 × 13 units. Drawn cell: 18 × 18 units. No sprite is copied from another game.
