package waterloo200;

import VASSAL.build.GameModule;
import VASSAL.build.module.Map;
import VASSAL.configure.BooleanConfigurer;
import VASSAL.configure.Configurer;
import VASSAL.configure.DoubleConfigurer;
import VASSAL.configure.StringEnumConfigurer;
import VASSAL.preferences.Prefs;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Shape;

/**
 * Each player's own view of the main map (Preferences, tab "Waterloo 200", and the Waterloo 200 menu): the three
 * views of Mark's Commands &amp; Colors UE modules, Flat, Standing (perspective) and Standing (isometric), and the
 * camera height of the standing views. They can be changed at any time in a game and change only the drawing.
 */
public final class View {
  private View() { }

  public static final String TAB = "Waterloo 200";
  public static final String PVIEW = "W200_View", PELEV = "W200_Elevation", PINFO = "W200_AreaInfo", PHINTS = "W200_Hints",
                             PCOACH = "W200_Coach", PSIDE = "W200_SeenFrom",
                             PPOINTLOG = "W200_PointerInLogs", PSOUND = "W200_Sounds", PCB = "W200_ColourBlind",
                             PINTRO = "W200_IntroSeen";
  public static final String[] VIEWS = {"Flat", "Standing, perspective", "Standing, isometric"};
  /** Which side of the table the board is seen from (Mark, v0.5.1: "Can I have Allies view if I am playing allies?"). */
  /** Pointer flashes kept in a log, when stepping through it (cc-ue-core standards.md, "The pointer"). */
  public static final String[] POINTLOGS = {"Only from games by email (no other player connected)", "Always", "Never"};
  public static final String[] SIDES = {"From the side I play", "From the French side (south)", "From the Allied side (north)"};

  static void install() {
    final Prefs prefs = GameModule.getGameModule().getPrefs();
    if (prefs.getOption(PVIEW) != null) return;
    add(prefs, new StringEnumConfigurer(PVIEW, "Map view (Flat; or the board tilted with the pieces standing up)", VIEWS));
    add(prefs, new StringEnumConfigurer(PSIDE, "Map seen from (the board turned half round for the Allied side)", SIDES));
    add(prefs, new StringEnumConfigurer(PPOINTLOG, "Show pointer flashes when stepping through a log", POINTLOGS));
    add(prefs, new DoubleConfigurer(PELEV, "Camera height of the standing views, in degrees (22 to 80; Alt or Option + mouse wheel)",
                                    Tilt.DEFAULT_ELEVATION));
    add(prefs, new BooleanConfigurer(PINFO, "Show Area information on mouse-over", Boolean.TRUE));
    add(prefs, new BooleanConfigurer(PHINTS, "After each Waterloo 200 menu action, say what comes next", Boolean.TRUE));
    add(prefs, new BooleanConfigurer(PSOUND, "Wooden-piece sounds when a block is picked up, set down or removed", Boolean.TRUE));
    add(prefs, new BooleanConfigurer(PCB, "Colour-blind friendly colours (British orange and striped; lit places yellow)", Boolean.FALSE));
    add(prefs, new BooleanConfigurer(PINTRO, "Welcome window already seen (untick to see it again at the next start)", Boolean.FALSE));
    add(prefs, new BooleanConfigurer(PCOACH, "Beginner help in the bar: what each step means, what to do and why", Boolean.TRUE));
    if (prefs.getValue(PVIEW) == null || "".equals(prefs.getValue(PVIEW))) prefs.setValue(PVIEW, VIEWS[0]);
    if (prefs.getValue(PPOINTLOG) == null || "".equals(prefs.getValue(PPOINTLOG))) prefs.setValue(PPOINTLOG, POINTLOGS[0]);
    if (prefs.getValue(PSIDE) == null || "".equals(prefs.getValue(PSIDE))) prefs.setValue(PSIDE, SIDES[0]);
  }

  private static void add(Prefs prefs, Configurer c) {
    prefs.addOption(TAB, c);
    c.addPropertyChangeListener(e -> changed());
  }

  /** The view changed: each main map is resized and redrawn, the same place kept in the middle of its window. */
  static void changed() {
    for (Map m : Map.getMapList()) {
      if (m instanceof W200Map) ((W200Map) m).viewChanged(centres.get(m));
      else m.repaint();
    }
    centres.clear();
  }

  private static final java.util.Map<Map, Point> centres = new java.util.HashMap<>();

  static Object pref(String key) {
    final GameModule gm = GameModule.getGameModule();
    return gm == null || gm.getPrefs() == null ? null : gm.getPrefs().getValue(key);
  }

  public static void set(String key, Object value) {
    centres.clear();
    for (Map m : Map.getMapList()) if (m instanceof W200Map && m.getView().isShowing()) centres.put(m, ((W200Map) m).centre());
    GameModule.getGameModule().getPrefs().setValue(key, value);
    changed();
  }

  /** 0 Flat, 1 Standing (perspective), 2 Standing (isometric). */
  public static int mode() {
    final Object o = pref(PVIEW);
    for (int i = 1; i < VIEWS.length; i++) if (VIEWS[i].equals(o)) return i;
    return 0;
  }

  /** 0 the side I play, 1 the French side, 2 the Allied side. */
  public static int seenFrom() {
    final Object o = pref(PSIDE);
    for (int i = 1; i < SIDES.length; i++) if (SIDES[i].equals(o)) return i;
    return 0;
  }

  /**
   * The board seen from the Allied (north) side: chosen so, or, by default, when the player plays the Allies, the
   * British or the Prussians (a solitaire player, an observer and the French see it from the French side).
   */
  public static boolean turned() {
    final int s = seenFrom();
    if (s != 0) return s == 2;
    final String side = VASSAL.build.module.PlayerRoster.getMySide();
    return "Allies".equals(side) || "British".equals(side) || "Prussian".equals(side);
  }

  public static double elevation() {
    final Object o = pref(PELEV);
    double e = Tilt.DEFAULT_ELEVATION;
    if (o instanceof Number) e = ((Number) o).doubleValue();
    else if (o != null) try { e = Double.parseDouble(o.toString()); } catch (NumberFormatException ignored) { }
    return Math.max(Tilt.MIN_ELEVATION, Math.min(Tilt.MAX_ELEVATION, e));
  }

  static void setElevation(double deg) {
    final double e = Math.max(Tilt.MIN_ELEVATION, Math.min(Tilt.MAX_ELEVATION, deg));
    if (e != elevation()) set(PELEV, e);
  }

  public static boolean areaInfo() { return !Boolean.FALSE.equals(pref(PINFO)); }

  /** The colour-blind friendly colours (Mark, 3 Dec 2026: "colour blindness support options under an acessibliity menu"). */
  public static boolean colourBlind() { return Boolean.TRUE.equals(pref(PCB)); }

  /** The British colour: scarlet (Mark, 3 Dec 2026: "a more scarlet red would be nice"); orange for colour blindness. */
  public static final Color SCARLET = new Color(212, 33, 26), CB_BRITISH = new Color(232, 128, 16);
  public static Color british() { return colourBlind() ? CB_BRITISH : SCARLET; }

  /** The lit places' fill and edge (Moves): green; yellow with a dark keyline for colour blindness. */
  static Color litFill() { return colourBlind() ? new Color(250, 235, 60, 80) : new Color(120, 220, 120, 70); }
  static Color litEdge() { return colourBlind() ? new Color(250, 225, 40, 240) : new Color(30, 140, 50, 230); }

  /** A dark outline along a piece's edges. */
  static void drawOutline(Graphics2D g, Shape[] shapes, double zoom) {
    g.setColor(new Color(20, 20, 20));
    g.setStroke(new BasicStroke((float) Math.max(1, zoom * 1.2), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    for (Shape s : shapes) g.draw(s);
  }
}
