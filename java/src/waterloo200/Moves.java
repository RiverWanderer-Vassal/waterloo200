package waterloo200;

import VASSAL.build.GameModule;
import VASSAL.build.module.Map;
import VASSAL.build.module.PlayerRoster;
import VASSAL.build.module.map.Drawable;
import VASSAL.build.module.map.boardPicker.board.mapgrid.Zone;
import VASSAL.command.Command;
import VASSAL.counters.DragBuffer;
import VASSAL.counters.GamePiece;
import VASSAL.counters.KeyBuffer;
import VASSAL.counters.PieceFinder;
import VASSAL.counters.Stack;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * Where a picked block may go (Mark, 3 Dec 2026: "if the destimate is not allowed, show a no entry sign ... show the
 * allowed places - which work for click as well. if no battle from the allowed space or no activiation allow (used all
 * MP) show a symbol for those things too").
 *
 * <p>While one of this player's blocks is picked (selected, or being dragged), each Area the rules let it move or be
 * placed into now is lit, and a click on a lit Area moves it there as a drag would. On each lit Area, signs in the
 * family of the UE modules' movement signs (cc-ue-core MoveSigns, "Movement signs" in its standards): the <b>Stop</b>
 * sign where it engages and must stop (3.8), the <b>No Battle</b> sign where it could take part in no Battle this
 * Impulse (6.2.3, 3.9.5.4, 3.10.1, 6.4.1), and the <b>No Activation</b> sign (a horseshoe struck through) where it
 * could not then be activated: no MP left to reveal Artillery (3.10.1), or enemy units where a Leader is to be revealed
 * (3.9.1). While a block is dragged over an Area it may not enter, the <b>No Entry</b> sign is drawn at the pointer.
 * What is allowed is the rules code's own checks ({@link Engine#judge}), tried without changing anything.
 */
final class Moves {
  private final W200Map map;
  /** Where a drag is now (window point), or null when nothing is being dragged over this map. */
  private Point dragAt;
  /** The Area a press on a lit place was made in, to move the picked block there on release. */
  private Data.Area pressed;
  /** The verdicts last worked out, and for what (the block, where it was, the game's state). */
  private String cacheKey;
  private java.util.Map<String, Engine.Verdict> cache;

  Moves(W200Map map) { this.map = map; }

  final Drawable under = new Drawable() {
    @Override public void draw(Graphics g, Map m) { lit((Graphics2D) g, m); }
    @Override public boolean drawAboveCounters() { return false; }
  };

  final Drawable over = new Drawable() {
    @Override public void draw(Graphics g, Map m) { signs((Graphics2D) g, m); }
    @Override public boolean drawAboveCounters() { return true; }
  };

  // ------------------------------------------------------------------ the picked block and its places

  /** The block this player has picked: the one being dragged, else the one selected (one only), if it is his. */
  Game.Block picked() {
    if (Engine.instance() == null || Data.AREAS.isEmpty()) return null;
    GamePiece p = null;
    if (dragAt != null) {
      final List<GamePiece> d = DragBuffer.getBuffer().asList();
      if (d.size() == 1) p = d.get(0);
    }
    if (p == null) {
      final List<GamePiece> sel = new ArrayList<>();
      for (GamePiece q : KeyBuffer.getBuffer().asList()) if (q.getMap() == map) sel.add(q);
      if (sel.size() != 1) return null;
      p = sel.get(0);
    }
    if (p instanceof Stack) p = ((Stack) p).getPieceCount() == 1 ? ((Stack) p).topPiece() : null;
    final Game.Block b = p == null ? null : Game.block(p);
    return b != null && mine(b) ? b : null;
  }

  /** Is this block this player's to move (his side's, or any in solitaire)? Never shows an opponent's options. */
  static boolean mine(Game.Block b) {
    final String side = PlayerRoster.getMySide();
    if (side == null || side.isEmpty() || "Solitaire".equals(side)) return true;
    if (PlayerRoster.OBSERVER.equals(side)) return false;
    if ("French".equals(side)) return "French".equals(b.side());
    if ("Allies".equals(side)) return "Allies".equals(b.side());
    if ("British".equals(side)) return b.faction() == 'B';
    if ("Prussian".equals(side)) return b.faction() == 'P';
    return false;
  }

  /** The verdict for each Area for this block (worked out again only when the block or the game has changed). */
  java.util.Map<String, Engine.Verdict> verdicts(Game.Block b) {
    final StringBuilder k = new StringBuilder(b.u.id).append('@').append(b.p.getPosition());
    for (String n : new String[] {"Deployed", "Impulse", "ImpulseSide", "Phase", "Activated", "ActivatedArt", "Moved",
                                  "Arriving", "ContestedStart", "Mode", "Control", "Turn"}) k.append('|').append(Game.prop(n));
    long h = 0;
    for (Game.Block x : Game.blocks()) h = h * 31 + x.u.id.hashCode() * 7L + String.valueOf(x.p.getPosition()).hashCode()
                                           + String.valueOf(x.p.getProperty("Step_Facing")).hashCode();
    k.append('|').append(h);
    final String key = k.toString();
    if (key.equals(cacheKey) && cache != null) return cache;
    final java.util.Map<String, Engine.Verdict> v = new LinkedHashMap<>();
    for (Data.Area a : Data.AREAS.values()) v.put(a.id, Engine.judge(b, a));
    cacheKey = key;
    cache = v;
    return v;
  }

  /** The Areas lit for this block: those it may move or be placed into now. */
  List<Data.Area> allowed(Game.Block b) {
    final List<Data.Area> out = new ArrayList<>();
    for (java.util.Map.Entry<String, Engine.Verdict> e : verdicts(b).entrySet()) {
      if (e.getValue().allowed) out.add(Data.AREAS.get(e.getKey()));
    }
    return out;
  }

  // ------------------------------------------------------------------ the mouse (W200Map passes its events here)

  void dragOver(Point c) { if (c == null ? dragAt != null : !c.equals(dragAt)) { dragAt = c; map.repaint(); } }
  void dragEnd() { if (dragAt != null) { dragAt = null; map.repaint(); } }

  /** A press: true (and taken) when it is a plain click on a lit Area, off any piece, for the picked block. */
  boolean press(MouseEvent e) {
    pressed = null;
    if (e.getButton() != MouseEvent.BUTTON1 || e.isShiftDown() || e.isControlDown() || e.isMetaDown() || e.isAltDown()) return false;
    if (map.hand.onBand(e.getPoint())) return false;
    final Game.Block b = picked();
    if (b == null) return false;
    final Point mp = map.componentToMap(e.getPoint());
    if (map.findPiece(mp, PieceFinder.MOVABLE) != null) return false;
    final Data.Area a = Game.areaAt(map.boardPoint(e.getPoint()));
    if (a == null || a.equals(b.area())) return false;
    final Engine.Verdict v = verdicts(b).get(a.id);
    if (v == null || !v.allowed) return false;
    pressed = a;
    return true;
  }

  /** The release after a press taken by {@link #press}: the picked block moves into that Area, as a drag would. */
  boolean release(MouseEvent e) {
    final Data.Area a = pressed;
    pressed = null;
    if (a == null) return false;
    final Game.Block b = picked();
    if (b == null) return true;
    if (!a.equals(Game.areaAt(map.boardPoint(e.getPoint())))) return true;     // let go somewhere else: nothing
    final Command c = Engine.instance().moveTo(b.p, a.id);
    if (c != null && !c.isNull()) { GameModule.getGameModule().sendAndLog(c); Sounds.play(Sounds.PLACE); }
    map.repaint();
    return true;
  }

  // ------------------------------------------------------------------ drawing

  /** The Area chosen in the Resolve a Battle dialog, lit while the dialog is open (Mark, 4 Dec 2026), else null. */
  static volatile Data.Area battleArea;

  /** Repaints every map (the battle Area lit or no longer lit). */
  static void repaintAll() {
    for (Map m : Map.getMapList()) if (m.getView() != null) m.getView().repaint();
  }

  /** The lit Areas, under the pieces. */
  private void lit(Graphics2D g, Map m) {
    // the Area lit: the one chosen in Resolve a Battle, else the one being fought step by step, for both players
    Data.Area battle = battleArea;
    if (battle == null && !Game.prop("BattleOn").isEmpty()) battle = Data.AREAS.get(Game.prop("BattleOn").split("\\|")[0]);
    final Game.Block b = battle == null ? picked() : null;
    if (b == null && battle == null) return;
    final double os = g.getDeviceConfiguration().getDefaultTransform().getScaleX();
    final Object aa = g.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    for (Data.Area a : battle != null ? java.util.Collections.singletonList(battle) : allowed(b)) {
      final Path2D shape = outline(m, a, os);
      if (shape == null) continue;
      g.setColor(View.litFill());
      g.fill(shape);
      if (View.colourBlind()) {   // a dark keyline under the yellow edge, so it reads on the pale board
        g.setColor(new Color(30, 30, 30, 200));
        g.setStroke(new BasicStroke((float) Math.max(3, 8 * m.getZoom() * os)));
        g.draw(shape);
      }
      g.setColor(View.litEdge());
      g.setStroke(new BasicStroke((float) Math.max(2, 5 * m.getZoom() * os)));
      g.draw(shape);
    }
    if (aa != null) g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, aa);
  }

  /** The Area's outline as drawn now (flat or on the tilted board). */
  static Path2D outline(Map m, Data.Area a, double os) {
    final Zone z = m.findZone(a.title);
    if (z == null) return null;
    final Polygon p = z.getPolygon();
    if (p == null || p.npoints < 3) return null;
    final Path2D s = new Path2D.Double();
    for (int i = 0; i < p.npoints; i++) {
      final Point d = m.mapToDrawing(new Point(p.xpoints[i], p.ypoints[i]), os);
      if (i == 0) s.moveTo(d.x, d.y); else s.lineTo(d.x, d.y);
    }
    s.closePath();
    return s;
  }

  /** The signs on the lit Areas, and the No Entry sign at the pointer of a drag over a place not allowed. */
  private void signs(Graphics2D g0, Map m) {
    final Game.Block b = battleArea == null && Game.prop("BattleOn").isEmpty() ? picked() : null;
    if (b == null) return;
    final Graphics2D g = (Graphics2D) g0.create();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
      final double os = g.getDeviceConfiguration().getDefaultTransform().getScaleX();
      final java.util.Map<String, Engine.Verdict> v = verdicts(b);
      for (Data.Area a : allowed(b)) {
        final Engine.Verdict x = v.get(a.id);
        final List<Integer> kinds = new ArrayList<>();
        if (x.stop) kinds.add(0);
        if (x.noBattle) kinds.add(1);
        if (x.noActivation) kinds.add(2);
        if (kinds.isEmpty()) continue;
        // on the lower right of the Area's badge (its numbered circle), clear of its control cube (upper right)
        final Point at = new Point(a.x + 42, a.y + 40);
        final double sz = SIGN * m.getZoom() * os * W200Map.scaleAt(m, at);
        final Point d = m.mapToDrawing(at, os);
        double x0 = d.x - (kinds.size() - 1) * sz * 0.55;
        for (int k : kinds) {
          final double sx = x0 - sz / 2, sy = d.y - sz / 2;
          if (k == 0) stop(g, sx, sy, sz);
          else if (k == 1) noBattle(g, sx, sy, sz);
          else noActivation(g, sx, sy, sz);
          x0 += sz * 1.1;
        }
      }
      // dragging: the No Entry sign at the pointer where the block may not go
      if (dragAt != null && !map.hand.onBand(dragAt)) {
        final Data.Area a = Game.areaAt(map.boardPoint(dragAt));
        final Engine.Verdict x = a == null ? null : v.get(a.id);
        if (a != null && !a.equals(b.area()) && (x == null || !x.allowed)) {
          final double sz = 34 * os;
          final Point d = new Point((int) Math.round(dragAt.x * os), (int) Math.round(dragAt.y * os));
          noEntry(g, d.x + 14 * os, d.y - sz - 10 * os, sz);
        }
      }
    }
    finally { g.dispose(); }
  }

  /** A sign's size on the board, in map pixels (an Area's circle is about 96 across). */
  static final int SIGN = 50;

  // ------------------------------------------------------------------ the signs (cc-ue-core MoveSigns' shapes)

  static final Color RED = new Color(0xd0, 0x10, 0x10), RIM = new Color(0xf4, 0xc4, 0xc4), DARK = new Color(0x8a, 0x00, 0x00),
      BLUE = new Color(33, 150, 243), AMBER = new Color(240, 170, 30);

  /** The Stop sign: a red octagon with a pale rim and a white raised hand. */
  static void stop(Graphics2D g, double x, double y, double sz) {
    final Path2D oct = octagon(x + sz / 2, y + sz / 2, sz / 2);
    g.setColor(RIM); g.fill(oct);
    final Path2D in = octagon(x + sz / 2, y + sz / 2, sz / 2 * 0.84);
    g.setColor(RED); g.fill(in);
    g.setColor(DARK); g.setStroke(new BasicStroke((float) Math.max(0.6, sz * 0.03))); g.draw(in);
    hand(g, x, y, sz);
  }

  /** The No Battle sign: a blue disc, a black ring, a bar from lower left to upper right. */
  static void noBattle(Graphics2D g, double x, double y, double sz) {
    final Ellipse2D e = new Ellipse2D.Double(x, y, sz, sz);
    g.setColor(BLUE); g.fill(e);
    g.setColor(Color.BLACK); g.setStroke(new BasicStroke((float) Math.max(1.5, sz * 0.09))); g.draw(e);
    g.setStroke(new BasicStroke((float) Math.max(2, sz * 0.14), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.draw(new Line2D.Double(x + sz * 0.27, y + sz * 0.73, x + sz * 0.73, y + sz * 0.27));
  }

  /** The No Activation sign: an amber disc, a black ring, the blocks' black horseshoe (MP), struck through in red. */
  static void noActivation(Graphics2D g, double x, double y, double sz) {
    final Ellipse2D e = new Ellipse2D.Double(x, y, sz, sz);
    g.setColor(AMBER); g.fill(e);
    g.setColor(Color.BLACK); g.setStroke(new BasicStroke((float) Math.max(1.5, sz * 0.09))); g.draw(e);
    // the horseshoe: open at the bottom, as on the blocks
    g.setStroke(new BasicStroke((float) Math.max(2, sz * 0.11), BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
    g.draw(new Arc2D.Double(x + sz * 0.28, y + sz * 0.22, sz * 0.44, sz * 0.50, -50, 280, Arc2D.OPEN));
    g.setColor(RED);
    g.setStroke(new BasicStroke((float) Math.max(2, sz * 0.12), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.draw(new Line2D.Double(x + sz * 0.22, y + sz * 0.78, x + sz * 0.78, y + sz * 0.22));
  }

  /** The No Entry sign: a red disc with a white rim and a white bar across. */
  static void noEntry(Graphics2D g, double x, double y, double sz) {
    final Ellipse2D e = new Ellipse2D.Double(x, y, sz, sz);
    g.setColor(new Color(0, 0, 0, 90)); g.fill(new Ellipse2D.Double(x + sz * 0.05, y + sz * 0.07, sz, sz));
    g.setColor(Color.WHITE); g.fill(e);
    g.setColor(RED); g.fill(new Ellipse2D.Double(x + sz * 0.06, y + sz * 0.06, sz * 0.88, sz * 0.88));
    g.setColor(Color.WHITE);
    g.fill(new RoundRectangle2D.Double(x + sz * 0.2, y + sz * 0.42, sz * 0.6, sz * 0.16, sz * 0.05, sz * 0.05));
  }

  static Path2D octagon(double cx, double cy, double rad) {
    final Path2D p = new Path2D.Double();
    for (int i = 0; i < 8; i++) {
      final double a = Math.toRadians(22.5 + 45 * i), px = cx + rad * Math.cos(a), py = cy + rad * Math.sin(a);
      if (i == 0) p.moveTo(px, py); else p.lineTo(px, py);
    }
    p.closePath();
    return p;
  }

  static void hand(Graphics2D g, double x, double y, double sz) {
    final double u = sz / 25.0;
    final java.awt.geom.Area a = new java.awt.geom.Area(new RoundRectangle2D.Double(x + 7.6 * u, y + 10.5 * u, 9.6 * u, 9.6 * u, 4.5 * u, 4.5 * u));
    final double[][] f = {{7.6, 6.6, 9.0}, {10.1, 5.2, 10.4}, {12.6, 5.6, 10.0}, {15.1, 7.0, 8.6}};
    for (double[] k : f) a.add(new java.awt.geom.Area(new RoundRectangle2D.Double(x + k[0] * u, y + k[1] * u, 2.1 * u, k[2] * u, 2.1 * u, 2.1 * u)));
    final java.awt.Shape thumb = new RoundRectangle2D.Double(-1.2 * u, -7.0 * u, 2.4 * u, 8.2 * u, 2.4 * u, 2.4 * u);
    final AffineTransform t = AffineTransform.getTranslateInstance(x + 16.0 * u, y + 17.8 * u);
    t.rotate(Math.toRadians(42));
    a.add(new java.awt.geom.Area(t.createTransformedShape(thumb)));
    g.setColor(Color.WHITE);
    g.fill(a);
  }
}
