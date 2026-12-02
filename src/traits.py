"""Trait encodings this game needs beyond the core's seq.py (game file).

Each helper returns (type, state) like seq.py's, for seq.add_piece(). The layouts follow Vassal 3.8.0's
myGetType()/myGetState() for each trait (VASSAL.counters.Obscurable, FreeRotator, Restricted,
DynamicProperty); test/Check.java checks the pieces behave as these say.
"""
from seq import enc, ks as _ks


def ks(key):
    """A key as a code (with Ctrl) or a (code, modifiers) pair."""
    return _ks(*key) if isinstance(key, tuple) else _ks(key)


def mask(key, back_image, owner_overlay, mask_name, sides, cmd='Conceal', owner=None):
    """Obscurable (Mask), display style G: others see back_image; the owner sees the face with
    owner_overlay drawn over it. sides: the sides that may see and unmask it. owner: the side the piece
    starts concealed by (None: starts revealed)."""
    t = [ks(key), back_image, cmd, 'G' + owner_overlay, mask_name, 'sides:' + enc(sides, ':'),
         'Peek', 'Conceal', 'true', '', '']
    return ('obs;' + enc(t, ';'), enc([owner or 'null', ''], ';'))


def rotate4(name, cw_key, ccw_key, cw_text, ccw_text, start=0):
    """Can Rotate with 4 fixed facings (90 degrees). Property <name>_Facing is 1..4."""
    t = ['4', ks(cw_key), ks(ccw_key), cw_text, ccw_text, '', '', name, name, '', '', '', 'false']
    return ('rotate;' + enc(t, ';'), str(start))


def restrict(sides):
    """Restricted Access: only these sides may move the piece or use its commands."""
    return ('restrict;' + enc([enc(sides, ','), 'false', 'true', 'Owner only'], ';'), '')


def dyn(name, value=''):
    """Dynamic Property with no commands: a per-piece value the custom code reads and sets."""
    return ('PROP;' + enc([name, 'false,0,100,false', '', name], ';'), str(value))
