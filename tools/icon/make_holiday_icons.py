"""UI20 4c: the Mori launcher icon for each holiday. Owner request 2026-11-08: use the supplied M/heart artwork.
Every holiday icon keeps that art (drawable-nodpi/ic_launcher_art.png, made by make_owner_icon.py) as its background, and
only its foreground is the holiday: a few ornaments inside the visible mask and a round badge with the holiday's symbol
near the upper-right corner (positions from the phase 3 geometry in make_icon.py). All shapes
are original simple geometry (no third-party logos, characters or fonts) and inferred, pending the owner's review.

Needs Pillow + resvg-py (tool only, not shipped). Usage: python -I tools/icon/make_holiday_icons.py <repo> <out dir>
The out dir receives previews (512 px each, a contact sheet) and holiday-report.json; keep it outside Git.
"""
import io, json, math, os, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import make_icon as base  # noqa: E402
from make_owner_icon import mono_layers  # noqa: E402
from PIL import Image  # noqa: E402

f, lin, rad, circle, ellipse, FULL = base.f, base.lin, base.rad, base.circle, base.ellipse, base.FULL
SX, SY, SA = base.SX, base.SY, base.SA


def poly(points):
    return 'M' + ' L'.join(f'{f(x)},{f(y)}' for x, y in points) + ' Z'


def star5(cx, cy, outer, inner_ratio=0.42, turn=-90):
    pts = []
    for i in range(10):
        r = outer if i % 2 == 0 else outer * inner_ratio
        a = math.radians(turn + i * 36)
        pts.append((cx + r * math.cos(a), cy + r * math.sin(a)))
    return poly(pts)


def flower(cx, cy, r, petal, heart, petals=5, turn=-90):
    """Five round petals and a centre: hoa mai / a generic blossom."""
    layers = []
    for i in range(petals):
        a = math.radians(turn + i * 360 / petals)
        layers.append({'d': circle(cx + r * 0.52 * math.cos(a), cy + r * 0.52 * math.sin(a), r * 0.48), 'fill': petal})
    layers.append({'d': circle(cx, cy, r * 0.3), 'fill': heart})
    return layers


def heart(cx, cy, s):
    # A 24-unit heart scaled to s, centred.
    k = s / 24
    pts = [(12, 21.5), (3, 13), (1.5, 8), (4, 3), (8.5, 2.5), (12, 6), (15.5, 2.5), (20, 3), (22.5, 8), (21, 13)]
    p = [(cx + (x - 12) * k, cy + (y - 12) * k) for x, y in pts]
    return (f'M{f(p[0][0])},{f(p[0][1])} C{f(p[1][0])},{f(p[1][1])} {f(p[2][0])},{f(p[2][1])} {f(p[2][0])},{f(p[2][1])} '
            f'C{f(p[2][0])},{f(p[2][1] - 4 * k)} {f(p[3][0])},{f(p[3][1])} {f(p[4][0])},{f(p[4][1])} '
            f'C{f(p[4][0] + 2 * k)},{f(p[4][1])} {f(p[5][0] - 1 * k)},{f(p[5][1] - 1 * k)} {f(p[5][0])},{f(p[5][1])} '
            f'C{f(p[5][0] + 1 * k)},{f(p[5][1] - 1 * k)} {f(p[6][0] - 2 * k)},{f(p[6][1])} {f(p[7][0])},{f(p[7][1])} '
            f'C{f(p[7][0] + 2 * k)},{f(p[7][1])} {f(p[8][0])},{f(p[8][1] - 4 * k)} {f(p[8][0])},{f(p[8][1])} '
            f'C{f(p[8][0])},{f(p[8][1])} {f(p[9][0])},{f(p[9][1])} {f(p[0][0])},{f(p[0][1])} Z')


def rays(cx, cy, inner, outer, n, width_deg, turn=0):
    """n thin triangular rays between two radii (sunburst, firework)."""
    d = []
    for i in range(n):
        a = math.radians(turn + i * 360 / n)
        w = math.radians(width_deg) / 2
        p1 = (cx + inner * math.cos(a - w), cy + inner * math.sin(a - w))
        p2 = (cx + outer * math.cos(a), cy + outer * math.sin(a))
        p3 = (cx + inner * math.cos(a + w), cy + inner * math.sin(a + w))
        d.append(poly([p1, p2, p3]))
    return ' '.join(d)


def snowflake(cx, cy, r, colour):
    arms = []
    for i in range(6):
        a = math.radians(i * 60 - 90)
        ux, uy = math.cos(a), math.sin(a)
        px, py = -uy * r * 0.09, ux * r * 0.09
        arms.append(poly([(cx + px, cy + py), (cx + ux * r + px * 0.5, cy + uy * r + py * 0.5),
                          (cx + ux * r - px * 0.5, cy + uy * r - py * 0.5), (cx - px, cy - py)]))
        # A small V on each arm.
        bx, by = cx + ux * r * 0.6, cy + uy * r * 0.6
        for side in (-1, 1):
            b = a + side * math.radians(40)
            arms.append(poly([(bx + px * 0.6, by + py * 0.6), (bx + math.cos(b) * r * 0.32, by + math.sin(b) * r * 0.32),
                              (bx - px * 0.6, by - py * 0.6)]))
    return [{'d': ' '.join(arms), 'fill': colour}, {'d': circle(cx, cy, r * 0.14), 'fill': colour}]


def lantern(cx, cy, s):
    """A red round lantern with gold caps and tassel (Trung thu)."""
    return [
        {'d': base.rrect(cx - s * 0.18, cy - s * 0.78, s * 0.36, s * 0.16, s * 0.05), 'fill': '#FFF4B73A'},
        {'d': ellipse(cx, cy, s * 0.62, s * 0.58), 'fill': rad(cx - s * 0.2, cy - s * 0.2, s * 0.8, (0, '#FFFF6B4A'), (1, '#FFC9252E'))},
        {'d': ellipse(cx, cy, s * 0.24, s * 0.58), 'fill': '#40FFE08A'},
        {'d': base.rrect(cx - s * 0.18, cy + s * 0.56, s * 0.36, s * 0.14, s * 0.05), 'fill': '#FFF4B73A'},
        {'d': base.rrect(cx - s * 0.05, cy + s * 0.7, s * 0.1, s * 0.34, s * 0.04), 'fill': '#FFF4B73A'},
    ]


def pumpkin(cx, cy, s):
    return [
        {'d': ellipse(cx - s * 0.32, cy, s * 0.42, s * 0.52), 'fill': '#FFE8731F'},
        {'d': ellipse(cx + s * 0.32, cy, s * 0.42, s * 0.52), 'fill': '#FFE8731F'},
        {'d': ellipse(cx, cy, s * 0.42, s * 0.56), 'fill': lin(cx, cy - s * 0.5, cx, cy + s * 0.5, (0, '#FFFFA347'), (1, '#FFF07A22'))},
        {'d': base.rrect(cx - s * 0.07, cy - s * 0.78, s * 0.14, s * 0.3, s * 0.05), 'fill': '#FF4C8A3A'},
    ]


def book(cx, cy, s):
    """An open book: a warm cover behind two cream pages with a few lines and a spine (20/11)."""
    def page(sign, fill):
        return {'d': poly([(cx + sign * s, cy - s * 0.5), (cx + sign * s * 0.08, cy - s * 0.32), (cx + sign * s * 0.08, cy + s * 0.6),
                           (cx + sign * s, cy + s * 0.42)]), 'fill': fill}
    lines = ' '.join(poly([(cx + sign * s * 0.25, cy + dy), (cx + sign * s * 0.82, cy + dy - s * 0.1),
                           (cx + sign * s * 0.82, cy + dy - s * 0.1 + 0.55), (cx + sign * s * 0.25, cy + dy + 0.55)])
                     for sign in (-1, 1) for dy in (-s * 0.12, s * 0.12, s * 0.36))
    return [
        {'d': poly([(cx - s * 1.08, cy - s * 0.42), (cx, cy - s * 0.2), (cx + s * 1.08, cy - s * 0.42), (cx + s * 1.08, cy + s * 0.56),
                    (cx, cy + s * 0.78), (cx - s * 1.08, cy + s * 0.56)]), 'fill': '#FFE8603C'},
        page(-1, '#FFFFFBF2'), page(1, '#FFFFF1DC'),
        {'d': lines, 'fill': '#80C9A07A'},
        {'d': base.rrect(cx - 0.45, cy - s * 0.3, 0.9, s * 0.9, 0.45), 'fill': '#FFC9A07A'},
    ]


def circle_rev(cx, cy, r):
    """The same circle drawn the other way round: inside a FULL path it cuts a hole (non-zero rule)."""
    return f'M{f(cx - r)},{f(cy)} A{f(r)},{f(r)} 0 1 0 {f(cx + r)},{f(cy)} A{f(r)},{f(r)} 0 1 0 {f(cx - r)},{f(cy)} Z'


def dots(points, colour):
    return {'d': ' '.join(circle(x, y, r) for x, y, r in points), 'fill': colour}


# Ornaments stay within ~30 dp of the centre (inside every launcher mask) and off the pin.
HOLIDAYS = {
    'tet': {
        'emblem': '#FFC8282E',
        'ornaments': flower(31, 37, 7.5, '#FFFFC83D', '#FFE8731F') + flower(28, 66, 5, '#FFFFD666', '#FFE8731F')
            + flower(78, 71, 6, '#FFFFC83D', '#FFE8731F') + [dots([(36, 28, 0.9), (24, 52, 0.8), (84, 58, 0.9), (70, 80, 0.8)], '#CCFFE08A')],
        'symbol': flower(SX, SY, 9.5, '#FFFFD23F', '#FFE8731F'),
    },
    'christmas': {
        'emblem': '#FF1B7A55',
        'ornaments': snowflake(30, 38, 6, '#CCFFFFFF') + snowflake(79, 71, 5, '#B3FFFFFF') + snowflake(29, 67, 3.6, '#99FFFFFF')
            + [dots([(37, 27, 0.9), (24, 53, 0.8), (84, 56, 1.0), (68, 81, 0.9), (40, 80, 0.7)], '#E6FFFFFF')],
        'symbol': [{'d': star5(SX, SY, 8.6), 'fill': lin(SX - 8, SY - 8, SX + 8, SY + 8, (0, '#FFFFF3A6'), (1, '#FFF5AE1F'))}],
    },
    'valentine': {
        'emblem': '#FFE0336A',
        'ornaments': [{'d': heart(31, 37, 9), 'fill': '#59FFFFFF'}, {'d': heart(28, 67, 6), 'fill': '#40FFFFFF'},
                      {'d': heart(78, 71, 7.5), 'fill': '#4DFFFFFF'}, dots([(37, 27, 0.9), (84, 57, 0.9)], '#CCFFFFFF')],
        'symbol': [{'d': heart(SX, SY + 0.5, 16), 'fill': lin(SX - 8, SY - 8, SX + 8, SY + 8, (0, '#FFFF5C7A'), (1, '#FFD81E4F'))}],
    },
    'womens_day': {
        'emblem': '#FFC8407E',
        'ornaments': flower(31, 37, 7, '#80FFFFFF', '#B3FFE0EC') + flower(78, 71, 6, '#66FFFFFF', '#99FFE0EC')
            + [dots([(28, 66, 1.4), (37, 27, 0.9), (84, 57, 0.9)], '#B3FFFFFF')],
        'symbol': flower(SX, SY, 9.5, '#FFFF7AAE', '#FFFFD23F'),
    },
    'vietnamese_womens_day': {
        'emblem': '#FF8A4DBE',
        'ornaments': flower(31, 37, 7, '#80FFFFFF', '#B3F6E3FF') + flower(78, 71, 6, '#66FFFFFF', '#99F6E3FF')
            + [dots([(28, 66, 1.4), (37, 27, 0.9), (84, 57, 0.9)], '#B3FFFFFF')],
        'symbol': flower(SX, SY, 9.5, '#FFE07AD8', '#FFFFD23F'),
    },
    'hung_kings': {
        'emblem': '#FFA0612A',
        'ornaments': [{'d': circle(54, 50, 30), 'fill': rad(54, 50, 30, (0, '#00FFE7A8'), (0.75, '#26FFE7A8'), (1, '#00FFE7A8'))},
                      {'d': rays(54, 50, 24, 31, 16, 7), 'fill': '#40FFE7A8'}],
        'symbol': [{'d': circle(SX, SY, 4.2), 'fill': '#FFFFD23F'}, {'d': rays(SX, SY, 4.6, 9.2, 12, 14), 'fill': '#FFFFD23F'}],
    },
    'reunification': {
        'emblem': '#FFDA251D',
        'ornaments': [{'d': rays(31, 37, 2.5, 8, 10, 10), 'fill': '#B3FFD23F'}, {'d': rays(78, 71, 2, 6.5, 10, 10), 'fill': '#99FFD23F'},
                      dots([(28, 66, 1.2), (37, 27, 0.8), (84, 57, 0.9)], '#CCFFE08A')],
        'symbol': [{'d': star5(SX, SY, 9.2), 'fill': '#FFFFDD00'}],
    },
    'national_day': {
        'emblem': '#FFDA251D',
        'ornaments': [{'d': rays(31, 37, 2.5, 9, 12, 9), 'fill': '#CCFFD23F'}, {'d': rays(78, 71, 2, 7, 12, 9), 'fill': '#B3FFC2D6'},
                      {'d': rays(29, 66, 1.5, 4.5, 8, 12), 'fill': '#99FFD23F'}, dots([(37, 27, 0.8), (84, 57, 0.9)], '#CCFFE08A')],
        'symbol': [{'d': star5(SX, SY, 9.2), 'fill': '#FFFFDD00'}],
    },
    'mid_autumn': {
        'emblem': '#FF33388A',
        'ornaments': [{'d': circle(31, 36, 13), 'fill': rad(31, 36, 13, (0, '#66FFE7A0'), (1, '#00FFE7A0'))},
                      {'d': circle(31, 36, 8.5), 'fill': rad(28, 33, 10, (0, '#FFFFF4C8'), (1, '#FFFFD36B'))},
                      dots([(24, 60, 0.8), (40, 26, 0.7), (84, 57, 0.9), (76, 80, 0.8), (30, 76, 0.7)], '#E6FFF4C8')],
        'symbol': lantern(SX, SY + 0.5, 8.5),
    },
    'new_year': {
        'emblem': '#FF372A78',
        'ornaments': [{'d': rays(31, 37, 2.5, 9, 14, 8), 'fill': '#E6FFD23F'}, {'d': rays(78, 71, 2, 7.5, 14, 8), 'fill': '#CCFF7AAE'},
                      {'d': rays(29, 66, 1.5, 5, 10, 10), 'fill': '#B38AD6FF'}, dots([(37, 27, 0.8), (84, 57, 1.0), (60, 82, 0.7)], '#E6FFFFFF')],
        'symbol': [{'d': base.star_path(SX, SY, 9.2, 0.18), 'fill': lin(SX - 8, SY - 8, SX + 8, SY + 8, (0, '#FFFFF3A6'), (0.5, '#FFFFD54A'), (1, '#FFF5AE1F'))}],
    },
    'halloween': {
        'emblem': '#FF6A2F86',
        'ornaments': [{'d': circle(31, 36, 8), 'fill': '#FFFFF1CC', 'clip': FULL + ' ' + circle_rev(34.5, 33.5, 7)},
                      dots([(24, 60, 0.9), (40, 26, 0.8), (84, 57, 1.0), (76, 80, 0.9)], '#E66A2F86')],
        'symbol': pumpkin(SX, SY + 0.5, 8.5),
    },
    'teachers_day': {
        'emblem': '#FF2E8A72',
        'ornaments': flower(31, 37, 7, '#99FFFFFF', '#CCFFD23F') + flower(78, 71, 6, '#80FFFFFF', '#B3FFD23F')
            + [dots([(28, 66, 1.4), (37, 27, 0.9), (84, 57, 0.9)], '#B3FFFFFF')],
        'symbol': book(SX, SY, 8.2),
    },
}


# The badge under each symbol: cream like the logo's pin, or the holiday colour where the symbol is gold/yellow.
STRONG_DISC = {'reunification': '#FFDA251D', 'national_day': '#FFDA251D', 'hung_kings': '#FFA0612A'}
BADGE_R = 8.4


def layers_for(name):
    """(ornaments, foreground, monochrome): the ornaments sit on the background (over the art, may run to the mask);
    the foreground — badge and symbol — stays inside the 66 dp safe zone."""
    spec = HOLIDAYS[name]
    disc = STRONG_DISC.get(name, '#FFFFFBF5')
    badge = [
        {'d': circle(SX + 0.2, SY + 0.4, BADGE_R + 0.4), 'fill': rad(SX, SY + 0.8, BADGE_R + 1, (0.7, '#40B83F2E'), (1, '#00B83F2E'))},
        {'d': circle(SX, SY, BADGE_R), 'fill': disc},
        {'d': circle(SX, SY, BADGE_R) + ' ' + circle_rev(SX, SY, BADGE_R - 1.1), 'fill': '#CCFFFFFF'},
    ]
    fg = badge + spec['symbol']
    mono = mono_layers() + [dict(l, fill='#FF000000') for l in spec['symbol']]
    return spec['ornaments'], fg, mono


def emblem_xml(name):
    """The 24 dp in-app badge: the holiday colour disc and the symbol in white, centred."""
    spec = HOLIDAYS[name]
    scale = 0.82
    tx, ty = 12 - SX * scale, 12 - SY * scale
    paths = ''.join(f'<path android:fillColor="#FFFFFFFF" android:pathData="{l["d"]}" />' for l in spec['symbol'])
    return ('<?xml version="1.0" encoding="utf-8"?>\n'
            '<!-- Generated by tools/icon/make_holiday_icons.py: edit the script, not this file. -->\n'
            '<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp"'
            ' android:viewportWidth="24" android:viewportHeight="24">'
            f'<path android:fillColor="{spec["emblem"]}" android:pathData="{circle(12, 12, 12)}" />'
            f'<group android:translateX="{f(tx)}" android:translateY="{f(ty)}" android:scaleX="{scale}" android:scaleY="{scale}">'
            f'{paths}</group></vector>\n')


def main(repo, out):
    os.makedirs(out, exist_ok=True)
    res = os.path.join(repo, 'app', 'src', 'main', 'res')
    report = {}
    previews = []
    art = Image.open(os.path.join(res, 'drawable-nodpi', 'ic_launcher_art.png')).convert('RGBA')
    for name in HOLIDAYS:
        ornaments, fg, mono = layers_for(name)
        header = '<!-- Generated by tools/icon/make_holiday_icons.py: edit the script, not this file. -->'
        # The background: the owner's M/heart art, then the holiday's ornaments over it.
        open(os.path.join(res, 'drawable', f'holiday_background_{name}.xml'), 'w', encoding='utf-8', newline='\n').write(
            '<?xml version="1.0" encoding="utf-8"?>\n' + header + '\n'
            '<layer-list xmlns:android="http://schemas.android.com/apk/res/android">\n'
            '    <item android:drawable="@drawable/ic_launcher_art" />\n'
            f'    <item android:drawable="@drawable/holiday_ornaments_{name}" />\n</layer-list>\n')
        for kind, layers in (('ornaments', ornaments), ('foreground', fg), ('monochrome', mono)):
            xml = base.vd(layers).replace(
                '<!-- Generated by tools/icon/make_icon.py (Mori logo 11:3 rebuilt as vectors): edit the script, not this file. -->',
                header)
            open(os.path.join(res, 'drawable', f'holiday_{kind}_{name}.xml'), 'w', encoding='utf-8', newline='\n').write(xml)
        open(os.path.join(res, 'drawable', f'holiday_emblem_{name}.xml'), 'w', encoding='utf-8', newline='\n').write(emblem_xml(name))
        open(os.path.join(res, 'mipmap-anydpi', f'ic_launcher_{name}.xml'), 'w', encoding='utf-8', newline='\n').write(
            '<?xml version="1.0" encoding="utf-8"?>\n<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
            f'    <background android:drawable="@drawable/holiday_background_{name}" />\n'
            f'    <foreground android:drawable="@drawable/holiday_foreground_{name}" />\n'
            f'    <monochrome android:drawable="@drawable/holiday_monochrome_{name}" />\n</adaptive-icon>\n')
        fg_radius = base.safe_radius(base.render(base.svg(fg), 1080))
        mono_radius = base.safe_radius(base.render(base.svg(mono), 1080))
        composed = art.copy()
        composed.alpha_composite(base.render(base.svg(ornaments, 432), 432))
        composed.alpha_composite(base.render(base.svg(fg, 432), 432))
        visible = composed.crop((72, 72, 360, 360)).resize((512, 512), Image.LANCZOS)
        shape = Image.new('L', (512, 512), 0)
        from PIL import ImageDraw
        ImageDraw.Draw(shape).rounded_rectangle((0, 0, 511, 511), radius=150, fill=255)
        preview = Image.new('RGBA', (512, 512), (0, 0, 0, 0))
        preview.paste(visible, (0, 0), shape)
        preview.save(os.path.join(out, f'holiday-{name}.png'))
        previews.append(preview)
        report[name] = {'foreground_max_radius_dp': round(fg_radius, 2), 'monochrome_max_radius_dp': round(mono_radius, 2),
                        'safe': fg_radius <= 33 and mono_radius <= 33, 'background': 'ic_launcher_art (owner M/heart) + ornaments'}
    cols = 4
    sheet = Image.new('RGBA', (cols * 268, ((len(previews) + cols - 1) // cols) * 268), '#F4F1EC')
    for i, im in enumerate(previews):
        sheet.paste(im.resize((256, 256)), (6 + (i % cols) * 268, 6 + (i // cols) * 268), im.resize((256, 256)))
    sheet.save(os.path.join(out, 'holiday-sheet.png'))
    json.dump(report, open(os.path.join(out, 'holiday-report.json'), 'w'), indent=1)
    print(json.dumps(report, indent=1))


if __name__ == '__main__':
    main(*sys.argv[1:3])
