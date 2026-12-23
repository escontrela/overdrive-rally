"""Compose crops from actual OVE-203 framebuffer PNGs, not mockups."""
from pathlib import Path
import sys
from PIL import Image, ImageDraw, ImageFont

raw, out = map(Path, sys.argv[1:3])
out.mkdir(parents=True, exist_ok=True)
font = ImageFont.load_default(size=20)
hud_states = [("hud-normal", "FUEL NORMAL"), ("hud-reserve", "RESERVA"),
              ("hud-empty", "AGOTADO"), ("hud-infinite", "INFINITO")]
boxes = [("box-astra", "ASTRA"), ("box-porsche-911-carrera", "PORSCHE 911"),
         ("box-audi-q3-sportback", "AUDI Q3"),
         ("box-mini-john-cooper-works", "MINI JCW"), ("box-subaru-rival", "SUBARU RIVAL")]

def crop(name, width, height, region):
    scale = height / 600
    offset = (width - 800 * scale) / 2
    x0, y0, x1, y1 = region
    with Image.open(raw / f"{name}-{width}x{height}.png") as im:
        return im.convert("RGB").crop((round(offset+x0*scale), round(y0*scale),
                                       round(offset+x1*scale), round(y1*scale)))

def sheet(items, width, height, region, columns, magnify, filename):
    panels = []
    for name, label in items:
        panel = crop(name, width, height, region)
        if magnify != 1:
            panel = panel.resize((panel.width*magnify, panel.height*magnify), Image.Resampling.NEAREST)
        panels.append((panel, label))
    pw, ph = panels[0][0].size
    gap = 12
    label_h = 30
    rows = (len(panels)+columns-1)//columns
    canvas = Image.new("RGB", (columns*(pw+gap)+gap, rows*(ph+label_h+gap)+gap), (24,30,39))
    draw = ImageDraw.Draw(canvas)
    for i, (panel, label) in enumerate(panels):
        x = gap+(i%columns)*(pw+gap)
        y = gap+(i//columns)*(ph+label_h+gap)
        draw.text((x+3,y+3), label, font=font, fill=(230,235,242))
        canvas.paste(panel,(x,y+label_h))
    canvas.save(out / filename, quality=94, subsampling=0, optimize=True)

for w,h in [(800,600),(1280,720)]:
    size=f"{w}x{h}"
    sheet(hud_states,w,h,(658,458,782,582),4,2,f"hud-detail-{size}.jpg")
    sheet(boxes,w,h,(222,112,578,466),3,1,f"boxes-{size}.jpg")
    sheet([("guide-player", "PLAYER"), ("guide-rival", "RIVAL")],w,h,
          (222,112,578,466),2,1,f"parking-guide-{size}.jpg")
    for name in ("hud-normal","settings-infinite"):
        with Image.open(raw / f"{name}-{size}.png") as im:
            im.convert("RGB").save(out / f"{name}-{size}.jpg",quality=91,optimize=True)
