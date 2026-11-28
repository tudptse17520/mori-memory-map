"""UI20 (owner request 2026-11-05: "the app icon must match the Figma logo"): the launcher icon is the Figma logo
Brand/Logo 11:3 itself (drawable-nodpi/mori_logo.png, the image fill the app shows on Splash), not a vector redraw.

The logo is a rounded glass tile on white. The launcher draws its own mask, so the tile's own rim and the white around
it must not show: the tile's inside (inset past the rim) is kept pixel for pixel, and every pixel outside it takes the
colour of the nearest point just inside that edge, so the art runs on to the edge of the 108 dp layer. The tile maps to
the visible 72 dp (the logo's proportions are unchanged). Writes:
  app/src/main/res/drawable-nodpi/ic_launcher_art.png (432 px = 108 dp at xxxhdpi), docs/store/icon-512.png,
  and previews + edge scans under <out dir>. Needs Pillow (tool only). Usage: python -I make_logo_icon.py <repo> <out>
"""
import json, math, os, sys
from PIL import Image, ImageDraw

repo, out = sys.argv[1:3]
os.makedirs(out, exist_ok=True)
logo = Image.open(os.path.join(repo, 'app', 'src', 'main', 'res', 'drawable-nodpi', 'mori_logo.png')).convert('RGB')
px = logo.load()

# The tile on the 1254 px logo (measured: x 101-1151, y 96-1141; corner radius ~240 px; rim ~30 px).
L, T, R, B, RAD, RIM = 101, 96, 1151, 1141, 240, 34
IL, IT, IR, IB, IRAD = L + RIM, T + RIM, R - RIM, B - RIM, RAD - RIM


def inside_point(x, y):
    """The nearest point on the inset rounded rectangle (or (x, y) itself when already inside), stepped 3 px in."""
    cx = min(max(x, IL + IRAD), IR - IRAD)
    cy = min(max(y, IT + IRAD), IB - IRAD)
    dx, dy = x - cx, y - cy
    d = math.hypot(dx, dy)
    if d <= IRAD - 3:
        return x, y
    k = (IRAD - 3) / d if d else 0
    return cx + dx * k, cy + dy * k


# Layer: 108 dp = 1.5 x the 72 dp tile; sampled straight from the logo with the edge extension.
SIZE = 432
tile = R - L
scale = tile / (SIZE * 72 / 108)          # logo px per layer px
art = Image.new('RGB', (SIZE, SIZE))
ap = art.load()
ox = L - (SIZE - SIZE * 72 / 108) / 2 * scale
oy = T - (SIZE - SIZE * 72 / 108) / 2 * scale
for v in range(SIZE):
    for u in range(SIZE):
        # 2 x 2 supersampling for a clean resize.
        acc = [0, 0, 0]
        for su in (0.25, 0.75):
            for sv in (0.25, 0.75):
                x, y = ox + (u + su) * scale, oy + (v + sv) * scale
                sx, sy = inside_point(x, y)
                p = px[min(max(int(sx), 0), logo.width - 1), min(max(int(sy), 0), logo.height - 1)]
                acc[0] += p[0]; acc[1] += p[1]; acc[2] += p[2]
        ap[u, v] = (acc[0] // 4, acc[1] // 4, acc[2] // 4)
res = os.path.join(repo, 'app', 'src', 'main', 'res', 'drawable-nodpi', 'ic_launcher_art.png')
art.save(res, optimize=True)

# Store icon: the visible 72 dp at 512 px (Play applies its own corner mask).
visible = art.crop((SIZE // 6, SIZE // 6, SIZE - SIZE // 6, SIZE - SIZE // 6)).resize((512, 512), Image.LANCZOS)
visible.save(os.path.join(repo, 'docs', 'store', 'icon-512.png'), optimize=True)


def mask(kind, size):
    m = Image.new('L', (size, size), 0)
    d = ImageDraw.Draw(m)
    if kind == 'circle':
        d.ellipse((0, 0, size - 1, size - 1), fill=255)
    elif kind == 'rounded_square':
        d.rounded_rectangle((0, 0, size - 1, size - 1), radius=int(size * 14 / 72), fill=255)
    else:  # squircle |x|^5 + |y|^5 <= 1
        pts = []
        for i in range(360):
            t = 2 * math.pi * i / 360
            c, s = math.cos(t), math.sin(t)
            pts.append((size / 2 + size / 2 * (abs(c) ** 0.4) * (1 if c >= 0 else -1),
                        size / 2 + size / 2 * (abs(s) ** 0.4) * (1 if s >= 0 else -1)))
        d.polygon(pts, fill=255)
    return m


report = {'size_px': SIZE, 'visible_px': SIZE * 72 // 108, 'scans': {}}
sheet = Image.new('RGB', (3 * 300 + 40, 300 + 20), (24, 24, 28))
for i, kind in enumerate(('circle', 'squircle', 'rounded_square')):
    m = mask(kind, 288)
    shown = Image.new('RGB', (288, 288), (24, 24, 28))
    shown.paste(art.crop((72, 72, 360, 360)), (0, 0), m)
    sheet.paste(shown, (10 + i * 310, 16))
    mp, sp = m.load(), shown.load()
    band = [sp[x, y] for y in range(1, 287) for x in range(1, 287)
            if mp[x, y] > 250 and any(mp[x + dx, y + dy] < 5 for dx in (-2, 0, 2) for dy in (-2, 0, 2)
                                      if 0 <= x + dx < 288 and 0 <= y + dy < 288)]
    report['scans'][kind] = {'edge_pixels': len(band), 'white_ring_pixels': sum(1 for p in band if min(p) >= 248)}
sheet.save(os.path.join(out, 'figma-logo-icon-masks.png'))
cmp = Image.new('RGB', (2 * 520, 530), (255, 255, 255))
cmp.paste(logo.crop((L, T, R, B)).resize((512, 512)), (4, 9))
cmp.paste(visible, (524, 9))
cmp.save(os.path.join(out, 'figma-logo-vs-icon.png'))
json.dump(report, open(os.path.join(out, 'figma-logo-icon.json'), 'w'), indent=1)
print(json.dumps(report, indent=1))
