"""Mori's two colour editions of the owner's logo (owner requests 2026-11-13): sapphire for Mori, gold for Mori+.

Both start from the owner's artwork (tools/icon/mori_owner_art.png, never changed): the glass M and heart are lifted off
its warm background (what is brighter than its surroundings, plus the logo's own outline for an even frosted body) and
set on deep, glossy metal-like leaf in the edition's colour, with a soft shadow, a breath of rose in the heart and a
diagonal sheen. Writes, per edition, the adaptive icon's art layer (432 px, the artwork in the 72 dp middle, edges
continued like make_owner_icon.py) and the in-app logo (512 px); the sapphire one is also the store icon.
Usage: python tools/icon/make_edition_icons.py <repo> [<preview dir>]
"""
import math
import os
import sys
from PIL import Image, ImageChops, ImageDraw, ImageFilter

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from make_owner_icon import HEART_PATH, M_PATH, mask  # noqa: E402
from make_plus_icon import path_points  # noqa: E402

N = 1024  # working size of the full artwork

EDITIONS = {
    # Polished sapphire: light and deep blue bands crossing diagonally.
    'sapphire': dict(foil=[(0.0, (170, 192, 255)), (0.2, (64, 98, 236)), (0.38, (140, 166, 255)), (0.56, (30, 54, 178)),
                           (0.74, (78, 108, 240)), (0.9, (20, 36, 132)), (1.0, (12, 24, 98))],
                     glass=(248, 251, 255), halo=(200, 216, 255), shade=(8, 16, 70), rose=(255, 184, 200)),
    # Deep, glossy gold leaf.
    'gold': dict(foil=[(0.0, (255, 230, 160)), (0.2, (222, 164, 58)), (0.38, (252, 216, 130)), (0.56, (176, 116, 30)),
                       (0.74, (232, 176, 74)), (0.9, (150, 96, 22)), (1.0, (120, 74, 16))],
                 glass=(255, 251, 238), halo=(255, 236, 176), shade=(96, 58, 12), rose=(248, 176, 164)),
}


def band(stops, t):
    for (a, ca), (b, cb) in zip(stops, stops[1:]):
        if t <= b:
            u = (t - a) / (b - a)
            u = u * u * (3 - 2 * u)
            return tuple(ca[k] + (cb[k] - ca[k]) * u for k in range(3))
    return stops[-1][1]


def edition(src, name):
    e = EDITIONS[name]
    lum = src.convert('L')
    bg = Image.new('RGB', (N, N))
    p = bg.load()
    for y in range(N):
        for x in range(N):
            c = band(e['foil'], min(1.0, max(0.0, (x * 0.8 + y * 1.2) / (2 * N - 2))))
            rim = min(1.0, math.hypot(x - N / 2, y - N / 2) / (N * 0.72))
            k = 1.0 - 0.28 * rim ** 2.2
            p[x, y] = tuple(min(255, int(c[i] * k)) for i in range(3))
    s = N / 432.0
    local = ImageChops.subtract(lum, lum.filter(ImageFilter.GaussianBlur(34 * s)))
    glass = local.point(lambda v: min(255, int(v * 5.4)))
    core = lum.point(lambda v: max(0, min(255, (v - 186) * 5)))
    glass = ImageChops.lighter(glass, core).filter(ImageFilter.GaussianBlur(0.6 * s))
    body = Image.new('L', (N * 2, N * 2), 0)
    def px(points):
        return [(x / 1254 * N * 2, y / 1254 * N * 2) for x, y in points]
    ImageDraw.Draw(body).polygon(px(path_points(M_PATH)), fill=255)
    ImageDraw.Draw(body).polygon(px(path_points(HEART_PATH)), fill=255)
    body = body.resize((N, N), Image.LANCZOS).filter(ImageFilter.GaussianBlur(1.2 * s))
    glass = ImageChops.lighter(glass, body.point(lambda v: int(v * 0.5)))
    shade = ImageChops.offset(glass, 0, int(7 * s)).filter(ImageFilter.GaussianBlur(9 * s)).point(lambda v: int(v * 0.42))
    bg = Image.composite(Image.new('RGB', (N, N), e['shade']), bg, shade)
    out = Image.composite(Image.new('RGB', (N, N), e['halo']), bg, glass.filter(ImageFilter.GaussianBlur(10 * s)).point(lambda v: int(v * 0.55)))
    out = Image.composite(Image.new('RGB', (N, N), e['glass']), out, glass.point(lambda v: int(v * 0.92)))
    sr, sg, _ = src.split()
    pink = ImageChops.subtract(sr, sg).point(lambda v: max(0, min(255, (v - 70) * 3)))
    centre = Image.new('L', (N, N), 0)
    ImageDraw.Draw(centre).ellipse((N * 0.39, N * 0.43, N * 0.61, N * 0.63), fill=255)
    pink = ImageChops.multiply(pink, centre.filter(ImageFilter.GaussianBlur(8 * s)))
    out = Image.composite(Image.blend(out, Image.new('RGB', (N, N), e['rose']), 0.4), out, pink)
    sheen = Image.new('L', (N, N), 0)
    d = ImageDraw.Draw(sheen)
    for k in range(N * 2):
        x = k - N * 0.5
        v = math.exp(-((x - N * 0.5) / (N * 0.06)) ** 2) * 80
        d.line((x, 0, x - N, N), fill=int(v))
    return Image.composite(Image.new('RGB', (N, N), (255, 252, 240)), out, sheen.filter(ImageFilter.GaussianBlur(8 * s)))


def launcher_layer(full):
    """The artwork in the 72 dp middle of the 108 dp layer, its edge pixels continued outwards (as make_owner_icon.py)."""
    visible = full.resize((288, 288), Image.LANCZOS)
    art = Image.new('RGB', (432, 432))
    vp = visible.load()
    ap = art.load()
    for y in range(432):
        for x in range(432):
            ap[x, y] = vp[min(max(x - 72, 0), 287), min(max(y - 72, 0), 287)]
    return art, visible


def main():
    repo = sys.argv[1]
    preview = sys.argv[2] if len(sys.argv) > 2 else None
    res = os.path.join(repo, 'app', 'src', 'main', 'res', 'drawable-nodpi')
    src = Image.open(os.path.join(repo, 'tools', 'icon', 'mori_owner_art.png')).convert('RGB').resize((N, N), Image.LANCZOS)
    shown = []
    for name, art_name, logo_name in (('sapphire', 'ic_launcher_art.png', 'mori_logo.png'),
                                      ('gold', 'ic_launcher_plus_art.png', 'mori_logo_plus.png')):
        full = edition(src, name)
        art, visible = launcher_layer(full)
        art.save(os.path.join(res, art_name), optimize=True)
        full.resize((512, 512), Image.LANCZOS).save(os.path.join(res, logo_name), optimize=True)
        if name == 'sapphire':
            full.resize((512, 512), Image.LANCZOS).save(os.path.join(repo, 'docs', 'store', 'icon-512.png'), optimize=True)
        shown.append(visible)
        print('wrote', name)
    if preview:
        os.makedirs(preview, exist_ok=True)
        owner = src.resize((288, 288), Image.LANCZOS)
        sheet = Image.new('RGB', (20 + 308 * 3, 328), (240, 240, 244))
        for i, img in enumerate([owner] + shown):
            sheet.paste(img, (20 + i * 308, 20), mask('squircle', 288))
        sheet.save(os.path.join(preview, 'editions.png'))
        print('preview', os.path.join(preview, 'editions.png'))


if __name__ == '__main__':
    main()
