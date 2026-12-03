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
 */
public class Overlay extends AbstractConfigurable implements Drawable {
  private Map map;
  private Data.Area hover;
  private Point mouse = new Point();

  static final Color FRENCH = new Color(38, 70, 160), BRITISH = new Color(190, 30, 30), PRUSSIAN = new Color(30, 30, 30);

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
      @Override public void mouseMoved(MouseEvent e) { hover(map.componentToMap(e.getPoint())); }
      @Override public void mouseDragged(MouseEvent e) { hover(map.componentToMap(e.getPoint())); }
    });
  }

  private void hover(Point p) {
    mouse = p;
    final Data.Area a = Data.AREAS.isEmpty() ? null : Game.areaAt(p);
    if (a != hover) { hover = a; map.repaint(); }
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
      final int x = c.x + (int) Math.round(30 * z), y = c.y - (int) Math.round(64 * z);
      final Color cc = now == 'F' ? FRENCH : (now == 'B' ? BRITISH : PRUSSIAN);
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
    final int x = left ? vis.x + pad : vis.x + vis.width - width - pad, y = vis.y + pad + (int) Math.round(Bar.height(m) * os);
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
