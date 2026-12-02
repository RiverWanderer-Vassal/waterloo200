#!/usr/bin/env python3
"""Placeholder art so the template builds and tests before any real art exists.

Usage: art.py <images out dir> [assets dir]
For each picture the build needs, a file of the same name in assets/ (committed, your own or permitted
art) wins; otherwise a plain placeholder is drawn here. Replace placeholders by dropping real files into
assets/ (or point ART_DIR at a folder outside git for art you may not commit, such as publisher scans).
"""
import os
import shutil
import sys

from PIL import Image, ImageDraw, ImageFont

sys.path.insert(0, os.path.dirname(__file__))
import layout as L  # noqa: E402  (sizes and positions shared with build.py)


def font(size):
    for f in ('DejaVuSans-Bold.ttf', '/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf',
              '/System/Library/Fonts/Supplemental/Arial Bold.ttf', 'arialbd.ttf'):
        try:
            return ImageFont.truetype(f, size)
        except OSError:
            pass
    return ImageFont.load_default()


def centred(d, box, text, size, fill):
    f = font(size)
    l, t, r, b = d.textbbox((0, 0), text, font=f)
    x = (box[0] + box[2] - (r - l)) / 2 - l
    y = (box[1] + box[3] - (b - t)) / 2 - t
    d.text((x, y), text, font=f, fill=fill)


def board(path):
    im = Image.new('RGB', (L.BOARD_W, L.BOARD_H), (226, 214, 180))
    d = ImageDraw.Draw(im)
    for c in range(L.COLS):
        for r in range(L.ROWS):
            x0, y0 = L.GRID_X0 + c * L.CELL, L.GRID_Y0 + r * L.CELL
            fill = (200, 190, 150) if (c + r) % 2 else (214, 204, 166)
            d.rectangle([x0, y0, x0 + L.CELL, y0 + L.CELL], fill=fill, outline=(120, 110, 80), width=2)
            d.text((x0 + 6, y0 + 4), f'{chr(65 + c)}{r + 1}', fill=(110, 100, 70), font=font(14))
    for key, (title, (x0, y0, x1, y1)) in L.BOXES.items():
        d.rectangle([x0, y0, x1, y1], fill=(240, 232, 205), outline=(90, 80, 60), width=3)
        centred(d, (x0, y0, x1, y0 + 40), title, 22, (60, 50, 40))
    im.save(path, quality=92)


def counter(path, side, label, reduced=False):
    s = L.COUNTER
    rgb = L.SIDE_COLOURS[side]
    im = Image.new('RGBA', (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    fill = tuple(int(v * 0.65 + 255 * 0.35) for v in rgb) if reduced else rgb
    d.rounded_rectangle([1, 1, s - 2, s - 2], radius=8, fill=fill + (255,), outline=(20, 20, 20, 255), width=3)
    centred(d, (0, 4, s, s * 0.6), label, 17, (255, 255, 255, 255))
    centred(d, (0, s * 0.55, s, s - 4), 'reduced' if reduced else 'full', 12, (255, 255, 255, 230))
    im.save(path)


def icon(path, glyph):
    n = 96  # drawn at 4x, saved at 24 px
    im = Image.new('RGBA', (n, n), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    ink = (43, 58, 85, 255)
    if glyph == 'die':
        d.rounded_rectangle([10, 10, 86, 86], radius=14, fill=(250, 250, 245, 255), outline=ink, width=7)
        for px, py in ((30, 30), (48, 48), (66, 66)):
            d.ellipse([px - 8, py - 8, px + 8, py + 8], fill=ink)
    elif glyph == 'turn':
        d.arc([12, 12, 84, 84], 30, 330, fill=ink, width=10)
        d.polygon([(76, 20), (92, 44), (64, 44)], fill=ink)
    elif glyph == 'notes':
        d.rectangle([20, 8, 76, 88], fill=(250, 250, 245, 255), outline=ink, width=6)
        for y in (30, 48, 66):
            d.line([32, y, 64, y], fill=ink, width=6)
    else:
        centred(d, (0, 0, n, n), glyph, 60, ink)
    im.resize((24, 24), Image.LANCZOS).save(path)


def about(path, title):
    im = Image.new('RGB', (480, 320), (43, 58, 85))
    d = ImageDraw.Draw(im)
    centred(d, (0, 80, 480, 180), title, 34, (246, 239, 220))
    centred(d, (0, 190, 480, 240), 'placeholder about image: replace with assets/about.png', 14, (200, 200, 210))
    im.save(path)


def main(out, assets=None, title='Module'):
    os.makedirs(out, exist_ok=True)
    srcs = [a for a in (os.environ.get('ART_DIR'), assets) if a and os.path.isdir(a)]

    def have(name):
        for s in srcs:
            p = os.path.join(s, name)
            if os.path.exists(p):
                shutil.copy(p, os.path.join(out, name))
                return True
        return False

    if not have(L.BOARD_IMAGE):
        board(os.path.join(out, L.BOARD_IMAGE))
    for side, units in L.UNITS.items():
        for u in units:
            for red in (False, True):
                f = L.counter_image(side, u, red)
                if not have(f):
                    counter(os.path.join(out, f), side, u, red)
    for f, g in L.ICONS.items():
        if not have(f):
            icon(os.path.join(out, f), g)
    if not have(L.ABOUT_IMAGE):
        about(os.path.join(out, L.ABOUT_IMAGE), title)


if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2] if len(sys.argv) > 2 else None)
