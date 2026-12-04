package waterloo200;

import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.counters.Decorator;
import VASSAL.counters.EditablePiece;
import VASSAL.counters.GamePiece;
import VASSAL.counters.KeyCommand;
import VASSAL.counters.PieceEditor;
import VASSAL.counters.SimplePieceEditor;
import VASSAL.build.module.documentation.HelpFile;

import java.util.ArrayList;
import java.util.List;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Stroke;
import java.awt.geom.AffineTransform;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.event.InputEvent;
import javax.swing.KeyStroke;

/**
 * The rules trait, outermost on every piece (build.py adds it when the custom code is built). It draws each piece
 * with an outline that follows its edges. On a block it also reads the block's key commands before its other traits do: a step lost at minimum strength eliminates the block (3.6); a block at
 * full strength cannot regain a step; a reveal tells the rules code (activations, 3.9.1 and 3.10.1); an
 * elimination shows the block face up (6.2.3.1.9) and checks for victory.
 */
public class Rules extends Decorator implements EditablePiece {
  public static final String ID = "w200rules;";
  /** The outline of a revealed block in the Flat view. */
  static final Color REVEALED = new Color(240, 228, 66);

  public Rules() { this(ID, null); }

  public Rules(String type, GamePiece inner) {
    mySetType(type);
    setInner(inner);
  }

  @Override public void mySetType(String type) { }
  @Override public String myGetType() { return ID; }
  @Override public String myGetState() { return ""; }
  @Override public void mySetState(String state) { }
  @Override protected KeyCommand[] myGetKeyCommands() { return KeyCommand.NONE; }
  @Override public Command myKeyEvent(KeyStroke stroke) { return null; }

  static boolean is(KeyStroke s, int code) {
    return s != null && s.getKeyCode() == code && (s.getModifiers() & InputEvent.CTRL_DOWN_MASK) != 0
           && (s.getModifiers() & (InputEvent.SHIFT_DOWN_MASK | InputEvent.ALT_DOWN_MASK)) == 0;
  }

  @Override
  public Command keyEvent(KeyStroke stroke) {
    final Game.Block b = Engine.instance() == null ? null : Game.block(this);
    if (b == null) return piece.keyEvent(stroke);
    // rules enforced: a command that breaks a rule (an activation out of turn...) is taken back (Engine.vet)
    // a key pressed by the rules code itself while it acts (a battle's losses...) must not lose the checks that
    // action has already made: they are put back afterwards (else the outer action was never refused)
    final List<String> outer = new ArrayList<>(Engine.FIRED);
    Engine.FIRED.clear();
    final Command c = outer.isEmpty() ? Engine.marked(Engine.vet(blockKey(b, stroke))) : Engine.vet(blockKey(b, stroke));
    Engine.FIRED.clear();
    Engine.FIRED.addAll(outer);
    return c;
  }

  private Command blockKey(Game.Block b, KeyStroke stroke) {
    // by hand, with the rules enforced, a block neither loses nor regains steps: the rules code does that in Battles
    // (6.2.3.1.7), Deactivation (6.2.4) and Reorganization (6.4). Mark's game, 3 Dec 2026: three of his units were
    // eliminated by hand to get past a stop, each counting against French Morale (3.6)
    if (Engine.enforced() && "true".equals(Game.prop("Deployed"))
        && (is(stroke, Ops.KEY_ELIM) || is(stroke, Ops.KEY_REDUCE) || is(stroke, Ops.KEY_RESTORE))) {
      return Engine.check("3.5, 3.6", "with the rules enforced, blocks lose steps or are eliminated only by Battle losses"
          + " and Deactivation, and regain steps only by Reorganization; to correct the board by hand, switch to free play");
    }
    if (is(stroke, Ops.KEY_REDUCE) && b.atMinimum()) {
      // reduced below its minimum: eliminated (3.6)
      Command c = Ops.reveal(b).append(piece.keyEvent(Ops.ctrl(Ops.KEY_ELIM)));
      return c.append(Engine.instance().eliminated(b));
    }
    if (is(stroke, Ops.KEY_RESTORE) && b.step() == 0) return new NullCommand();
    if (is(stroke, Ops.KEY_POOL) && Engine.enforced() && "true".equals(Game.prop("Deployed")) && b.area() != null) {
      // a deployed block goes back to the Reserve Pool only as a Reinforcement that cannot be placed (5.0), which the
      // game does itself (the review, 4 Dec 2026: Ctrl+P took a deployed block off the board unchecked)
      return Engine.check("5.0", "with the rules enforced, a block on the board goes back to the Reserve Pool only as a"
          + " Reinforcement that cannot be placed; to correct the board by hand, switch to free play");
    }
    if (is(stroke, Ops.KEY_POOL)) {
      // back to the Reserve Pool: hidden from everyone there (Ops.poolMask)
      final Command c = piece.keyEvent(stroke);
      return c == null ? Ops.poolMask(this, true) : c.append(Ops.poolMask(this, true));
    }
    if (is(stroke, Ops.KEY_ELIM)) {
      Command c = Ops.reveal(b).append(piece.keyEvent(stroke));
      return c.append(Engine.instance().eliminated(b));
    }
    if (is(stroke, Ops.KEY_REVEAL)) {
      final boolean was = b.revealed();
      final Command c = piece.keyEvent(stroke);
      if (!was && b.revealed()) return c == null ? Engine.instance().revealed(b) : c.append(Engine.instance().revealed(b));
      return c;
    }
    return piece.keyEvent(stroke);
  }

  @Override
  public void draw(Graphics g, int x, int y, Component obs, double zoom) {
    piece.draw(g, x, y, obs, zoom);
    if (!(g instanceof Graphics2D)) return;
    // an outline that follows the piece's edges
    final Graphics2D g2 = (Graphics2D) g;
    final Object aa = g2.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
    final Stroke st = g2.getStroke();
    final Color col = g2.getColor();
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    final AffineTransform t = AffineTransform.getTranslateInstance(x, y);
    t.scale(zoom, zoom);
    final Shape sh = t.createTransformedShape(piece.getShape());
    if (View.colourBlind() && "British".equals(getProperty("Faction"))
        && ("Cube".equals(getProperty("Unit")) || Boolean.TRUE.equals(getProperty(VASSAL.counters.Properties.OBSCURED_TO_ME)))) {
      // colour blindness: the British red shown as orange with white diagonal stripes (the back of a block, a cube)
      final Shape clip = g2.getClip();
      g2.clip(sh);
      g2.setColor(new Color(232, 128, 16, 190));
      g2.fill(sh);
      g2.setColor(new Color(255, 255, 255, 150));
      g2.setStroke(new java.awt.BasicStroke((float) Math.max(1, 3 * zoom)));
      final Rectangle bb = sh.getBounds();
      for (int d = -bb.height; d < bb.width; d += Math.max(4, (int) Math.round(12 * zoom))) {
        g2.drawLine(bb.x + d, bb.y + bb.height, bb.x + d + bb.height, bb.y);
      }
      g2.setClip(clip);
    }
    View.drawOutline(g2, new Shape[] {sh}, zoom);
    if (View.mode() == 0 && W200Map.laidDown(this)) {
      // the Flat view: a revealed block in an Area has a yellow outline with a dark keyline (Okabe-Ito yellow, read by
      // every kind of colour vision against the blue, red and black blocks; Mark, 4 Dec 2026)
      g2.setColor(new Color(20, 20, 20, 220));
      g2.setStroke(new java.awt.BasicStroke((float) Math.max(5, 10 * zoom)));
      g2.draw(sh);
      g2.setColor(REVEALED);
      g2.setStroke(new java.awt.BasicStroke((float) Math.max(3, 6 * zoom)));
      g2.draw(sh);
    }
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, aa);
    g2.setStroke(st);
    g2.setColor(col);
  }

  @Override
  public Rectangle boundingBox() {
    final Rectangle r = piece.boundingBox();
    r.grow(2, 2);
    return r;
  }

  @Override public Shape getShape() { return piece.getShape(); }
  @Override public String getName() { return piece.getName(); }
  @Override public String getDescription() { return "Waterloo 200 rules"; }
  @Override public HelpFile getHelpFile() { return null; }
  @Override public PieceEditor getEditor() { return new SimplePieceEditor(this); }
}
