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

import java.awt.Component;
import java.awt.Graphics;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.event.InputEvent;
import javax.swing.KeyStroke;

/**
 * The rules trait, outermost on every block (build.py adds it when the custom code is built). It reads the block's
 * key commands before its other traits do: a step lost at minimum strength eliminates the block (3.6); a block at
 * full strength cannot regain a step; a reveal tells the rules code (activations, 3.9.1 and 3.10.1); an
 * elimination shows the block face up (6.2.3.1.9) and checks for victory.
 */
public class Rules extends Decorator implements EditablePiece {
  public static final String ID = "w200rules;";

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
    if (is(stroke, Ops.KEY_REDUCE) && b.atMinimum()) {
      // reduced below its minimum: eliminated (3.6)
      Command c = Ops.reveal(b).append(piece.keyEvent(Ops.ctrl(Ops.KEY_ELIM)));
      return c.append(Engine.instance().eliminated(b));
    }
    if (is(stroke, Ops.KEY_RESTORE) && b.step() == 0) return new NullCommand();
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

  /** Face size of a block at zoom 1 (the sticker images are 82 pixels). */
  static final double FACE = 82;

  @Override
  public void draw(Graphics g, int x, int y, Component obs, double zoom) {
    if (View.threeD() && g instanceof java.awt.Graphics2D) {
      final Object f = piece.getProperty("Faction");
      View.drawBody((java.awt.Graphics2D) g, x, y, FACE * zoom, View.wood(f == null ? "" : f.toString()));
    }
    piece.draw(g, x, y, obs, zoom);
  }

  @Override
  public Rectangle boundingBox() {
    final Rectangle r = piece.boundingBox();
    return View.threeD() ? View.bounds(r, FACE) : r;
  }
  @Override public Shape getShape() { return piece.getShape(); }
  @Override public String getName() { return piece.getName(); }
  @Override public String getDescription() { return "Waterloo 200 rules"; }
  @Override public HelpFile getHelpFile() { return null; }
  @Override public PieceEditor getEditor() { return new SimplePieceEditor(this); }
}
