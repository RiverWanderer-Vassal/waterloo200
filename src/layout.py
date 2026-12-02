"""Sizes, positions and names shared by art.py (drawing) and build.py (the module). Edit for your game."""

BOARD_IMAGE = 'board.jpg'
ABOUT_IMAGE = 'about.png'
BOARD_W, BOARD_H = 1400, 900

# the playing area: a square grid, cells named A1..J8 (column letter, row number)
CELL = 100
COLS, ROWS = 10, 8
GRID_X0, GRID_Y0 = 50, 50

# off-map boxes: key -> (title, (x0, y0, x1, y1)); each gets a zone with one region per slot
BOXES = {
    'reinforcements': ('Reinforcements', (1100, 50, 1350, 420)),
    'eliminated': ('Eliminated', (1100, 480, 1350, 850)),
}
BOX_SLOTS = 6          # regions per box (2 columns x 3 rows)

COUNTER = 80
SIDE_COLOURS = {'Blue': (38, 76, 150), 'Red': (179, 27, 27)}
UNITS = {'Blue': ['1st Inf', '2nd Inf', '1st Cav'], 'Red': ['1st Inf', '2nd Inf', '1st Cav']}

ICONS = {'icon_d6.png': 'die', 'icon_turn.png': 'turn', 'icon_notes.png': 'notes'}


def counter_image(side, unit, reduced=False):
    return f"{side.lower()}_{unit.replace(' ', '').lower()}{'_r' if reduced else ''}.png"


def box_regions(key):
    """[(region name, x, y)] for a box: the slots under its title."""
    title, (x0, y0, x1, y1) = BOXES[key]
    out = []
    cw, ch = (x1 - x0) // 2, (y1 - y0 - 40) // 3
    for i in range(BOX_SLOTS):
        c, r = i % 2, i // 2
        out.append((f'{title} {i + 1}', x0 + cw * c + cw // 2, y0 + 40 + ch * r + ch // 2))
    return out


def cell_centre(col, row):
    """col 0-based, row 0-based -> board pixel centre"""
    return GRID_X0 + col * CELL + CELL // 2, GRID_Y0 + row * CELL + CELL // 2
