"""Superseded by make_plus_gold_icon.py (owner chose the gold edition of the logo, 2026-11-13). Kept for its path
helpers and the palette comparison sheet; it writes to the app only with --write.

The first Mori+ launcher icon (owner request 2026-11-13: when upgraded, the logo turns premium, "wow").

The same M and heart as the owner's artwork (paths from make_owner_icon.py), redrawn in gold glass with a rose-gold
heart over a deep night-violet sky with a soft aurora, a few stars and a four-point sparkle: the Mori+ look. Writes the
adaptive icon's art layer (432 px = 108 dp) and a preview. Pillow is build tooling only.
Usage: python -I tools/icon/make_plus_icon.py <repo> <preview dir>
"""
import math
import os
import random
import re
import sys
from PIL import Image, ImageChops, ImageDraw, ImageFilter

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from make_owner_icon import HEART_PATH, M_PATH, mask  # noqa: E402

SIZE = 432
SS = 3  # supersampling for smooth edges

# Colour schemes (owner 2026-11-13: not violet; more luxurious). bg: centre, rim; veils: aurora colours (may be empty);
# m: top, middle, bottom of the gold; band: the metallic reflection; heart: top, bottom; glow: M glow, heart glow.
PALETTES = {
    'onyx': dict(bg=((52, 44, 38), (6, 5, 5)), veils=[(255, 196, 110)], veil_alpha=0.22, stars=(255, 236, 200),
                 m=((255, 247, 222), (226, 184, 104), (140, 96, 40)), band=(255, 240, 200), heart=((255, 226, 214), (196, 112, 98)),
                 glow=((255, 200, 120), (255, 150, 140))),
    'emerald': dict(bg=((22, 92, 70), (2, 22, 16)), veils=[(90, 230, 190), (255, 210, 120)], veil_alpha=0.3, stars=(235, 255, 240),
                    m=((255, 248, 220), (232, 186, 96), (150, 100, 34)), band=(255, 240, 196), heart=((255, 228, 220), (212, 116, 110)),
                    glow=((255, 206, 120), (255, 160, 150))),
    'midnight': dict(bg=((34, 54, 110), (4, 8, 24)), veils=[(110, 170, 255), (255, 210, 130)], veil_alpha=0.28, stars=(235, 242, 255),
                     m=((255, 248, 222), (234, 190, 102), (150, 100, 36)), band=(255, 242, 204), heart=((255, 226, 230), (214, 108, 134)),
                     glow=((255, 206, 124), (255, 150, 170))),
    'rosegold': dict(bg=((58, 40, 40), (8, 5, 6)), veils=[(255, 170, 150)], veil_alpha=0.24, stars=(255, 232, 222),
                     m=((255, 236, 226), (232, 164, 140), (150, 82, 66)), band=(255, 236, 226), heart=((255, 246, 222), (226, 178, 96)),
                     glow=((255, 176, 150), (255, 214, 140))),
    'violet': dict(bg=((88, 42, 150), (12, 8, 34)), veils=[(60, 220, 200), (220, 80, 200)], veil_alpha=0.55, stars=(255, 245, 220),
                   m=((255, 248, 214), (232, 178, 66), (150, 92, 24)), band=(255, 238, 180), heart=((255, 222, 232), (214, 96, 136)),
                   glow=((255, 196, 92), (255, 120, 160))),
}
BIG = SIZE * SS


def path_points(path, steps=24):
    """Flattens an SVG path of M, C, L and Z (absolute) into polygon points in 1254-unit art space."""
    tokens = re.findall(r'[MCLZ]|-?\d+(?:\.\d+)?', path)
    pts, i, cur, cmd = [], 0, (0.0, 0.0), None
    while i < len(tokens):
        t = tokens[i]
        if t in 'MCLZ':
            cmd = t
            i += 1
            if cmd == 'Z':
                continue
        if cmd == 'M' or cmd == 'L':
            cur = (float(tokens[i]), float(tokens[i + 1]))
            pts.append(cur)
            i += 2
        elif cmd == 'C':
            c1 = (float(tokens[i]), float(tokens[i + 1]))
            c2 = (float(tokens[i + 2]), float(tokens[i + 3]))
            end = (float(tokens[i + 4]), float(tokens[i + 5]))
            for k in range(1, steps + 1):
                u = k / steps
                a = (1 - u) ** 3
                b = 3 * (1 - u) ** 2 * u
                c = 3 * (1 - u) * u * u
                d = u ** 3
                pts.append((a * cur[0] + b * c1[0] + c * c2[0] + d * end[0], a * cur[1] + b * c1[1] + c * c2[1] + d * end[1]))
            cur = end
            i += 6
    return pts


def to_px(points, scale=1.0, centre=(619, 590)):
    """Art space → supersampled icon pixels: the owner icon's 72/1254 dp per unit, offset 18 dp, 4 px per dp."""
    out = []
    for x, y in points:
        x = centre[0] + (x - centre[0]) * scale
        y = centre[1] + (y - centre[1]) * scale
        out.append(((18 + x * 72 / 1254) * 4 * SS, (18 + y * 72 / 1254) * 4 * SS))
    return out


def shape_mask(points):
    m = Image.new('L', (BIG, BIG), 0)
    ImageDraw.Draw(m).polygon(points, fill=255)
    return m


def vertical(top, bottom, size=BIG, mid=None):
    g = Image.new('RGB', (1, size))
    for y in range(size):
        t = y / (size - 1)
        if mid is not None:
            a, b, tt = (top, mid, t * 2) if t < 0.5 else (mid, bottom, (t - 0.5) * 2)
        else:
            a, b, tt = top, bottom, t
        g.putpixel((0, y), tuple(int(a[k] + (b[k] - a[k]) * tt) for k in range(3)))
    return g.resize((size, size))


def radial(centre, radius, inner, outer, size=BIG):
    g = Image.new('RGB', (size, size))
    px = g.load()
    for y in range(0, size, 2):
        for x in range(0, size, 2):
            d = min(1.0, math.hypot(x - centre[0], y - centre[1]) / radius)
            d = d * d * (3 - 2 * d)
            c = tuple(int(inner[k] + (outer[k] - inner[k]) * d) for k in range(3))
            px[x, y] = c
            if x + 1 < size: px[x + 1, y] = c
            if y + 1 < size:
                px[x, y + 1] = c
                if x + 1 < size: px[x + 1, y + 1] = c
    return g


def glow(m, radius, colour, strength=1.0):
    blurred = m.filter(ImageFilter.GaussianBlur(radius * SS))
    if strength != 1.0:
        blurred = blurred.point(lambda v: min(255, int(v * strength)))
    layer = Image.new('RGBA', (BIG, BIG), colour + (0,))
    layer.putalpha(blurred)
    return layer


def sparkle(draw_on, cx, cy, r, colour=(255, 248, 225)):
    """A four-point star with a soft halo."""
    star = Image.new('L', (BIG, BIG), 0)
    d = ImageDraw.Draw(star)
    pts = []
    for k in range(8):
        a = math.pi / 4 * k - math.pi / 2
        rr = r if k % 2 == 0 else r * 0.18
        pts.append((cx + math.cos(a) * rr, cy + math.sin(a) * rr))
    d.polygon(pts, fill=255)
    draw_on.alpha_composite(glow(star, 6, (255, 214, 120), 1.6))
    layer = Image.new('RGBA', (BIG, BIG), colour + (0,))
    layer.putalpha(star)
    draw_on.alpha_composite(layer)


def build(name='onyx'):
    pal = PALETTES[name]
    random.seed(13)
    # The night sky: violet in the middle, near black at the rim.
    art = radial((BIG * 0.5, BIG * 0.46), BIG * 0.74, pal['bg'][0], pal['bg'][1]).convert('RGBA')
    # A soft aurora: teal and magenta veils, heavily blurred.
    aurora = Image.new('L', (BIG, BIG), 0)
    ad = ImageDraw.Draw(aurora)
    for k in range(3):
        y0 = BIG * (0.18 + 0.08 * k)
        pts = [(x, y0 + math.sin(x / BIG * math.pi * 2 + k) * BIG * 0.05) for x in range(0, BIG + 1, BIG // 40)]
        ad.line(pts, fill=150 - 30 * k, width=int(BIG * 0.07))
    for i, colour in enumerate(pal['veils']):
        veil = Image.new('RGBA', (BIG, BIG), colour + (0,))
        veil.putalpha(ImageChops.offset(aurora, 0, int(BIG * 0.05 * i)).filter(ImageFilter.GaussianBlur(28 * SS))
                      .point(lambda v: int(v * pal['veil_alpha'])))
        art.alpha_composite(veil)
    # Stars.
    sd = ImageDraw.Draw(art)
    for _ in range(70):
        x, y = random.random() * BIG, random.random() * BIG
        r = random.choice((1, 1, 1.5, 2)) * SS
        a = random.randint(90, 230)
        sd.ellipse((x - r, y - r, x + r, y + r), fill=pal['stars'] + (a,))

    m = shape_mask(to_px(path_points(M_PATH)))
    heart = shape_mask(to_px(path_points(HEART_PATH)))
    # The heart sits in a small gap cut from the M, as in the owner's artwork.
    gap = shape_mask(to_px(path_points(HEART_PATH), 1.12, centre=(619, 698))).filter(ImageFilter.MaxFilter(3))
    m = ImageChops.subtract(m, gap)

    # Outer glows: gold round the M, rose round the heart.
    art.alpha_composite(glow(m, 18, pal['glow'][0], 1.1))
    art.alpha_composite(glow(heart, 14, pal['glow'][1], 1.2))

    # Gold glass: a bright top fading to deep amber, a white sheen on the upper half, a darker rim inside the edge.
    gold = vertical(pal['m'][0], pal['m'][2], mid=pal['m'][1]).convert('RGBA')
    # A metallic reflection band low on the letter, as polished gold catches the light twice.
    band = Image.new('L', (BIG, BIG), 0)
    ImageDraw.Draw(band).rectangle((0, BIG * 0.555, BIG, BIG * 0.585), fill=170)
    band = band.filter(ImageFilter.GaussianBlur(5 * SS))
    gold = Image.composite(Image.new('RGBA', (BIG, BIG), pal['band'] + (255,)), gold, band)
    gold.putalpha(m)
    art.alpha_composite(gold)
    rim = ImageChops.subtract(m, m.filter(ImageFilter.MinFilter(9)))
    rim_layer = Image.new('RGBA', (BIG, BIG), (120, 70, 10, 0))
    rim_layer.putalpha(rim.point(lambda v: int(v * 0.45)))
    art.alpha_composite(rim_layer)
    sheen = Image.new('L', (BIG, BIG), 0)
    ImageDraw.Draw(sheen).rectangle((0, 0, BIG, BIG * 0.47), fill=110)
    sheen = ImageChops.multiply(sheen.filter(ImageFilter.GaussianBlur(10 * SS)), m.filter(ImageFilter.MinFilter(11)))
    sheen_layer = Image.new('RGBA', (BIG, BIG), (255, 255, 255, 0))
    sheen_layer.putalpha(sheen)
    art.alpha_composite(sheen_layer)

    rose = vertical(pal['heart'][0], pal['heart'][1]).convert('RGBA')
    rose.putalpha(heart)
    art.alpha_composite(rose)
    hs = ImageChops.multiply(Image.new('L', (BIG, BIG), 0).point(lambda v: 0), heart)
    ImageDraw.Draw(hs).ellipse((BIG * 0.43, BIG * 0.47, BIG * 0.5, BIG * 0.52), fill=150)
    hs = ImageChops.multiply(hs.filter(ImageFilter.GaussianBlur(4 * SS)), heart)
    hs_layer = Image.new('RGBA', (BIG, BIG), (255, 255, 255, 0))
    hs_layer.putalpha(hs)
    art.alpha_composite(hs_layer)

    # The Mori+ sparkle, top right of the M, and a small one bottom left.
    sparkle(art, BIG * 0.68, BIG * 0.315, BIG * 0.07)
    sparkle(art, BIG * 0.315, BIG * 0.69, BIG * 0.03)
    return art.resize((SIZE, SIZE), Image.LANCZOS)


def main():
    repo = sys.argv[1]
    preview_dir = sys.argv[2] if len(sys.argv) > 2 else None
    name = sys.argv[3] if len(sys.argv) > 3 else 'onyx'
    if name == 'compare':
        # One sheet of every palette (squircle), for the owner to choose; nothing is written to the app.
        tiles = []
        for key in PALETTES:
            art = build(key).convert('RGB')
            crop = art.crop((SIZE * 18 // 108, SIZE * 18 // 108, SIZE * 90 // 108, SIZE * 90 // 108)).resize((260, 260), Image.LANCZOS)
            tiles.append((key, crop))
        sheet = Image.new('RGB', (280 * len(tiles) + 20, 300), (245, 244, 240))
        for i, (key, crop) in enumerate(tiles):
            sheet.paste(crop, (20 + i * 280, 20), mask('squircle', 260))
        sheet.save(os.path.join(preview_dir, 'plus-icon-compare.png'))
        print('compare', [k for k, _ in tiles])
        return
    art = build(name).convert('RGB')
    if '--write' in sys.argv:
        out = os.path.join(repo, 'app', 'src', 'main', 'res', 'drawable-nodpi', 'ic_launcher_plus_art.png')
        art.save(out, optimize=True)
        print('wrote', out, os.path.getsize(out))
    if preview_dir:
        os.makedirs(preview_dir, exist_ok=True)
        # The art as launchers cut it: circle, squircle, rounded square (inner 72/108 of the layer shows... the whole
        # layer is cropped to the mask after the launcher's own inset; here the 108 dp layer, cropped at 72 dp's edge).
        crop = art.crop((SIZE * 18 // 108, SIZE * 18 // 108, SIZE * 90 // 108, SIZE * 90 // 108)).resize((288, 288), Image.LANCZOS)
        sheet = Image.new('RGB', (288 * 3 + 40, 328), (240, 240, 244))
        for k, kind in enumerate(('circle', 'squircle', 'rounded_square')):
            sheet.paste(crop, (10 + k * 298, 20), mask(kind, 288))
        sheet.save(os.path.join(preview_dir, 'plus-icon-preview.png'))
        print('preview', os.path.join(preview_dir, 'plus-icon-preview.png'))


if __name__ == '__main__':
    main()
