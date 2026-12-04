package waterloo200;

import VASSAL.command.Command;
import VASSAL.command.NullCommand;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * One Battle (6.2.3): Offensive and Defensive Fire, the Final Result, Incurred Losses and their allocation, with
 * the optional rules 2.0 (Cavalry Charge), 6.0 (Languages), 8.0 (Combined Attack) and 9.0 (Morale) when in use.
 * {@link #compute} works it out without changing anything; {@link #apply} plays it.
 */
public final class Battle {
  public final Data.Area area;
  public final String attackerSide;          // French or Allies
  public final char attFac, defFac;          // the factions fighting: F, B or P
  public final List<Game.Block> attackers = new ArrayList<>();   // attacking units in the Area
  public final List<Game.Block> defenders = new ArrayList<>();
  public final List<Game.Block> isolated = new ArrayList<>();    // attacking units that may not attack (6.4.1)
  public final List<Game.Block> leaders = new ArrayList<>();     // activated TLs in adjacent Areas (3.9.5.4)
  public final List<Game.Block> guns = new ArrayList<>();        // committed Artillery in adjacent Areas (3.10.1)
  public final List<String> notes = new ArrayList<>();           // rules notes for the log
  public int of, df, fr, lossLoser, lossWinner;
  public final List<String> ofParts = new ArrayList<>(), dfParts = new ArrayList<>();

  private Battle(Data.Area a, String attackerSide, char attFac, char defFac) {
    this.area = a; this.attackerSide = attackerSide; this.attFac = attFac; this.defFac = defFac;
  }

  /** Activated Artillery of the attacker that may fire into the Area (3.10.1, final notes on TLs and Artillery). */
  public static List<Game.Block> eligibleGuns(Data.Area a, String attackerSide) {
    final java.util.Map<String, List<Game.Block>> where = Game.byArea();
    final char att = attackerFaction(a, attackerSide, where);
    final List<Game.Block> out = new ArrayList<>();
    final Set<String> act = Game.setProp("ActivatedArt");
    for (String n : a.adj) {
      final Data.Area b = Data.AREAS.get(n);
      if (b == null || Game.enemyIn(b, att, where)) continue;
      for (Game.Block g : where.getOrDefault(n, new ArrayList<>())) {
        if (g.u.artillery() && g.faction() == att && act.contains(g.u.id) && g.value() > 0) out.add(g);
      }
    }
    return out;
  }

  static char attackerFaction(Data.Area a, String attackerSide, java.util.Map<String, List<Game.Block>> where) {
    final boolean french = "French".equals(attackerSide);
    for (Game.Block b : where.getOrDefault(a.id, new ArrayList<>())) if ((b.faction() == 'F') == french) return b.faction();
    return french ? 'F' : 'B';
  }

  /** Works out the battle in Area a, attacked by attackerSide, with these committed Artillery (block ids). */
  public static Battle compute(Data.Area a, String attackerSide, List<String> committed) {
    final java.util.Map<String, List<Game.Block>> where = Game.byArea();
    final java.util.Map<String, Character> st = Game.stored();
    final boolean french = "French".equals(attackerSide);
    final char att = attackerFaction(a, attackerSide, where);
    char def = french ? 'B' : 'F';
    for (Game.Block b : where.getOrDefault(a.id, new ArrayList<>())) if ((b.faction() == 'F') != french) def = b.faction();
    final Battle bt = new Battle(a, attackerSide, att, def);
    for (Game.Block b : where.getOrDefault(a.id, new ArrayList<>())) {
      if ((b.faction() == 'F') == french) {
        if (Game.inLoc(b, where, st)) bt.attackers.add(b); else bt.isolated.add(b);
      }
      else bt.defenders.add(b);
    }
    // activated Tactical Leaders of the attacking faction in adjacent Areas free of enemy units (3.9.5.4)
    final Set<String> act = Game.setProp("Activated");
    for (String n : a.adj) {
      final Data.Area b = Data.AREAS.get(n);
      if (b == null || Game.enemyIn(b, att, where)) continue;
      for (Game.Block l : where.getOrDefault(n, new ArrayList<>())) {
        if ("TL".equals(l.u.type) && l.faction() == att && act.contains(l.u.id) && l.value() > 0) bt.leaders.add(l);
      }
    }
    final List<Game.Block> ok = eligibleGuns(a, attackerSide);
    for (String id : committed) {
      Game.Block g = null;
      for (Game.Block c : ok) if (c.u.id.equals(id)) g = c;
      if (g == null) {
        final Game.Block x = Game.byId(id);
        bt.notes.add((x == null ? id : x.u.name) + " may not fire into this Area (3.10.1): not counted");
        continue;
      }
      if (att != 'F' && !bt.guns.isEmpty()) {
        bt.notes.add("the Allies may commit only one Artillery to a Battle (3.10.3): " + g.u.name + " not counted");
        continue;
      }
      bt.guns.add(g);
    }

    // Offensive Fire (6.2.3.1.4)
    final boolean charge = Game.option("OR2") && a.terrain == 'G' && has(bt.attackers, "CAV") && !has(bt.defenders, "CAV");
    int units = 0;
    for (Game.Block b : bt.attackers) {
      int s = b.strength();
      if (charge && b.u.cavalry()) s *= 2;
      units += s;
    }
    bt.of = units;
    bt.ofParts.add("units " + units + " (" + list(bt.attackers, charge) + ")");
    if (charge) bt.ofParts.add("Cavalry Charge doubles the cavalry (OR 2.0)");
    if (!bt.leaders.isEmpty()) {
      int t = 0; for (Game.Block l : bt.leaders) t += l.value();
      bt.of += t;
      bt.ofParts.add("Tactical Leaders " + t + " (" + values(bt.leaders) + ")");
    }
    if (!bt.guns.isEmpty()) {
      int t = 0; for (Game.Block g : bt.guns) t += g.value();
      bt.of += t;
      bt.ofParts.add("committed Artillery " + t + " (" + values(bt.guns) + ")");
    }
    // Defensive Fire
    int dunits = 0; for (Game.Block b : bt.defenders) dunits += b.strength();
    bt.df = dunits + a.bonus;
    bt.dfParts.add("units " + dunits + " (" + list(bt.defenders, false) + ")");
    bt.dfParts.add("Terrain Bonus " + a.bonus);
    // OR 6.0 Languages: the British side loses 1 per language beyond the first, at most 2
    if (Game.option("OR6")) {
      if (att == 'B') {
        final int p = languages(bt.attackers, bt.leaders, bt.guns);
        if (p > 0) { bt.of -= p; bt.ofParts.add("Languages -" + p + " (OR 6.0)"); }
      }
      if (def == 'B') {
        final int p = languages(bt.defenders, new ArrayList<>(), new ArrayList<>());
        if (p > 0) { bt.df -= p; bt.dfParts.add("Languages -" + p + " (OR 6.0)"); }
      }
    }
    // OR 9.0 Morale
    if (Game.option("OR9")) {
      final int mo = Engine.morale(french ? "French" : "British"), md = Engine.morale(french ? "British" : "French");
      bt.of += mo; bt.ofParts.add("Morale " + mo + " (OR 9.0)");
      bt.df += md; bt.dfParts.add("Morale " + md + " (OR 9.0)");
    }
    bt.fr = bt.of - bt.df;

    // Incurred Losses (6.2.3.1.6)
    final int afr = Math.abs(bt.fr);
    if (afr > 0) {
      final List<Game.Block> loser = bt.fr > 0 ? bt.defenders : bt.attackers;
      bt.lossLoser = Math.min(afr, absorb(loser));
      final int il = bt.lossLoser;
      bt.lossWinner = afr <= 5 ? (il + 1) / 2 : (afr <= 10 ? (il + 3) / 4 : 1);
      // OR 8.0 Combined Attack: a Leader, an Artillery, an Infantry and a Cavalry take part: attacker loses 1 hit less
      if (Game.option("OR8") && combined(bt)) {
        if (bt.fr > 0) bt.lossWinner = Math.max(0, bt.lossWinner - 1); else bt.lossLoser = Math.max(0, bt.lossLoser - 1);
        bt.notes.add("Combined Attack: the attacker takes 1 hit less (OR 8.0)");
      }
    }
    for (Game.Block b : bt.isolated) bt.notes.add(b.u.name + " is isolated and may not attack (6.4.1): not counted");
    return bt;
  }

  static boolean has(List<Game.Block> l, String type) { for (Game.Block b : l) if (type.equals(b.u.type)) return true; return false; }

  static boolean combined(Battle bt) {
    boolean leader = !bt.leaders.isEmpty(), art = !bt.guns.isEmpty(), inf = false, cav = false;
    for (Game.Block b : bt.attackers) {
      if (b.u.leader()) leader = true;
      if (b.u.artillery()) art = true;
      if ("INF".equals(b.u.type)) inf = true;
      if (b.u.cavalry()) cav = true;
    }
    return leader && art && inf && cav;
  }

  static int languages(List<Game.Block> units, List<Game.Block> ls, List<Game.Block> gs) {
    final Set<String> l = new LinkedHashSet<>();
    for (Game.Block b : units) l.add(b.u.leader() || b.u.artillery() || b.u.lang.isEmpty() ? "E" : b.u.lang);
    if (!ls.isEmpty() || !gs.isEmpty()) l.add("E");    // British Leaders and Artillery speak English
    return Math.min(2, Math.max(0, l.size() - 1));
  }

  static String list(List<Game.Block> l, boolean charge) {
    final StringBuilder sb = new StringBuilder();
    for (Game.Block b : l) {
      if (sb.length() > 0) sb.append(", ");
      sb.append(b.u.name).append(' ').append(charge && b.u.cavalry() ? b.strength() * 2 : b.strength());
    }
    return sb.length() == 0 ? "none" : sb.toString();
  }

  static String values(List<Game.Block> l) {
    final StringBuilder sb = new StringBuilder();
    for (Game.Block b : l) { if (sb.length() > 0) sb.append(", "); sb.append(b.u.name).append(' ').append(b.value()); }
    return sb.toString();
  }

  /** The hits these units can take before all are eliminated (6.2.3.1.6). */
  static int absorb(List<Game.Block> l) {
    int n = 0;
    for (Game.Block b : l) for (int s = b.step(); s < b.u.steps(); s++) n += b.u.hits[s];
    return n;
  }

  /** What happens to one unit: steps lost, eliminated, or hits absorbed. */
  public static final class Hit {
    public final Game.Block b; public int steps; public boolean dead; public int absorbed;
    Hit(Game.Block b) { this.b = b; }
  }

  /**
   * Allocates hits (6.2.3.1.7): the strongest unit first; a unit that needs 2 or 3 hits for a Damage (white or
   * red dots, the Heart) shields others of the same strength; excess hits are ignored (6.2.3.1.8).
   */
  public static List<Hit> allocate(List<Game.Block> units, int hits) {
    final java.util.Map<Game.Block, Hit> res = new HashMap<>();
    final java.util.Map<Game.Block, Integer> step = new HashMap<>(), pending = new HashMap<>();
    final List<Game.Block> alive = new ArrayList<>(units);
    for (Game.Block b : units) { step.put(b, b.step()); pending.put(b, 0); }
    while (hits > 0 && !alive.isEmpty()) {
      alive.sort(Comparator.<Game.Block>comparingInt(b -> b.u.strength[step.get(b)]).reversed()
                   .thenComparing(Comparator.<Game.Block>comparingInt(b -> b.u.hits[step.get(b)] - pending.get(b)).reversed()));
      final Game.Block b = alive.get(0);
      final Hit h = res.computeIfAbsent(b, Hit::new);
      final int need = b.u.hits[step.get(b)] - pending.get(b);
      if (hits >= need) {
        hits -= need;
        pending.put(b, 0);
        if (step.get(b) >= b.u.steps() - 1) { h.dead = true; alive.remove(b); }
        else { step.put(b, step.get(b) + 1); h.steps++; }
      }
      else {
        pending.put(b, pending.get(b) + hits);
        h.absorbed += hits;
        hits = 0;
      }
    }
    final List<Hit> out = new ArrayList<>();
    for (Game.Block b : units) if (res.containsKey(b)) out.add(res.get(b));
    return out;
  }

  /** One line per unit hit, for the log. */
  static String describe(List<Hit> hs) {
    final StringBuilder sb = new StringBuilder();
    for (Hit h : hs) {
      if (sb.length() > 0) sb.append("; ");
      if (h.dead) sb.append(h.b.u.name).append(" is eliminated");
      else if (h.steps > 0) sb.append(h.b.u.name).append(h.steps == 1 ? " loses a step" : " loses " + h.steps + " steps");
      else sb.append(h.b.u.name).append(" absorbs ").append(h.absorbed).append(h.absorbed == 1 ? " hit" : " hits")
               .append(" without loss");
      if (h.steps > 0 && h.absorbed > 0) sb.append(" (and absorbs ").append(h.absorbed).append(" more)");
    }
    return sb.length() == 0 ? "no unit is hit" : sb.toString();
  }

  public String side(char f) { return f == 'F' ? "French" : (f == 'B' ? "British" : "Prussians"); }

  /** Plays the battle at once (the bots, and the tests): Showdown, both sides' losses, then the end; all logged. */
  public Command apply() {
    Command c = showdown();
    if (fr != 0) {
      c = c.append(losses(true, allocate(units(true), hits(true))));
      c = c.append(losses(false, allocate(units(false), hits(false))));
    }
    return c.append(finish());
  }

  /** The attacker won (FR above 0). */
  public boolean attackerWins() { return fr > 0; }

  /** The units of the losing (or winning) side in the Area, which take its hits. */
  public List<Game.Block> units(boolean loser) {
    final boolean att = attackerWins() != loser;    // the attacker's units: the winner's if he won, else the loser's
    final List<Game.Block> l = new ArrayList<>(att ? attackers : defenders);
    if (att) l.addAll(isolated);
    return l;
  }

  public int hits(boolean loser) { return loser ? lossLoser : lossWinner; }

  /** The losing (or winning) faction. */
  public char faction(boolean loser) { return (attackerWins() != loser) ? attFac : defFac; }

  /** The losing (or winning) Side: French or Allies. */
  public String sideOf(boolean loser) {
    return faction(loser) == 'F' ? "French" : "Allies";
  }

  /**
   * Showdown (6.2.3.1.3): everyone in the Area is revealed, for both players to see; then the Fire, the Final Result
   * and what each side must take, all logged (Mark, 4 Dec 2026: "the other side is supposed to reveal blocks too").
   */
  public Command showdown() {
    Ops.noUndoPast();                               // every block in the Area is now seen by both sides
    Command c = new NullCommand();
    for (Game.Block b : attackers) c = c.append(Ops.reveal(b));
    for (Game.Block b : isolated) c = c.append(Ops.reveal(b));
    for (Game.Block b : defenders) c = c.append(Ops.reveal(b));
    final String a = area.title;
    c = c.append(Ops.log("Battle in " + a + ": the " + side(attFac) + " attack the " + side(defFac) + "."));
    c = c.append(Ops.log("Offensive Fire " + of + ": " + String.join("; ", ofParts) + "."));
    c = c.append(Ops.log("Defensive Fire " + df + ": " + String.join("; ", dfParts) + "."));
    for (String n : notes) c = c.append(Ops.log("Note: " + n + "."));
    final int afr = Math.abs(fr);
    if (fr == 0) {
      c = c.append(Ops.log("Final Result 0: a tie, no losses (6.2.3.1.5)."));
    }
    else {
      final String kind = afr <= 5 ? "Marginal Victory" : (afr <= 10 ? "Decisive Victory" : "Brilliant Victory");
      c = c.append(Ops.log("Final Result " + (fr > 0 ? "+" : "") + fr + ": the " + side(faction(false))
                           + " win (" + kind + ")."));
    }
    return c;
  }

  /** The result at the Showdown, in a few lines: the Fire, the Final Result, the hits each side must take. */
  public String summary() {
    final StringBuilder sb = new StringBuilder();
    sb.append("Offensive Fire ").append(of).append(": ").append(String.join("; ", ofParts)).append(".\n");
    sb.append("Defensive Fire ").append(df).append(": ").append(String.join("; ", dfParts)).append(".\n");
    if (fr == 0) sb.append("Final Result 0: a tie, no losses.");
    else {
      final int afr = Math.abs(fr);
      sb.append("Final Result ").append(fr > 0 ? "+" : "").append(fr).append(": the ").append(side(faction(false))).append(" win (")
        .append(afr <= 5 ? "Marginal Victory" : (afr <= 10 ? "Decisive Victory" : "Brilliant Victory")).append(").\n");
      sb.append("The ").append(side(faction(true))).append(" take ").append(lossLoser).append(" first (6.2.3.1.7), then the ")
        .append(side(faction(false))).append(" take ").append(lossWinner).append(".");
    }
    return sb.toString();
  }

  /** One side's losses (6.2.3.1.7), the loser's first: applied and logged. */
  public Command losses(boolean loser, List<Hit> hs) {
    final int n = hits(loser);
    Command c = Ops.log("The " + side(faction(loser)) + " take " + n + (n == 1 ? " hit: " : " hits: ") + describe(hs) + ".");
    for (Hit h : hs) {
      if (h.dead) c = c.append(Ops.eliminate(h.b));
      else if (h.steps > 0) c = c.append(Ops.setStep(h.b, h.b.step() + h.steps));
    }
    return c;
  }

  /** The end of the Battle: committed Artillery reduced, units concealed again (3.10.1, 6.2.3.1.10). */
  public Command finish() {
    Command c = new NullCommand();
    // committed Artillery is reduced after firing (3.10.1); Leaders and Artillery in the Area are not
    for (Game.Block g : guns) {
      c = c.append(Ops.setStep(g, g.step() + 1));
      c = c.append(Ops.log(g.u.name + " fired into the Area and loses a step (3.10.1)."));
    }
    // after the battle: defenders concealed; attackers stay visible while the Area is still contested (6.2.3.1.10)
    final java.util.Map<String, List<Game.Block>> where = Game.byArea();
    final boolean still = Game.contested(area, where);
    for (Game.Block b : where.getOrDefault(area.id, new ArrayList<>())) {
      final boolean isAtt = (b.faction() == 'F') == "French".equals(attackerSide);
      if (!isAtt || !still) c = c.append(Ops.conceal(b));
    }
    c = c.append(Ops.log(still ? "The Area is still contested: the attacking units stay revealed."
                              : "The Area is no longer contested."));
    return c;
  }

  /**
   * The hits given one at a time to these units, as the player chose them (block ids, one per hit), checked against
   * 6.2.3.1.7: each hit goes to a unit of the greatest Strength left (a unit with white or red dots, or the Heart,
   * shields others of its Strength). Returns null if a hit breaks that.
   */
  public static List<Hit> play(List<Game.Block> units, List<String> order) {
    final java.util.Map<String, Hit> res = new java.util.LinkedHashMap<>();
    final java.util.Map<String, Integer> step = new HashMap<>(), pending = new HashMap<>();
    final java.util.Map<String, Game.Block> by = new java.util.LinkedHashMap<>();
    final Set<String> dead = new java.util.HashSet<>();
    for (Game.Block b : units) { by.put(b.u.id, b); step.put(b.u.id, b.step()); pending.put(b.u.id, 0); }
    for (String id : order) {
      final Game.Block b = by.get(id);
      if (b == null || dead.contains(id)) return null;
      int top = 0;
      for (Game.Block x : units) if (!dead.contains(x.u.id)) top = Math.max(top, x.u.strength[step.get(x.u.id)]);
      if (b.u.strength[step.get(id)] < top) return null;
      // a unit that has taken part of a Damage takes the next hit too, until it is reduced: hits are not spread so that
      // nobody loses a step ("The strongest unit(s) must be reduced first", 6.2.3.1.7; Mark's question, 4 Dec 2026)
      for (java.util.Map.Entry<String, Integer> e : pending.entrySet()) if (e.getValue() > 0 && !e.getKey().equals(id)) return null;
      final Hit h = res.computeIfAbsent(id, k -> new Hit(b));
      final int p = pending.get(id) + 1;
      if (p >= b.u.hits[step.get(id)]) {
        pending.put(id, 0);
        h.absorbed = 0;
        if (step.get(id) >= b.u.steps() - 1) { h.dead = true; dead.add(id); }
        else { step.put(id, step.get(id) + 1); h.steps++; }
      }
      else { pending.put(id, p); h.absorbed = p; }
    }
    final List<Hit> out = new ArrayList<>();
    for (Game.Block b : units) if (res.containsKey(b.u.id)) out.add(res.get(b.u.id));
    return out;
  }

  /**
   * The different outcomes the player may choose for these hits (6.2.3.1.7), each with one order of hits that gives it
   * (block ids); the default allocation first. At most max outcomes.
   */
  public static java.util.LinkedHashMap<String, List<String>> choices(List<Game.Block> units, int hits, int max) {
    final java.util.LinkedHashMap<String, List<String>> out = new java.util.LinkedHashMap<>();
    explore(units, hits, new ArrayList<>(), out, max, new java.util.HashSet<>());
    final java.util.LinkedHashMap<String, List<String>> sorted = new java.util.LinkedHashMap<>();
    final String dk = describe(allocate(units, hits));
    if (out.containsKey(dk)) sorted.put(dk, out.get(dk));
    for (java.util.Map.Entry<String, List<String>> e : out.entrySet()) sorted.putIfAbsent(e.getKey(), e.getValue());
    return sorted;
  }

  private static void explore(List<Game.Block> units, int hits, List<String> order,
                              java.util.LinkedHashMap<String, List<String>> out, int max, Set<String> seen) {
    if (out.size() >= max) return;
    final List<Hit> now = play(units, order);
    if (now == null) return;
    final StringBuilder state = new StringBuilder().append(order.size()).append('|');
    final Set<String> dead = new java.util.HashSet<>();
    for (Hit h : now) {
      state.append(h.b.u.id).append(':').append(h.steps).append(h.dead ? 'x' : '-').append(h.absorbed).append(';');
      if (h.dead) dead.add(h.b.u.id);
    }
    if (!seen.add(state.toString())) return;               // reached already by another order of the same hits
    boolean anyAlive = false;
    for (Game.Block b : units) if (!dead.contains(b.u.id)) anyAlive = true;
    if (order.size() == hits || !anyAlive) {               // excess hits are ignored (6.2.3.1.8)
      out.putIfAbsent(describe(now), new ArrayList<>(order));
      return;
    }
    for (Game.Block b : units) {
      if (dead.contains(b.u.id)) continue;
      order.add(b.u.id);
      explore(units, hits, order, out, max, seen);
      order.remove(order.size() - 1);
    }
  }
}
