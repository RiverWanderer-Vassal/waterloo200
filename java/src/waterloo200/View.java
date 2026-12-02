package waterloo200;

import VASSAL.build.GameModule;
import VASSAL.build.module.Map;
import VASSAL.configure.BooleanConfigurer;
import VASSAL.configure.Configurer;
import VASSAL.configure.StringEnumConfigurer;
import VASSAL.preferences.Prefs;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.RenderingHints;

/**
 * How the blocks are drawn: flat (2D) or as solid blocks (3D), and for 3D the viewing angle (tilt) and the corner
 * they are seen from (rotate). These are each player's own Preferences (tab "Waterloo 200"), also in the toolbar
 * menu; they change only the drawing, never the game. Board and stickers stay face-on so they stay readable.
 */
public final class View {
  private View() { }

  public static final String TAB = "Waterloo 200";
  public static final String P3D = "W200_3D", PTILT = "W200_Tilt", PFROM = "W200_ViewFrom", PINFO = "W200_AreaInfo", PHINTS = "W200_Hints";
  public static final String[] TILTS = {"Low", "Medium", "High"};
  public static final String[] FROM = {"From the south-east", "From the south-west", "From the north-east", "From the north-west"};

  /** Block size in mm (Mark's figures; the rules give none): 16 wide, 16 high, 8 thick, standing on edge. */
  public static final double W = 16, H = 16, D = 8;

  static void install() {
    final Prefs prefs = GameModule.getGameModule().getPrefs();
    if (prefs.getOption(P3D) != null) return;
    add(prefs, new BooleanConfigurer(P3D, "Draw the blocks in 3D (untick for the flat 2D view)", Boolean.TRUE));
    add(prefs, new StringEnumConfigurer(PTILT, "3D viewing angle (tilt)", TILTS));
    add(prefs, new StringEnumConfigurer(PFROM, "3D blocks seen (rotate)", FROM));
    add(prefs, new BooleanConfigurer(PINFO, "Show Area information on mouse-over", Boolean.TRUE));
    add(prefs, new BooleanConfigurer(PHINTS, "After each Waterloo 200 menu action, say what comes next", Boolean.TRUE));
    if (prefs.getValue(PTILT) == null || "".equals(prefs.getValue(PTILT))) prefs.setValue(PTILT, "Medium");
    if (prefs.getValue(PFROM) == null || "".equals(prefs.getValue(PFROM))) prefs.setValue(PFROM, FROM[0]);
  }

  private static void add(Prefs prefs, Configurer c) {
    prefs.addOption(TAB, c);
    c.addPropertyChangeListener(e -> repaint());
  }

  static void repaint() {
    for (Map m : Map.getMapList()) m.repaint();
  }

  static Object pref(String key) {
    final GameModule gm = GameModule.getGameModule();
    return gm == null || gm.getPrefs() == null ? null : gm.getPrefs().getValue(key);
  }

  public static void set(String key, Object value) { GameModule.getGameModule().getPrefs().setValue(key, value); repaint(); }

  public static boolean threeD() { return !Boolean.FALSE.equals(pref(P3D)); }
  public static boolean areaInfo() { return !Boolean.FALSE.equals(pref(PINFO)); }
  public static String tilt() { final Object o = pref(PTILT); return o == null || "".equals(o) ? "Medium" : o.toString(); }
  public static String from() { final Object o = pref(PFROM); return o == null || "".equals(o) ? FROM[0] : o.toString(); }

  /** Viewing angle above the table (tilt): the higher, the more of the blocks' tops shows. */
  static double elevation() { return Math.toRadians("Low".equals(tilt()) ? 30 : ("High".equals(tilt()) ? 60 : 45)); }

  /** The viewer's bearing from the block, measured from south towards east (rotate). */
  static double bearing() {
    final String f = from();
    return Math.toRadians(f.contains("south") ? (f.endsWith("east") ? 45 : -45) : (f.endsWith("east") ? 135 : -135));
  }

  /**
   * A point of the block (mm; x east, y north, z up, the block's centre at 0) on screen, relative to the piece's
   * centre, at k pixels per mm: a parallel (axonometric) projection, so every edge keeps its true proportion.
   */
  static Point2D.Double proj(double x, double y, double z, double k) {
    final double p = bearing(), e = elevation();
    final double sx = x * Math.cos(p) + y * Math.sin(p);
    final double up = (-x * Math.sin(p) + y * Math.cos(p)) * Math.sin(e) + z * Math.cos(e);
    return new Point2D.Double(sx * k, -up * k);
  }

  /** The block's visible faces, as screen polygons at k pixels per mm: [0] top, [1] the long face, [2] the end. */
  static Path2D.Double[] faces(double k) {
    final double x = W / 2, y = D / 2, z = H / 2;
    final double p = bearing();
    final double fy = Math.cos(p) > 0 ? -y : y;     // the long face towards the viewer: south or north
    final double fx = Math.sin(p) > 0 ? x : -x;     // the end towards the viewer: east or west
    return new Path2D.Double[] {
      poly(k, new double[][] {{-x, -y, z}, {x, -y, z}, {x, y, z}, {-x, y, z}}),
      poly(k, new double[][] {{-x, fy, z}, {x, fy, z}, {x, fy, -z}, {-x, fy, -z}}),
      poly(k, new double[][] {{fx, -y, z}, {fx, y, z}, {fx, y, -z}, {fx, -y, -z}}),
    };
  }

  private static Path2D.Double poly(double k, double[][] pts) {
    final Path2D.Double path = new Path2D.Double();
    for (int i = 0; i < pts.length; i++) {
      final Point2D.Double q = proj(pts[i][0], pts[i][1], pts[i][2], k);
      if (i == 0) path.moveTo(q.x, q.y); else path.lineTo(q.x, q.y);
    }
    path.closePath();
    return path;
  }

  /**
   * Maps an image of iw x ih pixels onto the long face: its top-left corner at the face's top edge, at the end
   * on the viewer's left.
   */
  static AffineTransform faceTransform(double k, double iw, double ih) {
    final double x = W / 2, y = D / 2, z = H / 2;
    final double p = bearing();
    final double fy = Math.cos(p) > 0 ? -y : y;
    final double left = Math.cos(p) > 0 ? -x : x, right = -left;
    final Point2D.Double o = proj(left, fy, z, k), r = proj(right, fy, z, k), d = proj(left, fy, -z, k);
    return new AffineTransform((r.x - o.x) / iw, (r.y - o.y) / iw, (d.x - o.x) / ih, (d.y - o.y) / ih, o.x, o.y);
  }

  /** The block's outline, at zoom 1, relative to the piece's centre (for the bounding box and for clicking). */
  static Shape silhouette(double k) {
    final Area a = new Area();
    for (Path2D.Double f : faces(k)) a.add(new Area(f));
    return a;
  }

  /** Draws the top and the end of the block, and the outline of every visible edge (after the face is drawn). */
  static void drawBody(Graphics2D g, double k, Color c) {
    final Path2D.Double[] f = faces(k);
    g.setColor(shade(c, 1.25)); g.fill(f[0]);
    g.setColor(shade(c, 0.65)); g.fill(f[2]);
  }

  static void drawOutline(Graphics2D g, Shape[] shapes, double zoom) {
    g.setColor(new Color(20, 20, 20));
    g.setStroke(new BasicStroke((float) Math.max(1, zoom * 1.2), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    for (Shape s : shapes) g.draw(s);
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
