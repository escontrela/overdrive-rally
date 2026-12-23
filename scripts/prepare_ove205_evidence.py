"""Compose crops from production TrackScreen framebuffer PNGs, not mockups."""
from pathlib import Path
import sys
from PIL import Image, ImageDraw, ImageFont

raw, out = map(Path, sys.argv[1:3])
out.mkdir(parents=True, exist_ok=True)
font = ImageFont.load_default(size=20)
for width, height in ((800, 600), (1280, 720)):
    size = f"{width}x{height}"
    scale = height / 600
    offset = (width - 800 * scale) / 2
    region = (round(offset + 16 * scale), round(16 * scale),
              round(offset + 194 * scale), round(172 * scale))
    panels = []
    for laps in range(4):
        with Image.open(raw / f"laps-{laps}-{size}.png") as im:
            panels.append(im.convert("RGB").crop(region))
            if laps == 3:
                im.convert("RGB").save(out / f"lap-counter-full-{size}.jpg", quality=91, optimize=True)
    w, h = panels[0].size
    gap, title = 10, 28
    sheet = Image.new("RGB", (4 * (w + gap) + gap, h + title + 2 * gap), (24, 30, 39))
    draw = ImageDraw.Draw(sheet)
    for laps, panel in enumerate(panels):
        x = gap + laps * (w + gap)
        draw.text((x, gap), f"{laps} valid laps", font=font, fill=(230, 235, 242))
        sheet.paste(panel, (x, gap + title))
    sheet.save(out / f"lap-counter-{size}.jpg", quality=94, subsampling=0, optimize=True)
