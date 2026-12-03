package waterloo200;

import VASSAL.build.AbstractConfigurable;
import VASSAL.build.Buildable;
import VASSAL.build.module.Map;
import VASSAL.build.module.documentation.HelpFile;
import VASSAL.build.module.map.Drawable;

import java.awt.BasicStroke;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.util.ArrayList;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.util.List;

/**
 * Draws on the main map: the Area control cubes (1.5.2), a cube of the new owner's colour beside the circle of
 * every Area that has changed hands; a ring round the circle of each contested Area; and, while the mouse is over
 * an Area, a panel in the corner of the view with everything about that Area (terrain, MP, Terrain Bonus,
 * stacking, specials, control, units, icons, neighbours). The panel can be turned off in Preferences.
 *
 * <p>The panel opens only over an Area's badge (its numbered circle) or its control cube, or anywhere with Shift held,
 * after half a second; never while a block is dragged or picked with its places lit (Mark, 3 Dec 2026: "reduce
 * mouseover so that it is activiated only on blocks (including cubes) and terrain badges", and the refinements he
 * agreed: a short delay, quiet while acting, Shift for everything).
 */
public class Overlay extends AbstractConfigurable implements Drawable {
  private Map map;
  private Data.Area hover;
  private Point mouse = new Point();

  static final Color FRENCH = new Color(38, 70, 160), BRITISH = View.SCARLET, PRUSSIAN = new Color(30, 30, 30);

  @Override public String[] getAttributeNames() { return new String[0]; }
  @Override public String[] getAttributeDescriptions() { return new String[0]; }
  @Override public Class<?>[] getAttributeTypes() { return new Class<?>[0]; }
  @Override public void setAttribute(String key, Object value) { }
  @Override public String getAttributeValueString(String key) { return null; }
  @Override public Class<?>[] getAllowableConfigureComponents() { return new Class<?>[0]; }
  @Override public HelpFile getHelpFile() { return null; }

  @Override
  public void addTo(Buildable parent) {
    map = (Map) parent;
    map.addDrawComponent(this);
    // in the standing views the cubes and rings lie on the board under the standing blocks
    map.addDrawComponent(new Drawable() {
      @Override public boolean drawAboveCounters() { return false; }
      @Override public void draw(Graphics g, Map m) { if (standing(m)) marks(g, m); }
    });
    map.getView().addMouseMotionListener(new MouseMotionAdapter() {
      @Override public void mouseMoved(MouseEvent e) { hover(e.getPoint(), e.isShiftDown()); }
      @Override public void mouseDragged(MouseEvent e) { quiet(); }
    });
    map.getView().addMouseListener(new java.awt.event.MouseAdapter() {
      @Override public void mousePressed(MouseEvent e) { quiet(); }
      @Override public void mouseExited(MouseEvent e) { quiet(); }
    });
    map.getView().addKeyListener(new java.awt.event.KeyAdapter() {
      @Override public void keyPressed(java.awt.event.KeyEvent e) { if (e.getKeyCode() == java.awt.event.KeyEvent.VK_SHIFT) hover(last, true); }
      @Override public void keyReleased(java.awt.event.KeyEvent e) { if (e.getKeyCode() == java.awt.event.KeyEvent.VK_SHIFT) hover(last, false); }
    });
  }

  /** The Area whose panel is waiting for the delay, and the last window point of the mouse. */
  private Data.Area pending;
  private Point last = new Point();
  /** How long the mouse rests before the panel opens. */
  static final int DELAY_MS = 500;
  private final javax.swing.Timer timer = new javax.swing.Timer(DELAY_MS, e -> show());
  { timer.setRepeats(false); }

  private void hover(Point c, boolean shift) {
    if (c == null) return;
    last = c;
    final Point p = map instanceof W200Map ? ((W200Map) map).boardPoint(c) : map.componentToMap(c);
    mouse = p;
    final Data.Area a = Data.AREAS.isEmpty() || busy() ? null : (shift ? Game.areaAt(p) : badgeAt(p));
    if (a == hover && a == pending) return;
    pending = a;
    if (hover != null && a != hover) { hover = null; map.repaint(); }
    if (a == null) timer.stop(); else timer.restart();
  }

  private void show() {
    if (busy()) { pending = null; return; }
    if (pending != hover) { hover = pending; map.repaint(); }
  }

  private void quiet() {
    pending = null;
    timer.stop();
    if (hover != null) { hover = null; map.repaint(); }
  }

  /** A block is being dragged, or picked with its places lit: no panel over them. */
  private boolean busy() {
    return map instanceof W200Map && ((W200Map) map).moves.picked() != null;
  }

  /** The Area whose badge (its numbered circle) or control cube is at this map point, or null. */
  static Data.Area badgeAt(Point p) {
    final java.util.Map<String, Character> st = Game.stored();
    for (Data.Area a : Data.AREAS.values()) {
      final long dx = p.x - a.x, dy = p.y - a.y;
      if (dx * dx + dy * dy <= 52L * 52L) return a;
      final char now = st.getOrDefault(a.id, a.start);
      if (now != a.start && new Rectangle(a.x + 26, a.y - 68, 42, 42).contains(p)) return a;
    }
    return null;
  }

  @Override
  public void removeFrom(Buildable parent) {
    map.removeDrawComponent(this);
  }

  @Override public boolean drawAboveCounters() { return true; }

  static boolean standing(Map m) { return m instanceof W200Map && ((W200Map) m).tilted(); }

  @Override
  public void draw(Graphics g, Map m) {
    if (Data.AREAS.isEmpty()) return;
    if (!standing(m)) marks(g, m);
    final Graphics2D g2 = (Graphics2D) g;
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    final double os = g2.getDeviceConfiguration().getDefaultTransform().getScaleX();
    if (hover != null && View.areaInfo()) panel(g2, m, os, describe(hover));
  }

  /** The control cubes and the contested rings. */
  private void marks(Graphics g, Map m) {
    if (Data.AREAS.isEmpty()) return;
    final Graphics2D g2 = (Graphics2D) g;
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    final double os = g2.getDeviceConfiguration().getDefaultTransform().getScaleX();
    initiative(g2, m, os);
    final java.util.Map<String, List<Game.Block>> where = Game.byArea();
    final java.util.Map<String, Character> st = Game.stored();
    for (Data.Area a : Data.AREAS.values()) {
      // in the standing views, drawn where the Area lies on the tilted board, at the size of a piece standing there
      final Point at = new Point(a.x, a.y);
      final double z = m.getZoom() * os * W200Map.scaleAt(m, at);
      final int size = (int) Math.round(34 * z);
      final Point c = m.mapToDrawing(at, os);
      if (Game.contested(a, where)) {
        g2.setColor(new Color(255, 200, 0, 220));
        g2.setStroke(new BasicStroke((float) Math.max(2, 7 * z)));
        // the ring round the Area's circle, as the circle lies on the (perhaps tilted) board
        final Rectangle ring = m.mapToDrawing(new Rectangle(a.x - 48, a.y - 48, 96, 96), os);
        g2.drawOval(ring.x, ring.y, ring.width, ring.height);
      }
      final char now = st.getOrDefault(a.id, a.start);
      if (now == a.start) continue;
      // an Area holding only its controller's units is controlled by definition (1.5): its cube shows once they leave
      // (Mark, 3 Dec 2026: "if the area only has one side's pieces it is by definition controlled")
      if (!where.getOrDefault(a.id, new ArrayList<>()).isEmpty() && !Game.contested(a, where)) continue;
      final int x = c.x + (int) Math.round(30 * z), y = c.y - (int) Math.round(64 * z);
      final Color cc = now == 'F' ? FRENCH : (now == 'B' ? View.british() : PRUSSIAN);
      if (standing(m)) {
        // the standing views: a solid cube, seen as the blocks are (Solid)
        Solid.cube(g2, x, y, size, cc);
        continue;
      }
      g2.setColor(cc);
      g2.fillRoundRect(x, y, size, size, size / 4, size / 4);
      g2.setColor(Color.WHITE);
      g2.setStroke(new BasicStroke((float) Math.max(1, 2 * z)));
      g2.drawRoundRect(x, y, size, size, size / 4, size / 4);
    }
  }

  /** The commanders' portraits printed at the two ends of the board's left edge: Wellington (north), Napoleon (south). */
  static final int[] PORTRAIT_ALLIES = {123, 103, 50}, PORTRAIT_FRENCH = {125, 3449, 54};

  /**
   * The side without the Initiative Disc has its commander's portrait greyed (Mark, 3 Dec 2026: "it is hard to see who
   * has got initiative, so how about grey out the board icon that doesn't have the counter"). A grey veil drawn over
   * the board; the board's art is unchanged.
   */
  static void initiative(Graphics2D g, Map m, double os) {
    final String holder = Game.prop("Initiative");
    if (!"French".equals(holder) && !"Allies".equals(holder)) return;
    final int[] c = "French".equals(holder) ? PORTRAIT_ALLIES : PORTRAIT_FRENCH;
    final Rectangle r = m.mapToDrawing(new Rectangle(c[0] - c[2], c[1] - c[2], 2 * c[2], 2 * c[2]), os);
    g.setColor(new Color(70, 70, 70, 190));
    g.fillOval(r.x, r.y, r.width, r.height);
  }

  static final String[] HQ_OF = {"100", "Napoleon", "3", "Wellington", "50", "Blücher"};

  /** Everything players need about an Area, one line each (the mouse-over panel; tested by CheckRules). */
  public static List<String> describe(Data.Area a) {
    final List<String> l = new ArrayList<>();
    l.add(a.title);
    switch (a.terrain) {
    case 'G': l.add("Green circle: clear terrain, 1 MP to enter (1.2)"); break;
    case 'Y': l.add("Yellow circle: rough terrain, 2 MP to enter (1.2)"); break;
    case 'R': l.add("Red circle: rough terrain, 2 MP to enter (1.2)"); break;
    default: l.add("Black Area: Prussian deployment, closed to the French and British; Prussians who leave may not re-enter (1.4)");
    }
    if (!a.black()) {
      l.add("Terrain Bonus " + a.bonus + " (added to the defender's fire)");
      l.add("Stacking: " + a.stack + (a.stack == 1 ? " unit" : " units") + " per side (1.3)");
    }
    else l.add("Stacking: unlimited Prussians");
    if (a.victory) l.add("Victory Area (1.6)");
    if (!a.chemin.isEmpty()) l.add("Chemin Creux: if the French attack here while it is British and was uncontested at the start of the Impulse, a random "
                                   + ("orange".equals(a.chemin) ? "orange" : "light blue") + " British unit from the Reserve Pool may join the defence (6.2.3.1.2)");
    for (int i = 0; i < HQ_OF.length; i += 2) if (HQ_OF[i].equals(a.id)) l.add("General HQ Area of " + HQ_OF[i + 1] + " (6.4)");
    if ("13".equals(a.id)) l.add("Brunswick: the cavalry and one infantry deploy here; the other infantry may arrive only here (4.1)");
    final java.util.Map<String, List<Game.Block>> where = Game.byArea();
    final java.util.Map<String, Character> st = Game.stored();
    final char c = Game.control(a, where, st);
    if (Game.contested(a, where)) {
      String s = "Contested; held by the " + Game.factionName(c) + " (1.5)";
      if (!Game.setProp("Battles").contains(a.id) && !Game.setProp("ContestedStart").contains(a.id) && !"None".equals(Game.prop("Impulse")) && !Game.prop("Impulse").isEmpty()) s += "; newly engaged: a battle is mandatory";
      l.add(s);
    }
    else l.add("Controlled by the " + Game.factionName(c) + (c == a.start ? "" : " (taken during play)"));
    if (Game.setProp("Battles").contains(a.id)) l.add("A battle has been fought here this Impulse");
    int f = 0, b = 0, p = 0;
    for (Game.Block x : where.getOrDefault(a.id, new ArrayList<>())) { if (x.faction() == 'F') f++; else if (x.faction() == 'B') b++; else p++; }
    final List<String> u = new ArrayList<>();
    if (f > 0) u.add(f + " French");
    if (b > 0) u.add(b + " British");
    if (p > 0) u.add(p + " Prussian");
    l.add(u.isEmpty() ? "No units" : "Units: " + String.join(", ", u));
    if (!a.icons.isEmpty()) {
      final List<String> ic = new ArrayList<>();
      for (String i : a.icons) ic.add(icon(i));
      l.add("Map icons (setup and reinforcements): " + String.join(", ", ic));
    }
    l.add("Next to Areas " + String.join(", ", labels(a.adj)));
    return l;
  }

  static List<String> labels(List<String> ids) {
    final List<String> out = new ArrayList<>();
    for (String id : ids) { final Data.Area x = Data.AREAS.get(id); out.add(x == null ? id : x.label + ("104B".equals(id) ? " (Bois de Chantelet)" : "")); }
    return out;
  }

  /** "Forange-INF" as "French orange infantry". */
  static String icon(String key) {
    if (key.startsWith("SL-")) {
      final String n = key.substring(3);
      return "blucher".equals(n) ? "Blücher" : Character.toUpperCase(n.charAt(0)) + n.substring(1);
    }
    String side = "British ", rest = key;
    if (key.startsWith("F")) { side = "French "; rest = key.substring(1); }
    else if (key.startsWith("p")) { side = "Prussian "; rest = key.substring(1); }
    final String[] parts = rest.split("-");
    final String colour = "lblue".equals(parts[0]) ? "light blue" : parts[0];
    final String type = "INF".equals(parts[1]) ? "infantry" : ("CAV".equals(parts[1]) ? "cavalry"
                        : ("ART".equals(parts[1]) ? "artillery" : "Tactical Leader"));
    return "brunswick".equals(parts[0]) ? "Brunswick " + type : side + colour + " " + type;
  }

  /** The panel, in the top corner of the visible map away from the mouse, every line wrapped to fit (never cut off). */
  private void panel(Graphics2D g, Map m, double os, List<String> lines) {
    Rectangle seen = m.getView().getVisibleRect();
    if (seen.isEmpty()) seen = new Rectangle(m.getView().getSize());    // not on screen (headless pictures)
    final Rectangle vis = m.componentToDrawing(seen, os);
    final int pad = (int) Math.round(8 * os), width = (int) Math.round(Math.min(380, vis.width / os - 40) * os);
    final Font plain = new Font(Font.SANS_SERIF, Font.PLAIN, (int) Math.round(13 * os));
    final Font bold = plain.deriveFont(Font.BOLD, (float) (15 * os));
    final List<String> out = new ArrayList<>();
    final List<Font> fonts = new ArrayList<>();
    for (int i = 0; i < lines.size(); i++) {
      final Font f = i == 0 ? bold : plain;
      for (String w : wrap(lines.get(i), g.getFontMetrics(f), width - 2 * pad)) { out.add(w); fonts.add(f); }
    }
    int h = 2 * pad;
    for (Font f : fonts) h += g.getFontMetrics(f).getHeight();
    final boolean left = m.mapToDrawing(mouse, os).x > vis.x + vis.width / 2;
    // clear of the map's buttons down the right edge (Buttons)
    final int x = left ? vis.x + pad : vis.x + vis.width - width - pad - (int) Math.round(Buttons.width() * os), y = vis.y + pad;    // the map shows below the bar
    g.setColor(new Color(250, 246, 232, 235));
    g.fillRoundRect(x, y, width, h, pad, pad);
    g.setColor(new Color(90, 75, 50));
    g.setStroke(new BasicStroke((float) Math.max(1, os)));
    g.drawRoundRect(x, y, width, h, pad, pad);
    int ty = y + pad;
    g.setColor(new Color(30, 25, 20));
    for (int i = 0; i < out.size(); i++) {
      final FontMetrics fm = g.getFontMetrics(fonts.get(i));
      g.setFont(fonts.get(i));
      g.drawString(out.get(i), x + pad, ty + fm.getAscent());
      ty += fm.getHeight();
    }
  }

  static List<String> wrap(String text, FontMetrics fm, int width) {
    final List<String> l = new ArrayList<>();
    String cur = "";
    for (String w : text.split(" ")) {
      final String t = cur.isEmpty() ? w : cur + " " + w;
      if (fm.stringWidth(t) <= width || cur.isEmpty()) cur = t;
      else { l.add(cur); cur = "  " + w; }
    }
    if (!cur.isEmpty()) l.add(cur);
    return l;
  }
}
