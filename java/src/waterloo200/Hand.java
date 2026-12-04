package waterloo200;

import VASSAL.build.module.Map;
import VASSAL.build.module.PlayerRoster;
import VASSAL.build.module.map.Drawable;
import VASSAL.build.module.map.boardPicker.board.mapgrid.Zone;
import VASSAL.counters.Deck;
import VASSAL.counters.GamePiece;
import VASSAL.counters.Properties;
import VASSAL.counters.Stack;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * A side's hand: the blocks it has still to place, its army before deployment and the Reinforcements it has drawn
 * (Mark, 3 Dec 2026: "have the deployement window like a plalyer hand", "the player hands can be separate per side").
 * The hand band lies along the bottom of the map window, in front of the board, the blocks face up at a readable
 * size, Corps by Corps; drag one onto the board to place it. Each player sees only his own side's hand (the British
 * and the French; the Prussians are never in a hand: they arrive by themselves); solitaire shows the hand of the side
 * to act, or the other one's when that is empty; an observer sees none.
 *
 * <p>On the map the hand's blocks keep a place of their own in the strip's hidden places ("British Army, not yet
 * deployed" and "French Army, not yet deployed"), never drawn there: a click on a block in the band is turned into
 * that block's own place ({@link W200Map#componentToMap}), so that Vassal's selecting, menus and dragging work on it
 * as on any piece.
 */
final class Hand implements Drawable {
  static final String BRITISH = "British Army, not yet deployed", FRENCH = "French Army, not yet deployed";
  /** A block's size in the band, and the gaps, in window pixels. */
  static final int SIZE = 58, GAP = 6, CORPS_GAP = 16, TITLE = 26, PAD = 10, LINE = 18;
  private static final Color BAND = new Color(40, 34, 28, 235), INK = new Color(245, 236, 210);

  /** For the tests' pictures (a window that is not on a screen sees nothing): the part of the map seen, else null. */
  static Rectangle seen;

  private final W200Map map;
  /** Where each block of the hand was drawn, in the window's (component) coordinates, at the last paint. */
  private final List<Object[]> spots = new ArrayList<>();
  private Rectangle band;

  Hand(W200Map map) { this.map = map; }

  /** The hand place on the map that this point lies in: BRITISH, FRENCH or null. */
  static String place(Map m, Point p) {
    if (p == null || m == null || p.x < Game.BOARD_W) return null;
    final Zone z = m.findZone(p);
    if (z == null) return null;
    final String n = z.getName();
    return BRITISH.equals(n) || FRENCH.equals(n) ? n : null;
  }

  /** Is this piece (or the stack it heads) a block in a hand? */
  static boolean inHand(Map m, GamePiece p) {
    if (p == null || p instanceof Deck) return false;
    final GamePiece q = p instanceof Stack ? ((Stack) p).topPiece() : p;
    return q != null && "Block".equals(q.getProperty("Unit")) && place(m, p.getPosition()) != null;
  }

  /** The blocks in the hand of that faction (British or French), Corps by Corps as they lie in its place. */
  static List<GamePiece> blocks(Map m, String faction) {
    final List<GamePiece> out = new ArrayList<>();
    final String want = "French".equals(faction) ? FRENCH : BRITISH;
    for (GamePiece p : m.getPieces()) {
      if (!want.equals(place(m, p.getPosition()))) continue;
      if (p instanceof Stack) { for (GamePiece q : ((Stack) p).asList()) if ("Block".equals(q.getProperty("Unit"))) out.add(q); }
      else if ("Block".equals(p.getProperty("Unit"))) out.add(p);
    }
    // in the order they lie: row by row (layout.py hand_slots, Ops.freePlace), so Corps by Corps at the start
    out.sort((a, b) -> a.getPosition().y != b.getPosition().y ? Integer.compare(a.getPosition().y, b.getPosition().y)
                                                              : Integer.compare(a.getPosition().x, b.getPosition().x));
    return out;
  }

  /** Whose hand this screen shows: British, French, or null for none. */
  static String whose(Map m) {
    final String side = PlayerRoster.getMySide();
    if ("French".equals(side)) return "French";
    if ("Allies".equals(side) || "British".equals(side)) return "British";
    if ("Prussian".equals(side) || PlayerRoster.OBSERVER.equals(side)) return null;
    // solitaire (or no side yet): the side to act, else the one with blocks to place
    String a = null;
    try { a = Bar.actor(); } catch (RuntimeException e) { a = null; }
    final String first = "French".equals(a) ? "French" : "British";
    final String second = "French".equals(first) ? "British" : "French";
    if (!blocks(m, first).isEmpty()) return first;
    if (!blocks(m, second).isEmpty()) return second;
    return null;
  }

  /** The block of the band under this window point, if any. */
  GamePiece at(Point c) {
    if (band == null || !band.contains(c)) return null;
    for (Object[] s : spots) if (((Rectangle) s[0]).contains(c)) return (GamePiece) s[1];
    return null;
  }

  /** Where a block was drawn in the band at the last paint (the middle of it, window coordinates), or null. */
  Point centreOf(GamePiece p) {
    for (Object[] s : spots) if (s[1] == p) { final Rectangle r = (Rectangle) s[0]; return new Point(r.x + r.width / 2, r.y + r.height / 2); }
    return null;
  }

  /** Is this window point on the band (on a block or not)? */
  boolean onBand(Point c) { return band != null && band.contains(c); }

  @Override public boolean drawAboveCounters() { return true; }

  @Override
  public void draw(Graphics g, Map m) {
    if (Boolean.getBoolean("vmcore.film")) return;   // not in a film of the game (vmcore.VlogFilm)
    spots.clear();
    band = null;
    final String faction = whose(m);
    if (faction == null) return;
    final List<GamePiece> hand = blocks(m, faction);
    if (hand.isEmpty()) return;
    final Graphics2D g2 = (Graphics2D) g;
    final double os = g2.getDeviceConfiguration().getDefaultTransform().getScaleX();
    final Rectangle vis = seen != null ? seen : m.getView().getVisibleRect();
    // Corps by Corps, wrapped into as many rows as the window's width needs
    final java.util.Map<String, List<GamePiece>> corps = new LinkedHashMap<>();
    for (GamePiece p : hand) {
      final Object c = p.getProperty("CorpsName");
      corps.computeIfAbsent(c == null ? "" : c.toString(), k -> new ArrayList<>()).add(p);
    }
    final int width = Math.max(SIZE + 2 * PAD, vis.width - 2 * PAD);
    final List<int[]> at = new ArrayList<>();   // x, row for each block, in hand order
    final List<GamePiece> order = new ArrayList<>();
    int x = 0, row = 0;
    for (List<GamePiece> group : corps.values()) {
      if (x > 0) {
        x += CORPS_GAP - GAP;
        // a Corps that would not fit whole on this row starts a new one (unless it fits on no row)
        final int need = group.size() * (SIZE + GAP) - GAP;
        if (x + need > width - 2 * PAD && need <= width - 2 * PAD) { x = 0; row++; }
      }
      for (GamePiece p : group) {
        if (x > 0 && x + SIZE > width - 2 * PAD) { x = 0; row++; }
        at.add(new int[] {x, row});
        order.add(p);
        x += SIZE + GAP;
      }
    }
    final int rows = row + 1;
    // the caption wraps onto more lines in a narrow window, never cut off (the review, 4 Dec 2026)
    final String who = "French".equals(faction) ? "French" : "British";
    final Font font = new Font(Font.SANS_SERIF, Font.BOLD, (int) Math.round(14 * os));
    final List<String> lines = wrap(hand.size() == 1 ? Tr.t("hand.caption1", Tr.side(who)) : Tr.t("hand.caption", Tr.side(who), hand.size()),
                                    g2.getFontMetrics(font), (int) ((width - 2 * PAD) * os));
    final int title = TITLE + (lines.size() - 1) * LINE;
    final int h = title + rows * (SIZE + GAP) + PAD;
    band = new Rectangle(vis.x + PAD, vis.y + vis.height - h - PAD, width, h);
    final Rectangle d = m.componentToDrawing(band, os);
    final Object aa = g2.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g2.setColor(BAND);
    g2.fillRoundRect(d.x, d.y, d.width, d.height, (int) (14 * os), (int) (14 * os));
    g2.setColor(INK);
    g2.setStroke(new BasicStroke((float) Math.max(1, os)));
    g2.drawRoundRect(d.x, d.y, d.width, d.height, (int) (14 * os), (int) (14 * os));
    g2.setFont(font);
    for (int i = 0; i < lines.size(); i++) g2.drawString(lines.get(i), (int) (d.x + PAD * os), (int) (d.y + (18 + i * LINE) * os));
    final Color wood = Solid.wood(who);
    for (int i = 0; i < order.size(); i++) {
      final GamePiece p = order.get(i);
      final Rectangle r = new Rectangle(band.x + PAD + at.get(i)[0], band.y + title + at.get(i)[1] * (SIZE + GAP), SIZE, SIZE);
      spots.add(new Object[] {r, p});
      final Rectangle rd = m.componentToDrawing(r, os);
      final double z = rd.width / (double) Math.max(1, p.getShape().getBounds().width);
      g2.setColor(wood);
      g2.fillRect(rd.x - (int) (2 * os), rd.y - (int) (2 * os), rd.width + (int) (4 * os), rd.height + (int) (4 * os));
      p.draw(g2, rd.x + rd.width / 2, rd.y + rd.height / 2, m.getView(), z);
      if (Boolean.TRUE.equals(p.getProperty(Properties.SELECTED))) {
        g2.setColor(new Color(255, 200, 0));
        g2.setStroke(new BasicStroke((float) (3 * os)));
        g2.drawRect(rd.x - (int) (3 * os), rd.y - (int) (3 * os), rd.width + (int) (6 * os), rd.height + (int) (6 * os));
        g2.setStroke(new BasicStroke((float) Math.max(1, os)));
      }
    }
    if (aa != null) g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, aa);
  }

  /** The text in lines no wider than w (in the metrics' units), broken between words. */
  static List<String> wrap(String text, java.awt.FontMetrics fm, int w) {
    final List<String> out = new ArrayList<>();
    String line = "";
    for (String word : text.split(" ")) {
      final String t = line.isEmpty() ? word : line + " " + word;
      if (fm.stringWidth(t) <= w) { line = t; continue; }
      if (!line.isEmpty()) out.add(line);
      line = "";
      for (char ch : word.toCharArray()) {                  // a word wider than the band (Chinese, Japanese): by characters
        if (!line.isEmpty() && fm.stringWidth(line + ch) > w) { out.add(line); line = ""; }
        line += ch;
      }
    }
    if (!line.isEmpty() || out.isEmpty()) out.add(line);
    return out;
  }
}
