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

# ------------------------------------------------------------------ the second map: pools and holding boxes
SIDE_BOARD = 'pools.png'
SIDE_W, SIDE_H = 1500, 1280
# key -> (title, (x0, y0, x1, y1))
SIDE_BOXES = {
    'french_pool': ('French Reserve Pool', (20, 20, 490, 300)),
    'british_pool': ('British Reserve Pool', (510, 20, 990, 300)),
    'prussian_pool': ('Prussian Reserve Pool', (1010, 20, 1480, 300)),
    'french_setup': ('French Army, not yet deployed', (20, 320, 490, 1000)),
    'british_setup': ('British Army, not yet deployed', (510, 320, 990, 1000)),
    'prussian_setup': ('Prussian Army, arriving from turn 3', (1010, 320, 1480, 1000)),
    'prussian_dead': ('Prussian Eliminated', (1010, 1020, 1480, 1260)),
    'disc': ('Initiative Disc', (20, 1020, 490, 1260)),
    'notes': ('Reminders', (510, 1020, 990, 1260)),
}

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
SIDE_COLOURS = {'French': (38, 70, 160), 'British': (190, 30, 30), 'Prussian': (30, 30, 30)}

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
