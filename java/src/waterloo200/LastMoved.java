package waterloo200;

import VASSAL.build.module.Map;
import VASSAL.build.module.map.HighlightLastMoved;

import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;

/**
 * Vassal's highlight of the last piece moved, drawn where the piece stands in every view (Vassal's own draws it
 * where the piece would be on the flat map).
 */
public class LastMoved extends HighlightLastMoved {
  @Override
  public void draw(Graphics g, Map map) {
    if (!(map instanceof W200Map) || !((W200Map) map).tilted() || lastMoved == null || !enabled) {
      super.draw(g, map);
      return;
    }
    if (lastMoved.getMap() != map || lastMoved.getParent() != null && lastMoved.getParent().getMap() != map) {
      lastMoved = null;
      return;
    }
    final double os = ((Graphics2D) g).getDeviceConfiguration().getDefaultTransform().getScaleX();
    final Point pos = lastMoved.getPosition();
    final Point at = map.mapToDrawing(pos, os);
    highlighter.draw(lastMoved, g, at.x, at.y, map.getView(), map.getZoom() * os * W200Map.scaleAt(map, pos));
  }
}
