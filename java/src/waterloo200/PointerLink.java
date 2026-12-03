package waterloo200;

import VASSAL.build.GameModule;
import VASSAL.build.module.Map;
import VASSAL.build.module.PlayerRoster;
import VASSAL.command.Command;
import VASSAL.command.CommandEncoder;
import VASSAL.tools.SequenceEncoder;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Point;
import javax.swing.JComponent;

/**
 * The pointer of Mark's UE modules ({@link Pointer}; cc-ue-core standards.md, "The pointer") in Waterloo 200: Alt +
 * click (Option + click on a Mac) turns your pointer on, the other players see a hand with your name follow your mouse
 * over the map (at the same place on the board, whatever their zoom, view or the side they see it from) and over the
 * main window; holding Alt (Option) flashes it; Alt + click again, or any plain click, turns it off.
 *
 * <p>Orientation (Mark, 30 Nov 2026: "is the hand pointer ... orientation aware???"): the hand reaches from the
 * pointing player's own edge of the board as this screen shows it: the French from the south, the Allies from the
 * north, so on a board seen from the Allied side the French hand comes down from the top. Its outline is the side's
 * colour (French blue, British red, Prussian dark).
 *
 * <p>The live pointer is sent to the other players and never logged. Each flash is written into the log, marked with
 * whether another player was connected: stepping through a log shows the flashes of a game by email and hides those of
 * a live game (Preferences, Waterloo 200, can show or hide them all).
 */
public final class PointerLink implements CommandEncoder, Pointer.Link {
  static final String PREFIX = "W200PTR\t";
  private static PointerLink instance;
  /** Each player's side, as his pointer said (for the hand's colour and edge). */
  static final java.util.Map<String, String> SIDES = new java.util.HashMap<>();

  private PointerLink() { }

  static void install() {
    if (instance != null) return;
    instance = new PointerLink();
    GameModule.getGameModule().addCommandEncoder(instance);
    Pointer.ownPackages = new String[] {"waterloo200."};
    Pointer.mainPanel = VASSAL.build.module.Chatter.class;
    Pointer.board = new Board();
    Pointer.colourOf = PointerLink::colour;
    Pointer.fromTop = PointerLink::fromTop;
    Pointer.install(instance);
  }

  // ------------------------------------------------------------------ the map, as the pointer needs it

  /** The main map: fractions of the whole board, through the map's own camera, so every view and side agree. */
  static final class Board implements Pointer.Board {
    @Override public JComponent component() {
      final Map m = Game.main();
      return m == null ? null : (JComponent) m.getView();
    }

    @Override public double[] toFraction(Point p) {
      final Map m = Game.main();
      if (m == null) return null;
      final Point b = m instanceof W200Map ? ((W200Map) m).boardPoint(p) : m.componentToMap(p);
      final Dimension d = m.mapSize();
      if (b == null || d.width <= 0 || d.height <= 0) return null;
      return new double[] {b.x / (double) d.width, b.y / (double) d.height};
    }

    @Override public Point fromFraction(double fx, double fy) {
      final Map m = Game.main();
      if (m == null) return null;
      final Dimension d = m.mapSize();
      return m.mapToComponent(new Point((int) Math.round(fx * d.width), (int) Math.round(fy * d.height)));
    }
  }

  // ------------------------------------------------------------------ sides

  /** The side a player plays: from his pointer, else from the roster. */
  static String sideOf(String who) {
    final String s = SIDES.get(who);
    if (s != null) return s;
    final PlayerRoster r = GameModule.getGameModule().getComponentsOf(PlayerRoster.class).stream().findFirst().orElse(null);
    if (r != null) for (PlayerRoster.PlayerInfo p : r.getPlayers()) if (who.equals(p.playerName)) return p.getSide();
    if (who.equals(instance == null ? null : instance.me())) return PlayerRoster.getMySide();
    return null;
  }

  static boolean allied(String side) { return "Allies".equals(side) || "British".equals(side) || "Prussian".equals(side); }

  static Color colour(String who) {
    final String s = sideOf(who);
    if ("French".equals(s)) return Solid.wood("French");
    if ("Prussian".equals(s)) return Solid.wood("Prussian");
    if (allied(s)) return Solid.wood("British");
    return null;   // a solitaire player or an observer: the standard red
  }

  /** Whether that player's own edge of the board is at the top of this screen's view. */
  static boolean fromTop(String who) {
    final String s = sideOf(who);
    if (s == null || !("French".equals(s) || allied(s))) return false;
    return allied(s) != View.turned();
  }

  // ------------------------------------------------------------------ the link

  @Override public String me() {
    final Object n = GameModule.getGameModule().getPrefs().getValue(GameModule.REAL_NAME);
    return n == null ? "" : n.toString();
  }

  private static String mySide() {
    final String s = PlayerRoster.getMySide();
    return s == null ? "" : s;
  }

  @Override public void send(String where, double x, double y, boolean flash, boolean on) {
    final GameModule g = GameModule.getGameModule();
    if (g.getServer() == null || !g.getServer().isConnected()) return;
    g.getServer().sendToOthers(new Place(me(), mySide(), where, x, y, flash, on, false, false));
  }

  @Override public void mark(String where, double x, double y) {
    final GameModule g = GameModule.getGameModule();
    final Place c = new Place(me(), mySide(), where, x, y, true, true, true, live());
    g.getLogger().log(c);
  }

  /** Is another player (not an observer) connected now? */
  static boolean live() {
    final GameModule g = GameModule.getGameModule();
    if (g.getServer() == null || !g.getServer().isConnected()) return false;
    final PlayerRoster r = g.getComponentsOf(PlayerRoster.class).stream().findFirst().orElse(null);
    if (r == null) return false;
    int players = 0;
    for (PlayerRoster.PlayerInfo p : r.getPlayers()) if (!p.isObserver()) players++;
    return players > 1;
  }

  /** Show a logged flash when stepping through a log: by default only those made with no other player connected. */
  static boolean showLogged(boolean live) {
    final Object o = View.pref(View.PPOINTLOG);
    final int i = o == null ? 0 : java.util.Arrays.asList(View.POINTLOGS).indexOf(o.toString());
    if (i == 1) return true;
    if (i == 2) return false;
    return !live;
  }

  /** A pointer place: live (sent, never logged) or a flash kept in the log. */
  static final class Place extends Command {
    final String who, side, where;
    final double x, y;
    final boolean flash, on, logged, live;

    Place(String who, String side, String where, double x, double y, boolean flash, boolean on, boolean logged, boolean live) {
      this.who = who; this.side = side; this.where = where; this.x = x; this.y = y;
      this.flash = flash; this.on = on; this.logged = logged; this.live = live;
    }

    @Override protected void executeCommand() {
      if (who == null || who.isEmpty() || who.equals(instance.me())) return;
      SIDES.put(who, side);
      if (logged) {
        final GameModule g = GameModule.getGameModule();
        if (g.getBasicLogger() != null && g.getBasicLogger().isReplaying() && showLogged(live)) Pointer.markFromLog(who, where, x, y);
        return;
      }
      Pointer.show(who, where, x, y, flash, on);
    }

    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return logged; }
  }

  @Override public Command decode(String s) {
    if (!s.startsWith(PREFIX)) return null;
    final SequenceEncoder.Decoder d = new SequenceEncoder.Decoder(s.substring(PREFIX.length()), '\t');
    try {
      return new Place(d.nextToken(""), d.nextToken(""), d.nextToken(""), d.nextDouble(0), d.nextDouble(0),
                       d.nextBoolean(false), d.nextBoolean(false), d.nextBoolean(false), d.nextBoolean(false));
    }
    catch (RuntimeException e) {
      return null;
    }
  }

  @Override public String encode(Command c) {
    if (!(c instanceof Place)) return null;
    final Place p = (Place) c;
    final SequenceEncoder se = new SequenceEncoder('\t');
    se.append(p.who).append(p.side).append(p.where).append(p.x).append(p.y).append(p.flash).append(p.on).append(p.logged).append(p.live);
    return PREFIX + se.getValue();
  }
}
