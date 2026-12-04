package waterloo200;

import VASSAL.build.module.Map;
import VASSAL.build.module.map.boardPicker.Board;
import VASSAL.counters.Deck;
import VASSAL.counters.GamePiece;
import VASSAL.counters.Properties;
import VASSAL.counters.Stack;
import VASSAL.tools.imageop.Op;

import java.awt.AlphaComposite;
import java.awt.Component;
import java.awt.Composite;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.swing.SwingUtilities;

/**
 * The main map, with the three views of Mark's Commands &amp; Colors UE modules: Flat (the ordinary Vassal map), and
 * the board tilted away from the player with the pieces standing up on it, in perspective or isometric ({@link Tilt}).
 * Each player chooses his own view, and can change it at any time during a game (Waterloo 200 menu, View; or
 * Preferences); Alt (Option) + mouse wheel raises or lowers the camera. The views change only the drawing, never the
 * game: pieces keep their map positions, and a click or a drop on the tilted board is turned back into the map point
 * under it (on a standing piece, the point of that piece).
 */
public class W200Map extends Map {
  private final Tilt tilt = new Tilt();
  private BufferedImage boardImage;
  /** Room above the far edge and below the near edge (tilt units) for the pieces standing there. */
  private static final double HEADROOM = 110, FOOTROOM = 50;

  public W200Map() {
    super();
    getView().addMouseWheelListener(wheelListener);
    // Swing's quick scrolling copies the pixels already drawn; the Area panel and the bar stay put in the window, so
    // copying them left a row of cut-off copies (Mark, v0.3.0): the whole view is redrawn at each scroll instead
    scroll.getViewport().setScrollMode(javax.swing.JViewport.SIMPLE_SCROLL_MODE);
    addDrawComponent(hand);
    addDrawComponent(moves.under);
    addDrawComponent(moves.over);
    addDrawComponent(buttons);
  }

  /** The map's buttons down its right edge (zoom, whole board, picture, comment, welcome). */
  final Buttons buttons = new Buttons(this);

  @Override
  public void mouseMoved(java.awt.event.MouseEvent e) {
    buttons.hover(e.getPoint());
    super.mouseMoved(e);
  }

  @Override
  public void mouseExited(java.awt.event.MouseEvent e) {
    buttons.hover(null);
    super.mouseExited(e);
  }

  /** The last press was on one of the map's buttons (its release is theirs too). */
  private boolean buttonPress;

  /** Where a picked block may go: the lit Areas, their signs, a click to move (Mark, 3 Dec 2026). */
  final Moves moves = new Moves(this);

  @Override
  public void mousePressed(java.awt.event.MouseEvent e) {
    if (e.getButton() == java.awt.event.MouseEvent.BUTTON1 && buttons.press(e.getPoint())) { e.consume(); buttonPress = true; return; }
    if (moves.press(e)) { e.consume(); return; }
    final Game.Block before = moves.picked();
    // a second click on a selected block of one's own: its choices in a menu on the piece (Bar.pieceMenu)
    again = null;
    if (e.getButton() == java.awt.event.MouseEvent.BUTTON1 && !e.isShiftDown() && !e.isControlDown() && !e.isMetaDown() && !e.isAltDown()) {
      VASSAL.counters.GamePiece under = findPiece(componentToMap(e.getPoint()), VASSAL.counters.PieceFinder.MOVABLE);
      if (under instanceof Stack) under = ((Stack) under).topPiece();
      if (under != null && VASSAL.counters.KeyBuffer.getBuffer().contains(under)) { again = Game.block(under); pressAt = e.getPoint(); }
    }
    super.mousePressed(e);
    final Game.Block now = moves.picked();
    if (now != null && !now.equals(before)) Sounds.play(Sounds.PICK);   // a block picked up
    else if (now != null && e.getButton() == java.awt.event.MouseEvent.BUTTON1 && findPiece(componentToMap(e.getPoint()),
             VASSAL.counters.PieceFinder.MOVABLE) != null) Sounds.play(Sounds.PICK);
  }

  @Override
  public void mouseReleased(java.awt.event.MouseEvent e) {
    moves.dragEnd();
    if (buttonPress) { buttonPress = false; e.consume(); return; }
    if (moves.release(e)) { e.consume(); return; }
    super.mouseReleased(e);
    final Game.Block b = again;
    again = null;
    if (b != null && pressAt != null && pressAt.distance(e.getPoint()) < 5) {
      if (Bar.pieceMenu(b, getView(), e.getPoint())) e.consume();
    }
  }

  /** The selected block clicked again (its menu opens on the release, unless it was dragged), and where. */
  private Game.Block again;
  private java.awt.Point pressAt;

  @Override
  public void dragOver(java.awt.dnd.DropTargetDragEvent e) {
    if (!isNotPieceDrag(e.getTransferable())) moves.dragOver(e.getLocation());
    super.dragOver(e);
  }

  @Override
  public void dragExit(java.awt.dnd.DropTargetEvent e) {
    moves.dragEnd();
    super.dragExit(e);
  }

  @Override
  public void drop(java.awt.dnd.DropTargetDropEvent e) {
    moves.dragEnd();
    super.drop(e);
  }

  /** The hand band along the bottom of the window: the blocks this screen's side has still to place. */
  final Hand hand = new Hand(this);
  /** The block last picked in the hand band (by {@link #componentToMap}), for {@link #findPiece}. */
  private GamePiece handPick;

  /** The table round the tilted board. */
  static final java.awt.Color TABLE = new java.awt.Color(58, 52, 44);
  /** The Turn Track cube. */
  static final java.awt.Color TURN_YELLOW = new java.awt.Color(230, 200, 40);

  /** The view now chosen: 0 Flat, 1 Standing, perspective, 2 Standing, isometric. */
  public int mode() { return waterloo200.View.mode(); }
  public boolean tilted() { return mode() != 0; }
  /** The board seen from the Allied (north) side, turned half round. */
  public boolean turned() { return waterloo200.View.turned(); }
  /** Drawn by this class's camera: the standing views, and the Flat view seen from the Allied side. */
  public boolean custom() { return tilted() || turned(); }
  private Boolean lastTurned;

  /** Sets the camera for the board and the current view and camera height; the tilt is ready to use. */
  private Tilt camera() {
    final Dimension d = mapSize();
    final boolean flat = !tilted();
    tilt.setup(d.width, d.height, flat ? 0 : HEADROOM, flat ? 0 : FOOTROOM, waterloo200.View.elevation(), mode() == 1,
               flat, turned());
    return tilt;
  }

  /**
   * The prompt bar lies across the top of the map window: the map is shown below it, never under it, in every view
   * (Mark, v0.5.0: the top of the board could not be scrolled into sight).
   */
  void topInset(int h) {
    final javax.swing.border.Border now = scroll.getViewportBorder();
    final int was = now == null ? 0 : now.getBorderInsets(scroll).top;
    if (was == h) return;
    // the board stays where it was on the screen: the view scrolls by as much as the window's top edge moved
    // (Mark, v0.6.0: "jerking the map between turns or actions is very annoying")
    final javax.swing.JViewport vp = scroll.getViewport();
    final Point at = vp.getViewPosition();
    scroll.setViewportBorder(h > 0 ? javax.swing.BorderFactory.createEmptyBorder(h, 0, 0, 0) : null);
    scroll.validate();
    final int maxY = Math.max(0, theMap.getHeight() - vp.getExtentSize().height);
    vp.setViewPosition(new Point(at.x, Math.max(0, Math.min(maxY, at.y + (h - was)))));
    scroll.repaint();
  }

  /** The view or the camera height changed: resize the map, keeping the same place in the middle of the window. */
  void viewChanged(Point centre) {
    camera();
    lastTurned = turned();
    scroll.getViewport().setBackground(tilted() ? TABLE : bgColor);
    theMap.revalidate();
    theMap.repaint();
    if (centre != null) SwingUtilities.invokeLater(() -> centerAt(centre));
  }

  /** The map point in the middle of the window (for keeping it there when the view changes). */
  Point centre() {
    final Rectangle r = theMap.getVisibleRect();
    return boardPoint(new Point(r.x + r.width / 2, r.y + r.height / 2));
  }

  /** Alt (Option) + wheel: the camera up or down (the UE modules' gesture); every other wheel event goes on to the window. */
  private void wheel(MouseWheelEvent e) {
    if (e.isControlDown() || e.isMetaDown()) { zoomAt(e); return; }
    if (e.isAltDown() && tilted()) {
      waterloo200.View.setElevation(waterloo200.View.elevation() - e.getWheelRotation() * 2);
      e.consume();
      return;
    }
    pan(e);
  }

  /** Pixels the map moves for one notch of the wheel (as CCN UE's BoardCanvas). */
  static final double PAN_STEP = 36;

  /**
   * The plain wheel or a two-finger scroll moves the map (Shift, or a sideways swipe: across), as standard Vassal and the
   * UE modules do (Mark, 3 Dec 2026: "scroll wheel is not working for the map"). Done here, on the viewport, rather than
   * handed on to the scroll pane, which let the event drop.
   */
  private void pan(MouseWheelEvent e) {
    e.consume();
    final double d = e.getPreciseWheelRotation() * PAN_STEP;
    if (d == 0) return;
    final javax.swing.JViewport vp = scroll.getViewport();
    final Point p = vp.getViewPosition();
    final Dimension ext = vp.getExtentSize();
    final int maxX = Math.max(0, theMap.getWidth() - ext.width), maxY = Math.max(0, theMap.getHeight() - ext.height);
    if (e.isShiftDown()) p.x = (int) Math.round(Math.max(0, Math.min(maxX, p.x + d)));
    else p.y = (int) Math.round(Math.max(0, Math.min(maxY, p.y + d)));
    vp.setViewPosition(p);
  }

  /** The zoom range of the wheel (the Zoomer's own levels run 0.2 to 1.4). */
  static final double MIN_ZOOM = 0.2, MAX_ZOOM = 1.4;

  /**
   * Ctrl or Cmd + wheel, or + two-finger scroll on a trackpad (Mark, v0.6.0: "trackpad / mouse zoom controls should
   * work"): zooms smoothly about the pointer, the board point under it staying under it, in every view, as in the UE
   * modules (CCN UE BoardCanvas). Vassal's own wheel zoom (Cmd only on a Mac, in steps, about the window's centre, and
   * scrolling the map as well) is taken off the map.
   */
  private void zoomAt(MouseWheelEvent e) {
    e.consume();
    final double rot = e.getPreciseWheelRotation();
    if (rot == 0) return;
    zoomTo(getZoom() * Math.pow(1.12, -rot), e.getPoint());
  }

  /** Zooms to z (kept in range), the board point under the window point mouse staying under it. */
  void zoomTo(double target, Point mouse) {
    final java.util.List<VASSAL.build.module.map.Zoomer> zs = getComponentsOf(VASSAL.build.module.map.Zoomer.class);
    if (zs.isEmpty()) return;
    final double z0 = getZoom(), z = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, target));
    if (Math.abs(z - z0) < 1e-6) return;
    final Point at = boardPoint(mouse);
    final Point onScreen = SwingUtilities.convertPoint(theMap, mouse, scroll.getViewport());
    zs.get(0).setZoomFactor(z);
    theMap.revalidate();
    scroll.validate();
    final Point now = mapToComponent(at);
    final javax.swing.JViewport vp = scroll.getViewport();
    final int maxX = Math.max(0, theMap.getWidth() - vp.getExtentSize().width);
    final int maxY = Math.max(0, theMap.getHeight() - vp.getExtentSize().height);
    vp.setViewPosition(new Point(Math.max(0, Math.min(maxX, now.x - onScreen.x)), Math.max(0, Math.min(maxY, now.y - onScreen.y))));
  }

  /** The map's buttons (Buttons): zoom in or out about the middle of the window, or the whole board in the window. */
  void zoomStep(int dir) {
    final Rectangle r = theMap.getVisibleRect();
    zoomTo(getZoom() * (dir > 0 ? 1.25 : 0.8), new Point(r.x + r.width / 2, r.y + r.height / 2));
  }

  void zoomFit() {
    final javax.swing.JViewport vp = scroll.getViewport();
    final Dimension ext = vp.getExtentSize();
    final double z0 = getZoom();
    final double w = theMap.getWidth() / z0, h = theMap.getHeight() / z0;
    if (w <= 0 || h <= 0) return;
    final Rectangle r = theMap.getVisibleRect();
    zoomTo(Math.min(ext.width / w, ext.height / h), new Point(r.x + r.width / 2, r.y + r.height / 2));
  }

  /** Only this map's wheel handling: Vassal's Zoomer adds its own, which would zoom in steps and scroll as well. */
  void ownWheel() {
    for (java.awt.event.MouseWheelListener l : theMap.getMouseWheelListeners()) {
      if (l != wheelListener) theMap.removeMouseWheelListener(l);
    }
  }

  private final java.awt.event.MouseWheelListener wheelListener = this::wheel;

  // ------------------------------------------------------------------ coordinates

  /** How much bigger a piece standing at this map point is drawn than on the flat map (1 when flat). */
  public double scaleAt(Point p) { return tilted() ? camera().scaleAt(p.x, p.y) : 1; }
  public static double scaleAt(Map m, Point p) { return m instanceof W200Map ? ((W200Map) m).scaleAt(p) : 1; }

  private Point toTilt(Point p, double z) {
    final Point2D.Double t = camera().toTilt(p.x, p.y);
    return new Point((int) Math.round(t.x * z), (int) Math.round(t.y * z));
  }

  private Point fromTilt(Point p, double z) {
    final Point2D.Double m = camera().toMap(p.x / z, p.y / z);
    return new Point((int) Math.round(m.x), (int) Math.round(m.y));
  }

  /** The box round the four corners of r, each carried by f (lines stay lines, so the corners are enough). */
  private static Rectangle box(Rectangle r, java.util.function.Function<Point, Point> f) {
    final Rectangle out = new Rectangle(f.apply(new Point(r.x, r.y)));
    out.add(f.apply(new Point(r.x + r.width, r.y)));
    out.add(f.apply(new Point(r.x, r.y + r.height)));
    out.add(f.apply(new Point(r.x + r.width, r.y + r.height)));
    return out;
  }

  @Override public Point mapToDrawing(Point p, double os) { return custom() ? toTilt(p, getZoom() * os) : super.mapToDrawing(p, os); }
  @Override public Rectangle mapToDrawing(Rectangle r, double os) { return custom() ? box(r, p -> mapToDrawing(p, os)) : super.mapToDrawing(r, os); }
  @Override public Point mapToComponent(Point p) { return custom() ? toTilt(p, getZoom()) : super.mapToComponent(p); }
  @Override public Rectangle mapToComponent(Rectangle r) { return custom() ? box(r, this::mapToComponent) : super.mapToComponent(r); }
  @Override public Point drawingToMap(Point p, double os) { return custom() ? fromTilt(p, getZoom() * os) : super.drawingToMap(p, os); }
  @Override public Rectangle drawingToMap(Rectangle r, double os) { return custom() ? box(r, p -> drawingToMap(p, os)) : super.drawingToMap(r, os); }
  @Override public Rectangle componentToMap(Rectangle r) { return custom() ? box(r, this::boardPoint) : super.componentToMap(r); }

  /** The map point of the board under this window point (ignoring the pieces standing on it). */
  public Point boardPoint(Point c) { return custom() ? fromTilt(c, getZoom()) : super.componentToMap(c); }

  /**
   * The map point under this window point. On the tilted board a standing piece covers the board behind it, so a point
   * on a piece is that piece's own point (so that clicks, menus, the mouse-over viewer and drops find it), and anywhere
   * else the board's point.
   */
  @Override
  public Point componentToMap(Point c) {
    // a block in the hand band: its own place on the map, so that Vassal's selecting, menus and dragging find it
    final GamePiece h = hand.at(c);
    handPick = h;
    if (h != null) return new Point(h.getPosition());
    if (!custom()) return super.componentToMap(c);
    final Tilt t = camera();
    final double tx = c.x / getZoom(), ty = c.y / getZoom();
    final List<GamePiece> order = depthOrder();
    for (int i = order.size() - 1; i >= 0; i--) {
      final GamePiece p = order.get(i);
      if (lying(p)) continue;
      final Point pos = p.getPosition();
      final Point2D.Double u = t.toMapUpright(tx, ty, pos);
      if (hit(p, u.x - pos.x, u.y - pos.y)) return new Point((int) Math.round(u.x), (int) Math.round(u.y));
    }
    // pieces lying on the board are found where they lie
    final Point b = fromTilt(c, getZoom());
    for (int i = order.size() - 1; i >= 0; i--) {
      final GamePiece p = order.get(i);
      if (Hand.inHand(this, p)) continue;
      if (lying(p) && !arriving(p) && onPile(p, b)) return new Point(p.getPosition());
      if (lying(p) && hit(p, b.x - p.getPosition().x, b.y - p.getPosition().y)) return b;
      // a revealed block laid flat in an Area is found where it lies, too
      if (!lying(p) && hasLaid(p) && hit(p, b.x - p.getPosition().x, b.y - p.getPosition().y)) return b;
    }
    return b;
  }

  /**
   * The piece at a map point: the block picked in the hand band at its own place; never a block in a hand otherwise
   * (they lie, undrawn, in the strip's hidden places, and a click there finds nothing).
   */
  @Override
  public GamePiece findPiece(Point pt, VASSAL.counters.PieceFinder finder) {
    final GamePiece h = handPick;
    if (h != null && h.getPosition() != null && h.getPosition().equals(pt)) {
      final GamePiece outer = h.getParent() != null ? h.getParent() : h;
      final GamePiece r = finder.select(this, outer, pt);
      return r != null ? r : h;
    }
    final GamePiece r = super.findPiece(pt, finder);
    return r != null && Hand.inHand(this, r) ? null : r;
  }

  /** A board point on a pile of blocks lying off the Areas (drawn by {@link #flat}, each on the one under it). */
  private boolean onPile(GamePiece p, Point b) {
    if (!(p instanceof Stack) || p instanceof Deck || ((Stack) p).getPieceCount() < 2) return false;
    final GamePiece top = ((Stack) p).topPiece();
    if (top == null) return false;
    final Rectangle r = top.getShape().getBounds();
    r.translate(p.getPosition().x, p.getPosition().y);
    // the pile's height, as a stretch of board behind it (seen from the camera's height)
    final double el = Math.toRadians(waterloo200.View.elevation());
    final int up = (int) Math.ceil(((Stack) p).getPieceCount() * Solid.DEPTH_MM * Solid.PX_PER_MM / Math.tan(el));
    if (turned()) r.height += up; else { r.y -= up; r.height += up; }
    return r.contains(b);
  }

  private boolean hit(GamePiece p, double dx, double dy) {
    if (p instanceof Deck) return p.getShape().contains(dx, dy);   // a Reserve Pool's draw bag, as a whole
    if (p instanceof Stack) {
      final Stack s = (Stack) p;
      final Point[] rel = new Point[s.getPieceCount()];
      final Shape[] shapes = new Shape[s.getPieceCount()];
      getStackMetrics().getContents(s, rel, shapes, null, 0, 0);
      for (int i = 0; i < rel.length; i++) {
        if (rel[i] != null && shapes[i] != null && visible(s.getPieceAt(i)) && shapes[i].contains(dx, dy)) return true;
      }
      return false;
    }
    return visible(p) && p.getShape().contains(dx, dy);
  }

  private static boolean visible(GamePiece p) { return !Boolean.TRUE.equals(p.getProperty(Properties.INVISIBLE_TO_ME)); }

  /** The map's pieces, far to near (the board's far side first), keeping Vassal's layer order between equals. */
  private List<GamePiece> depthOrder() {
    final List<GamePiece> l = new ArrayList<>(Arrays.asList(pieces.getPieces()));
    final int far = turned() ? -1 : 1;   // seen from the north, the far side is the south
    l.sort((a, b) -> far * Integer.compare(a.getPosition().y, b.getPosition().y));   // stable: layers kept
    return l;
  }

  @Override
  public Dimension getPreferredSize() {
    if (!tilted()) return super.getPreferredSize();   // flat, from either side: the board's own size
    final Tilt t = camera();
    return new Dimension((int) Math.ceil(t.width() * getZoom()), (int) Math.ceil(t.height() * getZoom()));
  }

  @Override
  public void repaint(Rectangle r) {
    if (custom()) theMap.repaint(); else super.repaint(r);
  }

  // ------------------------------------------------------------------ drawing

  @Override
  public void paintRegion(Graphics g, Rectangle visibleRect, Component c) {
    if (lastTurned == null) lastTurned = turned();
    else if (lastTurned != turned()) {
      // the side played changed (a player took a side): the map is resized and redrawn from that side
      lastTurned = turned();
      SwingUtilities.invokeLater(() -> viewChanged(null));
    }
    if (!custom()) { super.paintRegion(g, visibleRect, c); return; }
    setAnyMouseoverDrawn(false);
    final Graphics2D g2 = (Graphics2D) g;
    final double os = g2.getDeviceConfiguration().getDefaultTransform().getScaleX();
    final double dz = getZoom() * os;
    g2.setColor(TABLE);
    g2.fill(visibleRect);
    camera().paintBoard(g2, board(), dz, new Rectangle2D.Double(visibleRect.x, visibleRect.y, visibleRect.width, visibleRect.height));
    drawDrawable(g, false);
    drawPiecesInRegion(g, visibleRect, c);
    drawDrawable(g, true);
  }

  /** The board picture, flat, one pixel to a map unit (the board's own image). */
  private BufferedImage board() {
    if (boardImage == null && !boards.isEmpty()) {
      try {
        boardImage = Op.load(boards.get(0).getAttributeValueString(Board.IMAGE)).getImage();
      }
      catch (RuntimeException e) {
        boardImage = null;
      }
    }
    return boardImage;
  }

  @Override
  public void drawPiecesInRegion(Graphics g, Rectangle visibleRect, Component c) {
    if (!custom()) { flatPieces(g, visibleRect, c); return; }
    final Graphics2D g2 = (Graphics2D) g;
    final double os = g2.getDeviceConfiguration().getDefaultTransform().getScaleX();
    final double dz = getZoom() * os;
    final Tilt t = camera();
    final Composite old = g2.getComposite();
    g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, pieceOpacity));
    // first what lies on the board (eliminated blocks), then what stands on it, far to near
    final boolean standing = tilted();
    for (GamePiece p : depthOrder()) {
      if (!lost(p)) continue;
      final Point2D.Double at = t.toTilt(p.getPosition().x, p.getPosition().y);
      lostIcon(g2, at.x * dz, at.y * dz, dz * t.scaleAt(p.getPosition().x, p.getPosition().y), p);
    }
    for (GamePiece p : depthOrder()) {
      if (!standing || !lying(p) || Hand.inHand(this, p) || lost(p)) continue;
      final Point pos = p.getPosition();
      if (p instanceof Stack && !(p instanceof Deck)) {
        final Stack s = (Stack) p;
        final Point[] rel = new Point[s.getPieceCount()];
        getStackMetrics().getContents(s, rel, null, null, 0, 0);
        // a stack lying off the Areas (blocks dropped together on a mat) is a pile: each block lies on the one
        // under it, so the top one shows whole and the others their edges (Mark, v0.8.0: "uppermost blocks not drawn")
        if (arriving(p)) {
          // the Prussians arriving: the top block and the number in the pile, kept low (Mark, v0.10.0: "concisely")
          final GamePiece top = s.topPiece();
          if (top != null && visible(top)) flat(g2, top, pos.x, pos.y, c, dz, 0);
          final Point2D.Double at = t.toTilt(pos.x, pos.y);
          final double pz = dz * t.scaleAt(pos.x, pos.y);
          badge(g2, at.x * dz + 34 * pz, at.y * dz - 60 * pz, pz, s.getPieceCount());
          continue;
        }
        int level = 0;
        for (int i = 0; i < s.getPieceCount(); i++) {
          if (visible(s.getPieceAt(i))) flat(g2, s.getPieceAt(i), pos.x, pos.y, c, dz, level++);
        }
      }
      else if (visible(p)) flat(g2, p, pos.x, pos.y, c, dz, 0);
    }
    for (GamePiece p : depthOrder()) {
      if ((standing && lying(p)) || Hand.inHand(this, p) || lost(p)) continue;
      final Point pos = p.getPosition();
      final Point2D.Double at = t.toTilt(pos.x, pos.y);
      final double k = t.scaleAt(pos.x, pos.y), pz = dz * k;
      if (p instanceof Stack && !(p instanceof Deck)) {
        final Stack s = (Stack) p;
        if (arriving(p)) {
          final GamePiece top = s.topPiece();
          if (top != null && visible(top)) draw(g2, top, at.x * dz, at.y * dz, c, pz, standing);
          badge(g2, at.x * dz + 34 * pz, at.y * dz - 34 * pz, pz, s.getPieceCount());
          continue;
        }
        final Point[] rel = new Point[s.getPieceCount()];
        getStackMetrics().getContents(s, rel, null, null, 0, 0);
        // revealed blocks first, laid flat on the board, then the standing ones on and behind them
        for (int pass = 0; pass < 2; pass++) {
          for (int i = 0; i < rel.length; i++) {
            final GamePiece q = s.getPieceAt(i);
            if (rel[i] == null || !visible(q) || (standing && laidDown(q)) != (pass == 0)) continue;
            if (pass == 0) flat(g2, q, pos.x + rel[i].x, pos.y + rel[i].y, c, dz, 0);
            else draw(g2, q, (at.x + rel[i].x * k) * dz, (at.y + rel[i].y * k) * dz, c, pz, standing);
          }
        }
      }
      else if (visible(p)) {
        if (standing && laidDown(p)) flat(g2, p, pos.x, pos.y, c, dz, 0);
        else draw(g2, p, at.x * dz, at.y * dz, c, pz, standing);
      }
    }
    g2.setComposite(old);
  }

  /** Is this the pile of a Prussian corps waiting to arrive (in the strip beside the board)? */
  boolean arriving(GamePiece p) {
    if (!(p instanceof Stack) || p instanceof Deck || p.getPosition() == null || p.getPosition().x < Game.BOARD_W) return false;
    final VASSAL.build.module.map.boardPicker.board.mapgrid.Zone z = findZone(p.getPosition());
    return z != null && z.getName().contains(", arriving on turn ");
  }

  /** A pile's number, in a dark disc at its corner. */
  private static void badge(Graphics2D g, double x, double y, double z, int n) {
    final double r = 17 * z;
    final Object aa = g.getRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING);
    g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
    g.setColor(new java.awt.Color(30, 30, 30));
    g.fill(new java.awt.geom.Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r));
    g.setColor(new java.awt.Color(240, 240, 240));
    g.setStroke(new java.awt.BasicStroke((float) Math.max(1, 1.5 * z)));
    g.draw(new java.awt.geom.Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r));
    g.setFont(new java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.BOLD, (int) Math.max(6, Math.round(18 * z))));
    final String t = String.valueOf(n);
    final java.awt.FontMetrics fm = g.getFontMetrics();
    g.drawString(t, (float) (x - fm.stringWidth(t) / 2.0), (float) (y + fm.getAscent() / 2.0 - 2 * z));
    if (aa != null) g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, aa);
  }

  /** The Prussians eliminated: one pile, kept under an icon. */
  static final String LOST = "Prussian Eliminated";

  /** Is this the pile of the Prussians eliminated? */
  boolean lost(GamePiece p) {
    if (p == null || p instanceof Deck || p.getPosition() == null || p.getPosition().x < Game.BOARD_W) return false;
    final VASSAL.build.module.map.boardPicker.board.mapgrid.Zone z = findZone(p.getPosition());
    return z != null && LOST.equals(z.getName());
  }

  /**
   * The Prussian losses under an icon at the board's edge (Mark, 3 Dec 2026: "If Prussians losses don't count for
   * morale they can be kept under an icon by the board edge - moueover to reveal them"; they do not: Morale counts
   * the British and French blocks on their Morale tracks only, Engine.morale): an iron cross on the Prussians' dark
   * wood with the number lost; the mouse-over viewer shows the blocks under it.
   */
  private void lostIcon(Graphics2D g, double cx, double cy, double z, GamePiece p) {
    final int n = p instanceof Stack ? ((Stack) p).getPieceCount() : 1;
    final double s = 84 * z, r = 12 * z;
    final java.awt.geom.RoundRectangle2D.Double box = new java.awt.geom.RoundRectangle2D.Double(cx - s / 2, cy - s / 2, s, s, r, r);
    final Object aa = g.getRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING);
    g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
    g.setColor(Solid.wood("Prussian"));
    g.fill(box);
    g.setColor(new java.awt.Color(230, 230, 230));
    g.setStroke(new java.awt.BasicStroke((float) Math.max(1, 2 * z)));
    g.draw(box);
    // the cross: four flared arms
    final double a = s * 0.30, w = s * 0.09, f = s * 0.16;
    final java.awt.geom.Path2D.Double cross = new java.awt.geom.Path2D.Double();
    final double ox = cx, oy = cy - s * 0.08;
    for (int k = 0; k < 4; k++) {
      final java.awt.geom.AffineTransform rot = java.awt.geom.AffineTransform.getRotateInstance(k * Math.PI / 2, ox, oy);
      final java.awt.geom.Path2D.Double arm = new java.awt.geom.Path2D.Double();
      arm.moveTo(ox - w, oy); arm.lineTo(ox - f, oy - a); arm.lineTo(ox + f, oy - a); arm.lineTo(ox + w, oy); arm.closePath();
      cross.append(rot.createTransformedShape(arm), false);
    }
    g.fill(cross);
    g.setFont(new java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.BOLD, (int) Math.max(6, Math.round(18 * z))));
    final String t = n + " lost";
    final java.awt.FontMetrics fm = g.getFontMetrics();
    g.drawString(t, (float) (cx - fm.stringWidth(t) / 2.0), (float) (cy + s / 2 - 8 * z));
    if (aa != null) g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, aa);
  }

  /** The Flat view seen from the French side: as Vassal draws it, leaving out the blocks in the hands. */
  private void flatPieces(Graphics g, Rectangle visibleRect, Component c) {
    final Graphics2D g2 = (Graphics2D) g;
    final double os = g2.getDeviceConfiguration().getDefaultTransform().getScaleX();
    final double dz = getZoom() * os;
    final Composite old = g2.getComposite();
    g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, pieceOpacity));
    for (GamePiece p : pieces.getPieces()) {
      if (Hand.inHand(this, p)) continue;
      final Point pt = mapToDrawing(p.getPosition(), os);
      if (lost(p)) { lostIcon(g2, pt.x, pt.y, dz, p); continue; }
      if (arriving(p) && p instanceof Stack) {
        final GamePiece top = ((Stack) p).topPiece();
        if (top != null) top.draw(g, pt.x, pt.y, c, dz);
        badge(g2, pt.x + 34 * dz, pt.y - 34 * dz, dz, ((Stack) p).getPieceCount());
        continue;
      }
      if (p.getClass() == Stack.class) getStackMetrics().draw((Stack) p, pt, g, this, dz, visibleRect);
      else {
        p.draw(g, pt.x, pt.y, c, dz);
        if (Boolean.TRUE.equals(p.getProperty(Properties.SELECTED))) highlighter.draw(p, g, pt.x, pt.y, c, dz);
      }
    }
    g2.setComposite(old);
  }

  /**
   * Eliminated blocks lie flat, face up, on the Morale tracks (Mark, 3 Dec 2026: "dead blocks lie flat (and in
   * perspective in the perspective view)"): in the standing views they are drawn on the tilted board, foreshortened
   * like it, as 8 mm thick blocks lying there.
   */
  public static boolean lying(GamePiece p) {
    if (p instanceof Deck) return true;   // a Reserve Pool's draw bag lies on the table beside the board
    final GamePiece q = p instanceof Stack ? ((Stack) p).topPiece() : p;
    if (q != null && "Disc".equals(q.getProperty("Unit"))) return true;   // the Initiative Disc lies on its track
    return q != null && "Block".equals(q.getProperty("Unit")) && Game.areaOf(q) == null;
  }

  /**
   * A revealed block in an Area, laid flat in the standing views as on a real table (Mark, 4 Dec 2026: "reveal blocks
   * should be placed flat"; rule 3.9.1: "lay the unit flat so it is visible for all the players").
   */
  private static boolean hasLaid(GamePiece p) {
    if (p instanceof Stack) { for (GamePiece q : ((Stack) p).asList()) if (laidDown(q)) return true; return false; }
    return laidDown(p);
  }

  static boolean laidDown(GamePiece q) {
    return "Block".equals(q.getProperty("Unit")) && q.getProperty(VASSAL.counters.Obscurable.ID) == null && Game.areaOf(q) != null;
  }

  /** A piece lying on the tilted board at map point (mx, my), its face up, with the near edge of its thickness showing. */
  private void flat(Graphics2D g, GamePiece p, double mx, double my, Component c, double dz, int level) {
    final Tilt t = camera();
    // seen from the north the block is turned half round too, so that its face reads the right way up
    final int u = turned() ? -50 : 50;
    final Point2D.Double a = t.toTilt(mx, my), bx = t.toTilt(mx + u, my), by = t.toTilt(mx, my + u);
    final java.awt.geom.AffineTransform on = new java.awt.geom.AffineTransform(
        (bx.x - a.x) / 50 * dz, (bx.y - a.y) / 50 * dz, (by.x - a.x) / 50 * dz, (by.y - a.y) / 50 * dz, a.x * dz, a.y * dz);
    final double k = t.scaleAt(mx, my);
    final double lift = Solid.DEPTH_MM * Solid.PX_PER_MM * dz * k * Math.cos(Math.toRadians(waterloo200.View.elevation()));
    final java.awt.geom.AffineTransform pile = g.getTransform();
    g.translate(0, -level * lift);   // on the blocks under it in a pile
    final Rectangle f = p.getShape().getBounds();
    if ("Disc".equals(p.getProperty("Unit"))) { disc(g, p, f, on, lift * DISC_MM / Solid.DEPTH_MM, dz * k, c); g.setTransform(pile); return; }
    final Point2D bl = on.transform(new Point2D.Double(f.x, f.y + f.height), null);
    final Point2D br = on.transform(new Point2D.Double(f.x + f.width, f.y + f.height), null);
    final java.awt.geom.Path2D.Double edge = new java.awt.geom.Path2D.Double();
    edge.moveTo(bl.getX(), bl.getY()); edge.lineTo(br.getX(), br.getY());
    edge.lineTo(br.getX(), br.getY() - lift); edge.lineTo(bl.getX(), bl.getY() - lift); edge.closePath();
    final Object fac = p.getProperty("Faction");
    final java.awt.Color wood = Solid.wood(fac == null ? "" : fac.toString());
    final java.awt.Color ink = new java.awt.Color(20, 20, 20);
    g.setStroke(new java.awt.BasicStroke((float) Math.max(1, dz * k * 1.2)));
    // the two side faces first (Mark, v0.5.0: "missing their right edges"): the one turned from the camera falls
    // under the top face, drawn last, so only the side facing the middle of the board shows
    final Point2D tl = on.transform(new Point2D.Double(f.x, f.y), null);
    final Point2D tr = on.transform(new Point2D.Double(f.x + f.width, f.y), null);
    for (Point2D[] e : new Point2D[][] {{bl, tl}, {br, tr}}) {
      final java.awt.geom.Path2D.Double side = new java.awt.geom.Path2D.Double();
      side.moveTo(e[0].getX(), e[0].getY()); side.lineTo(e[1].getX(), e[1].getY());
      side.lineTo(e[1].getX(), e[1].getY() - lift); side.lineTo(e[0].getX(), e[0].getY() - lift); side.closePath();
      g.setColor(Solid.shade(wood, 0.6));
      g.fill(side);
      g.setColor(ink);
      g.draw(side);
    }
    g.setColor(Solid.shade(wood, 0.75));
    g.fill(edge);
    g.setColor(ink);
    g.draw(edge);
    final java.awt.geom.AffineTransform was = g.getTransform();
    final Object hint = g.getRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION);
    g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    g.translate(0, -lift);
    g.transform(on);
    p.draw(g, 0, 0, c, 1.0);
    if (Boolean.TRUE.equals(p.getProperty(Properties.SELECTED))) highlighter.draw(p, g, 0, 0, c, 1.0);
    g.setTransform(pile);
    if (hint != null) g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, hint);
  }

  /** The Initiative Disc's thickness, a wooden disc as the blocks are wood. */
  static final double DISC_MM = 5;
  static final java.awt.Color DISC_WOOD = new java.awt.Color(196, 160, 110);

  /**
   * The Initiative Disc in the standing views (Mark, 3 Dec 2026: "initiative dice should be 3d in the 3d modes!"): a
   * wooden disc lying on its space at the end of the Turn Track, foreshortened with the board, its rim showing under
   * the face it shows.
   */
  private void disc(Graphics2D g, GamePiece p, Rectangle f, java.awt.geom.AffineTransform on, double h, double pz, Component c) {
    final java.awt.Shape round = on.createTransformedShape(new java.awt.geom.Ellipse2D.Double(f.x, f.y, f.width, f.height));
    final java.awt.Color ink = new java.awt.Color(20, 20, 20);
    final java.awt.geom.AffineTransform at = g.getTransform();
    g.setStroke(new java.awt.BasicStroke((float) Math.max(1, pz * 1.2)));
    g.setColor(ink);
    g.draw(round);                        // the rim's lower edge, on the board
    final int steps = Math.max(2, (int) Math.ceil(h));
    g.setColor(Solid.shade(DISC_WOOD, 0.7));
    for (int i = 1; i <= steps; i++) {    // the rim: the disc's outline raised step by step to its full thickness
      g.setTransform(at);
      g.translate(0, -h * i / steps);
      g.fill(round);
    }
    final Object hint = g.getRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION);
    g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    g.transform(on);
    final java.awt.Shape clip = g.getClip();
    g.clip(new java.awt.geom.Ellipse2D.Double(f.x, f.y, f.width, f.height));
    p.draw(g, 0, 0, c, 1.0);              // the face it shows, on top, round as the disc
    g.setClip(clip);
    if (Boolean.TRUE.equals(p.getProperty(Properties.SELECTED))) highlighter.draw(p, g, 0, 0, c, 1.0);
    g.setTransform(at);
    g.translate(0, -h);
    g.setColor(ink);
    g.draw(round);
    g.setTransform(at);
    if (hint != null) g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, hint);
  }

  private void draw(Graphics2D g, GamePiece p, double x, double y, Component c, double z, boolean standing) {
    final int ix = (int) Math.round(x), iy = (int) Math.round(y);
    if (!standing) {
      // the Flat view seen from the Allied side: each piece as on the flat map, upright for the player
      p.draw(g, ix, iy, c, z);
      if (Boolean.TRUE.equals(p.getProperty(Properties.SELECTED))) highlighter.draw(p, g, ix, iy, c, z);
      return;
    }
    if ("TurnMarker".equals(p.getProperty("Unit"))) {
      // the yellow cube on the Turn Track, solid as the control cubes are (Mark, 3 Dec 2026)
      final double s = p.getShape().getBounds().width * z;
      Solid.cube(g, ix - s / 2, iy - s / 2, s, TURN_YELLOW);
      return;
    }
    if ("Block".equals(p.getProperty("Unit"))) {
      final Object f = p.getProperty("Faction");
      Solid.block(g, p.getShape().getBounds(), ix, iy, z, Solid.wood(f == null ? "" : f.toString()));
    }
    p.draw(g, ix, iy, c, z);
    if (Boolean.TRUE.equals(p.getProperty(Properties.SELECTED))) highlighter.draw(p, g, ix, iy, c, z);
  }

  /** For the tests: how many times the board has been warped. */
  public int warps() { return tilt.warps; }
}
