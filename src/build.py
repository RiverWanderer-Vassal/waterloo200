#!/usr/bin/env python3
"""Generate the module: art, buildFile.xml, moduledata, help, custom code, and the .vmod.

Usage: build.py <out dir>
Reads module.json (name, version, sides...). Writes <out>/work/ (the unpacked module) and
dist/<Name>_v<version>.vmod. Custom code compiled by build.sh into <out>/modcode/ is packed in and its
components are added to the buildFile; without it the module is plain Vassal and still loads.

This file is the module. Edit it (and layout.py), rebuild, never hand-edit buildFile.xml.
"""
import json
import os
import shutil
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
sys.path.insert(0, HERE)
import art  # noqa: E402
import layout as L  # noqa: E402
import vmod as V  # noqa: E402
from seq import add_piece, first_free, layer, marker, report, sendto  # noqa: E402

OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(ROOT, 'out')
CFG = json.load(open(os.path.join(ROOT, 'module.json'), encoding='utf-8'))
NAME, VERSION, PKG = CFG['name'], CFG['version'], CFG['package']
WORK = os.path.join(OUT, 'work')
IMG = os.path.join(WORK, 'images')
shutil.rmtree(WORK, ignore_errors=True)
os.makedirs(IMG)

MAP = 'Main Map'
BOARD = 'Board'
CTRL = 130                          # NamedKeyStroke modifier: Ctrl (Cmd on a Mac)
KEY_FLIP = 70                       # F
KEY_ELIM = 69                       # E

# ------------------------------------------------------------------ art
art.main(IMG, os.path.join(ROOT, 'assets'), NAME)

# ------------------------------------------------------------------ pieces
_gpid = [0]


def gpid():
    _gpid[0] += 1
    return str(_gpid[0])


ELIM = [n for n, _, _ in L.box_regions('eliminated')]
STACKS = []   # (stack name, x, y, [(entry, piece text, w, h)])
for side, units in L.UNITS.items():
    for i, u in enumerate(units):
        nm = f'{side} {u}'
        traits = [
            # every action reports in the chat log, so the .vlog is a full record of the game
            report([KEY_FLIP], '$PlayerSide$ flips $oldPieceName$ (now $newPieceName$)', 'Report flip'),
            report([KEY_ELIM], '$PlayerSide$ eliminates $oldPieceName$', 'Report elimination'),
            sendto('Eliminate', KEY_ELIM, MAP, first_free(ELIM, MAP)),
            layer('Strength', [L.counter_image(side, u), L.counter_image(side, u, True)], ['', '+ (reduced)'],
                  flip_cmd='Flip', flip_key=KEY_FLIP),
            marker({'Type': 'Unit', 'Side': side}),
        ]
        col = 1 + i * 2 if side == 'Blue' else 2 + i * 2
        x, y = L.cell_centre(col, 1 if side == 'Blue' else L.ROWS - 2)
        STACKS.append((nm, x, y, [(nm, add_piece(traits, nm, '', gpid()), L.COUNTER, L.COUNTER)]))

# ------------------------------------------------------------------ buildFile
custom = os.path.isdir(os.path.join(OUT, 'modcode', PKG))
x = V.XML()
x.open('VASSAL.launch.BasicModule', ModuleOther1='', ModuleOther2='', VassalVersion=CFG['vassalVersion'],
       description=CFG['description'], name=NAME, nextPieceSlotId=_gpid[0] + 1, version=VERSION)
x.leaf('VASSAL.build.module.BasicCommandEncoder')
V.documentation(x, about_image=L.ABOUT_IMAGE, title=f'About {NAME}')
V.roster(x, CFG['sides'])
V.global_options(x)
x.leaf('VASSAL.build.module.Chatter')
x.leaf('VASSAL.build.module.KeyNamer')
V.dice(x, 'Roll d6', hotkey='68,520', icon='icon_d6.png', tooltip='Roll one six-sided die (Alt+D)')
V.turn_tracker(x, ['Blue', 'Red', 'End of turn'], icon='icon_turn.png')
x.leaf('VASSAL.build.module.PrototypesContainer')

V.open_map(x, MAP)
zones = [('Battlefield', V.rect(L.GRID_X0, L.GRID_Y0, L.GRID_X0 + L.COLS * L.CELL, L.GRID_Y0 + L.ROWS * L.CELL),
          [], ('square', L.CELL, L.CELL, L.GRID_X0 + L.CELL // 2, L.GRID_Y0 + L.CELL // 2))]
for key, (title, box) in L.BOXES.items():
    zones.append((title, V.rect(*box), L.box_regions(key), None))
V.board(x, BOARD, L.BOARD_IMAGE, zones)
V.map_furniture(x, detail_filter='{Type=="Unit"}')
for name, px, py, slots in STACKS:
    V.setup_stack(x, BOARD, name, px, py, slots)
x.close('VASSAL.build.module.Map')

V.notes(x, icon='icon_notes.png')
if custom:
    x.leaf(f'{PKG}.Welcome')         # custom component: see java/src/<package>/Welcome.java
x.close('VASSAL.launch.BasicModule')

with open(os.path.join(WORK, 'buildFile.xml'), 'w', encoding='utf-8') as f:
    f.write(x.text())
with open(os.path.join(WORK, 'moduledata'), 'w', encoding='utf-8') as f:
    f.write(V.moduledata(NAME, VERSION, CFG['description'], CFG['vassalVersion']))

# ------------------------------------------------------------------ help, licence, custom code
shutil.copytree(os.path.join(ROOT, 'help'), os.path.join(WORK, 'help'))
idx = os.path.join(WORK, 'help', 'index.html')
html = open(idx, encoding='utf-8').read().replace('@NAME@', NAME).replace('@VERSION@', VERSION)
open(idx, 'w', encoding='utf-8').write(html)
for f in ('LICENSE.txt', 'CREDITS.txt', 'CHANGELOG.txt'):
    p = os.path.join(ROOT, 'module', f)
    if os.path.exists(p):
        shutil.copy(p, os.path.join(WORK, f))
if custom:
    shutil.copytree(os.path.join(OUT, 'modcode', PKG), os.path.join(WORK, PKG))

vmod_name = f"{NAME.replace(' ', '')}_v{VERSION}.vmod"
dist = os.path.join(ROOT, 'dist', vmod_name)
V.pack(WORK, dist)
with open(os.path.join(OUT, 'vmod.txt'), 'w') as f:   # for build.sh and the tests
    f.write(dist)
print(f'wrote {dist}: {sum(len(s[3]) for s in STACKS)} pieces, custom code {"in" if custom else "none"}')
