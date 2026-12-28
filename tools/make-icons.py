#!/usr/bin/env python3
"""Generate the launcher icon set and masked previews.

Motif: a 2x2 tile grid on the charcoal widget field; the
top-left tile is a calendar page (white, accent header,
date dots), the other three are app tiles. The artwork
bounds are 32..76 in the 108dp adaptive-icon canvas, so
the farthest foreground point from the centre is
sqrt(22^2 + 22^2) = 31.1dp, inside the 33dp safe-circle
radius. The script measures the rendered alpha as well
and fails if it ever leaves the safe circle.

Outputs: adaptive foreground PNGs per density, legacy
launcher PNGs (square + round), the splash icon, and
preview/icon-mask-preview.png (circle / squircle /
splash masks). Run: python3 tools/make-icons.py
"""
import math
import os
import sys

from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(
    os.path.abspath(__file__)))
RES = os.path.join(ROOT, "app/src/main/res")
BG = (25, 28, 34, 255)          # #191C22 charcoal
WHITE = (248, 250, 252, 255)
ACCENTS = [(57, 73, 171, 255),  # calendar header indigo
           (0, 137, 123, 255),  # teal tile
           (244, 81, 30, 255),  # orange tile
           (94, 53, 177, 255)]  # purple tile

# Artwork geometry in the 108dp canvas.
ORIGIN = 32.0
TILE = 20.0
GAP = 4.0
RADIUS = 4.0


def draw_tiles(draw, scale, origin=ORIGIN, tile=TILE,
               gap=GAP):
    """Draw the 2x2 motif; scale maps dp to pixels."""
    def box(x, y, w, h):
        return [x * scale, y * scale,
                (x + w) * scale, (y + h) * scale]
    r = RADIUS * scale
    x0, y0 = origin, origin
    x1, y1 = origin + tile + gap, origin + tile + gap
    # Calendar tile (top-left): white page, accent header,
    # date dots.
    draw.rounded_rectangle(box(x0, y0, tile, tile), r,
                           fill=WHITE)
    draw.rounded_rectangle(box(x0, y0, tile, 6), r,
                           fill=ACCENTS[0])
    draw.rectangle(box(x0, y0 + 3, tile, 3),
                   fill=ACCENTS[0])
    for row in range(2):
        for col in range(3):
            cx = x0 + 4.5 + col * 5.5
            cy = y0 + 10.5 + row * 5.5
            draw.ellipse(box(cx - 1.4, cy - 1.4, 2.8, 2.8),
                         fill=(95, 104, 117, 255))
    # App tiles: accent field, white glyph.
    # Top-right: circle glyph.
    draw.rounded_rectangle(box(x1, y0, tile, tile), r,
                           fill=ACCENTS[1])
    draw.ellipse(box(x1 + 5, y0 + 5, 10, 10), fill=WHITE)
    # Bottom-left: bars glyph.
    draw.rounded_rectangle(box(x0, y1, tile, tile), r,
                           fill=ACCENTS[2])
    for i in range(3):
        draw.rounded_rectangle(
            box(x0 + 4, y1 + 4.5 + i * 4.5, 12 - i * 3, 2.4),
            1.2 * scale, fill=WHITE)
    # Bottom-right: grid glyph (four dots).
    draw.rounded_rectangle(box(x1, y1, tile, tile), r,
                           fill=ACCENTS[3])
    for row in range(2):
        for col in range(2):
            cx = x1 + 6 + col * 8
            cy = y1 + 6 + row * 8
            draw.ellipse(box(cx - 2.2, cy - 2.2, 4.4, 4.4),
                         fill=WHITE)


def foreground(size):
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    draw_tiles(ImageDraw.Draw(img), size / 108.0)
    return img


def legacy(size, round_mask=False):
    img = Image.new("RGBA", (size, size), BG)
    img.alpha_composite(foreground(size))
    if round_mask:
        mask = Image.new("L", (size, size), 0)
        ImageDraw.Draw(mask).ellipse([0, 0, size, size],
                                     fill=255)
        out = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        out.paste(img, (0, 0), mask)
        return out
    return img


def measure_farthest(img):
    """Farthest opaque pixel from centre, in 108dp units."""
    size = img.width
    alpha = img.getchannel("A")
    px = alpha.load()
    far = 0.0
    for y in range(size):
        for x in range(size):
            if px[x, y] > 8:
                dx = (x + 0.5) / size * 108 - 54
                dy = (y + 0.5) / size * 108 - 54
                far = max(far, math.hypot(dx, dy))
    return far


def save(img, rel):
    path = os.path.join(RES, rel)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)
    print("wrote", rel, img.size)


def main():
    far = measure_farthest(foreground(432))
    print(f"farthest foreground point: {far:.2f}dp "
          f"(safe radius 33dp)")
    if far > 32.5:
        print("ERROR: artwork leaves the safe circle",
              file=sys.stderr)
        return 1
    for density, fg, leg in [("mdpi", 108, 48),
                             ("hdpi", 162, 72),
                             ("xhdpi", 216, 96),
                             ("xxhdpi", 324, 144),
                             ("xxxhdpi", 432, 192)]:
        save(foreground(fg),
             f"drawable-{density}/ic_launcher_foreground.png")
        save(legacy(leg), f"mipmap-{density}/ic_launcher.png")
        save(legacy(leg, True),
             f"mipmap-{density}/ic_launcher_round.png")
    # Splash: own inset artwork (tighter mask than the
    # launcher), tiles centred at 55% of the canvas.
    splash = Image.new("RGBA", (512, 512), (0, 0, 0, 0))
    scale = 512 / 108.0
    inset_origin = 54 - (TILE * 2 + GAP) / 2 * 0.82
    draw_tiles(ImageDraw.Draw(splash), scale,
               origin=inset_origin, tile=TILE * 0.82,
               gap=GAP * 0.82)
    # Charcoal rounded field behind the splash tiles so
    # they read on the white splash background.
    field = Image.new("RGBA", (512, 512), (0, 0, 0, 0))
    fd = ImageDraw.Draw(field)
    m = 512 * 0.14
    fd.rounded_rectangle([m, m, 512 - m, 512 - m],
                         512 * 0.16, fill=BG)
    field.alpha_composite(splash)
    save(field, "drawable-xxxhdpi/ic_splash.png")

    # Masked preview: circle, squircle, splash.
    cell = 288
    preview = Image.new("RGB", (cell * 3, cell),
                        (240, 240, 240))
    base = legacy(cell)
    circle = Image.new("L", (cell, cell), 0)
    ImageDraw.Draw(circle).ellipse([0, 0, cell, cell],
                                   fill=255)
    squircle = Image.new("L", (cell, cell), 0)
    ImageDraw.Draw(squircle).rounded_rectangle(
        [0, 0, cell, cell], cell * 0.28, fill=255)
    for i, mask in enumerate([circle, squircle]):
        tile = Image.new("RGBA", (cell, cell), (0, 0, 0, 0))
        tile.paste(base, (0, 0), mask)
        preview.paste(tile, (i * cell, 0), tile)
    splash_tile = field.resize((cell, cell))
    preview.paste(splash_tile, (2 * cell, 0), splash_tile)
    out = os.path.join(ROOT, "preview")
    os.makedirs(out, exist_ok=True)
    preview.save(os.path.join(out, "icon-mask-preview.png"))
    print("wrote preview/icon-mask-preview.png")
    return 0


if __name__ == "__main__":
    sys.exit(main())
