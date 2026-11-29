"""Previews of single-colour palettes for Mori (owner request 2026-11-13: one colour instead of orange-pink, luxurious),
each on a mock of the first screen (header, filter chips, a memory card, the action button, the bottom bar with the
camera). Build tooling only (Pillow). Usage: python tools/palette/preview_palettes.py <out.png>
"""
import os
import sys
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
FONT = os.path.join(ROOT, 'app', 'src', 'main', 'res', 'font')

# name: (label, accent, deep accent, soft tint, base background, gradient light end)
PALETTES = {
    'sapphire': ('Xanh sapphire', (37, 70, 214), (22, 44, 150), (226, 233, 255), (247, 249, 255), (110, 150, 255)),
    'emerald': ('Lục bảo', (14, 122, 95), (7, 84, 64), (214, 241, 232), (246, 251, 248), (72, 196, 156)),
    'ocean': ('Xanh đại dương', (8, 120, 160), (4, 82, 112), (214, 238, 247), (245, 250, 252), (80, 190, 230)),
    'graphite': ('Đen than chì', (32, 36, 44), (12, 14, 18), (232, 233, 236), (248, 248, 249), (110, 118, 132)),
}
S = 2  # supersampling


def font(weight, size):
    return ImageFont.truetype(os.path.join(FONT, f'inter_{weight}.otf'), size * S)


def mock(key):
    label, accent, deep, soft, base, light = PALETTES[key]
    w, h = 360 * S, 740 * S
    im = Image.new('RGB', (w, h), base)
    # Two soft glows of the accent, as the calm background has.
    glow = Image.new('L', (w, h), 0)
    d = ImageDraw.Draw(glow)
    d.ellipse((-120 * S, 80 * S, 260 * S, 420 * S), fill=70)
    d.ellipse((160 * S, 420 * S, 520 * S, 820 * S), fill=55)
    glow = glow.filter(ImageFilter.GaussianBlur(60 * S))
    im = Image.composite(Image.new('RGB', (w, h), light), im, glow)
    d = ImageDraw.Draw(im, 'RGBA')

    def card(box, r=22, fill=(255, 255, 255, 235)):
        d.rounded_rectangle([v * S for v in box], radius=r * S, fill=fill, outline=(255, 255, 255, 255), width=S)

    def grad(box, r):
        x0, y0, x1, y1 = [v * S for v in box]
        g = Image.new('RGB', (x1 - x0, y1 - y0))
        gd = ImageDraw.Draw(g)
        for i in range(x1 - x0):
            t = i / max(1, x1 - x0 - 1)
            c = tuple(int(light[k] + (deep[k] - light[k]) * t) for k in range(3))
            gd.line((i, 0, i, y1 - y0), fill=c)
        m = Image.new('L', g.size, 0)
        ImageDraw.Draw(m).rounded_rectangle((0, 0, g.size[0] - 1, g.size[1] - 1), radius=r * S, fill=255)
        im.paste(g, (x0, y0), m)

    # Header.
    card((16, 46, 344, 116))
    d.ellipse([v * S for v in (30, 61, 70, 101)], fill=soft)
    d.text((84 * S, 62 * S), 'Bản đồ của bạn', font=font('bold', 17), fill=(27, 24, 33))
    d.text((84 * S, 86 * S), 'Những nơi lưu giữ bạn', font=font('regular', 12), fill=(113, 107, 120))
    d.ellipse([v * S for v in (296, 63, 330, 97)], fill=(255, 255, 255), outline=soft, width=2 * S)
    # Chips.
    x = 16
    for i, t in enumerate(['Tất cả', 'Bạn bè', 'Chuyến đi', 'Đồ ăn']):
        tw = d.textlength(t, font=font('semibold', 13)) / S + 28
        if i == 0:
            d.rounded_rectangle([x * S, 130 * S, (x + tw) * S, 164 * S], radius=17 * S, fill=accent)
            d.text(((x + 14) * S, 138 * S), t, font=font('semibold', 13), fill=(255, 255, 255))
        else:
            d.rounded_rectangle([x * S, 130 * S, (x + tw) * S, 164 * S], radius=17 * S, fill=(255, 255, 255, 230))
            d.text(((x + 14) * S, 138 * S), t, font=font('semibold', 13), fill=(60, 56, 70))
        x += tw + 8
    # A memory card with a photo stand-in and an accent tile.
    card((16, 182, 344, 420), r=26)
    ph = Image.new('RGB', (296 * S, 150 * S))
    pd = ImageDraw.Draw(ph)
    for y in range(150 * S):
        t = y / (150 * S)
        pd.line((0, y, 296 * S, y), fill=(int(170 + 60 * t), int(200 + 30 * t), int(230 - 20 * t)))
    pd.ellipse((200 * S, 24 * S, 250 * S, 74 * S), fill=(255, 244, 214))
    pd.polygon([(0, 150 * S), (110 * S, 70 * S), (210 * S, 150 * S)], fill=(92, 140, 110))
    m = Image.new('L', ph.size, 0)
    ImageDraw.Draw(m).rounded_rectangle((0, 0, ph.size[0] - 1, ph.size[1] - 1), radius=18 * S, fill=255)
    im.paste(ph, (32 * S, 198 * S), m)
    d.text((34 * S, 360 * S), 'Hoàng hôn Đà Lạt', font=font('bold', 16), fill=(27, 24, 33))
    d.text((34 * S, 384 * S), '13 Thg 11 · Phường 1, Đà Lạt', font=font('regular', 12), fill=(113, 107, 120))
    d.rounded_rectangle([290 * S, 362 * S, 326 * S, 398 * S], radius=10 * S, fill=soft)
    d.text((300 * S, 368 * S), '♥', font=font('bold', 16), fill=accent)
    # Primary button.
    grad((16, 440, 344, 492), 26)
    d.text((118 * S, 455 * S), 'Lưu ký ức', font=font('bold', 16), fill=(255, 255, 255))
    # Secondary text link and a toggle.
    d.text((16 * S, 512 * S), 'Năm 2026 của tôi', font=font('semibold', 14), fill=accent)
    d.rounded_rectangle([292 * S, 508 * S, 340 * S, 534 * S], radius=13 * S, fill=accent)
    d.ellipse([316 * S, 511 * S, 336 * S, 531 * S], fill=(255, 255, 255))
    # Bottom bar with the camera.
    card((16, 660, 344, 724), r=30)
    for i, cx in enumerate((56, 116, 244, 304)):
        col = accent if i == 0 else (150, 146, 156)
        d.ellipse([(cx - 9) * S, 683 * S, (cx + 9) * S, 701 * S], outline=col, width=2 * S)
    grad((154, 666, 206, 718), 26)
    d.ellipse([170 * S, 682 * S, 190 * S, 702 * S], outline=(255, 255, 255), width=3 * S)
    # Name.
    d.text((16 * S, 560 * S), label, font=font('bold', 22), fill=deep)
    d.text((16 * S, 592 * S), '#%02X%02X%02X' % accent, font=font('medium', 13), fill=(113, 107, 120))
    return im.resize((w // S, h // S), Image.LANCZOS)


def main():
    out = sys.argv[1]
    tiles = [mock(k) for k in PALETTES]
    sheet = Image.new('RGB', (len(tiles) * 370 + 10, 760), (232, 232, 236))
    for i, t in enumerate(tiles):
        sheet.paste(t, (10 + i * 370, 10))
    sheet.save(out)
    print('wrote', out)


if __name__ == '__main__':
    main()
