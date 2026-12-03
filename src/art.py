#!/usr/bin/env python3
"""Pictures for the module.

Usage: art.py <images out dir> [assets dir]
The publisher's art (the mapboard, the block stickers, the player aids) is not in git: build with
ART_DIR pointing at a folder of it (art-private/ by default). Each file there is copied as it is, never
re-encoded or resized. Without it, plain placeholders are drawn from the game data so the module still
builds and tests (on GitHub, for example).

Always drawn here (our own art): the block backs, the "concealed" overlay, the Area control cubes, the
pools board and the toolbar icons.
"""
import os
import shutil
import sys

from PIL import Image, ImageDraw, ImageFont

sys.path.insert(0, os.path.dirname(__file__))
import layout as L  # noqa: E402


def font(size, bold=True):
    names = ('DejaVuSans-Bold.ttf', '/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf',
             '/System/Library/Fonts/Supplemental/Arial Bold.ttf', 'arialbd.ttf') if bold else (
             'DejaVuSans.ttf', '/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf',
             '/System/Library/Fonts/Supplemental/Arial.ttf', 'arial.ttf')
    for f in names:
        try:
            return ImageFont.truetype(f, size)
        except OSError:
            pass
    return ImageFont.load_default()


def wrap(d, text, f, width):
    """Split text into lines that fit width (wrap, never truncate)."""
    lines, cur = [], ''
    for w in text.split():
        t = (cur + ' ' + w).strip()
        if d.textlength(t, font=f) <= width or not cur:
            cur = t
        else:
            lines.append(cur)
            cur = w
    if cur:
        lines.append(cur)
    return lines


def centred(d, box, text, size, fill, bold=True):
    f = font(size, bold)
    lines = wrap(d, text, f, box[2] - box[0] - 4)
    lh = size + 3
    y = (box[1] + box[3] - lh * len(lines)) / 2
    for ln in lines:
        w = d.textlength(ln, font=f)
        d.text(((box[0] + box[2] - w) / 2, y), ln, font=f, fill=fill)
        y += lh


# ------------------------------------------------------------------ our own art

def block_back(path, rgb):
    s = L.BLOCK
    im = Image.new('RGBA', (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rounded_rectangle([1, 1, s - 2, s - 2], radius=7, fill=rgb + (255,), outline=(15, 15, 15, 255), width=2)
    hi = tuple(min(255, v + 45) for v in rgb)
    d.rounded_rectangle([6, 6, s - 7, s - 7], radius=5, outline=hi + (255,), width=2)
    im.save(path)


def masked_overlay(path):
    """What the owner sees on his own concealed block: the sticker with a dark frame and an eye-slash corner."""
    s = L.BLOCK
    im = Image.new('RGBA', (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rounded_rectangle([0, 0, s - 1, s - 1], radius=6, outline=(20, 20, 20, 255), width=5)
    d.polygon([(s - 26, 0), (s - 1, 0), (s - 1, 25)], fill=(20, 20, 20, 235))
    im.save(path)


def cube(path, rgb, s=None):
    s = s or L.CUBE
    im = Image.new('RGBA', (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rounded_rectangle([2, 2, s - 3, s - 3], radius=4, fill=rgb + (255,), outline=(240, 240, 240, 255), width=2)
    im.save(path)


def table(out):
    """The board and the table beside it as one picture (Mark, 3 Dec 2026: "no separate window"): the board's pixels
    copied unchanged into a lossless PNG, the table to its right with the Reserve Pools, the armies not yet deployed,
    the Prussian losses and the reminders. The board image itself is then not needed in the module."""
    board = os.path.join(out, L.BOARD_IMAGE)
    with Image.open(board) as b:              # a JPEG or a lossless PNG, by its content
        assert b.size == (L.BOARD_W, L.BOARD_H), f'the board is {b.size}, not {(L.BOARD_W, L.BOARD_H)}'
        im = Image.new('RGB', (L.TABLE_W, L.TABLE_H), L.TABLE_RGB)
        im.paste(b.convert('RGB'), (0, 0))
    d = ImageDraw.Draw(im)
    for key, (title, (x0, y0, x1, y1)) in L.SIDE_BOXES.items():
        if key in L.HAND_KEYS:
            continue                                 # the hands' places: their blocks show in the hand band
        d.rounded_rectangle([x0, y0, x1, y1], radius=14, fill=(222, 212, 184), outline=(240, 228, 196), width=4)
        centred(d, (x0 + 8, y0 + 4, x1 - 8, y0 + 46), title, 24, (60, 45, 30))
    # the Prussians arriving: a column for each corps, headed by its turn
    for turn, head in L.PRUSSIAN_ROW_TITLE.items():
        x0, y0, x1, y1 = L.prussian_row(turn)
        d.rounded_rectangle([x0, y0, x1, y1], radius=10, outline=(190, 176, 140), width=3)
        centred(d, (x0 + 4, y0 + 2, x1 - 4, y0 + 30), head, 22, (70, 55, 40))
    im.save(os.path.join(out, L.TABLE_IMAGE), compress_level=6)
    os.remove(board)


def icon(path, kind):
    s = 24
    im = Image.new('RGBA', (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    ink = (40, 40, 40, 255)
    if kind == 'turn':
        d.ellipse([3, 3, 21, 21], outline=ink, width=2)
        d.line([12, 12, 12, 6], fill=ink, width=2)
        d.line([12, 12, 17, 12], fill=ink, width=2)
    elif kind == 'notes':
        d.rectangle([5, 3, 19, 21], outline=ink, width=2)
        for y in (8, 12, 16):
            d.line([8, y, 16, y], fill=ink, width=1)
    elif kind == 'rules':
        d.rectangle([4, 4, 20, 20], outline=ink, width=2)
        d.text((8, 5), '?', font=font(14), fill=ink)
    else:
        d.rectangle([3, 5, 21, 19], outline=ink, width=2)
        d.line([12, 5, 12, 19], fill=ink, width=1)
    im.save(path)


# ------------------------------------------------------------------ placeholders for the publisher's art

def placeholder_map(path):
    im = Image.new('RGB', (L.BOARD_W, L.BOARD_H), (226, 218, 178))
    d = ImageDraw.Draw(im)
    fills = {'G': (150, 190, 110), 'Y': (225, 200, 90), 'R': (200, 80, 70), 'B': (60, 60, 60)}
    for a in L.areas():
        d.polygon([tuple(p) for p in a['poly']], fill=(232, 226, 196), outline=(40, 40, 40))
        x, y = a['cx'], a['cy']
        d.ellipse([x - 38, y - 38, x + 38, y + 38], fill=fills[a['terrain']], outline=(20, 20, 20), width=3)
        centred(d, (x - 38, y - 30, x + 38, y), a['label'], 22, (0, 0, 0))
        centred(d, (x - 38, y, x + 38, y + 30), str(a['bonus']), 22, (255, 255, 255))
    d.rectangle([0, 0, 250, L.BOARD_H], fill=(30, 60, 50))
    for name, y in L.BRITISH_MORALE + L.FRENCH_MORALE + L.TURN_TRACK:
        d.rectangle([30, y - 50, 220, y + 50], outline=(230, 230, 230), width=2)
        centred(d, (32, y - 48, 218, y + 48), name, 18, (240, 240, 240))
    im.save(path, quality=90)


def placeholder_block(path, u):
    s = L.BLOCK
    rgb = L.SIDE_COLOURS[u['faction']] if u['faction'] in L.SIDE_COLOURS else (120, 120, 120)
    im = Image.new('RGBA', (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, s - 1, s - 1], fill=(245, 240, 230, 255), outline=rgb + (255,), width=4)
    steps = u['steps'].split(',')
    centred(d, (6, 2, s - 6, 18), steps[0], 12, (0, 0, 0))
    centred(d, (4, 20, s - 4, s - 20), u['name'], 11, (0, 0, 0))
    centred(d, (6, s - 18, s - 6, s - 2), u['type'], 10, rgb)
    im.save(path)


def placeholder_aid(path, n):
    im = Image.new('RGB', (900, 1270), (250, 250, 245))
    d = ImageDraw.Draw(im)
    centred(d, (40, 500, 860, 700), f'Player aid page {n}: build with ART_DIR to include it', 36, (60, 60, 60))
    im.save(path, quality=90)


def placeholder_about(path):
    im = Image.new('RGB', (525, 371), (40, 50, 70))
    d = ImageDraw.Draw(im)
    centred(d, (20, 120, 505, 250), 'Waterloo 200', 48, (240, 220, 150))
    im.save(path, quality=90)


def main(out, assets, art_dir=None):
    os.makedirs(out, exist_ok=True)
    art_dir = art_dir or os.environ.get('ART_DIR') or os.path.join(L.ROOT, 'art-private')
    have = set(os.listdir(art_dir)) if os.path.isdir(art_dir) else set()
    have_assets = set(os.listdir(assets)) if os.path.isdir(assets) else set()

    def take(name):
        """Copy name from ART_DIR (or assets/) unchanged; True if found."""
        for folder, files in ((art_dir, have), (assets, have_assets)):
            if name in files:
                shutil.copyfile(os.path.join(folder, name), os.path.join(out, name))
                return True
        return False

    missing = []
    if take(L.BOARD_IMAGE):
        pass
    elif take(L.BOARD_IMAGE_PNG):
        # the board kept losslessly as a PNG (the iMac, since v0.8.0, has no Map.jpg): used as it is, unchanged
        os.replace(os.path.join(out, L.BOARD_IMAGE_PNG), os.path.join(out, L.BOARD_IMAGE))
    else:
        placeholder_map(os.path.join(out, L.BOARD_IMAGE)); missing.append(L.BOARD_IMAGE)
    if not take(L.ABOUT_IMAGE):
        placeholder_about(os.path.join(out, L.ABOUT_IMAGE)); missing.append(L.ABOUT_IMAGE)
    for i, a in enumerate(L.AIDS):
        if not take(a):
            placeholder_aid(os.path.join(out, a), i + 1); missing.append(a)
    us = L.units()
    for u in us:
        if not take(u['image'] + '.png'):
            placeholder_block(os.path.join(out, u['image'] + '.png'), u); missing.append(u['image'])
    for side, img in L.SL_BACKS.items():
        if not take(img):
            block_back(os.path.join(out, img), (200, 170, 60)); missing.append(img)
    for img, rgb in zip(L.DISC_FACES, ((40, 60, 170), (190, 30, 30))):
        if not take(img):
            block_back(os.path.join(out, img), rgb); missing.append(img)
    # the Turn Track marker is a yellow cube (Mark, 3 Dec 2026); the publisher's Marker.png is not it
    cube(os.path.join(out, L.TURN_MARKER), (230, 200, 40), L.TURN_CUBE)

    for side, img in L.BACKS.items():
        block_back(os.path.join(out, img), {'French': (40, 75, 170), 'British': (212, 33, 26),
                                            'Prussian': (35, 35, 35)}[side])
    masked_overlay(os.path.join(out, L.MASKED))
    for side, img in L.CUBES.items():
        cube(os.path.join(out, img), L.SIDE_COLOURS[side])
    table(out)
    for name, kind in L.ICONS.items():
        icon(os.path.join(out, name), kind)
    if missing:
        print(f'art: {len(missing)} placeholders (no publisher art in {art_dir})')
    return missing


if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2] if len(sys.argv) > 2 else os.path.join(L.ROOT, 'assets'))
