package waterloo200;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.Path2D;

/**
 * Solid blocks and cubes for the standing views (Mark, 2 Dec 2026: "I want to see 3d cube and blocks in iso-metric
 * and perspective views; the angle onto a block should be per GMT style standards"). As in Mark's Commands &amp;
 * Colors UE modules (ccnapoleonics-ue BoardCanvas, "the block pictures"): the block stands upright with its sticker
 * face towards the player, to size, and its depth is drawn in one oblique (cabinet) projection, at half length, 30
 * degrees above the horizontal, so the right side and the top show. A Waterloo 200 block is 16 x 16 mm and 8 mm
 * thick (Mark's figure; the rules give none); the control cubes are cubes.
 */
final class Solid {
  private Solid() { }

  /** Face size of a block at zoom 1 (the sticker images are 82 pixels) is 16 mm: pixels per mm. */
  static final double PX_PER_MM = 82 / 16.0, DEPTH_MM = 8, THETA = Math.toRadians(30);

  /** The depth's offset on screen for a depth of d (any unit): across and up (negative y). */
  static double dx(double d) { return d / 2 * Math.cos(THETA); }
  static double dy(double d) { return -d / 2 * Math.sin(THETA); }

  /**
   * The body of a block whose face (piece shape bounds at zoom 1) is drawn at (x, y) at zoom z: the top and the right
   * side, behind the face, in the wood colour, with dark edges. The face itself is the piece's own drawing.
   */
  static void block(Graphics2D g, Rectangle face, int x, int y, double z, Color wood) {
    final double l = x + face.x * z, t = y + face.y * z, r = l + face.width * z, b = t + face.height * z;
    final double d = DEPTH_MM * PX_PER_MM * z;
    body(g, l, t, r, b, dx(d), dy(d), wood, Math.max(1, z * 1.2));
  }

  /** A cube of side s (drawing pixels) whose front face has its top-left at (x, y), in colour c with a light edge. */
  static void cube(Graphics2D g, double x, double y, double s, Color c) {
    body(g, x, y, x + s, y + s, dx(s), dy(s), c, Math.max(1, s / 17));
    g.setColor(c);
    g.fill(new java.awt.geom.Rectangle2D.Double(x, y, s, s));
    g.setColor(shade(c, 0.45));
    g.draw(new java.awt.geom.Rectangle2D.Double(x, y, s, s));
  }

  private static void body(Graphics2D g, double l, double t, double r, double b, double ox, double oy, Color c, double line) {
    final Path2D.Double top = new Path2D.Double();
    top.moveTo(l, t); top.lineTo(r, t); top.lineTo(r + ox, t + oy); top.lineTo(l + ox, t + oy); top.closePath();
    final Path2D.Double side = new Path2D.Double();
    side.moveTo(r, t); side.lineTo(r + ox, t + oy); side.lineTo(r + ox, b + oy); side.lineTo(r, b); side.closePath();
    g.setColor(shade(c, 1.3));
    g.fill(top);
    g.setColor(shade(c, 0.7));
    g.fill(side);
    g.setColor(new Color(20, 20, 20));
    g.setStroke(new BasicStroke((float) line, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.draw(top);
    g.draw(side);
  }

  static Color shade(Color c, double f) {
    if (f > 1) {
      return new Color(Math.min(255, (int) (c.getRed() + (255 - c.getRed()) * (f - 1))),
                       Math.min(255, (int) (c.getGreen() + (255 - c.getGreen()) * (f - 1))),
                       Math.min(255, (int) (c.getBlue() + (255 - c.getBlue()) * (f - 1))));
    }
    return new Color((int) (c.getRed() * f), (int) (c.getGreen() * f), (int) (c.getBlue() * f));
  }

  /** The wood colour of each faction's blocks (Game Components: blue, red and black blocks). */
  static Color wood(String faction) {
    return "French".equals(faction) ? new Color(40, 75, 170) : ("British".equals(faction) ? new Color(175, 30, 30)
                                                                                              : new Color(45, 45, 45));
  }
}
