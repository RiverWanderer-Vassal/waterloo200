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
import java.awt.Polygon;
import java.awt.Rectangle;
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

  /** Block depth as a share of its face: 16 x 16 mm blocks 8 mm thick (Mark's sizes; the rules give none). */
  public static final double DEPTH = 0.5;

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

  /**
   * Where the back of a block appears, relative to its face, for a face of size s. The blocks stand on edge, their
   * face (the sticker) towards the viewer, so the depth recedes away from the viewer's corner: seen from the
   * south-east the top and side show above and to the left. Drawn in true proportion (oblique projection, the face
   * kept square so it stays readable); the higher the viewing angle (tilt), the more of the top shows.
   */
  public static double[] offset(double s) {
    final double ang = "Low".equals(tilt()) ? 30 : ("High".equals(tilt()) ? 60 : 45);
    final double d = s * DEPTH, a = Math.toRadians(ang);
    final String f = from();
    final double sx = f.endsWith("east") ? -1 : 1;
    final double sy = f.contains("south") ? -1 : 1;
    return new double[] {sx * d * Math.cos(a), sy * d * Math.sin(a)};
  }

  /** The block's body behind its face (its top and one side), drawn before the face. (x, y) is the face's centre. */
  static void drawBody(Graphics2D g, int x, int y, double s, Color c) {
    final double[] o = offset(s);
    final int h = (int) Math.round(s / 2), ox = (int) Math.round(o[0]), oy = (int) Math.round(o[1]);
    final int x0 = x - h, y0 = y - h, x1 = x + h, y1 = y + h;
    final Object aa = g.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    // the horizontal band (top or bottom) and the vertical band (right or left) between face and back
    final int ye = oy < 0 ? y0 : y1, xe = ox > 0 ? x1 : x0;
    final Polygon horiz = new Polygon(new int[] {x0, x1, x1 + ox, x0 + ox}, new int[] {ye, ye, ye + oy, ye + oy}, 4);
    final Polygon vert = new Polygon(new int[] {xe, xe, xe + ox, xe + ox}, new int[] {y0, y1, y1 + oy, y0 + oy}, 4);
    final Color top = shade(c, 1.25), side = shade(c, 0.65), edge = shade(c, 0.35);
    g.setColor(top); g.fillPolygon(horiz);
    g.setColor(side); g.fillPolygon(vert);
    g.setColor(edge);
    g.setStroke(new BasicStroke((float) Math.max(1, s / 60)));
    g.drawPolygon(horiz); g.drawPolygon(vert);
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, aa);
  }

  /** The face plus the body, at zoom 1, relative to the piece's centre. */
  static Rectangle bounds(Rectangle face, double s) {
    final double[] o = offset(s);
    final Rectangle r = new Rectangle(face);
    r.add(new Rectangle(face.x + (int) Math.floor(o[0]), face.y + (int) Math.floor(o[1]), face.width, face.height));
    r.grow(2, 2);
    return r;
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
