package waterloo200;

import VASSAL.build.Buildable;
import VASSAL.build.module.Map;
import VASSAL.build.module.map.Zoomer;

/**
 * Vassal's Zoomer without its toolbar buttons (Mark, 4 Dec 2026: "w200 can do without the toolbar zoom buttons"):
 * the map's own buttons down its right edge zoom in, out and to the whole board (Buttons), and the zoom keys and the
 * zoom levels stay as the Zoomer sets them.
 */
public class ZoomKeys extends Zoomer {
  @Override
  public void addTo(Buildable b) {
    super.addTo(b);
    if (!(b instanceof Map)) return;
    final javax.swing.JComponent bar = ((Map) b).getToolBar();
    for (javax.swing.JComponent c : new javax.swing.JComponent[] {zoomInButton, zoomOutButton, zoomPickButton}) {
      if (c != null) bar.remove(c);
    }
    bar.revalidate();
  }
}
