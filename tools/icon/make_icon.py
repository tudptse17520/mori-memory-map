"""UI20 Phase 3: the Mori launcher icon, rebuilt as clean vectors from the raster logo (Figma 11:3; its vector frame
11:4 has opacity 0 and no children). One geometry definition emits the Android VectorDrawables (background,
foreground, monochrome) and matching SVGs; the SVGs are rendered (resvg) for the store PNG, the 3 variants and the
mask/edge checks. Coordinates are in the 108 x 108 adaptive-icon space: the logo's rounded tile (x 101-1150,
y 96-1141 of 1254 px) maps to the visible 72 dp mask (18-90), so the logo's proportions carry over unchanged.

Needs Pillow + resvg-py (tool only, not shipped). Usage: python -I tools/icon/make_icon.py <repo> <out dir>
The out dir receives the previews and icon-report.json (keep it outside Git, e.g. evidence/).
"""
import io, json, math, os, sys
from PIL import Image
import resvg_py



def f(v):
    return ('%.2f' % v).rstrip('0').rstrip('.')


def rrect(x, y, w, h, r):
    return (f'M{f(x + r)},{f(y)} H{f(x + w - r)} A{f(r)},{f(r)} 0 0 1 {f(x + w)},{f(y + r)} V{f(y + h - r)} '
            f'A{f(r)},{f(r)} 0 0 1 {f(x + w - r)},{f(y + h)} H{f(x + r)} A{f(r)},{f(r)} 0 0 1 {f(x)},{f(y + h - r)} '
            f'V{f(y + r)} A{f(r)},{f(r)} 0 0 1 {f(x + r)},{f(y)} Z')


def circle(cx, cy, r):
    return f'M{f(cx - r)},{f(cy)} A{f(r)},{f(r)} 0 1 1 {f(cx + r)},{f(cy)} A{f(r)},{f(r)} 0 1 1 {f(cx - r)},{f(cy)} Z'


def ellipse(cx, cy, rx, ry):
    return (f'M{f(cx - rx)},{f(cy)} A{f(rx)},{f(ry)} 0 1 1 {f(cx + rx)},{f(cy)} '
            f'A{f(rx)},{f(ry)} 0 1 1 {f(cx - rx)},{f(cy)} Z')


# --- Geometry measured on the logo (px -> dp: (px - origin) * 72 / 1050 + 18) ---
CX, CY, R, TIP = 54.0, 49.6, 21.0, 76.6        # pin: head circle + tip
phi = math.acos(R / (TIP - CY))
TX = R * math.sin(phi); TY = CY + R * math.cos(phi)
ROUND = 2.6                                    # rounded tip: distance from the tip along each side


def pin_path():
    # Right tangent -> big arc over the top -> left tangent -> rounded tip (points ROUND away from the tip).
    lx, rx = CX - TX, CX + TX
    k = ROUND / math.hypot(TX, TIP - TY)
    sx, sy = TX * k, (TY - TIP) * k
    return (f'M{f(CX + sx)},{f(TIP + sy)} L{f(rx)},{f(TY)} A{f(R)},{f(R)} 0 1 0 {f(lx)},{f(TY)} '
            f'L{f(CX - sx)},{f(TIP + sy)} Q{f(CX)},{f(TIP + 0.4)} {f(CX + sx)},{f(TIP + sy)} Z')


GX, GY, GW, GH, GR = 42.8, 38.6, 22.5, 20.0, 3.4   # photo glyph
SUN = (59.4, 44.6, 2.8)


def mountains():
    yb = GY + GH + 1
    big = f'M{f(GX - 1)},{f(yb)} L{f(49.1)},{f(48.3)} Q{f(50.2)},{f(47.0)} {f(51.3)},{f(48.3)} L{f(59.5)},{f(yb)} Z'
    small = f'M{f(52.4)},{f(yb)} L{f(57.4)},{f(51.1)} Q{f(58.4)},{f(49.9)} {f(59.4)},{f(51.1)} L{f(GX + GW + 1)},{f(yb)} Z'
    return big, small


SX, SY, SA = 69.8, 35.8, 7.3                     # sparkle star centre + arm length


def star_path(cx=SX, cy=SY, a=SA, k=0.20):
    c = a * k
    return (f'M{f(cx)},{f(cy - a)} Q{f(cx + c)},{f(cy - c)} {f(cx + a)},{f(cy)} Q{f(cx + c)},{f(cy + c)} {f(cx)},{f(cy + a)} '
            f'Q{f(cx - c)},{f(cy + c)} {f(cx - a)},{f(cy)} Q{f(cx - c)},{f(cy - c)} {f(cx)},{f(cy - a)} Z')


FULL = 'M0,0 H108 V108 H0 Z'


def star_hole(gap=1.8):
    """A larger star drawn the other way round: inside FULL it cuts a gap (non-zero rule) between pin and star."""
    a, c = SA + gap, (SA + gap) * 0.32
    return (f'M{f(SX)},{f(SY - a)} Q{f(SX - c)},{f(SY - c)} {f(SX - a)},{f(SY)} Q{f(SX - c)},{f(SY + c)} {f(SX)},{f(SY + a)} '
            f'Q{f(SX + c)},{f(SY + c)} {f(SX + a)},{f(SY)} Q{f(SX + c)},{f(SY - c)} {f(SX)},{f(SY - a)} Z')


def lin(x1, y1, x2, y2, *stops):
    return {'type': 'linear', 'x1': x1, 'y1': y1, 'x2': x2, 'y2': y2, 'stops': stops}


def rad(cx, cy, r, *stops):
    return {'type': 'radial', 'cx': cx, 'cy': cy, 'r': r, 'stops': stops}


def variant(name):
    """Layers per variant: list of dicts {d, fill, clip?, even?}. Colours are #AARRGGBB."""
    big, small = mountains()
    glyph = rrect(GX, GY, GW, GH, GR)
    if name == 'A':      # closest to the logo: warm gradient with soft waves, glossy pin, gold sparkle
        bg = [
            {'d': FULL, 'fill': lin(14, 96, 94, 14, (0, '#FFF6505F'), (0.42, '#FFFE7B5E'), (0.78, '#FFFEA95E'), (1, '#FFFDC57A'))},
            {'d': 'M0,70 C22,60 40,86 62,80 C80,75 92,60 108,58 V108 H0 Z',
             'fill': lin(40, 70, 100, 100, (0, '#00FFD6A0'), (0.55, '#99FFD39A'), (1, '#CCFFE1B0'))},
            {'d': 'M0,58 C16,54 30,66 42,80 C50,90 58,100 70,108 H0 Z',
             'fill': lin(0, 60, 50, 108, (0, '#55E8404F'), (1, '#00E8404F'))},
            {'d': FULL, 'fill': rad(30, 22, 34, (0, '#AAFFF0DC'), (1, '#00FFF0DC'))},
        ]
        fg = [
            {'d': ellipse(CX, 78.6, 11.0, 2.0), 'fill': rad(CX, 78.6, 11.0, (0, '#99FFE4C8'), (1, '#00FFE4C8'))},
            {'d': pin_path(), 'fill': lin(CX, CY - R, CX, TIP, (0, '#FFFFFBF6'), (0.55, '#FFFFEDE4'), (1, '#FFFFCDBE'))},
            {'d': glyph, 'fill': lin(GX, GY, GX + GW, GY + GH, (0, '#FFFDC06E'), (0.55, '#FFFC7E57'), (1, '#FFF8565A'))},
            {'d': circle(*SUN), 'fill': '#FFFFF6E2'},
            {'d': big, 'fill': lin(50, 47, 50, GY + GH, (0, '#FFFFF4EC'), (1, '#FFFFCFC2')), 'clip': glyph},
            {'d': small, 'fill': lin(58, 50, 58, GY + GH, (0, '#FFFFEDE3'), (1, '#FFFFC6B8')), 'clip': glyph},
            {'d': star_path(), 'fill': lin(SX - SA, SY - SA, SX + SA, SY + SA, (0, '#FFFFF3A6'), (0.5, '#FFFFD54A'), (1, '#FFF5AE1F'))},
        ]
    elif name == 'B':    # flat: one gradient, no waves or gloss
        bg = [{'d': FULL, 'fill': lin(14, 96, 94, 14, (0, '#FFF6505F'), (1, '#FFFDB566'))}]
        fg = [
            {'d': pin_path(), 'fill': '#FFFFFAF5'},
            {'d': glyph, 'fill': '#FFFA6F58'},
            {'d': circle(*SUN), 'fill': '#FFFFF6E2'},
            {'d': big, 'fill': '#FFFFE6DC', 'clip': glyph},
            {'d': small, 'fill': '#FFFFD5C9', 'clip': glyph},
            {'d': star_path(), 'fill': '#FFFFC93C'},
        ]
    else:                # C, deep: solid coral with a soft centre glow, glossy pin
        bg = [
            {'d': FULL, 'fill': '#FFEE4A57'},
            {'d': FULL, 'fill': rad(54, 46, 60, (0, '#FFFF8A5C'), (1, '#00FF8A5C'))},
        ]
        fg = variant('A')[1][1:]
    return bg, fg


def mono():
    big, small = mountains()
    hole = rrect(GX, GY, GW, GH, GR)
    return [
        {'d': pin_path() + ' ' + hole, 'fill': '#FF000000', 'even': True, 'clip': FULL + ' ' + star_hole()},
        {'d': circle(*SUN), 'fill': '#FF000000'},
        {'d': big, 'fill': '#FF000000', 'clip': hole},
        {'d': small, 'fill': '#FF000000', 'clip': hole},
        {'d': star_path(), 'fill': '#FF000000'},
    ]


# --- Emitters ---
def vd(layers):
    o = ['<?xml version="1.0" encoding="utf-8"?>',
         '<!-- Generated by tools/icon/make_icon.py (Mori logo 11:3 rebuilt as vectors): edit the script, not this file. -->',
         '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
         '    xmlns:aapt="http://schemas.android.com/aapt"',
         '    android:width="108dp" android:height="108dp"',
         '    android:viewportWidth="108" android:viewportHeight="108">']

    def path(l, ind):
        attrs = f'android:pathData="{l["d"]}"'
        if l.get('even'):
            attrs += ' android:fillType="evenOdd"'
        fill = l['fill']
        if isinstance(fill, str):
            o.append(f'{ind}<path android:fillColor="{fill}" {attrs} />')
            return
        o.append(f'{ind}<path {attrs}>')
        o.append(f'{ind}    <aapt:attr name="android:fillColor">')
        if fill['type'] == 'linear':
            g = (f'android:type="linear" android:startX="{f(fill["x1"])}" android:startY="{f(fill["y1"])}" '
                 f'android:endX="{f(fill["x2"])}" android:endY="{f(fill["y2"])}"')
        else:
            g = (f'android:type="radial" android:centerX="{f(fill["cx"])}" android:centerY="{f(fill["cy"])}" '
                 f'android:gradientRadius="{f(fill["r"])}"')
        o.append(f'{ind}        <gradient {g}>')
        for off, col in fill['stops']:
            o.append(f'{ind}            <item android:offset="{f(off)}" android:color="{col}" />')
        o.append(f'{ind}        </gradient>')
        o.append(f'{ind}    </aapt:attr>')
        o.append(f'{ind}</path>')

    for l in layers:
        if l.get('clip'):
            o.append('    <group>')
            o.append(f'        <clip-path android:pathData="{l["clip"]}" />')
            path(l, '        ')
            o.append('    </group>')
        else:
            path(l, '    ')
    o.append('</vector>')
    return '\n'.join(o) + '\n'


def svg_col(c):
    a = int(c[1:3], 16) / 255
    return f'#{c[3:]}', a


def svg(layers, size=108, view=(0, 0, 108, 108), extra_defs='', mask=None):
    defs, body = [extra_defs], []
    for i, l in enumerate(layers):
        fill = l['fill']
        if isinstance(fill, str):
            col, a = svg_col(fill)
            paint = f'fill="{col}" fill-opacity="{a:.3f}"'
        else:
            st = ''.join(f'<stop offset="{off}" stop-color="{svg_col(c)[0]}" stop-opacity="{svg_col(c)[1]:.3f}"/>'
                         for off, c in fill['stops'])
            if fill['type'] == 'linear':
                defs.append(f'<linearGradient id="g{i}" gradientUnits="userSpaceOnUse" x1="{fill["x1"]}" y1="{fill["y1"]}" '
                            f'x2="{fill["x2"]}" y2="{fill["y2"]}">{st}</linearGradient>')
            else:
                defs.append(f'<radialGradient id="g{i}" gradientUnits="userSpaceOnUse" cx="{fill["cx"]}" cy="{fill["cy"]}" '
                            f'r="{fill["r"]}">{st}</radialGradient>')
            paint = f'fill="url(#g{i})"'
        rule = ' fill-rule="evenodd"' if l.get('even') else ''
        clip = ''
        if l.get('clip'):
            defs.append(f'<clipPath id="c{i}"><path d="{l["clip"]}"/></clipPath>')
            clip = f' clip-path="url(#c{i})"'
        body.append(f'<path d="{l["d"]}" {paint}{rule}{clip}/>')
    group = ''.join(body)
    if mask:
        defs.append(f'<clipPath id="mask"><path d="{mask}"/></clipPath>')
        group = f'<g clip-path="url(#mask)">{group}</g>'
    vx, vy, vw, vh = view
    return (f'<svg xmlns="http://www.w3.org/2000/svg" width="{size}" height="{size}" viewBox="{vx} {vy} {vw} {vh}">'
            f'<defs>{"".join(defs)}</defs>{group}</svg>')


def render(svg_text, size):
    return Image.open(io.BytesIO(bytes(resvg_py.svg_to_bytes(svg_string=svg_text, width=size, height=size)))).convert('RGBA')


# Launcher masks inside the visible 72 dp (18..90).
def squircle(n=5.0, steps=180):
    pts = []
    for i in range(steps):
        t = 2 * math.pi * i / steps
        c, s = math.cos(t), math.sin(t)
        x = 54 + 36 * (abs(c) ** (2 / n)) * (1 if c >= 0 else -1)
        y = 54 + 36 * (abs(s) ** (2 / n)) * (1 if s >= 0 else -1)
        pts.append(f'{f(x)},{f(y)}')
    return 'M' + ' L'.join(pts) + ' Z'


MASKS = {'circle': circle(54, 54, 36), 'squircle': squircle(), 'rounded_square': rrect(18, 18, 72, 72, 14)}
VISIBLE = (18, 18, 72, 72)

def safe_radius(img):
    """The farthest non-transparent pixel from the centre, in dp, of a 1080 px render of the 108 dp canvas."""
    px = img.load(); worst = 0.0
    for y in range(0, 1080, 2):
        for x in range(0, 1080, 2):
            if px[x, y][3] > 8:
                worst = max(worst, math.hypot(x / 10 - 54, y / 10 - 54))
    return worst


def main(repo, out):
    os.makedirs(out, exist_ok=True)
    RES = os.path.join(repo, 'app', 'src', 'main', 'res', 'drawable')
    report = {'variants': {}, 'safe_zone': {}, 'edge_scan': {}}
    for name in ('A', 'B', 'C'):
        bg, fg = variant(name)
        # Safe zone: every non-transparent foreground pixel within the 66 dp circle (radius 33 around 54,54).
        fimg = render(svg(fg), 1080)
        px = fimg.load(); worst = 0.0
        for y in range(0, 1080, 2):
            for x in range(0, 1080, 2):
                if px[x, y][3] > 8:
                    worst = max(worst, math.hypot(x / 10 - 54, y / 10 - 54))
        report['safe_zone'][name] = {'max_radius_dp': round(worst, 2), 'limit_dp': 33, 'pass': worst <= 33}
        # Background is fully opaque everywhere.
        bimg = render(svg(bg), 540)
        report['variants'][name] = {'background_min_alpha': min(a for *_, a in bimg.getdata())}
        # Preview (visible 72 dp at 512 px) and masked edge scan on light/dark launchers.
        prev = render(svg(bg + fg, 512, VISIBLE), 512)
        prev.save(os.path.join(out, f'icon-{name}-512.png'))
        scans = {}
        for mname, md in MASKS.items():
            for wall, colour in (('light', '#F4F1EC'), ('dark', '#1C1B1F')):
                size = 432
                img = render(f'<svg xmlns="http://www.w3.org/2000/svg" width="{size}" height="{size}" viewBox="18 18 72 72">'
                             f'<rect x="0" y="0" width="108" height="108" fill="{colour}"/>'
                             + svg(bg + fg, size, VISIBLE, mask=md).split('viewBox="18 18 72 72">', 1)[1], size)
                mimg = render(svg([{'d': md, 'fill': '#FF000000'}], size, VISIBLE), size)
                mp, ip = mimg.load(), img.load()
                band = []
                for y in range(1, size - 1):
                    for x in range(1, size - 1):
                        if mp[x, y][3] > 250:
                            near = any(mp[x + dx, y + dy][3] < 5 for dx in (-2, 0, 2) for dy in (-2, 0, 2)
                                       if 0 <= x + dx < size and 0 <= y + dy < size)
                            if near:
                                band.append(ip[x, y])
                white = sum(1 for p in band if p[0] >= 235 and p[1] >= 235 and p[2] >= 235)
                scans[f'{mname}/{wall}'] = {'edge_pixels': len(band), 'near_white': white}
                if name == 'A':
                    img.save(os.path.join(out, f'mask-A-{mname}-{wall}.png'))
        report['edge_scan'][name] = scans

    # Monochrome preview + safe zone.
    mimg = render(svg(mono()), 1080); px = mimg.load(); worst = 0.0
    for y in range(0, 1080, 2):
        for x in range(0, 1080, 2):
            if px[x, y][3] > 8:
                worst = max(worst, math.hypot(x / 10 - 54, y / 10 - 54))
    report['safe_zone']['monochrome'] = {'max_radius_dp': round(worst, 2), 'limit_dp': 33, 'pass': worst <= 33}
    themed = render('<svg xmlns="http://www.w3.org/2000/svg" width="432" height="432" viewBox="18 18 72 72">'
                    f'<path d="{MASKS["circle"]}" fill="#D3E3FD"/>'
                    + svg([dict(l, fill='#FF0B57D0') for l in mono()], 432).split('viewBox="0 0 108 108">', 1)[1], 432)
    themed.save(os.path.join(out, 'themed-monochrome.png'))

    # Side-by-side sheet: logo | A | B | C.
    logo = Image.open(os.path.join(repo, 'app', 'src', 'main', 'res', 'drawable-nodpi', 'mori_logo.png')).convert('RGBA')
    logo = logo.crop((101, 96, 1151, 1142)).resize((512, 512))
    sheet = Image.new('RGBA', (512 * 4 + 60, 512 + 20), '#FFFFFF')
    for i, im in enumerate([logo] + [Image.open(os.path.join(out, f'icon-{n}-512.png')) for n in 'ABC']):
        sheet.paste(im, (10 + i * 522, 10))
    sheet.save(os.path.join(out, 'compare-logo-A-B-C.png'))
    # Owner request 2026-11-05: the launcher and store icon are the Figma logo art (make_logo_icon.py). This vector
    # geometry stays the source of the monochrome (themed) icon and of the holiday icons (make_holiday_icons.py).
    open(os.path.join(RES, 'ic_launcher_monochrome.xml'), 'w', encoding='utf-8', newline='\n').write(vd(mono()))
    json.dump(report, open(os.path.join(out, 'icon-report.json'), 'w'), indent=1)
    print(json.dumps(report, indent=1))


if __name__ == '__main__':
    main(*sys.argv[1:3])
