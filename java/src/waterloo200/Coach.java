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
 * bar ("Less help" / "More help") or in Preferences.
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
  private static String press(String label) {
    if (Engine.enforced()) return "press " + label + " on this bar";
    String item = label;
    if (label.startsWith("Reorganize the")) item = "Reorganize a Faction";
    return "choose " + item + " from the Waterloo 200 menu";
  }

  /** A Corps colour as players say it. */
  static String colour(String corps) { return "lblue".equals(corps) ? "light blue" : corps; }

  private static String para(String means, String todo, String why) {
    return "What it means: " + means + "\nWhat to do now: " + todo + (why.isEmpty() ? "" : "\nWhy: " + why);
  }

  // ------------------------------------------------------------------ the steps

  private static String setup() {
    return para("before the battle starts, both armies are set out on the map (4.0). Each French and British block goes "
                + "onto a printed icon of its own type and Corps colour, one per icon, picked at random; the blocks left "
                + "over wait in the Reserve Pools to come in later as Reinforcements. Napoleon starts in Area 100 "
                + "(Rossomme), Wellington in Area 3 (Mont St. Jean). The Prussians arrive on turns 3, 4 and 5 (5.1).",
                "check that you have the side you want: French, Allies, or Solitaire to play both. Then press one of the "
                + "two deploy buttons. While you learn, choose Rules enforced: the module then lets you make only legal "
                + "moves, and says why when it refuses one.",
                "the blocks stand on edge so that you see your own units and your opponent sees only the backs: each "
                + "side knows where the enemy is, but not what he is, until a battle reveals it.");
  }

  private static String waiting(String actor) {
    return "What it means: it is the " + actor + " Impulse; you do nothing until the bar shows your buttons. "
           + "Watch the map and the chat log: every move and battle is reported there.";
  }

  private static String choose(String side) {
    final boolean disc = side.equals(Game.prop("Initiative"));
    final List<String> can = leadersToActivate(side);
    String todo;
    if (can.isEmpty()) {
      todo = "none of your Tactical Leaders can be activated now (each is isolated, already used or among enemy units), "
             + "so a Tactical Action is not possible: " + (disc ? "play a Strategic Action or pass." : "pass.");
    }
    else {
      todo = "most Impulses are Tactical Actions. Leaders you could activate: " + String.join("; ", can) + ". You may "
             + "activate up to " + Guide.svOf(side) + " of them (your Strategic Leader's Strategic Value). To start, "
             + press("Tactical Action") + ".";
    }
    if (Game.intProp("Passes", 0) == 1) todo += " The enemy has just passed: if you pass too, the Impulses of this turn end.";
    return para("the turn is a series of Impulses, the two sides taking turns (6.0). In your Impulse you do one of three "
                + "things. A Tactical Action (6.2): activate some of your Corps commanders (Tactical Leaders); units of "
                + "their Corps near them may then move and attack. "
                + (disc ? "A Strategic Action (6.1), because you hold the Initiative Disc: move a few units anywhere along "
                          + "your supply lines, or call Reinforcements; the Disc then goes to the enemy. "
                        : "A Strategic Action needs the Initiative Disc, which the " + Game.prop("Initiative") + " hold. ")
                + "Or a Pass (6.3): move one unit, without attacking. When both sides pass one after the other, the "
                + "turn ends.",
                todo,
                "each leader you activate gives his Corps an extra Movement Point and allows one battle this Impulse, "
                + "but at the end of the Impulse he loses a step (he tires), so activate only the leaders you need.");
  }

  private static String tactical(String side) {
    final Set<String> act = Game.setProp("Activated");
    final List<String> due = dueBattles();
    boolean movedAny = false;   // a leader's own move before his reveal is part of his activation
    for (String id : Engine.moved().keySet()) { final Game.Block b = Game.byId(id); if (b != null && !"TL".equals(b.u.type)) movedAny = true; }
    final List<String> names = new ArrayList<>();
    for (String id : act) { final Game.Block b = Game.byId(id); if (b != null) names.add(b.u.name); }
    final String activation =
        "activating a Tactical Leader (3.9.1, 6.2.1) means two things, in this order: first you may move him, up to 3 "
        + "Movement Points (British leaders 4); then you reveal him, which costs 1 more MP. Revealed, he lies face up so "
        + "that everyone can see him. Only a revealed (activated) leader gives orders this Impulse. He cannot be revealed "
        + "in an Area with enemy units.";
    if (act.isEmpty() || (!movedAny && due.isEmpty())) {
      final List<String> can = leadersToActivate(side);
      String todo = act.isEmpty() ? "" : "activated so far: " + String.join(", ", names) + ". ";
      todo += can.isEmpty() ? "no other leader can be activated now. "
                            : "leaders you can still activate: " + String.join("; ", can) + ". For each one: (1) if he "
                              + "should be nearer his troops, drag him into a neighbouring Area (a green-circle Area "
                              + "costs 1 MP, a yellow or red one 2 MP); (2) right-click him and choose Reveal (or click "
                              + "him and press Ctrl+V). ";
      todo += act.isEmpty() ? "At least one leader you activate must have stars left (not be at Heart Level)."
                            : "When you have activated all you want, move your units (next step).";
      return para(activation, todo,
                  "a leader's orders reach his Tactical Range: 2 Areas for the French, 1 for the Allies (one less at "
                  + "Heart Level). Units of his colour within it may move this Impulse, with 1 extra MP (Movement "
                  + "Boosting, 3.9.5.3). He also adds his stars to a battle in an Area next to him (3.9.5.4), and each "
                  + "activated leader allows one battle in the Combat Phase.");
    }
    if (!due.isEmpty()) return combat(side, due, true);
    final int limit = Engine.battleLimit();
    final int made = Engine.newEngagements().size();
    final List<String> movers = movers(side);
    String todo = movers.isEmpty() ? "no unit of the activated Corps can still move. "
                                   : "units that can move: " + String.join("; ", movers) + ". ";
    todo += "Drag a block into a neighbouring Area; the module checks the cost. A green-circle Area costs 1 MP, a yellow "
            + "or red one 2 MP; entering an Area with enemy units costs 1 MP more and the unit must stop there (that is an "
            + "attack, an engagement); leaving an Area with enemy units also costs 1 MP more. You may start " + limit
            + " new engagement" + (limit == 1 ? "" : "s") + " this Impulse (" + made + " so far). At the end of the moves "
            + "an Area may hold no more of your units than its circle allows: green 4, yellow 2, red 1 (1.3). Artillery "
            + "can instead fire into a neighbouring Area: reveal it (Ctrl+V, 1 MP). When you have finished, "
            + press("End the Impulse") + ".";
    return para("the Movement Phase (6.2.2). Activated: " + String.join(", ", names) + ". A unit may move if it is of an "
                + "activated leader's Corps colour and within his Tactical Range when it starts, and is not Isolated "
                + "(cut off from its Strategic Leader, 6.4.1). It has its printed Movement Points (infantry 2, cavalry and "
                + "horse artillery 4, English cavalry 5, foot artillery 1) plus 1 for Movement Boosting. Each unit moves once.",
                todo,
                "moving into an Area held by the enemy is how you attack: the battle there is fought in the Combat Phase, "
                + "after the moves. Enemy units are concealed, so you may not know what you are attacking until then.");
  }

  private static String combat(String side, List<String> due, boolean tactical) {
    final int limit = Engine.battleLimit();
    return para("the Combat Phase (6.2.3). A battle must be fought in every Area you entered with enemy units this "
                + "Impulse; in an Area that was already contested when the Impulse began, you may fight or not. You may "
                + "fight up to " + limit + " battle" + (limit == 1 ? "" : "s") + " (" + Game.setProp("Battles").size()
                + " fought so far).",
                "battles due: " + String.join(", ", due) + ". " + press("Resolve a Battle...") + ", pick the Area, and "
                + "tick any of your revealed artillery next to it to fire in (committed; the French may commit any "
                + "number, the Allies one, 3.10.3). Both sides then reveal their units there (the Showdown), and the "
                + "module adds up the fire and applies the hits; read the result in the chat log. When the battles are "
                + "fought, " + press("End the Impulse") + ".",
                "the attacker's fire is the strength of his units in the Area, plus the stars of his activated leaders and "
                + "the cannonballs of his committed artillery next door; the defender's is the strength of his units plus "
                + "the Area's Terrain Bonus. The difference decides the winner and the hits each side takes (6.2.3.1). "
                + (tactical ? "At the end of the Impulse your activated leaders lose a step and are concealed again "
                              + "(Deactivation, 6.2.4)." : ""));
  }

  private static String strategic(String side) {
    final List<String> due = dueBattles();
    if (!due.isEmpty()) return combat(side, due, false);
    return para("a Strategic Action (6.1 A): you played the Initiative Disc to move units without activating any leader. "
                + "You may move up to " + Guide.svOf(side) + " units (your Strategic Value), any Corps, each with a Line of "
                + "Communication: a path to its Strategic Leader through Areas you control that are not contested "
                + "(6.4.1). There is no Movement Boosting.",
                "drag the units you want to move, at most " + Guide.svOf(side) + ". You may start at most 1 new engagement "
                + "(an Area with enemy units), and fight at most 1 battle per Faction afterwards (" + press("Resolve a Battle...")
                + "). Then " + press("End the Impulse") + ": the Initiative Disc goes to the enemy.",
                "a Strategic Action moves units that no leader can reach, for example to bring up reserves or plug a gap; "
                + "it costs you the Disc.");
  }

  private static String reinforcements(String side) {
    return para("a Strategic Action calling Reinforcements (6.1 B, 5.0): units drawn at random from your Reserve Pool, as "
                + "many as your Strategic Value, now wait in the \"not yet deployed\" box on the table beside the board.",
                "drag each waiting block from that box onto the board, onto an icon of its type and Corps "
                + "colour in an Area you control (one unit per icon, without going over the Area's stacking limit). No "
                + "battle is allowed. Then " + press("End the Impulse") + ": blocks not placed go back to the Reserve "
                + "Pool, and the Initiative Disc goes to the enemy.",
                "Reinforcements replace your losses, but they arrive only behind your own lines.");
  }

  private static String pass(String side) {
    return para("a Pass (6.3): you may move one unit, up to its printed Movement Points, without Movement Boosting. It may "
                + "leave an Area with enemy units, but not enter one, and there is no battle.",
                "drag one unit if you wish, then " + press("End the Impulse") + ".",
                "when both sides pass one after the other, the Impulses of the turn end and the Reorganization Phase "
                + "follows.");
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
      todo.add(sl.u.name + (at != null && at.id.equals(hq.id) ? " is in his General HQ, " + hq.title
                                                               : " must first be dragged to his General HQ, " + hq.title
                                                                 + " (up to 3 MP, Wellington 4)")
               + "; then " + press("Reorganize the " + f));
    }
    return para("the Reorganization Phase (6.4), at the end of the turn. The side without the Initiative Disc goes first. "
                + "A Faction reorganizes by activating its Strategic Leader in his General HQ Area, which must be yours "
                + "and free of enemy units. He then restores reduced Tactical Leaders, one step for each point of his "
                + "Strategic Value (only leaders with a Line of Communication), and the same number of Reinforcements "
                + "is drawn from the Reserve Pool. You may also choose not to reorganize.",
                (todo.isEmpty() ? "" : String.join(". ", todo) + ". ") + "Reinforcements drawn wait in their \"not yet deployed\" box on the table beside the board: "
                + "drag each onto an icon of its type and Corps colour in an Area you control. When both sides are done, "
                + press("End the Turn") + ".",
                "this is how tired leaders recover and losses are replaced; the Strategic Leader is reduced one step "
                + "afterwards (not at Heart Level).");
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
      l.add(b.u.name + " in " + a.title + " (" + colour(b.u.corps) + " blocks, range " + r + (r == 1 ? " Area" : " Areas")
            + (b.value() == 0 ? ", at Heart Level" : "") + ")");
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
    for (Map.Entry<String, Integer> e : byArea.entrySet()) l.add(e.getValue() + " in " + e.getKey());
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
