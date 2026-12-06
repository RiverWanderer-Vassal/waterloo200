package waterloo200;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Beginner help in the prompt bar (Mark, 3 Dec 2026: "As a new player, I need help to understand what 'activate a
 * leader' requires me to do. I'd like the module to walk through all steps at the level of detail required by such a
 * player"). For the step the game is at, three short paragraphs: what it means, what to do now on this map (with the
 * leaders, units and Areas of this game), and why it matters. Each cites the Rules Manual. Turned on and off from the
 * bar ("Less help" / "More help") or in Preferences. The words are in the player's language (Tr, keys coach.*).
 */
final class Coach {
  private Coach() { }

  static boolean on() { return !Boolean.FALSE.equals(View.pref(View.PCOACH)); }

  /** The help for this player at the step the game is at, or "" if none. */
  static String explain(String me, String actor) {
    if (Engine.instance() == null) return "";
    final boolean solo = "Solitaire".equals(me);
    if (!"true".equals(Game.prop("Deployed"))) return setup();
    final String phase = Game.prop("Phase");
    if ("Over".equals(phase)) return "";
    if (me.isEmpty()) return "";
    if (actor != null && !solo && !Engine.sideOf(me).equals(actor)) return waiting(actor);
    if ("Reorganization".equals(phase)) return reorganization(solo ? actor : Engine.sideOf(me));
    final String impulse = Game.prop("Impulse");
    final String side = impulse.isEmpty() || "None".equals(impulse) ? Engine.nextSide() : Game.prop("ImpulseSide");
    switch (impulse) {
    case "Tactical": return tactical(side);
    case "Strategic": return strategic(side);
    case "Reinforcements": return reinforcements(side);
    case "Pass": return pass(side);
    default: return choose(side);
    }
  }

  /** The bar's button in Rules enforced; the menu item (Waterloo 200 menu) in Free play, where the bar has none. */
  private static String press(String bar, String menu) {
    return Engine.enforced() ? Tr.t("coach.pressBar", bar) : Tr.t("coach.chooseMenu", menu);
  }

  /** A Corps colour as players say it, in their language. */
  static String colour(String corps) {
    final String k = "colour." + corps, t = Tr.t(k);
    return t.equals(k) ? corps : t;
  }

  private static String para(String means, String todo, String why) {
    return Tr.t("coach.means", means) + "\n" + Tr.t("coach.todo", todo) + (why.isEmpty() ? "" : "\n" + Tr.t("coach.why", why));
  }

  private static String endImpulse() { return press(Tr.t("bar.endImpulse"), Tr.t("menu.endImpulse")); }
  private static String battle() { return press(Tr.t("bar.battle"), Tr.t("menu.battle")); }

  // ------------------------------------------------------------------ the steps

  private static String setup() {
    return para(Tr.t("coach.setup.means"), Tr.t("coach.setup.todo"), Tr.t("coach.setup.why"));
  }

  private static String waiting(String actor) {
    return Tr.t("coach.waiting", Tr.side(actor));
  }

  private static String choose(String side) {
    final boolean disc = side.equals(Game.prop("Initiative"));
    final List<String> can = leadersToActivate(side);
    String todo = can.isEmpty()
      ? Tr.t("coach.choose.noLeader", Tr.t(disc ? "coach.choose.noLeaderDisc" : "coach.choose.noLeaderPass"))
      : Tr.t("coach.choose.leaders", String.join("; ", can), Guide.svOf(side), press(Tr.t("bar.tactical"), Tr.t("menu.tactical")));
    if (Game.intProp("Passes", 0) == 1) todo += " " + Tr.t("coach.choose.enemyPassed");
    return para(Tr.t("coach.choose.means", disc ? Tr.t("coach.choose.disc") : Tr.t("coach.choose.noDisc", Tr.side(Game.prop("Initiative")))),
                todo, Tr.t("coach.choose.why"));
  }

  private static String tactical(String side) {
    final Set<String> act = Game.setProp("Activated");
    final List<String> due = dueBattles();
    boolean movedAny = false;   // a leader's own move before his reveal is part of his activation
    for (String id : Engine.moved().keySet()) { final Game.Block b = Game.byId(id); if (b != null && !"TL".equals(b.u.type)) movedAny = true; }
    final List<String> names = new ArrayList<>();
    for (String id : act) { final Game.Block b = Game.byId(id); if (b != null) names.add(b.u.name); }
    // the Activation Phase lasts until the Movement Phase starts, by its button too, not only until a unit moves (seen
    // while recording the testers' video, 6 Dec 2026: the help stayed on activation after "Start the Movement Phase")
    final boolean fought = !Game.setProp("Battles").isEmpty() || "Combat".equals(Game.prop("Phase"));
    if (!fought && (act.isEmpty() || (Engine.enforced() ? Engine.inActivation() : !movedAny && due.isEmpty()))) {
      final List<String> can = leadersToActivate(side);
      final List<String> todo = new ArrayList<>();
      if (!act.isEmpty()) todo.add(Tr.t("coach.tac.soFar", String.join(", ", names)));
      todo.add(can.isEmpty() ? Tr.t("coach.tac.noOther") : Tr.t("coach.tac.canStill", String.join("; ", can)));
      todo.add(Tr.t(act.isEmpty() ? "coach.tac.firstStars" : "coach.tac.thenMove"));
      return para(Tr.t("coach.tac.means"), String.join(" ", todo), Tr.t("coach.tac.why"));
    }
    if (!due.isEmpty()) return combat(side, due, true);
    // the Combat Phase with no Battle that must be fought: the ones that may be, or none left (6.2.3)
    if (fought) {
      final List<String> may = new ArrayList<>();
      if (Engine.battlesLeft() > 0) for (String id : Engine.battleAreas()) may.add(Data.AREAS.get(id).title);
      if (!may.isEmpty()) return combat(side, may, true);
      return para(Tr.t("coach.combat.means", Engine.battleLimit(), Game.setProp("Battles").size()),
                  Tr.t("coach.combat.none", endImpulse()), Tr.t("coach.combat.deact"));
    }
    final List<String> movers = movers(side);
    final String todo = (movers.isEmpty() ? Tr.t("coach.move.none") : Tr.t("coach.move.units", String.join("; ", movers))) + " "
      + Tr.t("coach.move.todo", Engine.engagementLimit(), Engine.newEngagements().size(), endImpulse());
    return para(Tr.t("coach.move.means", String.join(", ", names)), todo, Tr.t("coach.move.why"));
  }

  private static String combat(String side, List<String> due, boolean tactical) {
    return para(Tr.t("coach.combat.means", Engine.battleLimit(), Game.setProp("Battles").size()),
                Tr.t("coach.combat.todo", String.join(", ", due), battle(), endImpulse()),
                Tr.t("coach.combat.why") + (tactical ? " " + Tr.t("coach.combat.deact") : ""));
  }

  private static String strategic(String side) {
    final List<String> due = dueBattles();
    if (!due.isEmpty()) return combat(side, due, false);
    return para(Tr.t("coach.strat.means", Guide.svOf(side)), Tr.t("coach.strat.todo", Guide.svOf(side), battle(), endImpulse()),
                Tr.t("coach.strat.why"));
  }

  private static String reinforcements(String side) {
    return para(Tr.t("coach.reinf.means"), Tr.t("coach.reinf.todo", endImpulse()), Tr.t("coach.reinf.why"));
  }

  private static String pass(String side) {
    return para(Tr.t("coach.pass.means"), Tr.t("coach.pass.todo", endImpulse()), Tr.t("coach.pass.why"));
  }

  private static String reorganization(String side) {
    final List<String> todo = new ArrayList<>();
    final Set<String> done = Game.setProp("Reorganized");
    for (String f : Engine.factions(side)) {
      if (done.contains(f)) continue;
      final Game.Block sl = Game.leader(f);
      if (sl == null || !sl.onMap()) continue;
      final Data.Area hq = Data.AREAS.get(Engine.HQ.get(f));
      final Data.Area at = sl.area();
      final String p = press(Tr.t("bar.reorganize", Tr.side(f)), Tr.t("menu.reorganize"));
      todo.add(Tr.t(at != null && at.id.equals(hq.id) ? "coach.reorg.inHQ" : "coach.reorg.toHQ", sl.u.name, hq.title, p));
    }
    return para(Tr.t("coach.reorg.means"),
                (todo.isEmpty() ? "" : String.join(" ", todo) + " ")
                + Tr.t("coach.reorg.todo", press(Tr.t("bar.endTurn"), Tr.t("menu.endTurn"))),
                Tr.t("coach.reorg.why"));
  }

  // ------------------------------------------------------------------ what this game allows now

  /** Tactical Leaders of this side that may be activated now, with their Areas and colours. */
  static List<String> leadersToActivate(String side) {
    final List<String> l = new ArrayList<>();
    final Map<String, List<Game.Block>> where = Game.byArea();
    final Map<String, Character> st = Game.stored();
    final Set<String> act = Game.setProp("Activated");
    for (Game.Block b : Game.blocks()) {
      if (!"TL".equals(b.u.type) || !b.onMap() || !Engine.factions(side).contains(b.u.faction)) continue;
      if (act.contains(b.u.id) || b.revealed()) continue;
      final Data.Area a = b.area();
      if (a == null || Game.enemyIn(a, b.faction(), where) || !Game.inLoc(b, where, st)) continue;
      final int r = Game.range(b);
      l.add(Tr.t(b.value() == 0 ? "coach.leaderHeart" : "coach.leader", b.u.name, a.title, colour(b.u.corps),
                 r == 1 ? Tr.t("coach.range1") : Tr.t("coach.rangeN", r)));
    }
    return l;
  }

  /** Units of the activated Corps that may still move, grouped by Area. */
  static List<String> movers(String side) {
    final Map<String, List<Game.Block>> where = Game.byArea();
    final Map<String, Character> st = Game.stored();
    final Set<String> moved = Engine.moved().keySet();
    final java.util.LinkedHashMap<String, Integer> byArea = new java.util.LinkedHashMap<>();
    for (String id : Game.setProp("Activated")) {
      final Game.Block tl = Game.byId(id);
      if (tl == null || tl.area() == null) continue;
      final Map<String, Integer> reach = Game.reach(tl.area(), tl.faction(), Game.range(tl), where, st);
      for (Game.Block b : Game.blocks()) {
        if (!b.onMap() || b.faction() != tl.faction() || !b.u.corps.equals(tl.u.corps)) continue;
        if ("TL".equals(b.u.type) || "SL".equals(b.u.type) || moved.contains(b.u.id)) continue;
        final Data.Area a = b.area();
        if (a == null || !reach.containsKey(a.id) || !Game.inLoc(b, where, st)) continue;
        byArea.merge(a.title, 1, Integer::sum);
      }
    }
    final List<String> l = new ArrayList<>();
    for (Map.Entry<String, Integer> e : byArea.entrySet()) l.add(Tr.t("coach.inArea", e.getValue(), e.getKey()));
    return l;
  }

  /** Newly contested Areas not yet fought over this Impulse. */
  static List<String> dueBattles() {
    final List<String> due = new ArrayList<>();
    final Set<String> fought = Game.setProp("Battles");
    for (String id : Engine.newEngagements()) if (!fought.contains(id)) due.add(Data.AREAS.get(id).title);
    return due;
  }
}
