#!/usr/bin/env python3
"""Generate the module: art, buildFile.xml, moduledata, help, custom code, and the .vmod.

Usage: build.py <out dir>
Reads module.json, data/areas.json (the 115 Areas: borders, terrain, links, setup icons) and
data/units.csv (the 116 blocks). Writes <out>/work/ (the unpacked module) and dist/<Name>_v<version>.vmod.
The custom code (java/src/waterloo200, compiled by build.sh into <out>/modcode/) adds the rules: the
Waterloo 200 toolbar, the movement checks, battles, LOC and control. Without it the module is plain
Vassal and still plays by hand.

This file is the module. Edit it (and layout.py), rebuild, never hand-edit buildFile.xml.
"""
import glob
import re
import json
import math
import os
import shutil
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
sys.path.insert(0, HERE)
import art  # noqa: E402
import layout as L  # noqa: E402
import vmod as V  # noqa: E402
from seq import add_piece, calc_prop, enc, first_free, layer, marker, report, sendto, trigger  # noqa: E402
from traits import mask, restrict, rotate4  # noqa: E402

OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(ROOT, 'out')
CFG = json.load(open(os.path.join(ROOT, 'module.json'), encoding='utf-8'))
NAME, VERSION, PKG = CFG['name'], CFG['version'], CFG['package']
WORK = os.path.join(OUT, 'work')
IMG = os.path.join(WORK, 'images')
shutil.rmtree(WORK, ignore_errors=True)
os.makedirs(IMG)
custom = os.path.isdir(os.path.join(OUT, 'modcode', PKG))

MAP = 'Main Map'
BOARD = 'Waterloo'
CTRL = 130
KEY_REDUCE, KEY_RESTORE, KEY_REVEAL, KEY_ELIM, KEY_POOL = 82, 84, 86, 69, 80     # R T V E P (with Ctrl)
KEY_REVEAL_MASK = 72                                                            # H: the mask's own toggle
KEY_FLIP_DISC = 73                                                              # I

SIDES = CFG['sides']
OWNERS = {'French': ['French', 'Solitaire'],
          'British': ['Allies', 'British', 'Prussian', 'Solitaire'],
          'Prussian': ['Allies', 'British', 'Prussian', 'Solitaire']}
MASK_OWNER = {'French': 'French', 'British': 'Allies', 'Prussian': 'Allies'}
TYPE_NAMES = {'INF': 'Infantry', 'CAV': 'Cavalry', 'FA': 'Foot Artillery', 'HA': 'Horse Artillery',
              'TL': 'Tactical Leader', 'SL': 'Strategic Leader'}
CORPS_NAMES = {
    'French': {'orange': 'I Corps (orange)', 'green': 'II Corps (green)', 'yellow': 'VI Corps (yellow)',
               'pink': 'III Cavalry Corps (pink)', 'brown': 'IV Cavalry Corps (brown)',
               'blue': 'Imperial Guard (blue)', 'none': 'Army HQ'},
    'British': {'orange': 'I Corps (orange)', 'green': 'II Corps (green)', 'lblue': 'Reserve Corps (light blue)',
                'red': 'Cavalry Corps (red)', 'none': 'Army HQ'},
    'Prussian': {'blue': 'I Corps (blue)', 'green': 'II Corps (green)', 'red': 'IV Corps (red)', 'none': 'Army HQ'},
}

# ------------------------------------------------------------------ art
art.main(IMG, os.path.join(ROOT, 'assets'))
# the standard About's picture (core-rules "About, Start Screen and Privacy"; GameAbout.java): the box art as it is, with
# the module's version on a band of the box's own black beneath it (art, title and version, no other words)
def _about_png():
    from PIL import Image, ImageDraw
    box = Image.open(os.path.join(IMG, L.ABOUT_IMAGE)).convert('RGB')
    band = 26
    im = Image.new('RGB', (box.width, box.height + band), (0, 0, 0))
    im.paste(box, (0, 0))
    d = ImageDraw.Draw(im)
    f = art.font(15, bold=False)
    t = f'Version {VERSION}'
    w = d.textlength(t, font=f)
    d.text(((im.width - w) / 2, box.height + 4), t, font=f, fill=(225, 215, 170))
    im.save(os.path.join(IMG, 'about.png'))
_about_png()

# ------------------------------------------------------------------ pieces
_gpid = [0]


def gpid():
    _gpid[0] += 1
    return str(_gpid[0])


AREAS = L.areas()
UNITS = L.units()
BRUNSWICK = {'British-001', 'British-043', 'British-044'}     # the black-and-blue Brunswick blocks (4.1)


def pool_location(faction):
    return {'French': 'French Reserve Pool', 'British': 'British Reserve Pool',
            'Prussian': 'Prussian Reserve Pool'}[faction]


def block(u):
    fac = u['faction']
    steps = u['steps'].split(',')
    title = u['name']
    elim = ({'French': [n for n, _ in L.FRENCH_MORALE[:10]], 'British': [n for n, _ in L.BRITISH_MORALE[:10]]}
            .get(fac))
    if elim:
        elim_to = (MAP, first_free(elim, MAP))
    else:
        elim_to = (MAP, '{"Prussian Eliminated"}')
    is_sl = u['type'] == 'SL'
    back = L.SL_BACKS[fac] if is_sl else L.BACKS[fac]
    props = {'Unit': 'Block', 'Faction': fac, 'Side': 'French' if fac == 'French' else 'Allies',
             'UnitType': u['type'], 'TypeName': TYPE_NAMES[u['type']], 'Corps': u['corps'],
             'CorpsName': CORPS_NAMES[fac][u['corps']], 'MP': u['mp'], 'Lang': u['lang'] or '-',
             'Steps': u['steps'], 'Designation': u['designation'] or '-', 'UnitName': title,
             'Brunswick': 'true' if u['image'] in BRUNSWICK else 'false', 'BlockId': u['image']}
    traits = ([('w200rules;', '')] if custom else []) + [
        report([KEY_REDUCE], '$PlayerSide$: $LogName$ loses a step in $CurrentZone$ (now $Strength$)', 'Report reduce'),
        report([KEY_RESTORE], '$PlayerSide$: $LogName$ regains a step in $CurrentZone$ (now $Strength$)',
               'Report restore'),
        report([KEY_REVEAL], '$PlayerSide$: $LogName$ is $Shown$ in $CurrentZone$', 'Report reveal'),
        report([KEY_ELIM], '$PlayerSide$: $UnitName$ is eliminated in $OldZone$', 'Report elimination'),
        report([KEY_POOL], '$PlayerSide$: a $Faction$ block goes to the $Faction$ Reserve Pool', 'Report to pool'),
        calc_prop('LogName', '{ObscuredToOthers ? "a " + Faction + " block" : UnitName}'),
        calc_prop('Shown', '{ObscuredToOthers ? "concealed" : "revealed"}'),
        calc_prop('Strength', '{Step_Facing == 1 ? "full strength" : (Step_Facing == 4 ? "one step lost" : '
                              '(Step_Facing == 3 ? "two steps lost" : "three steps lost"))}'),
        restrict(OWNERS[fac]),
        trigger('Reveal or conceal', (KEY_REVEAL, CTRL), [(KEY_REVEAL_MASK, CTRL)], cmd='Reveal or conceal'),
        sendto('Eliminate', KEY_ELIM, *elim_to),
        sendto('Return to the Reserve Pool', KEY_POOL, MAP, f'{{"{pool_location(fac)}"}}'),
        rotate4('Step', (KEY_RESTORE, CTRL), (KEY_REDUCE, CTRL), 'Regain a step', 'Lose a step'),
        mask((KEY_REVEAL_MASK, CTRL), back, L.MASKED, f'{fac} block', OWNERS[fac], cmd='',
             owner=MASK_OWNER[fac]),
        # the Reserve Pool mask (Ops.poolMask): on only while the block is in a Reserve Pool, hiding it from everyone
        mask((74, 195), back, L.MASKED, f'{fac} block in the Reserve Pool', ['Reserve Pool'], cmd=''),
        marker(props),
    ]
    return add_piece(traits, title, u['image'] + '.png', gpid())


PIECES = {u['image']: block(u) for u in UNITS}


def simple(name, image, props, extra=()):
    # the rules trait draws every piece's outline
    return add_piece(([('w200rules;', '')] if custom else []) + list(extra) + [marker(props)], name, image, gpid())


DISC = add_piece(([('w200rules;', '')] if custom else []) + [
    report([KEY_FLIP_DISC], '$PlayerSide$: the Initiative Disc now shows the $DiscSide$ side', 'Report disc'),
    calc_prop('DiscSide', '{Disc_Level == 1 ? "French" : "Allied"}'),
    layer('Disc', list(L.DISC_FACES), ['', ''], flip_cmd='Turn the disc over', flip_key=KEY_FLIP_DISC),
    marker({'Unit': 'Disc'}),
], 'Initiative Disc', '', gpid())
TURN = simple('Turn Marker', L.TURN_MARKER, {'Unit': 'TurnMarker'})
CUBES = {side: simple(f'{side} control cube', img, {'Unit': 'Cube', 'Faction': side})
         for side, img in L.CUBES.items()}

# ------------------------------------------------------------------ setup positions
# The armies start in their "not yet deployed" boxes, one stack per Corps; the Prussians in theirs. The
# Waterloo 200 toolbar deploys them at random onto the map's setup icons (rule 4.0); by hand, players do it.


def corps_groups(faction):
    groups = {}
    for u in UNITS:
        if u['faction'] != faction:
            continue
        g = 'Brunswick' if u['image'] in BRUNSWICK else u['corps']
        groups.setdefault(g, []).append(u)
    return groups


def hand_stacks(faction, key):
    """An army not yet deployed: its side's hand (W200Map's hand band shows it); on the map each block has its own
    place in the hand's hidden place in the strip, Corps by Corps."""
    title = L.SIDE_BOXES[key][0]
    groups = corps_groups(faction)
    keys = sorted(groups, key=lambda g: (g == 'none', g))
    units = [u for g in keys for u in groups[g]]
    cols, slots = L.hand_slots(key)
    assert len(units) <= len(slots)
    return [(f'{title}: {u["name"]}', x, y, [u]) for u, (x, y) in zip(units, slots)]


def prussian_zone(turn):
    corps = next(k for k, t in L.PRUSSIAN_CORPS_TURN.items() if t == turn)
    return f'Prussian {CORPS_NAMES["Prussian"][corps]}, arriving on turn {turn}'


STACKS = []
for fac, key in (('French', 'french_setup'), ('British', 'british_setup')):
    for nm, x, y, us in hand_stacks(fac, key):
        STACKS.append((BOARD, nm, x, y, [(u['name'], PIECES[u['image']], L.BLOCK, L.BLOCK) for u in us]))
# the Prussians wait in the strip, a pile per corps by the turn it arrives (5.1); Blücher comes with IV Corps on turn 3
pg = corps_groups('Prussian')
for corps, turn in L.PRUSSIAN_CORPS_TURN.items():
    us = (pg.get('none', []) if turn == 3 else []) + pg[corps]
    STACKS.append((BOARD, prussian_zone(turn), *L.prussian_pile(turn),
                   [(u['name'], PIECES[u['image']], L.BLOCK, L.BLOCK) for u in us]))
STACKS.append((BOARD, 'Initiative Disc', *L.DISC_AT['French'], [('Initiative Disc', DISC, L.DISC, L.DISC)]))
STACKS_MAIN = STACKS + [(BOARD, 'Turn Marker', L.TRACK_X, L.TURN_TRACK[0][1],
                         [('Turn Marker', TURN, L.TURN_CUBE, L.TURN_CUBE)])]

# ------------------------------------------------------------------ buildFile
x = V.XML()
x.open('VASSAL.launch.BasicModule', ModuleOther1='', ModuleOther2='', VassalVersion=CFG['vassalVersion'],
       description=CFG['description'], name=NAME, nextPieceSlotId=_gpid[0] + 1, version=VERSION)
x.leaf(f'{PKG}.W200CommandEncoder' if custom else 'VASSAL.build.module.BasicCommandEncoder')
x.open(V.P + 'Documentation')
# Help > About is the module's own page (java About.java), in the player's language, placed by core's Vassal fix
# (vbase.vassalfix, which hides this About Screen's own item); the About Screen stays so that a build without the
# custom code (./build.sh --plain) still has an About, and gives the fix its picture for the Mac Dock icon
x.leaf(V.P + 'documentation.AboutScreen', fileName=L.ABOUT_IMAGE, title=f'About {NAME}')
x.leaf(V.P + 'documentation.BrowserHelpFile', contents='help', startingPage='index.html',
       title='How to use this module')
x.close()
# Vassal's own translation (Preferences > General > User Interface Language): one Translation per language in
# data/i18n/strings.tsv, its words in Module_<lang>.properties (written below)
I18N = [l.rstrip('\n').split('\t') for l in open(os.path.join(ROOT, 'data', 'i18n', 'strings.tsv'), encoding='utf-8')
        if l.strip() and not l.startswith('#')]
I18N_LANGS = I18N[0][1:]
x.open('VASSAL.i18n.Language')
for lang in I18N_LANGS:
    x.leaf('VASSAL.i18n.Translation', locale=f'{lang},')
x.close()
V.roster(x, SIDES)
V.global_options(x, centerOnMove='Never')
x.leaf('VASSAL.build.module.Chatter')
x.leaf('VASSAL.build.module.KeyNamer')
x.open(V.P + 'ChartWindow', description='Player aids', hotkey='', icon='icon_aid.png', name='Player Aids',
       text='', tooltip='Player aids: sequence of play, combat, terrain')
x.open('VASSAL.build.widget.TabWidget', entryName='Player Aids')
for i, a in enumerate(L.AIDS):
    x.leaf('VASSAL.build.widget.Chart', chartName=f'Aid page {i + 1}', description='', fileName=a,
           zoomLevels='0.25,0.35,0.5,0.7,1.0', zoomStart=4)    # zoomStart: 1-based from the largest; 4 = 0.35
x.close()
x.close()
x.leaf(V.P + 'PrototypesContainer')

# the global state the rules code keeps (and players can read in the Properties of the module)
V.global_properties(x, [
    ('Turn', '1', 'Game turn, 1 to 5'),
    ('Initiative', 'French', 'Side holding the Initiative Disc'),
    ('ImpulseSide', '', 'Side playing the current Impulse'),
    ('Impulse', 'None', 'Current Impulse: None, Tactical, Strategic, Reinforcements or Pass'),
    ('Phase', 'Setup', 'Phase: Setup, Impulse, Combat, Reorganization, Over'),
    ('Passes', '0', 'Consecutive passes'),
    ('Control', '', 'Areas that changed hands: Area:faction pairs'),
    ('ControlStart', '', 'Control as it was at the start of the Impulse (to take moves back)'),
    ('ControlMove', '', 'Control as it was at the start of the Movement Phase (to take it back)'),
    ('ControlBy', '', 'Areas taken this Impulse and the block whose move took each: Area:block pairs (to take a move back)'),
    ('ContestedStart', '', 'Areas contested at the start of the Impulse'),
    ('CheminAsk', '', 'A French Battle declared in a Chemin Creux Area, waiting for the British answer: area|committed'),
    ('CheminDone', '', 'Areas where the Chemin Creux reserve was called this Impulse'),
    ('Moving', '', 'true once the Movement Phase of a Tactical Action has begun (6.2.2)'),
    ('LastBy', '', 'Who made the last action: French, Allies, Solitaire or Bot (Undo is offered to them only)'),
    ('Activated', '', 'Tactical Leaders activated this Impulse'),
    ('ActivatedArt', '', 'Artillery activated this Impulse'),
    ('Moved', '', 'Blocks moved this Impulse, with the Area each started from'),
    ('Battles', '', 'Areas whose battle was resolved this Impulse'),
    ('BattleOn', '', 'The Battle being fought step by step: Area|attacker|committed|FR|loser hits|winner hits|stage'),
    ('Options', '', 'Optional rules in use'),
    ('Deployed', 'false', 'Armies deployed'),
    ('Prussians', '', 'Prussian arrivals made'),
    ('Reorganized', '', 'Factions that have reorganized this turn'),
    ('Arriving', '', 'Reinforcements drawn and waiting to be placed'),
    ('Result', '', 'How the game ended'),
    ('Bot', '', 'Sides the solitaire bot plays: French, Allies or both'),
    ('BotAllies', 'Defend', 'The Allied bot: Defend until the Prussians arrive and the French waver, then Attack'),
    ('Mode', 'Enforced', 'How the rules apply: Enforced (only legal actions) or Free (checked and logged, never refused)'),
])

# ---- main map


def area_board(x, name, image, zones):
    """Like vmod.board, but a zone with no regions is named by its own name ($name$): an Area is a place,
    so moves report "Area 52 (Château de Goumont)", and a zone with regions by the region (a track box)."""
    x.open(V.MAPP + 'BoardPicker', addColumnText='Add column', addRowText='Add row', boardPrompt='Select board',
           slotHeight=125, slotScale=0.2, slotWidth=350, title='Choose Boards')
    x.open(V.BP + 'Board', image=image, name=name, reversible='false', color='', width=0, height=0)
    x.open(V.BP + 'board.ZonedGrid')
    for zname, path, regions, _ in zones:
        x.open(V.BP + 'board.mapgrid.Zone', highlightProperty='',
               locationFormat='$gridLocation$' if regions else '$name$', name=zname, path=path,
               useHighlight='false', useParentGrid='false')
        if regions:
            x.open(V.BP + 'board.RegionGrid', fontsize=9, snapto='true', visible='false')
            for n, rx, ry in regions:
                x.leaf(V.BP + 'board.Region', name=n, originx=rx, originy=ry)
            x.close()
        x.close()
    x.close()
    x.close()
    x.close()


V.open_map(x, MAP)
MAP_CLASS = 'VASSAL.build.module.Map'
if custom:
    # the main map draws the Flat and the two Standing views (W200Map, a Vassal Map)
    MAP_CLASS = f'{PKG}.W200Map'
    x.lines[-1] = x.lines[-1].replace('<VASSAL.build.module.Map ', f'<{MAP_CLASS} ', 1)
    x.stack[-1] = MAP_CLASS
zones = []
for a in AREAS:
    path = ';'.join(f'{px},{py}' for px, py in a['poly'])
    zones.append((L.area_title(a), path, [], None))
track = [(n, L.TRACK_X, y) for n, y in L.BRITISH_MORALE + L.FRENCH_MORALE + L.TURN_TRACK]
track += [(f'Initiative Disc, {side} end', dx, dy) for side, (dx, dy) in L.DISC_AT.items()]
zones.append(('Tracks', V.rect(0, 0, 250, L.BOARD_H), track, None))
# the table beside the board: the Reserve Pools (draw bags), the armies not yet deployed, the Prussian losses
for key, (title, box) in L.SIDE_BOXES.items():
    regions = []
    if key.endswith('_pool'):
        regions = [(title, (box[0] + box[2]) // 2, (box[1] + box[3]) // 2 + 20)]
    elif key == 'prussian_dead':                         # one pile under an icon (W200Map.lost)
        regions = [(title, (box[0] + box[2]) // 2, (box[1] + box[3]) // 2 + 20)]
    if key == 'prussian_setup':                          # a row for each corps, by the turn it arrives
        for turn in sorted(L.PRUSSIAN_CORPS_TURN.values()):
            zones.append((prussian_zone(turn), V.rect(*L.prussian_row(turn)), [], None))
    zones.append((title, V.rect(*box), regions, None))
# last, so they only catch what no other zone does: the log says where a block went instead of Vassal's "offboard"
# (the review, 4 Dec 2026: "moves within offboard")
zones.append(('Beside the board', V.rect(L.BOARD_W, 0, L.TABLE_W, L.BOARD_H), [], None))
zones.append(('the board, outside the Areas', V.rect(0, 0, L.BOARD_W, L.BOARD_H), [], None))
area_board(x, BOARD, L.TABLE_IMAGE, zones)
x.leaf(V.MAPP + 'StackMetrics', bottom=40, color='', disabled='false', downDistance=-6, exSepX=40, exSepY=40,
       unexSepX=8, unexSepY=8, top=38)
for cls in ('ForwardToKeyBuffer', 'Scroller', 'ForwardToChatter', 'MenuDisplayer', 'MapCenterer',
            'StackExpander', 'KeyBufferer', 'SelectionHighlighters'):
    x.leaf(V.MAPP + cls)
x.leaf(f'{PKG}.RulesMover' if custom else V.MAPP + 'PieceMover')
x.leaf(f'{PKG}.LastMoved' if custom else V.MAPP + 'HighlightLastMoved', color='255,200,0', enabled='true', thickness=3)
x.leaf(V.MAPP + 'ImageSaver', buttonText='Save image', canHide='false', hotkey='', icon='',
       tooltip='Save the map as an image')
# the zoom levels and keys, without toolbar buttons (Mark, 4 Dec 2026): the map's own buttons zoom (ZoomKeys)
x.leaf(f'{PKG}.ZoomKeys' if custom else V.MAPP + 'Zoomer', inButtonText='+', inIconName='', inTooltip='Zoom in', outButtonText='-',
       outIconName='', outTooltip='Zoom out', pickButtonText='Zoom', pickIconName='', pickTooltip='Select Zoom',
       zoomInKey='61,130', zoomLevels='0.2,0.3,0.4,0.5,0.7,1.0,1.4', zoomStart=3, zoomOutKey='45,130',
       zoomPickKey='61,195')
x.leaf(V.MAPP + 'CounterDetailViewer', borderWidth=0, centerAll='false', centerText='false',
       combineCounterSummary='false', counterReportFormat='', delay=500, description='Mouse-over zoom',
       display='from top-most layer only', emptyHexReportForma='$LocationName$', enableHTML='true',
       extraTextPadding=0, fgColor='0,0,0', fontSize=12, graphicsZoom=1.5, hotkey='', layerList='',
       minDisplayPieces=1, propertyFilter='{Unit=="Block" || Unit=="Cube" || Unit=="TurnMarker"}', showDeck='false', showMoveSelected='false',
       showNoStack='false', showNonMovable='false', showOverlap='false', showgraph='true', showtext='true',
       showtextsingle='true', stretchWidthSummary='false', summaryReportFormat='$LocationName$',
       unrotatePieces='false', version=4, verticalOffset=0, verticalTopText=5, zoomlevel=1.0)
if custom:
    x.leaf(f'{PKG}.Overlay')         # Area control cubes and highlights drawn by the rules code
# the Reserve Pools: draw bags (decks) on the table beside the board
for key in ('french_pool', 'british_pool', 'prussian_pool'):
    title, (bx0, by0, bx1, by1) = L.SIDE_BOXES[key]
    x.leaf(V.MAPP + 'DrawPile', name=title, owningBoard=BOARD, x=(bx0 + bx1) // 2, y=(by0 + by1) // 2 + 20,
           width=L.BLOCK + 10, height=L.BLOCK + 10, allowMultiple='false', allowSelect='false', faceDown='Never',
           drawFaceUp='false', shuffle='Always', reversible='false', draw='true', color='0,0,0',
           reshufflable='false', reportFormat='', canSave='false', maxStack=10, expressionCounting='false',
           countExpressions='', hotkeyOnEmpty='false', emptyHotkey='', restrictOption='false',
           restrictExpression='', deckRestrictAccess='false', deckOwners='',
           shuffleFormat='$playerSide$ shuffles $deckName$', shuffleCommand='Shuffle', shuffleHotkey='')
for brd, name, px, py, slots in STACKS_MAIN:
    V.setup_stack(x, brd, name, px, py, slots)
x.close(MAP_CLASS)

# ---- markers window: control cubes, for play by hand
x.open(V.P + 'PieceWindow', hidden='false', hotkey='', icon='', name='Markers', scale=1.0, text='Markers',
       tooltip='Control cubes and markers')
x.open('VASSAL.build.widget.ListWidget', divider=150, entryName='Markers', height=300, scale=1.0, width=220)
for side, p in CUBES.items():
    x.leaf('VASSAL.build.widget.PieceSlot', p, entryName=f'{side} control cube', gpid=x.slot_gpid(), height=L.CUBE, width=L.CUBE)
x.close()
x.close()

V.notes(x, icon='icon_notes.png')
if custom:
    x.leaf(f'{PKG}.Engine')          # the rules: the Waterloo 200 toolbar, state, checks and battles
x.close('VASSAL.launch.BasicModule')

with open(os.path.join(WORK, 'buildFile.xml'), 'w', encoding='utf-8') as f:
    f.write(x.text())
with open(os.path.join(WORK, 'moduledata'), 'w', encoding='utf-8') as f:
    f.write(V.moduledata(NAME, VERSION, CFG['description'], CFG['vassalVersion']))

# ------------------------------------------------------------------ data for the rules code, help, licence


def _inside(pt, poly):
    x, y = pt
    c = False
    for i in range(len(poly)):
        (x1, y1), (x2, y2) = poly[i], poly[(i + 1) % len(poly)]
        if (y1 > y) != (y2 > y) and x < (x2 - x1) * (y - y1) / (y2 - y1) + x1:
            c = not c
    return c


def _edge_distance(p, poly):
    best = 1e9
    for i in range(len(poly)):
        (x1, y1), (x2, y2) = poly[i], poly[(i + 1) % len(poly)]
        dx, dy = x2 - x1, y2 - y1
        t = max(0, min(1, ((p[0] - x1) * dx + (p[1] - y1) * dy) / ((dx * dx + dy * dy) or 1)))
        best = min(best, math.hypot(p[0] - x1 - t * dx, p[1] - y1 - t * dy))
    return best


def spots(a):
    """Two places in an Area to put blocks, clear of its printed circle and of each other: the first for the
    side that holds it, the second for the side that contests it."""
    cands = []
    for r in (95, 110, 125, 140, 160, 185):
        for k in range(16):
            t = k * math.pi / 8
            p = (round(a['cx'] + r * math.cos(t)), round(a['cy'] + r * math.sin(t)))
            if _inside(p, a['poly']):
                cands.append((_edge_distance(p, a['poly']), p))
    cands.sort(reverse=True)
    first = cands[0][1]
    second = next((p for d, p in cands if d >= 42 and math.dist(p, first) >= 90), None)
    if second is None:
        second = (first[0] + 45, first[1] + 45)
    return first, second


def slots(a):
    """Places for blocks in an Area, side by side and not stacked (Mark, 3 Dec 2026: "rather than stacking blocks
    distribute them sensibly within their area"): a grid a block and a gap apart, inside the Area's outline and
    clear of its printed circle, shifted to fit as many as the Area's shape allows."""
    poly = a['poly']
    xs = [p[0] for p in poly]
    ys = [p[1] for p in poly]
    best = []
    for step, edge, ring in ((92, 44, 95), (88, 36, 88), (84, 30, 80)):
        for ox in range(0, step, step // 4):
            for oy in range(0, step, step // 4):
                got = []
                for x in range(min(xs) - step + ox, max(xs) + step, step):
                    for y in range(min(ys) - step + oy, max(ys) + step, step):
                        if (_inside((x, y), poly) and _edge_distance((x, y), poly) >= edge
                                and math.dist((x, y), (a['cx'], a['cy'])) >= ring):
                            got.append((x, y))
                if len(got) > len(best):
                    best = got
        if len(best) >= 2 * min(a['stack'], 4):
            break
    return best


os.makedirs(os.path.join(WORK, 'w200'))
with open(os.path.join(WORK, 'w200', 'areas.txt'), 'w', encoding='utf-8') as f:
    # id|label|title|terrain|bonus|stack|victory|chemin|start|cx|cy|adj,adj|icons|x,y;x,y (block spots)
    # |x,y;x,y;... (the places for blocks, side by side)
    for a in AREAS:
        (s1, s2) = spots(a)
        f.write('|'.join([a['id'], a['label'], L.area_title(a), a['terrain'], str(a['bonus']), str(a['stack']),
                          'Y' if a['victory'] else 'N', a['chemin'] or '-', a['start'], str(a['cx']), str(a['cy']),
                          ','.join(a['adj']), ','.join(a['icons']) or '-',
                          f'{s1[0]},{s1[1]};{s2[0]},{s2[1]}',
                          ';'.join(f'{x},{y}' for x, y in slots(a)) or f'{s1[0]},{s1[1]}']) + '\n')
shutil.copy(os.path.join(ROOT, 'data', 'units.csv'), os.path.join(WORK, 'w200', 'units.csv'))

# the translations: for each key players may read (data/i18n/keys.tsv, from test/I18nKeys.java) whose English is in
# strings.tsv, its words in that language; Vassal reads Module_<lang>.properties (ISO 8859-1 with \\u escapes)
def prop_escape(t, key=False):
    out = []
    for i, ch in enumerate(t):
        if ch == '\\': out.append('\\\\')
        elif ch in ':=#!' or (key and ch == ' ') or (ch == ' ' and i == 0): out.append('\\' + ch)
        elif ord(ch) > 126 or ord(ch) < 32: out.append('\\u%04x' % ord(ch) if ord(ch) < 0x10000 else ch)
        else: out.append(ch)
    return ''.join(out)


words = {row[0]: row[1:] for row in I18N[1:]}
keys = [l.rstrip('\n').split('\t', 1) for l in open(os.path.join(ROOT, 'data', 'i18n', 'keys.tsv'), encoding='utf-8')
        if l.strip() and not l.startswith('#')]
for i, lang in enumerate(I18N_LANGS):
    lines = [f'# Waterloo 200: {lang} (src/build.py from data/i18n)']
    for k, en in keys:
        w = words.get(en.replace('\\n', '\n'))
        if w and i < len(w) and w[i]:
            lines.append(prop_escape(k, True) + '=' + prop_escape(w[i]))
    open(os.path.join(WORK, f'Module_{lang}.properties'), 'w', encoding='latin-1').write('\n'.join(lines) + '\n')
print(f'translations: {", ".join(I18N_LANGS)}; {sum(1 for k, en in keys if en in words)} of {len(keys)} texts')

# the rules code's own words (Tr.java): data/i18n/ui/<lang>.properties (UTF-8) packed as w200/i18n/<lang>.properties.
# Checked here: every key the code asks for is in en.properties; every other language has only English's keys, each
# with the same {n} placeholders. A key a language lacks is shown in English (counted, not refused).
def read_props(path):
    out, key, val = {}, None, None
    for raw in open(path, encoding='utf-8'):
        line = raw.rstrip('\n')
        if key is None:
            t = line.lstrip()
            if not t or t[0] in '#!':
                continue
            m = re.match(r'([^=:\s]+)\s*[=:]\s*(.*)$', t)
            if not m:
                raise SystemExit(f'{path}: cannot read line: {line}')
            key, val = m.group(1), m.group(2)
        else:
            val += line.lstrip()
        if val.endswith('\\') and not val.endswith('\\\\'):
            val = val[:-1]
            continue
        out[key] = val
        key = None
    return out


UI = os.path.join(ROOT, 'data', 'i18n', 'ui')
ui_en = read_props(os.path.join(UI, 'en.properties'))
used = set()
for jf in glob.glob(os.path.join(ROOT, 'java', 'src', PKG, '*.java')):
    used |= set(re.findall(r'Tr\.t\("([^"]+)"', open(jf, encoding='utf-8').read()))
missing_en = sorted(k for k in used if k not in ui_en)
if missing_en:
    raise SystemExit('Tr.t keys with no English in data/i18n/ui/en.properties: ' + ', '.join(missing_en))
os.makedirs(os.path.join(WORK, 'w200', 'i18n'), exist_ok=True)
cover = []
for f in sorted(os.listdir(UI)):
    if not f.endswith('.properties'):
        continue
    lang = f[:-len('.properties')]
    tr = read_props(os.path.join(UI, f))
    for k, v in tr.items():
        if k not in ui_en:
            raise SystemExit(f'data/i18n/ui/{f}: {k} is not in en.properties')
        if sorted(set(re.findall(r'\{\d+\}', v))) != sorted(set(re.findall(r'\{\d+\}', ui_en[k]))):
            raise SystemExit(f'data/i18n/ui/{f}: {k} has other {{n}} placeholders than the English')
    shutil.copyfile(os.path.join(UI, f), os.path.join(WORK, 'w200', 'i18n', f))
    if lang != 'en':
        cover.append(f'{lang} {len(tr)}')
print(f'module words: {len(ui_en)} in English; ' + ', '.join(cover))

# the rule books (Help > Rules, RuleBooks.java): a book with a URL is the publisher's own published copy, opened in the
# browser (core-rules: no publisher rule book inside the .vmod); the others (player aids) are the publisher's PDFs from
# $ART_DIR/rules, copied byte for byte into rules/ (not images/, which Vassal cuts into tiles); w200/rulebooks.txt lists them
RULES_SRC = os.path.join(os.environ.get('ART_DIR') or os.path.join(ROOT, 'art-private'), 'rules')
books = []
for line in open(os.path.join(ROOT, 'data', 'rulebooks.csv'), encoding='utf-8'):
    if line.strip() and not line.startswith('#'):
        f = line.strip().split('|')[0]
        if len(line.strip().split('|')) > 5 and line.strip().split('|')[5]:
            books.append(line.strip())   # the publisher's own copy online: a link, nothing carried
        elif os.path.isfile(os.path.join(RULES_SRC, f)):
            os.makedirs(os.path.join(WORK, 'rules'), exist_ok=True)
            shutil.copyfile(os.path.join(RULES_SRC, f), os.path.join(WORK, 'rules', f))
            books.append(line.strip())
with open(os.path.join(WORK, 'w200', 'rulebooks.txt'), 'w', encoding='utf-8') as f:
    f.write(''.join(b + '\n' for b in books))
print(f'rule books: {len(books)} carried' + ('' if books else ' (none: build with ART_DIR holding rules/)'))

shutil.copytree(os.path.join(ROOT, 'help'), os.path.join(WORK, 'help'))
# the wooden-piece sounds (made by src/sounds.py, kept in assets/sounds so deliver.sh saves them in the delivery folder too)
shutil.copytree(os.path.join(ROOT, 'assets', 'sounds'), os.path.join(WORK, 'sounds'))
# the Help page, in English (help/index.html) and translated (help/<lang>/index.html; help/README.md). A translation
# with a different number of sections than the English has fallen behind it: said here, not failed (the English page
# is linked from every translation)
_sections = lambda h: len(re.findall(r'<h2[ >]', h))
for _root, _, _files in os.walk(os.path.join(WORK, 'help')):
    for _f in _files:
        if not _f.endswith('.html'):
            continue
        _p = os.path.join(_root, _f)
        html = open(_p, encoding='utf-8').read().replace('@NAME@', NAME).replace('@VERSION@', VERSION)
        open(_p, 'w', encoding='utf-8').write(html)
_en = _sections(open(os.path.join(WORK, 'help', 'index.html'), encoding='utf-8').read())
_behind = []
for _l in sorted(os.listdir(os.path.join(WORK, 'help'))):
    _p = os.path.join(WORK, 'help', _l, 'index.html')
    if os.path.exists(_p) and _sections(open(_p, encoding='utf-8').read()) != _en:
        _behind.append(_l)
print('help pages: English' + ''.join(', ' + l for l in sorted(os.listdir(os.path.join(WORK, 'help')))
                                       if os.path.isdir(os.path.join(WORK, 'help', l)))
      + (f'; behind the English (sections differ): {", ".join(_behind)}' if _behind else ''))
if os.path.exists(os.path.join(WORK, 'help', 'README.md')):
    os.remove(os.path.join(WORK, 'help', 'README.md'))   # notes for the module's makers, not a page
# the Help pages, one folder per language: core's V.pack() zips them, folder entries first (core PR 6)
for f in ('LICENSE.txt', 'CREDITS.txt', 'CHANGELOG.txt'):
    p = os.path.join(ROOT, 'module', f)
    if os.path.exists(p):
        shutil.copy(p, os.path.join(WORK, f))
if custom:
    shutil.copytree(os.path.join(OUT, 'modcode', PKG), os.path.join(WORK, PKG))
    # the shared pieces: core's vmcore (logs, reports, films) and vassal-base's vbase (the Vassal fixes)
    for shared in ('vmcore', 'vbase'):
        if os.path.isdir(os.path.join(OUT, 'modcode', shared)):
            shutil.copytree(os.path.join(OUT, 'modcode', shared), os.path.join(WORK, shared))

vmod_name = f"{NAME.replace(' ', '')}_v{VERSION}.vmod"
dist = os.path.join(ROOT, 'dist', vmod_name)
V.pack(WORK, dist)
with open(os.path.join(OUT, 'vmod.txt'), 'w') as f:
    f.write(dist)
print(f'wrote {dist}: {len(PIECES)} blocks, {len(AREAS)} Areas, custom code {"in" if custom else "none"}')
