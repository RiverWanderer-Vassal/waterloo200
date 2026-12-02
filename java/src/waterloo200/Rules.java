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

import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Stroke;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.event.InputEvent;
import javax.swing.KeyStroke;

/**
 * The rules trait, outermost on every piece (build.py adds it when the custom code is built). It draws each piece
 * with an outline that follows its edges, and each block as a standing 16 x 16 x 8 mm block in the 3D view. On a
 * block it also reads the
 * block's key commands before its other traits do: a step lost at minimum strength eliminates the block (3.6); a block at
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

  /** Face size of a block at zoom 1 (the sticker images are 82 pixels): 16 mm, so the pixels per mm. */
  static final double FACE = 82, K = FACE / View.W;

  private String cacheKey;
  private BufferedImage cache;

  private boolean block() { return "Block".equals(piece.getProperty("Unit")); }

  @Override
  public void draw(Graphics g, int x, int y, Component obs, double zoom) {
    if (!(g instanceof Graphics2D)) { piece.draw(g, x, y, obs, zoom); return; }
    final Graphics2D g2 = (Graphics2D) g;
    final Object aa = g2.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
    final Object ip = g2.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
    final Stroke st = g2.getStroke();
    final Color col = g2.getColor();
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    if (block() && View.threeD()) {
      final AffineTransform saved = g2.getTransform();
      g2.translate(x, y);
      final double k = K * zoom;
      final Object f = piece.getProperty("Faction");
      View.drawBody(g2, k, View.wood(f == null ? "" : f.toString()));
      // the face: the block as Vassal draws it (sticker or back, turned for its steps), laid on the long face
      final BufferedImage img = face(obs, zoom);
      g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      final java.awt.Shape[] fs = View.faces(k);
      final java.awt.Shape clip = g2.getClip();
      g2.clip(fs[1]);
      g2.drawImage(img, View.faceTransform(k, img.getWidth(), img.getHeight()), null);
      g2.setClip(clip);
      View.drawOutline(g2, fs, zoom);
      g2.setTransform(saved);
    }
    else {
      piece.draw(g, x, y, obs, zoom);
      // an outline that follows the piece's edges
      final AffineTransform t = AffineTransform.getTranslateInstance(x, y);
      t.scale(zoom, zoom);
      View.drawOutline(g2, new java.awt.Shape[] {t.createTransformedShape(piece.getShape())}, zoom);
    }
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, aa);
    if (ip != null) g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, ip);
    g2.setStroke(st);
    g2.setColor(col);
  }

  /** The block drawn flat by its own traits, at twice the zoom (kept sharp when laid on the face); cached. */
  private BufferedImage face(Component obs, double zoom) {
    final double z = zoom * 2;
    final String key = piece.getState() + "|" + piece.getProperty(VASSAL.counters.Properties.OBSCURED_TO_ME) + "|" + z;
    if (key.equals(cacheKey) && cache != null) return cache;
    final Rectangle r = piece.getShape().getBounds();   // the face itself (the bounding box has a margin)
    final int w = Math.max(1, (int) Math.ceil(r.width * z)), h = Math.max(1, (int) Math.ceil(r.height * z));
    final BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D ig = img.createGraphics();
    ig.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    piece.draw(ig, (int) Math.round(-r.x * z), (int) Math.round(-r.y * z), obs, z);
    ig.dispose();
    cacheKey = key;
    cache = img;
    return img;
  }

  @Override
  public Rectangle boundingBox() {
    if (!block() || !View.threeD()) {
      final Rectangle r = piece.boundingBox();
      r.grow(2, 2);
      return r;
    }
    final Rectangle r = View.silhouette(K).getBounds();
    r.grow(3, 3);
    return r;
  }

  @Override public Shape getShape() { return block() && View.threeD() ? View.silhouette(K) : piece.getShape(); }
  @Override public String getName() { return piece.getName(); }
  @Override public String getDescription() { return "Waterloo 200 rules"; }
  @Override public HelpFile getHelpFile() { return null; }
  @Override public PieceEditor getEditor() { return new SimplePieceEditor(this); }
}
