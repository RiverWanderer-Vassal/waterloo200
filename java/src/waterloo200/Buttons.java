package waterloo200;

import VASSAL.build.GameModule;
import VASSAL.build.module.Chatter;
import VASSAL.build.module.Map;
import VASSAL.build.module.map.Drawable;
import VASSAL.command.Command;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;

/**
 * The map's own buttons down its right edge, as CCN UE's (cc-ue-core BoardButtons, "the full set of map buttons"), where
 * they fit Waterloo 200 (Mark, 3 Dec 2026: "provide the map buttons that we've deployed for CCN - where relevant"): zoom
 * in, zoom out, the whole board, a picture of the map (Vassal's Save Image), a comment on the game for the test report
 * (a #comment line in the log), and the welcome window. CCN's line of sight, battlefield window and film buttons have
 * no use here. Painted on the map in window coordinates (not Swing buttons), the same parchment faces as CCN's; a
 * pointer resting on one names it.
 */
final class Buttons implements Drawable {
  static final int ZOOM_IN = 0, ZOOM_OUT = 1, FIT = 2, PHOTO = 3, COMMENT = 4, WELCOME = 5, COUNT = 6;
  static final String[] TIP_KEYS = {"buttons.zoomIn", "buttons.zoomOut", "buttons.fit", "buttons.save", "buttons.comment",
                                    "buttons.welcome"};
  static String tipText(int i) { return Tr.t(TIP_KEYS[i]); }
  static final Color FACE = new Color(255, 250, 235, 215), EDGE = new Color(0x8c7a52), INK = new Color(0x2a1d0a);
  static final int SIZE = 30, STEP = 36, MARGIN = 10;

  private final W200Map map;
  /** The button under the pointer, or -1. */
  private int hover = -1;

  Buttons(W200Map map) { this.map = map; }

  /** The part of the window the map shows now (the tests' pictures: Hand.seen). */
  private Rectangle vis() { return Hand.seen != null ? Hand.seen : map.getView().getVisibleRect(); }

  /** Button i's place, in window coordinates. */
  Rectangle at(int i) {
    final Rectangle v = vis();
    return new Rectangle(v.x + v.width - SIZE - MARGIN, v.y + MARGIN + i * STEP, SIZE, SIZE);
  }

  /** The button at this window point, or -1. */
  int hit(Point c) {
    for (int i = 0; i < COUNT; i++) if (at(i).contains(c)) return i;
    return -1;
  }

  /** The width the buttons take at the window's right edge (the Area panel stays clear of them). */
  static int width() { return SIZE + 2 * MARGIN; }

  void hover(Point c) {
    final int h = c == null ? -1 : hit(c);
    if (h != hover) { hover = h; map.getView().repaint(); }
  }

  /** A press on a button: true (and done) if it was on one. */
  boolean press(Point c) {
    final int i = hit(c);
    if (i < 0) return false;
    switch (i) {
    case ZOOM_IN: map.zoomStep(1); break;
    case ZOOM_OUT: map.zoomStep(-1); break;
    case FIT: map.zoomFit(); break;
    case PHOTO:
      for (VASSAL.build.module.map.ImageSaver s : map.getComponentsOf(VASSAL.build.module.map.ImageSaver.class)) { s.writeMapAsImage(); break; }
      break;
    case COMMENT: comment(); break;
    case WELCOME: Intro.open(); break;
    default: break;
    }
    return true;
  }

  /** A comment on the game for the test report: a "#comment" line in the log, with the turn and the Impulse. */
  static void comment() {
    final String text = javax.swing.JOptionPane.showInputDialog(GameModule.getGameModule().getPlayerWindow(),
        Tr.t("buttons.commentAsk"), Tr.t("buttons.commentTitle"), javax.swing.JOptionPane.PLAIN_MESSAGE);
    if (text == null || text.trim().isEmpty()) return;
    final String when = "Turn " + Game.prop("Turn") + (Game.prop("ImpulseSide").isEmpty() ? "" : ", " + Game.prop("ImpulseSide")
                        + " " + Game.prop("Impulse"));
    final Command c = new Chatter.DisplayText(GameModule.getGameModule().getChatter(),
        "#comment (" + GameModule.getGameModule().getPrefs().getValue(GameModule.REAL_NAME) + ", " + when + "): " + text.trim());
    c.execute();
    GameModule.getGameModule().sendAndLog(c);
  }

  @Override public boolean drawAboveCounters() { return true; }

  @Override
  public void draw(Graphics g0, Map m) {
    if (Boolean.getBoolean("vmcore.film")) return;   // not in a film of the game (vmcore.VlogFilm)
    final Graphics2D g = (Graphics2D) g0.create();
    try {
      final double os = g.getDeviceConfiguration().getDefaultTransform().getScaleX();
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      // drawn in window pixels: the drawing's scale undone
      final AffineTransform t = g.getTransform();
      t.scale(os, os);
      g.setTransform(t);
      for (int i = 0; i < COUNT; i++) {
        final Rectangle r = at(i);
        g.setColor(FACE); g.fillRoundRect(r.x, r.y, r.width, r.height, 8, 8);
        g.setColor(i == hover ? new Color(0xb0402a) : EDGE);
        g.setStroke(new BasicStroke(i == hover ? 2.2f : 1.5f));
        g.drawRoundRect(r.x, r.y, r.width, r.height, 8, 8);
        icon(g, i, r);
      }
      if (hover >= 0) tip(g, at(hover), tipText(hover));
    }
    finally { g.dispose(); }
  }

  private static void icon(Graphics2D g, int i, Rectangle r) {
    g.setColor(INK);
    switch (i) {
    case ZOOM_IN: case ZOOM_OUT: case FIT: case WELCOME: {
      final String s = i == ZOOM_IN ? "+" : i == ZOOM_OUT ? "−" : i == FIT ? "⤢" : "?";
      g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, i == FIT ? 16 : 20));
      final FontMetrics fm = g.getFontMetrics();
      g.drawString(s, r.x + (r.width - fm.stringWidth(s)) / 2, r.y + (r.height + fm.getAscent() - fm.getDescent()) / 2);
      break;
    }
    case PHOTO: {   // a camera
      g.setStroke(new BasicStroke(1.6f));
      g.drawRoundRect(r.x + 6, r.y + 10, 18, 12, 3, 3);
      g.drawRect(r.x + 11, r.y + 7, 7, 3);
      g.drawOval(r.x + 11, r.y + 12, 8, 8);
      break;
    }
    case COMMENT: {   // a speech bubble with lines of writing
      g.setStroke(new BasicStroke(1.6f));
      final int x = r.x + 6, y = r.y + 7, w = 18, h = 12;
      g.drawRoundRect(x, y, w, h, 5, 5);
      g.drawLine(x + 4, y + h, x + 3, y + h + 5);
      g.drawLine(x + 3, y + h + 5, x + 9, y + h);
      g.setStroke(new BasicStroke(1.2f));
      g.drawLine(x + 4, y + 4, x + w - 4, y + 4);
      g.drawLine(x + 4, y + 8, x + w - 7, y + 8);
      break;
    }
    default: break;
    }
  }

  /** The button's name, to its left. */
  private static void tip(Graphics2D g, Rectangle r, String text) {
    g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
    final FontMetrics fm = g.getFontMetrics();
    final int w = fm.stringWidth(text) + 14, h = fm.getHeight() + 8;
    final int x = r.x - w - 6, y = r.y + (r.height - h) / 2;
    g.setColor(new Color(250, 246, 232, 240)); g.fillRoundRect(x, y, w, h, 8, 8);
    g.setColor(EDGE); g.setStroke(new BasicStroke(1f)); g.drawRoundRect(x, y, w, h, 8, 8);
    g.setColor(INK); g.drawString(text, x + 7, y + 4 + fm.getAscent());
  }
}
