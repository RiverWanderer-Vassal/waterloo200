"""Sizes, positions and names shared by art.py (drawing) and build.py (the module).

The game data (Areas and blocks) is in data/areas.json and data/units.csv; this file holds the picture
geometry: the map, its tracks, the off-map boards, and the piece images.
"""
import csv
import json
import os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

# ------------------------------------------------------------------ main map (the publisher's mapboard)
BOARD_IMAGE = 'Map.jpg'
BOARD_IMAGE_PNG = 'Map.png'                # the same board kept losslessly, used when Map.jpg is missing
BOARD_W, BOARD_H = 4961, 3544
ABOUT_IMAGE = 'splash.jpg'

# the tracks printed down the left edge (box centres, measured on Map.jpg)
TRACK_X = 125
BRITISH_MORALE = [('British Morale 10', 1291), ('British Morale 9', 1186), ('British Morale 8', 1079),
                  ('British Morale 7', 971), ('British Morale 6', 865), ('British Morale 5', 759),
                  ('British Morale 4', 653), ('British Morale 3', 546), ('British Morale 2', 439),
                  ('British Morale 1', 333), ('British Sudden Death', 228)]
FRENCH_MORALE = [('French Morale 10', 2256), ('French Morale 9', 2359), ('French Morale 8', 2467),
                 ('French Morale 7', 2577), ('French Morale 6', 2680), ('French Morale 5', 2788),
                 ('French Morale 4', 2893), ('French Morale 3', 3000), ('French Morale 2', 3108),
                 ('French Morale 1', 3215), ('French Sudden Death', 3320)]
TURN_TRACK = [('Turn 1 (11:00 to 13:00)', 1522), ('Turn 2 (13:00 to 15:00)', 1642), ('Turn 3 (15:00 to 17:00)', 1762),
              ('Turn 4 (17:00 to 19:00)', 1880), ('Turn 5 (19:00 to 21:00)', 1997)]
TRACK_W = 210          # the track strip is x 20..230
BOX_H = 104

# ------------------------------------------------------------------ the strip beside the board, and the hands
# Mark, 3 Dec 2026: "no separate window", then "have the deployement window like a plalyer hand. Once deployment is
# done ... the remaindar concisely as draw areas at the board edge" and "the player hands can be separate per side":
# a narrow strip on the board's right edge holds the three Reserve Pools (draw bags), the Prussians arriving and the
# Prussian losses. The blocks a side has still to place (its army before deployment, Reinforcements drawn) are its
# hand: W200Map's hand band shows them along the bottom of the window, to that side only. On the map they are kept
# out of sight in the strip's two hidden places (HAND_KEYS), never drawn there. The board and the strip are one
# picture (TABLE_IMAGE, lossless PNG): the board's pixels unchanged, the strip drawn beside it.
TABLE_IMAGE = 'table.png'
SIDE_X = BOARD_W                         # the strip starts at the board's right edge
SIDE_W = 420
TABLE_W, TABLE_H = BOARD_W + SIDE_W, BOARD_H
TABLE_RGB = (58, 52, 44)                 # the table round the board (W200Map.TABLE)


def _box(x0, y0, x1, y1):
    return (SIDE_X + x0, y0, SIDE_X + x1, y1)


# key -> (title, (x0, y0, x1, y1)) in map units; the Allies' things at the north end, the French at the south
SIDE_BOXES = {
    'british_pool': ('British Reserve Pool', _box(20, 30, 400, 290)),
    'prussian_pool': ('Prussian Reserve Pool', _box(20, 310, 400, 570)),
    'prussian_setup': ('Prussian Army, arriving', _box(20, 590, 400, 930)),
    'british_setup': ('British Army, not yet deployed', _box(20, 950, 400, 1700)),
    'prussian_dead': ('Prussian Eliminated', _box(20, 1720, 400, 1960)),
    'french_setup': ('French Army, not yet deployed', _box(20, 1980, 400, 3220)),
    'french_pool': ('French Reserve Pool', _box(20, 3240, 400, 3524)),
}
# the hands' places on the map: not drawn on the strip (the hand band shows the blocks)
HAND_KEYS = ('british_setup', 'french_setup')
HAND_STEP = 20                           # a block's place in a hidden hand place (Ops.freePlace: keep in step)
HAND_PAD = 20


def hand_slots(key):
    """The places of the blocks in a hand on the map, row by row, HAND_STEP apart."""
    title, (x0, y0, x1, y1) = SIDE_BOXES[key]
    cols = (x1 - x0 - 2 * HAND_PAD) // HAND_STEP
    rows = (y1 - y0 - 2 * HAND_PAD) // HAND_STEP
    return cols, [(x0 + HAND_PAD + c * HAND_STEP, y0 + HAND_PAD + r * HAND_STEP) for r in range(rows) for c in range(cols)]


# the Prussian corps wait in the strip, a pile for each by the turn it arrives (rules 5.1: IV Corps turn 3, II Corps
# turn 4, I Corps turn 5), side by side, each headed by its turn
PRUSSIAN_CORPS_TURN = {'red': 3, 'green': 4, 'blue': 5}
PRUSSIAN_ROW_TITLE = {3: 'Turn 3', 4: 'Turn 4', 5: 'Turn 5'}
MAT_TITLE = 50


def prussian_row(turn):
    """(x0, y0, x1, y1) of the place in the strip for the corps arriving on that turn (a column)."""
    title, (x0, y0, x1, y1) = SIDE_BOXES['prussian_setup']
    i = sorted(PRUSSIAN_CORPS_TURN.values()).index(turn)
    w = (x1 - x0 - 20) // 3
    left = x0 + 10 + i * w
    return (left, y0 + MAT_TITLE, left + w - 6, y1 - 10)


def prussian_pile(turn):
    """Where the pile of the corps arriving on that turn lies: low in its column, room above for its height."""
    x0, y0, x1, y1 = prussian_row(turn)
    return ((x0 + x1) // 2, y1 - 60)


# the Initiative Disc sits in the space at its holder's end of the Turn Track (Mark, 3 Dec 2026): the Allied end
# (north, by the British Morale track) or the French end (south, by the French one)
DISC_AT = {'Allies': (TRACK_X, 1399), 'French': (TRACK_X, 2147)}

# ------------------------------------------------------------------ pieces
BLOCK = 82                                   # face images are 82 x 80-82
CUBE = 34
DISC = 82
BACKS = {'French': 'back_french.png', 'British': 'back_british.png', 'Prussian': 'back_prussian.png'}
MASKED = 'masked.png'                        # what the owner sees on a concealed block
SL_BACKS = {'French': 'France-025.png', 'British': 'British-033.png', 'Prussian': 'Prussia-001.png'}
DISC_FACES = ('France-026.png', 'British-034.png')   # the Initiative Disc: French face, Allied face
TURN_MARKER = 'turn_cube.png'          # a yellow cube on the Turn Track (Mark, 3 Dec 2026)
TURN_CUBE = 42
CUBES = {'French': 'cube_french.png', 'British': 'cube_british.png', 'Prussian': 'cube_prussian.png'}
SIDE_COLOURS = {'French': (38, 70, 160), 'British': (212, 33, 26), 'Prussian': (30, 30, 30)}

ICONS = {'icon_turn.png': 'turn', 'icon_notes.png': 'notes', 'icon_rules.png': 'rules', 'icon_aid.png': 'aid'}
AIDS = ['aid-1.jpg', 'aid-2.jpg']            # the publisher's player aid pages (art-private)


def areas():
    with open(os.path.join(ROOT, 'data', 'areas.json'), encoding='utf-8') as f:
        return json.load(f)


def units():
    with open(os.path.join(ROOT, 'data', 'units.csv'), encoding='utf-8', newline='') as f:
        return list(csv.DictReader(f))


def area_title(a):
    """The name players see for an Area: its printed number, and its place name where the map gives one."""
    return f"Area {a['label']} ({a['name']})" if a['name'] else f"Area {a['label']}"


def box_slots(key, cols, rows, title_h=44):
    title, (x0, y0, x1, y1) = SIDE_BOXES[key]
    cw, ch = (x1 - x0) / cols, (y1 - y0 - title_h) / rows
    return [(f'{title} {i + 1}', int(x0 + cw * (i % cols) + cw / 2), int(y0 + title_h + ch * (i // cols) + ch / 2))
            for i in range(cols * rows)]
