package waterloo200;

import VASSAL.build.GameModule;
import VASSAL.build.module.Map;
import VASSAL.build.module.map.boardPicker.board.mapgrid.Zone;
import VASSAL.build.module.properties.MutableProperty;
import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.counters.Decorator;
import VASSAL.counters.GamePiece;
import VASSAL.counters.Properties;
import VASSAL.counters.Stack;

import java.awt.Point;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Reads the state of play from the pieces and the module's global properties: where the blocks are, who
 * controls each Area, Lines of Communication, Tactical Range, movement costs, strengths. No side effects
 * except through the Commands it returns.
 */
public final class Game {
  public static final String MAIN = "Main Map";
  /**
   * The board's width in map units: right of it lies the table, with the Reserve Pools, the armies not yet deployed
   * and the Prussian losses (Mark, 3 Dec 2026: "no separate window"; src/layout.py BOARD_W and SIDE_BOXES).
   */
  public static final int BOARD_W = 4961;

  private Game() { }

  // ------------------------------------------------------------------ blocks

  /** A block on the table: the piece (outermost trait) and its data. */
  public static final class Block {
    public final GamePiece p;
    public final Data.Unit u;
    Block(GamePiece p, Data.Unit u) { this.p = p; this.u = u; }

    /** Steps lost so far, 0 at full strength (3.5: each Damage rotates the block a quarter turn). */
    public int step() {
      int facing = 1;
      try { facing = Integer.parseInt(String.valueOf(p.getProperty("Step_Facing"))); }
      catch (NumberFormatException e) { /* full strength */ }
      return Math.min(u.steps() - 1, (5 - facing) % 4);
    }
    public int strength() { return u.strength[step()]; }
    public int value() { return u.value(step()); }
    public boolean atMinimum() { return step() >= u.steps() - 1; }
    public boolean revealed() { return p.getProperty(VASSAL.counters.Obscurable.ID) == null; }
    public Data.Area area() { return areaOf(p); }
    /** On the board (an Area, or a track): not on the table beside it, nor waiting by the Turn Track. */
    public boolean onMap() { return p.getMap() != null && MAIN.equals(p.getMap().getMapName()) && !offBoard(p.getPosition()); }
    public char faction() { return u.faction.charAt(0); }   // F, B, P
    public String side() { return u.side(); }
    public boolean is(String type) { return type.equals(u.type); }
    public boolean allied() { return u.allied(); }
    /** The name players may see: the unit's name when it is revealed, else "a French block". */
    public String shown() { return revealed() ? u.name : "a " + u.faction + " block"; }
    @Override public String toString() { return u.name; }
    @Override public boolean equals(Object o) { return o instanceof Block && ((Block) o).u.id.equals(u.id); }
    @Override public int hashCode() { return u.id.hashCode(); }
  }

  public static Map main() { return find(MAIN); }
  /** The Reserve Pools and the boxes beside the board: on the main map since v0.8.0. */
  public static Map pools() { return main(); }

  /** A map point off the board: on the table beside it (the mats: pools, armies waiting, Prussian losses). */
  public static boolean offBoard(Point pt) {
    return pt != null && pt.x >= BOARD_W;
  }

  private static Map find(String name) {
    for (Map m : Map.getMapList()) if (name.equals(m.getMapName())) return m;
    return null;
  }

  public static Block block(GamePiece piece) {
    if (piece == null || piece instanceof Stack) return null;
    final GamePiece p = Decorator.getOutermost(piece);
    final Object id = p.getProperty("BlockId");
    if (id == null) return null;
    final Data.Unit u = Data.UNITS.get(id.toString());
    return u == null ? null : new Block(p, u);
  }

  /** Every block, on both maps. */
  public static List<Block> blocks() {
    final List<Block> out = new ArrayList<>();
    for (Map m : Map.getMapList()) {
      for (GamePiece gp : m.getAllPieces()) {
        if (gp instanceof Stack) {
          for (GamePiece q : ((Stack) gp).asList()) { final Block b = block(q); if (b != null) out.add(b); }
        }
        else { final Block b = block(gp); if (b != null) out.add(b); }
      }
    }
    return out;
  }

  public static Block byId(String id) {
    for (Block b : blocks()) if (b.u.id.equals(id)) return b;
    return null;
  }

  public static Data.Area areaOf(GamePiece p) {
    final Map m = p.getMap();
    if (m == null || !MAIN.equals(m.getMapName())) return null;
    return areaAt(p.getPosition());
  }

  public static Data.Area areaAt(Point pt) {
    final Map m = main();
    if (m == null || pt == null) return null;
    final Zone z = m.findZone(pt);
    return z == null ? null : Data.byTitle(z.getName());
  }

  public static java.util.Map<String, List<Block>> byArea() {
    final java.util.Map<String, List<Block>> out = new HashMap<>();
    for (Block b : blocks()) {
      final Data.Area a = b.area();
      if (a != null) out.computeIfAbsent(a.id, k -> new ArrayList<>()).add(b);
    }
    return out;
  }

  public static List<Block> in(Data.Area a) {
    final List<Block> out = new ArrayList<>();
    for (Block b : blocks()) if (a.equals(b.area())) out.add(b);
    return out;
  }

  public static Block leader(String faction) {
    for (Block b : blocks()) if ("SL".equals(b.u.type) && b.u.faction.equals(faction)) return b;
    return null;
  }

  // ------------------------------------------------------------------ global properties

  public static String prop(String name) {
    final MutableProperty mp = GameModule.getGameModule().getMutableProperty(name);
    final String v = mp == null ? null : mp.getPropertyValue();
    return v == null ? "" : v;
  }

  public static int intProp(String name, int dflt) {
    try { return Integer.parseInt(prop(name).trim()); } catch (NumberFormatException e) { return dflt; }
  }

  public static Command set(String name, String value) {
    final MutableProperty mp = GameModule.getGameModule().getMutableProperty(name);
    if (mp == null || value.equals(mp.getPropertyValue())) return new NullCommand();
    return mp.setPropertyValue(value);
  }

  public static Set<String> setProp(String name) {
    final Set<String> s = new LinkedHashSet<>();
    for (String t : prop(name).split(",")) if (!t.trim().isEmpty()) s.add(t.trim());
    return s;
  }

  public static Command set(String name, Collection<String> values) { return set(name, String.join(",", values)); }

  public static boolean option(String key) { return setProp("Options").contains(key); }

  // ------------------------------------------------------------------ control (1.5)

  /** Last recorded controller of each Area that has changed hands: Area id -> F, B or P. */
  public static java.util.Map<String, Character> stored() {
    final java.util.Map<String, Character> m = new LinkedHashMap<>();
    for (String t : prop("Control").split(",")) {
      final int i = t.indexOf(':');
      if (i > 0 && i + 1 < t.length()) m.put(t.substring(0, i), t.charAt(i + 1));
    }
    return m;
  }

  public static String encodeControl(java.util.Map<String, Character> m) {
    final StringBuilder sb = new StringBuilder();
    for (java.util.Map.Entry<String, Character> e : m.entrySet()) {
      final Data.Area a = Data.AREAS.get(e.getKey());
      if (a != null && a.start == e.getValue()) continue;    // back to its original owner: no cube (1.5.2)
      if (sb.length() > 0) sb.append(',');
      sb.append(e.getKey()).append(':').append(e.getValue());
    }
    return sb.toString();
  }

  /** Who controls the Area now: the only Side with units there, else the recorded owner (1.5). */
  public static char control(Data.Area a, java.util.Map<String, List<Block>> where, java.util.Map<String, Character> st) {
    final List<Block> bs = where.getOrDefault(a.id, new ArrayList<>());
    boolean f = false, br = false, pr = false;
    for (Block b : bs) { if (b.faction() == 'F') f = true; else if (b.faction() == 'B') br = true; else pr = true; }
    final char rec = st.getOrDefault(a.id, a.start);
    if (f && !(br || pr)) return 'F';
    if (!f && (br || pr)) return br && pr ? (rec == 'P' ? 'P' : 'B') : (br ? 'B' : 'P');
    return rec;
  }

  public static boolean contested(Data.Area a, java.util.Map<String, List<Block>> where) {
    boolean f = false, al = false;
    for (Block b : where.getOrDefault(a.id, new ArrayList<>())) { if (b.allied()) al = true; else f = true; }
    return f && al;
  }

  /** Same Side: the British and the Prussians are friends (2.0). */
  public static boolean friendly(char faction, char controller) {
    return faction == 'F' ? controller == 'F' : controller != 'F';
  }

  public static boolean enemyIn(Data.Area a, char faction, java.util.Map<String, List<Block>> where) {
    for (Block b : where.getOrDefault(a.id, new ArrayList<>())) if ((b.faction() == 'F') != (faction == 'F')) return true;
    return false;
  }

  // ------------------------------------------------------------------ LOC (6.4.1) and Tactical Range (3.9.5.1)

  /**
   * Areas within reach of from along a path through friendly-controlled, uncontested Areas (6.4.1; the British and
   * the Prussians are friendly to each other, 2.0, so each may trace through the other's Areas); the path
   * may start and end in a contested Area. maxSteps < 0: unlimited. Returns Area id -> distance.
   */
  public static java.util.Map<String, Integer> reach(Data.Area from, char faction, int maxSteps,
                                                      java.util.Map<String, List<Block>> where,
                                                      java.util.Map<String, Character> st) {
    final java.util.Map<String, Integer> d = new HashMap<>();
    final Deque<Data.Area> q = new ArrayDeque<>();
    d.put(from.id, 0);
    q.add(from);
    while (!q.isEmpty()) {
      final Data.Area a = q.poll();
      final int da = d.get(a.id);
      if (maxSteps >= 0 && da >= maxSteps) continue;
      // a path may not cross a contested Area or an enemy-controlled one (only start or end there) (6.4.1)
      if (a != from && (contested(a, where) || !friendly(faction, control(a, where, st)))) continue;
      for (String n : a.adj) {
        final Data.Area b = Data.AREAS.get(n);
        if (b == null || d.containsKey(n)) continue;
        final char c = control(b, where, st);
        if (!friendly(faction, c) && !contested(b, where)) continue; // an end point may be contested, never enemy (6.4.1)
        d.put(n, da + 1);
        q.add(b);
      }
    }
    return d;
  }

  /** True if the block can trace a LOC to its Strategic Leader (6.4.1). */
  public static boolean inLoc(Block b, java.util.Map<String, List<Block>> where, java.util.Map<String, Character> st) {
    return inLoc(b, b.area(), where, st);
  }

  /** True if the block, standing in Area a, could trace a LOC to its Strategic Leader (6.4.1). */
  public static boolean inLoc(Block b, Data.Area a, java.util.Map<String, List<Block>> where, java.util.Map<String, Character> st) {
    if (a == null) return true;
    final Block sl = leader(b.u.faction);
    final Data.Area sa = sl == null ? null : sl.area();
    if (sa == null) return false;
    return reach(a, b.faction(), -1, where, st).containsKey(sa.id);
  }

  /** Tactical Range of a Tactical Leader at its current step (3.9.5.1, 3.9.3, 3.9.5.2). */
  public static int range(Block tl) {
    if ("British-002".equals(tl.u.id)) return tl.value();                  // Uxbridge: his Tactical Value
    final boolean heart = tl.u.heartOrPawn[tl.step()];
    if (tl.u.allied()) return heart ? 0 : 1;
    return heart ? 1 : 2;
  }

  /** Strategic Value of a Strategic Leader: his stars, 1 at Heart Level (3.9.4). */
  public static int sv(Block sl) {
    if (sl == null) return 0;
    return sl.u.heartOrPawn[sl.step()] ? 1 : sl.strength();
  }

  // ------------------------------------------------------------------ movement cost (1.2, 3.8, 6.2.2)

  /** The cheapest legal path for a block from one Area to another: its cost and the Areas entered. */
  public static final class Path {
    public final int cost;
    public final List<Data.Area> areas;     // entered, in order (the last is the destination)
    public final List<String> problems;
    Path(int cost, List<Data.Area> areas, List<String> problems) { this.cost = cost; this.areas = areas; this.problems = problems; }
  }

  private static final class Node implements Comparable<Node> {
    final Data.Area a; final boolean dis; final int cost; final Node prev;
    Node(Data.Area a, boolean dis, int cost, Node prev) { this.a = a; this.dis = dis; this.cost = cost; this.prev = prev; }
    @Override public int compareTo(Node o) { return Integer.compare(cost, o.cost); }
  }

  /**
   * Cheapest path by the movement rules. where: the blocks as they stand (the mover excluded).
   * Engaging (entering an Area with enemy units) costs +1 and ends the move; disengaging costs +1 and must enter
   * a friendly-controlled Area, after which only cavalry and horse artillery may still engage or enter enemy
   * Areas (3.8). Only Prussians enter Black Areas, never re-entering one once out (1.4). British and Prussians
   * may cross each other's Areas but not stop there (2.0).
   */
  public static Path path(Block mover, Data.Area from, Data.Area to,
                          java.util.Map<String, List<Block>> where, java.util.Map<String, Character> st) {
    final char fac = mover.faction();
    final boolean mounted = mover.u.cavalry() || "HA".equals(mover.u.type);
    final PriorityQueue<Node> q = new PriorityQueue<>();
    final java.util.Map<String, Integer> best = new HashMap<>();
    q.add(new Node(from, false, 0, null));
    Node found = null;
    while (!q.isEmpty()) {
      final Node n = q.poll();
      final String key = n.a.id + (n.dis ? "*" : "");
      if (best.containsKey(key)) continue;
      best.put(key, n.cost);
      if (n.a.equals(to)) { found = n; break; }
      if (n.prev != null && enemyIn(n.a, fac, where)) continue;               // engaged: must stop
      final boolean leaving = enemyIn(n.a, fac, where) && n.prev == null;
      for (String id : n.a.adj) {
        final Data.Area b = Data.AREAS.get(id);
        if (b == null) continue;
        if (b.black() && fac != 'P') continue;
        if (b.black() && fac == 'P' && !n.a.black()) continue;           // never back into a Black Area
        final char c = control(b, where, st);
        final boolean enemy = enemyIn(b, fac, where);
        int cost = n.cost + b.cost();
        boolean dis = n.dis;
        if (leaving) {
          if (!friendly(fac, c) || enemy) continue;                       // disengage into a friendly Area
          cost += 1;
          dis = true;
        }
        if (dis && !mounted && (enemy || !friendly(fac, c))) continue;
        if (enemy) cost += 1;
        q.add(new Node(b, dis, cost, n));
      }
    }
    if (found == null) return null;
    final List<Data.Area> areas = new ArrayList<>();
    for (Node n = found; n.prev != null; n = n.prev) areas.add(0, n.a);
    final List<String> problems = new ArrayList<>();
    return new Path(found.cost, areas, problems);
  }

  // ------------------------------------------------------------------ helpers

  public static Set<String> contestedNow() {
    final java.util.Map<String, List<Block>> w = byArea();
    final Set<String> s = new LinkedHashSet<>();
    for (Data.Area a : Data.AREAS.values()) if (contested(a, w)) s.add(a.id);
    return s;
  }

  public static String side(char faction) { return faction == 'F' ? "French" : "Allies"; }
  public static String factionName(char f) { return f == 'F' ? "French" : (f == 'B' ? "British" : "Prussian"); }

  public static Set<String> ids(Collection<Data.Area> as) {
    final Set<String> s = new HashSet<>();
    for (Data.Area a : as) s.add(a.id);
    return s;
  }
}
