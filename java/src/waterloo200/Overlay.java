package waterloo200;

import VASSAL.build.AbstractConfigurable;
import VASSAL.build.Buildable;
import VASSAL.build.module.Map;
import VASSAL.build.module.documentation.HelpFile;
import VASSAL.build.module.map.Drawable;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.util.List;

/**
 * Draws the Area control cubes (1.5.2) on the main map: a cube of the new owner's colour beside the circle of every
 * Area that has changed hands, as the rules code tracks them. Contested Areas get a ring round their circle.
 */
public class Overlay extends AbstractConfigurable implements Drawable {
  private Map map;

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
  }

  @Override
  public void removeFrom(Buildable parent) {
    map.removeDrawComponent(this);
  }

  @Override public boolean drawAboveCounters() { return false; }

  @Override
  public void draw(Graphics g, Map m) {
    if (Data.AREAS.isEmpty()) return;
    final Graphics2D g2 = (Graphics2D) g;
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    final double os = g2.getDeviceConfiguration().getDefaultTransform().getScaleX();
    final double z = m.getZoom() * os;
    final java.util.Map<String, List<Game.Block>> where = Game.byArea();
    final java.util.Map<String, Character> st = Game.stored();
    final int size = (int) Math.round(34 * z);
    for (Data.Area a : Data.AREAS.values()) {
      final Point c = m.mapToDrawing(new Point(a.x, a.y), os);
      if (Game.contested(a, where)) {
        g2.setColor(new Color(255, 200, 0, 220));
        g2.setStroke(new BasicStroke((float) Math.max(2, 7 * z)));
        final int r = (int) Math.round(48 * z);
        g2.drawOval(c.x - r, c.y - r, 2 * r, 2 * r);
      }
      final char now = st.getOrDefault(a.id, a.start);
      if (now == a.start) continue;
      final int x = c.x + (int) Math.round(30 * z), y = c.y - (int) Math.round(64 * z);
      g2.setColor(now == 'F' ? FRENCH : (now == 'B' ? BRITISH : PRUSSIAN));
      g2.fillRoundRect(x, y, size, size, size / 4, size / 4);
      g2.setColor(Color.WHITE);
      g2.setStroke(new BasicStroke((float) Math.max(1, 2 * z)));
      g2.drawRoundRect(x, y, size, size, size / 4, size / 4);
    }
  }
}
