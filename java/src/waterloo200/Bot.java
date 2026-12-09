package waterloo200;

import VASSAL.build.GameModule;
import VASSAL.command.Command;
import VASSAL.command.NullCommand;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Supplier;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.Timer;

/**
 * The solitaire bots (Mark, 3 Dec 2026): the computer plays the French, the Allies, or both.
 *
 * The French bot attacks: a Tactical Action whenever an attack or an advance is worth a Leader's step, the Victory
 * Areas first, massing units, batteries and Leaders' stars on each target. The Allied bot defends: it keeps its line,
 * plugs the gaps the French threaten, and counter-attacks with every arm wherever the French stand on its side of
 * the line (Mark, 4 Dec 2026: "does it ever actually attack?"), with cavalry beyond it; each battle is weighed by the
 * units it should destroy against those it may lose (Planner.swing: Morale is the game). The Prussians attack from
 * the moment they arrive. The British go over to the attack once the Prussians are on the map and the French waver
 * (WAVER French units eliminated), and counter-attack at once while the French hold more Victory Areas than the
 * Allies. Both bots keep a guard with their Strategic Leader (Planner.guard), whose death ends the game.
 *
 * The bot sees only what its side may see: a concealed enemy block counts as an average block (UNKNOWN). Each
 * candidate gets a score with a random swing; the bot picks among its three best, weighted by score, and rolls a
 * posture each Impulse (bold, steady or cautious) that shifts how close a fight it accepts. It plays through the
 * same entry points as a player (Engine.act, Engine.moveTo, the reveal of a block), so in the rules-enforced mode
 * an illegal step is refused as a player's would be. One step goes every PAUSE_MS, each logged, so the player can
 * follow it on the map; the player can pause it from the bar.
 */
final class Bot {
  private Bot() { }

  /** French units eliminated before the British go over to the attack (with the Prussians on the map). */
  static final int WAVER = 4;
  static final int PAUSE_MS = 900;
  /** The strength the bot assumes for a concealed enemy block. */
  static final double UNKNOWN = 3.0;

  /** The side the bot is acting for while it acts (Engine.mySide reads it), else null. */
  static String acting;
  static boolean paused;
  /** Set by the tests: the bot steps only when asked (Engine.act "botStep"), never by its timer. */
  static boolean manual;
  /** Steps of the bot refused by the rules-enforced mode (the tests expect none). */
  static final List<String> REFUSED = new ArrayList<>();

  private static Timer timer;
  private static boolean busy;
  private static final Deque<Supplier<Command>> plan = new ArrayDeque<>();
  private static int steps;
  private static int shift;                     // the posture: +1 cautious, 0 steady, -1 bold
  private static final Set<String> unplaceable = new HashSet<>();

  // ------------------------------------------------------------------ settings

  static Set<String> sides() { return Game.setProp("Bot"); }
  static boolean plays(String side) { return side != null && sides().contains(side); }

  /** Which sides the bot plays: "French", "Allies", both ("French,Allies") or none (""). */
  static Command set(String which) {
    final Set<String> s = new LinkedHashSet<>();
    for (String t : which.split(",")) if ("French".equals(t.trim()) || "Allies".equals(t.trim())) s.add(t.trim());
    if (String.join(",", s).equals(Game.prop("Bot"))) return new NullCommand();
    plan.clear();
    paused = false;
    final String what = s.isEmpty() ? "No side is played by the bot now."
      : s.size() == 2 ? "The bot plays both sides (a game to watch)."
      : "The bot plays the " + s.iterator().next() + "; you play the " + Engine.other(s.iterator().next()) + ".";
    return Game.set("Bot", s).append(Ops.log(what));
  }

  static Command toggle(String side) {
    final Set<String> s = sides();
    if (!s.remove(side)) s.add(side);
    return Engine.instance().act("bot", String.join(",", s));
  }

  static String label(String side) {
    return Tr.t(plays(side) ? "bot.on" : "bot.off", Tr.side(side));
  }

  /** The Bot submenu of the Waterloo 200 menu. */
  static JMenu menu() {
    final JMenu m = new JMenu(Tr.t("bot.menu"));
    for (String s : new String[] {"French", "Allies"}) {
      final JCheckBoxMenuItem i = new JCheckBoxMenuItem(Tr.t("bot.plays", Tr.side(s)), plays(s));
      i.addActionListener(e -> send(toggle(s)));
      m.add(i);
    }
    final JMenuItem p = new JMenuItem(Tr.t(paused ? "bot.resume" : "bot.pause"));
    p.addActionListener(e -> { paused = !paused; Bar.refresh(true); });
    p.setEnabled(!sides().isEmpty());
    m.add(p);
    return m;
  }

  private static void send(Command c) {
    if (c != null && !c.isNull()) GameModule.getGameModule().sendAndLog(c.append(Game.set("LastBy", "Bot")));
    Bar.refresh(true);
  }

  private static String doing = "";

  static void refused(String msg) {
    if (acting != null) REFUSED.add(msg + " [" + doing + "]");
  }

  // ------------------------------------------------------------------ the bar

  static String prompt(String side) {
    return Tr.t(paused ? "bot.promptPaused" : "bot.prompt", Tr.side(side));
  }

  static void choices(List<Bar.Choice> out) {
    out.add(new Bar.Choice(Tr.t(paused ? "bot.resume" : "bot.pause"), () -> { paused = !paused; return new NullCommand(); }));
    if (paused) out.add(new Bar.Choice(Tr.t("bot.oneStep"), () -> {
      final String side = due();
      final Command c = step();
      // the bot's step, recorded as its side's: the player's Undo stops there (the core's Undo rules, Mark 9 Dec 2026)
      if (c != null && !c.isNull()) Steps.as(side, () -> GameModule.getGameModule().sendAndLog(c.append(Game.set("LastBy", "Bot"))));
      return null;
    }));
  }

  /** True while a side the bot plays still has to reorganize (so the player may not end the turn yet). */
  static boolean waitsToReorganize() {
    if (!"Reorganization".equals(Game.prop("Phase"))) return false;
    for (String side : sides()) {
      for (String f : Engine.factions(side)) {
        final Game.Block sl = Game.leader(f);
        if (sl != null && sl.onMap() && !Game.setProp("Reorganized").contains(f)) return true;
      }
    }
    return false;
  }

  // ------------------------------------------------------------------ driving

  static void install() {
    if (timer != null) return;
    timer = new Timer(PAUSE_MS, e -> tick());
    timer.start();
  }

  private static void tick() {
    if (manual || paused || busy || Engine.instance() == null) return;
    if (Engine.mySide().isEmpty() || due() == null) return;       // observers never drive the bot
    busy = true;
    try {
      final String side = due();
      final Command c = step();
      Steps.as(side, () -> send(c));              // the bot's step, recorded as its side's (Steps)
    }
    finally { busy = false; }
  }

  /** The side the bot must act for now, or null. */
  static String due() {
    if (Engine.instance() == null || !"true".equals(Game.prop("Deployed")) || sides().isEmpty()) return null;
    final String phase = Game.prop("Phase");
    if ("Over".equals(phase) || "Setup".equals(phase)) return null;
    final String actor = Bar.actor();
    if (actor != null) return plays(actor) ? actor : null;
    if ("Reorganization".equals(phase)) {
      final String ini = Game.prop("Initiative");               // it reorganized last: it ends the turn
      return plays(ini) ? ini : null;
    }
    return null;
  }

  /** One step of the bot's play: the Command done (already done here, to send), or a NullCommand. */
  static Command step() {
    final String side = due();
    if (side == null) return new NullCommand();
    acting = side;
    try { return doStep(side); }
    catch (RuntimeException ex) {
      ex.printStackTrace();
      plan.clear();
      Command c = say(side, "something went wrong (" + ex + "); it ends its Impulse.");
      final String imp = Game.prop("Impulse");
      if (!imp.isEmpty() && !"None".equals(imp)) c = c.append(act("endImpulse"));
      else paused = true;
      return c;
    }
    finally { acting = null; }
  }

  private static Command doStep(String side) {
    // a Battle a player is fighting step by step: the bot takes its hits (the default allocation) or ends it
    if (!Game.prop("BattleOn").isEmpty()) return act("end".equals(Engine.battleStage()) ? "endBattle" : "losses");
    final Command arrival = placeArrival(side);
    if (arrival != null) return arrival;
    if ("Reorganization".equals(Game.prop("Phase"))) return reorganize(side);
    final String imp = Game.prop("Impulse");
    if (imp.isEmpty() || "None".equals(imp)) {
      plan.clear();
      steps = 0;
      return begin(side);
    }
    if (++steps > 120) plan.clear();
    while (!plan.isEmpty()) {
      final Command c = plan.poll().get();
      if (c != null && !c.isNull()) return c;
    }
    return finish(side);
  }

  private static Command act(String action, String... args) { return Engine.instance().act(action, args); }

  private static Command say(String side, String what) {
    return Ops.log("Bot (" + side + "): " + what);
  }

  static Random rng() { return GameModule.getGameModule().getRNG(); }

  // ------------------------------------------------------------------ an Impulse

  private static Command begin(String side) {
    Command c = new NullCommand();
    final boolean allies = "Allies".equals(side);
    if (allies) c = c.append(switchToAttack());
    final int roll = rng().nextInt(6);
    shift = roll == 0 ? 1 : (roll == 5 ? -1 : 0);
    final String posture = shift > 0 ? "cautious" : (shift < 0 ? "bold" : "steady");
    final Planner pl = new Planner(side);
    // Reinforcements by the Initiative Disc (6.1 B), unless the Strategic Leader needs guarding now
    if (side.equals(Game.prop("Initiative")) && Engine.canReinforce(side) && !pl.hqThreatened() && wantsReinforcements(side)) {
      c = c.append(say(side, "plays the Initiative Disc to call Reinforcements (6.1 B)."));
      return started(side, c.append(act("impulse", "Reinforcements")));
    }
    final List<Option> chosen = pl.tactical();
    double total = 0;
    for (Option o : chosen) total += o.score;
    if (!chosen.isEmpty() && total >= 4) {
      final List<String> parts = new ArrayList<>();
      for (Option o : chosen) parts.add(o.describe());
      c = c.append(say(side, posture + ", plays a Tactical Action: " + String.join("; ", parts) + "."));
      c = started(side, c.append(act("impulse", "Tactical")));
      queue(side, chosen);
      return c;
    }
    final Shift m = pl.passMove();
    c = c.append(say(side, posture + ", passes" + (m == null ? "." : ", moving one unit from " + m.from.title + " to "
                                                              + m.to.title + " (" + m.why + ").")));
    c = started(side, c.append(act("impulse", "Pass")));
    if (m != null) plan.add(move(m.b, m.to, false));
    return c;
  }

  /** An Impulse the rules refused to start: the bot stops and says so (it would only try again). */
  private static Command started(String side, Command c) {
    final String imp = Game.prop("Impulse");
    if (imp.isEmpty() || "None".equals(imp)) {
      paused = true;
      plan.clear();
      return c.append(say(side, "could not start its Impulse; it is paused. Play this Impulse by hand, then resume it."));
    }
    return c;
  }

  private static boolean wantsReinforcements(String side) {
    final int turn = Game.intProp("Turn", 1);
    if (turn > 4) return false;
    // only when there is room for them: a Reinforcement enters on a free icon of its Corps colour and type in an Area its
    // side controls (5.0). At the start every icon is filled, so the Disc was played for nothing and the units went back
    // (Mark's game, 4 Dec 2026: the French bot's first Impulse did nothing, and it looked as if the Allies went first)
    final Planner pl = new Planner(side);
    int room = 0;
    for (String f : Engine.factions(side)) for (Game.Block b : Ops.inPool(f)) if (pl.placeFor(b) != null) room++;
    if (room < 2) return false;
    if ("French".equals(side)) return Ops.inPool("French").size() >= 3 && rng().nextInt(10) < 6;
    return Ops.inPool("British").size() >= 2 && rng().nextInt(10) < 7;
  }

  private static void queue(String side, List<Option> chosen) {
    // Activation Phase (6.2.1): each Leader moves first, then is revealed
    for (Option o : chosen) {
      if (!o.pos.equals(o.tl.area())) plan.add(move(o.tl, o.pos, true));
      plan.add(activate(o.tl));
    }
    // Movement Phase (6.2.2): batteries to their firing places and revealed, then the other moves, then the attackers
    for (Option o : chosen) for (java.util.Map.Entry<Game.Block, Data.Area> e : o.guns.entrySet()) {
      if (!e.getValue().equals(e.getKey().area())) plan.add(move(e.getKey(), e.getValue(), true));
      plan.add(gun(e.getKey(), o.target));
    }
    for (Option o : chosen) for (java.util.Map.Entry<Game.Block, Data.Area> e : o.shifts.entrySet()) plan.add(move(e.getKey(), e.getValue(), true));
    for (Option o : chosen) for (java.util.Map.Entry<Game.Block, Data.Area> e : o.movers.entrySet()) plan.add(move(e.getKey(), e.getValue(), true));
    // Combat Phase (6.2.3): the best attack first
    final List<Option> fights = new ArrayList<>();
    for (Option o : chosen) if (o.target != null) fights.add(o);
    fights.sort((a, b) -> Double.compare(b.score, a.score));
    for (Option o : fights) plan.add(battle(side, o));
  }

  private static Supplier<Command> move(Game.Block b0, Data.Area to, boolean tactical) {
    return () -> {
      final Game.Block b = Game.byId(b0.u.id);
      if (b == null || !b.onMap() || b.area() == null || to.equals(b.area())) return null;
      final java.util.Map<String, List<Game.Block>> where = Game.byArea();
      if (!locAt(b, to, where)) return null;                    // no Line of Communication there (6.4.1)
      if (!to.black() && sideCount(to, b.side(), where) >= to.stack) return null;   // no room left (1.3)
      // British and Prussian units never stop in the same Area (2.0; BotLab, 4 Dec 2026: Treskow refused)
      if (b.allied()) for (Game.Block x : where.getOrDefault(to.id, new ArrayList<>())) if (x.allied() && x.faction() != b.faction()) return null;
      // still commanded and within its MP, as this Impulse's earlier moves left the map (3.9.5, 6.2.2)
      final java.util.Map<String, Character> st = Game.stored();
      final Data.Area start = Data.AREAS.get(Engine.moved().getOrDefault(b.u.id, b.area().id));
      boolean boost = false;
      if (tactical && !b.u.leader()) {
        for (String id : Game.setProp("Activated")) {
          final Game.Block l = Game.byId(id);
          if (l == null || l.faction() != b.faction() || !l.u.corps.equals(b.u.corps) || l.area() == null) continue;
          if (Game.reach(l.area(), l.faction(), Game.range(l), where, st).containsKey(start.id)) boost = true;
        }
        if (!boost) return null;
      }
      final Game.Path p = Game.path(b, start, to, where, st);
      final int allow = Engine.activating(b) ? b.u.mp - 1 : b.u.mp + (boost ? 1 : 0);
      if (p == null || p.cost > allow) return null;
      // a new engagement only within what the Impulse allows (6.2.3)
      if (Game.enemyIn(to, b.faction(), where) && !Game.contested(to, where)
          && Engine.newEngagements().size() >= Engine.engagementLimit()) return null;
      // Leaders and Artillery never attack without a Combat Unit (3.4): only into an enemy Area one already holds
      if (!b.u.combat() && Game.enemyIn(to, b.faction(), where)) {
        boolean cu = false;
        for (Game.Block x : where.getOrDefault(to.id, new ArrayList<>())) if (x.side().equals(b.side()) && x.u.combat()) cu = true;
        if (!cu) return null;
      }
      doing = b.u.name + " from " + b.area().title + " to " + to.title;
      return Engine.instance().moveTo(b.p, to.id);
    };
  }

  /** As the rules code checks a move: a Line of Communication from where the block ends (Engine.movementChecks). */
  static boolean locAt(Game.Block b, Data.Area to, java.util.Map<String, List<Game.Block>> where) {
    final Game.Block sl = Game.leader(b.u.faction);
    final Data.Area sa = sl == null ? null : sl.area();
    if (sa == null) return false;
    return Game.reach(to, b.faction(), -1, where, Game.stored()).containsKey(sa.id);
  }

  static int sideCount(Data.Area a, String side, java.util.Map<String, List<Game.Block>> where) {
    int n = 0;
    for (Game.Block x : where.getOrDefault(a.id, new ArrayList<>())) if (x.side().equals(side)) n++;
    return n;
  }

  private static Supplier<Command> activate(Game.Block l0) {
    return () -> {
      final Game.Block l = Game.byId(l0.u.id);
      if (l == null || !l.onMap() || l.revealed()) return null;
      doing = "reveal " + l.u.name;
      return reveal(l);
    };
  }

  private static Command reveal(Game.Block b) {
    Engine.FIRED.clear();
    final Command c = Engine.vet(Ops.reveal(b).append(Engine.instance().revealed(b)));
    Engine.FIRED.clear();
    return c;
  }

  /** A battery revealed to fire into the target (3.10.1): only if it is next to it and the reveal's MP is left. */
  private static Supplier<Command> gun(Game.Block g0, Data.Area target) {
    return () -> {
      final Game.Block g = Game.byId(g0.u.id);
      if (g == null || !g.onMap() || g.revealed() || g.value() == 0 || g.area() == null) return null;
      if (!target.adj.contains(g.area().id)) return null;
      final java.util.Map<String, List<Game.Block>> where = Game.byArea();
      if (Game.enemyIn(g.area(), g.faction(), where)) return null;
      final String start = Engine.moved().getOrDefault(g.u.id, g.area().id);
      int cost = 0;
      if (!start.equals(g.area().id)) {
        final Game.Path p = Game.path(g, Data.AREAS.get(start), g.area(), where, Game.stored());
        cost = p == null ? 99 : p.cost;
      }
      if (cost + 1 > g.u.mp + 1) return null;
      // the tests the rules make of a reveal, as the bar's Reveal button makes them (3.10.1, 6.2.2): the battery may have
      // left its Leader's Tactical Range on the way (BotLab, 4 Dec 2026: 1 game in 15 refused)
      if (!Engine.canActivate(g)) return null;
      doing = "reveal " + g.u.name;
      return reveal(g);
    };
  }

  private static Supplier<Command> battle(String side, Option o) {
    return () -> {
      final Data.Area t = o.target;
      final java.util.Map<String, List<Game.Block>> where = Game.byArea();
      if (!Game.contested(t, where) || Game.setProp("Battles").contains(t.id)) return null;
      if (Game.setProp("Battles").size() >= Engine.battleLimit()) return null;
      final boolean mandatory = Engine.newEngagements().contains(t.id);
      final Planner pl = new Planner(side);
      final double fr = pl.expected(t, o.tl.faction());
      if (!mandatory && fr < pl.margin(o.tl.faction(), t)) return null;
      return say(side, "attacks in " + t.title + ", expecting about " + signed(fr) + ".").append(fight(side, t));
    };
  }

  private static Command fight(String side, Data.Area t) {
    final List<Game.Block> ok = Battle.eligibleGuns(t, side);
    ok.sort((a, b) -> Integer.compare(b.value(), a.value()));
    final List<String> ids = new ArrayList<>();
    for (Game.Block g : ok) {
      ids.add(g.u.id);
      if (!"French".equals(side)) break;                       // the Allies commit one (3.10.3)
    }
    return act("battle", t.id, String.join(",", ids));
  }

  static String signed(double v) {
    final long r = Math.round(v);
    return r > 0 ? "+" + r : String.valueOf(r);
  }

  /** The end of the bot's Impulse: any battle the rules make mandatory, then Deactivation. */
  private static Command finish(String side) {
    final Set<String> fought = Game.setProp("Battles");
    for (String id : Engine.newEngagements()) {
      if (fought.contains(id)) continue;
      final Data.Area t = Data.AREAS.get(id);
      return say(side, "must fight in " + t.title + " (6.2.3).").append(fight(side, t));
    }
    final Command c = act("endImpulse");
    final String imp = Game.prop("Impulse");
    if (!imp.isEmpty() && !"None".equals(imp)) {
      paused = true;
      return c.append(say(side, "could not end its Impulse; it is paused. Finish the Impulse by hand, then resume it."));
    }
    return c;
  }

  // ------------------------------------------------------------------ Reinforcements (5.0) and Reorganization (6.4)

  private static Command placeArrival(String side) {
    final List<Game.Block> waiting = Engine.waitingArrivals();
    if (waiting.isEmpty()) { unplaceable.clear(); return null; }
    boolean mine = false;
    for (Game.Block b : waiting) {
      final String id = b.u.id;
      if (!b.side().equals(side)) continue;
      mine = true;
      if (unplaceable.contains(id)) continue;
      final Data.Area a = new Planner(side).placeFor(b);
      if (a == null) { unplaceable.add(id); continue; }
      final Command c = Engine.instance().moveTo(b.p, a.id);
      if (c == null || c.isNull()) { unplaceable.add(id); continue; }
      return c.append(say(side, "a " + b.u.faction + " Reinforcement enters in " + a.title + " (5.0)."));
    }
    // none of the rest has a place: they go back to the pool, and the turn goes on (5.0)
    if (mine && "Reorganization".equals(Game.prop("Phase"))) return act("doneArriving", side);
    return null;
  }

  private static Command reorganize(String side) {
    if (Bar.actor() == null) return say(side, "ends the turn.").append(act("endTurn"));
    for (String f : Engine.factions(side)) {
      if (Game.setProp("Reorganized").contains(f)) continue;
      final Game.Block sl = Game.leader(f);
      if (sl == null || !sl.onMap() || sl.area() == null) continue;
      final Data.Area hq = Data.AREAS.get(Engine.HQ.get(f));
      boolean worth = !Ops.inPool(f).isEmpty();
      for (Game.Block l : Game.blocks()) if ("TL".equals(l.u.type) && l.u.faction.equals(f) && l.onMap() && l.step() > 0) worth = true;
      if (!worth) return skip(side, f, "no Tactical Leader to restore and an empty Reserve Pool");
      final java.util.Map<String, List<Game.Block>> where = Game.byArea();
      final java.util.Map<String, Character> st = Game.stored();
      if (Game.enemyIn(hq, sl.faction(), where) || !Game.friendly(sl.faction(), Game.control(hq, where, st))) {
        return skip(side, f, hq.title + " is not free of the enemy");
      }
      if (!hq.equals(sl.area())) {
        final Game.Path p = Game.path(sl, sl.area(), hq, where, st);
        if (p == null || p.cost > sl.u.mp - 1) return skip(side, f, sl.u.name + " cannot reach " + hq.title);
        final Command c = Engine.instance().moveTo(sl.p, hq.id);
        if (c == null || c.isNull()) return skip(side, f, sl.u.name + " cannot reach " + hq.title);
        return c.append(say(side, sl.u.name + " rides to " + hq.title + " to reorganize."));
      }
      return say(side, "reorganizes the " + f + " (6.4).").append(act("reorganize", f));
    }
    return say(side, "has nothing to reorganize.").append(act("endTurn"));
  }

  private static Command skip(String side, String f, String why) {
    return say(side, "the " + f + " do not reorganize (" + why + ").").append(act("skipReorg", f));
  }

  // ------------------------------------------------------------------ the Allied switch to the attack

  static boolean attacking() { return "Attack".equals(Game.prop("BotAllies")); }

  private static Command switchToAttack() {
    if (attacking()) return new NullCommand();
    boolean prussians = false;
    for (Game.Block b : Game.blocks()) if (b.faction() == 'P' && b.onMap() && b.area() != null) prussians = true;
    final int lost = Engine.eliminatedCount("French");
    if (!prussians || lost < WAVER) return new NullCommand();
    return Game.set("BotAllies", "Attack").append(say("Allies", "the Prussians are on the field and the French are wavering ("
      + lost + " French units lost, French Morale " + Engine.morale("French") + "): the British go over to the attack."));
  }

  /** Called by Engine.battle before the Showdown: the Chemin Creux reserve for the British (6.2.3.1.2). */
  static Command beforeBattle(Data.Area a) {
    if (sides().isEmpty() || a.chemin.isEmpty() || !"French".equals(Game.prop("ImpulseSide"))) return new NullCommand();
    final java.util.Map<String, List<Game.Block>> where = Game.byArea();
    if (Game.setProp("ContestedStart").contains(a.id) || Game.control(a, where, Game.stored()) != 'B'
        || !Game.contested(a, where)) return new NullCommand();
    int mine = 0;
    for (Game.Block x : where.getOrDefault(a.id, new ArrayList<>())) if (x.allied()) mine++;
    if (mine >= a.stack) return new NullCommand();
    boolean any = false;
    for (Game.Block b : Ops.inPool("British")) if (b.u.corps.equals(a.chemin) && !b.u.brunswick()) any = true;
    if (!any) return new NullCommand();
    final String who = plays("Allies") ? "Bot (Allies)" : "For the British";
    return Ops.log(who + ": the Chemin Creux reserve is called into " + a.title + ".").append(Engine.instance().chemin(a));
  }

  // ------------------------------------------------------------------ choosing among candidates

  /** One of the three best, weighted by score, each score with a random swing of about 20%. */
  static <T extends Scored> T pick(List<T> l) {
    final List<T> c = new ArrayList<>();
    for (T t : l) if (t.score() > 0) { t.jitter(t.score() * (0.8 + 0.4 * rng().nextDouble())); c.add(t); }
    if (c.isEmpty()) return null;
    c.sort((a, b) -> Double.compare(b.jittered(), a.jittered()));
    final List<T> top = c.subList(0, Math.min(3, c.size()));
    double sum = 0;
    for (T t : top) sum += t.jittered();
    double r = rng().nextDouble() * sum;
    for (T t : top) { r -= t.jittered(); if (r <= 0) return t; }
    return top.get(0);
  }

  abstract static class Scored {
    private double j;
    abstract double score();
    void jitter(double v) { j = v; }
    double jittered() { return j; }
  }

  /** A Tactical Leader's part in a Tactical Action: where he activates, his attack, his Corps' other moves. */
  static final class Option extends Scored {
    final Game.Block tl;
    final Data.Area pos;
    Data.Area target;
    double fr, score;
    final LinkedHashMap<Game.Block, Data.Area> movers = new LinkedHashMap<>(), guns = new LinkedHashMap<>(),
                                               shifts = new LinkedHashMap<>();
    Option(Game.Block tl, Data.Area pos) { this.tl = tl; this.pos = pos; }
    @Override double score() { return score; }

    String describe() {
      final String where = pos.equals(tl.area()) ? " in " + pos.title : " from " + tl.area().title + " to " + pos.title;
      String s = tl.u.name + " activates" + where;
      if (target != null) s += ", to attack " + target.title + " (expects about " + signed(fr) + ")";
      else if (!shifts.isEmpty()) s += ", to move his Corps";
      return s;
    }
  }

  /** A unit's move outside an attack. */
  static final class Shift extends Scored {
    final Game.Block b; final Data.Area from, to; final double gain; final String why;
    Shift(Game.Block b, Data.Area from, Data.Area to, double gain, String why) {
      this.b = b; this.from = from; this.to = to; this.gain = gain; this.why = why;
    }
    @Override double score() { return gain; }
  }

  // ------------------------------------------------------------------ the planner

  private static java.util.Map<String, java.util.Map<String, Integer>> hops;

  /** Steps between two Areas over the map's adjacencies. */
  static int hop(Data.Area a, Data.Area b) {
    if (hops == null) {
      hops = new HashMap<>();
      for (Data.Area s : Data.AREAS.values()) {
        final java.util.Map<String, Integer> d = new HashMap<>();
        final Deque<Data.Area> q = new ArrayDeque<>();
        d.put(s.id, 0);
        q.add(s);
        while (!q.isEmpty()) {
          final Data.Area x = q.poll();
          for (String n : x.adj) if (!d.containsKey(n) && Data.AREAS.get(n) != null) { d.put(n, d.get(x.id) + 1); q.add(Data.AREAS.get(n)); }
        }
        hops.put(s.id, d);
      }
    }
    return hops.get(a.id).getOrDefault(b.id, 99);
  }

  /** The state of play as the bot's side sees it, and the moves it plans. */
  static final class Planner {
    final String side;
    final boolean french;
    final boolean defending;     // the British hold their line (before the switch to the attack)
    final java.util.Map<String, List<Game.Block>> where;
    final java.util.Map<String, Character> st;
    final java.util.Map<String, Integer> cnt = new HashMap<>();       // the side's units per Area, as planned
    final java.util.Map<String, Integer> cus = new HashMap<>();       // and its Combat Units (3.4) among them
    final java.util.Map<String, Double> str = new HashMap<>();        // and their strength
    final java.util.Map<String, Character> holder = new HashMap<>();  // the Allied faction in an Area (B or P), as planned
    final java.util.Map<String, Double> enemy = new HashMap<>();      // the enemy's strength per Area, as the side sees it
    final Set<String> used = new HashSet<>(), targets = new HashSet<>();
    final java.util.Map<String, Integer> costs = new HashMap<>();
    final java.util.Map<String, Boolean> loc = new HashMap<>();
    final Set<String> lostVictory = new HashSet<>();                  // Allied start Victory Areas the French hold

    Planner(String side) {
      this.side = side;
      french = "French".equals(side);
      defending = !french && !attacking();
      where = Game.byArea();
      st = Game.stored();
      for (java.util.Map.Entry<String, List<Game.Block>> e : where.entrySet()) {
        for (Game.Block b : e.getValue()) {
          if (b.side().equals(side)) {
            cnt.merge(e.getKey(), 1, Integer::sum);
            if (b.u.combat()) cus.merge(e.getKey(), 1, Integer::sum);
            str.merge(e.getKey(), (double) b.strength(), Double::sum);
            if (!french) holder.put(e.getKey(), b.faction());
          }
          else enemy.merge(e.getKey(), b.revealed() ? b.strength() : UNKNOWN, Double::sum);
        }
      }
      int fr = 0, al = 0;
      for (Data.Area a : Data.AREAS.values()) {
        if (!a.victory) continue;
        if (Game.control(a, where, st) == 'F') { fr++; if (a.start != 'F') lostVictory.add(a.id); } else al++;
      }
      if (fr <= al) lostVictory.clear();                           // the counter-attack only while behind
    }

    // ---------------------------------------------------------------- what the side sees

    int cost(Game.Block b, Data.Area to) {
      final Data.Area from = b.area();
      if (from == null) return 99;
      if (from.equals(to)) return 0;
      return costs.computeIfAbsent(b.u.id + ">" + to.id, k -> {
        final Game.Path p = Game.path(b, from, to, where, st);
        return p == null ? 99 : p.cost;
      });
    }

    boolean inLoc(Game.Block b) {
      final Data.Area a = b.area();
      if (a == null) return false;
      return loc.computeIfAbsent(b.u.faction + a.id, k -> Game.inLoc(b, where, st));
    }

    boolean enemyIn(Data.Area a) { return enemy.getOrDefault(a.id, 0.0) > 0; }

    final java.util.Map<String, Boolean> locTo = new HashMap<>();
    /** A block of this faction ending in a would keep its Line of Communication (6.4.1), as the rules code checks it. */
    boolean locAt(Game.Block b, Data.Area a) {
      return locTo.computeIfAbsent(b.u.faction + a.id, k -> Bot.locAt(b, a, where));
    }
    boolean contested(Data.Area a) { return Game.contested(a, where); }
    char control(Data.Area a) { return Game.control(a, where, st); }
    boolean ours(char c) { return french ? c == 'F' : c != 'F'; }

    /** Room left in an Area for one more unit of this faction, as planned (1.3, 2.0). */
    boolean room(char fac, Data.Area a) {
      if (a.black()) return fac == 'P';
      if (!french) {
        final Character h = holder.get(a.id);
        if (h != null && h != fac && cnt.getOrDefault(a.id, 0) > 0) return false;
      }
      return cnt.getOrDefault(a.id, 0) < a.stack;
    }

    void moveUnit(Game.Block b, Data.Area from, Data.Area to) {
      if (b.u.combat()) {
        if (from != null) cus.merge(from.id, -1, Integer::sum);
        cus.merge(to.id, 1, Integer::sum);
      }
      if (from != null) {
        cnt.merge(from.id, -1, Integer::sum);
        str.merge(from.id, -(double) b.strength(), Double::sum);
        if (cnt.getOrDefault(from.id, 0) <= 0) holder.remove(from.id);
      }
      cnt.merge(to.id, 1, Integer::sum);
      str.merge(to.id, (double) b.strength(), Double::sum);
      if (!french) holder.put(to.id, b.faction());
    }

    /** The Victory Areas and the like the faction's attacks aim at. */
    Set<Data.Area> objectives(char fac) {
      final Set<Data.Area> o = new LinkedHashSet<>();
      for (Data.Area a : Data.AREAS.values()) if (a.victory && !ours(control(a))) o.add(a);
      if (o.isEmpty()) for (Data.Area a : Data.AREAS.values()) if (enemyIn(a)) o.add(a);
      return o;
    }

    int toObjective(char fac, Data.Area a) {
      int best = 99;
      for (Data.Area o : objectives(fac)) {
        int h = hop(a, o);
        if (fac == 'P' && "Plancenoit".equals(name(o))) h -= 1;     // the Prussians' historical goal
        best = Math.min(best, h);
      }
      return best;
    }

    static String name(Data.Area a) {
      final int i = a.title.indexOf('(');
      return i < 0 ? "" : a.title.substring(i + 1, a.title.length() - 1).replace("é", "e");
    }

    /** The margin the faction wants before it attacks: the French 0, the Prussians +1, the British +2 (design). */
    double margin(char fac, Data.Area t) {
      final double base = fac == 'F' ? 1 : (fac == 'P' ? 1 : (contested(t) || t.start != 'F' ? 1 : 2));
      return base + shift;
    }

    /** The defence of an Area against an attack by this faction, as the attacker sees it (6.2.3.1.4). */
    double defence(Data.Area t, char fac) {
      double d = enemy.getOrDefault(t.id, 0.0) + t.bonus;
      if (fac == 'F' && !t.chemin.isEmpty() && !contested(t) && control(t) == 'B') {
        for (Game.Block b : Ops.inPool("British")) if (b.u.corps.equals(t.chemin) && !b.u.brunswick()) { d += UNKNOWN; break; }
      }
      if (Game.option("OR9")) d += Engine.morale(fac == 'F' ? "British" : "French") - Engine.morale(fac == 'F' ? "French" : "British");
      return d;
    }

    /** The expected Final Result of a battle in t now, with the attacker's activated Leaders and guns (for a fight). */
    double expected(Data.Area t, char fac) {
      double of = 0;
      for (Game.Block b : where.getOrDefault(t.id, new ArrayList<>())) if (b.side().equals(side) && inLoc(b)) of += b.strength();
      final Set<String> act = Game.setProp("Activated");
      for (String n : t.adj) {
        final Data.Area a = Data.AREAS.get(n);
        if (a == null || enemyIn(a)) continue;
        for (Game.Block l : where.getOrDefault(n, new ArrayList<>())) {
          if ("TL".equals(l.u.type) && l.side().equals(side) && act.contains(l.u.id)) of += l.value();
        }
      }
      final List<Game.Block> guns = Battle.eligibleGuns(t, side);
      guns.sort((a, b) -> Integer.compare(b.value(), a.value()));
      for (Game.Block g : guns) { of += g.value(); if (!french) break; }
      return of - defence(t, fac);
    }

    double value(Data.Area t, char fac) {
      double v = t.victory ? 12 : (ours(t.start) ? 3 : 4);
      if (lostVictory.contains(t.id)) v += 6;
      if (fac == 'P') v += Math.max(0, 6 - toObjective(fac, t));
      if (contested(t)) v += 2;
      final Data.Area hq = hq(fac);
      if (hq != null && hop(t, hq) <= 2) v += hq.equals(t) ? 20 : 8;
      return v;
    }

    // ---------------------------------------------------------------- the defence (the British before the switch)

    double importance(Data.Area a) {
      if ("3".equals(a.id)) return 6;
      if (a.victory) return 4;
      if (!a.chemin.isEmpty()) return 2;
      return 1;
    }

    double threat(Data.Area a) {
      double t = enemy.getOrDefault(a.id, 0.0);
      for (String n : a.adj) {
        final Data.Area b = Data.AREAS.get(n);
        if (b == null) continue;
        t += enemy.getOrDefault(n, 0.0);
        for (String m : b.adj) if (!m.equals(a.id) && !a.adj.contains(m)) t += 0.3 * enemy.getOrDefault(m, 0.0);
      }
      return t;
    }

    final java.util.Map<String, Double> threats = new HashMap<>();

    /** The Area of the faction's Strategic Leader, on the map, or null (Blücher's Black Area needs no guard). */
    Data.Area hq(char fac) {
      if (fac == 'P') return null;
      final Game.Block sl = Game.leader(fac == 'F' ? "French" : "British");
      return sl == null || !sl.onMap() ? null : sl.area();
    }

    /**
     * How far the defence of a lies below what the enemy could throw at it in its next Impulse: its blocks within
     * reach (cavalry rides 5 or 6 MP, 3.7.1, 3.9.5.3: within 2 Areas fully, 3 or 4 Areas away half), with a Leader's
     * and a battery's support, against the side's units there and the Terrain Bonus.
     */
    double shortfall(Data.Area a) {
      double r = 0;
      for (java.util.Map.Entry<String, Double> e : enemy.entrySet()) {
        final Data.Area x = Data.AREAS.get(e.getKey());
        if (x == null) continue;
        final int h = hop(x, a);
        if (h <= 2) r += e.getValue(); else if (h <= 4) r += 0.5 * e.getValue();
      }
      if (r <= 0) return 0;
      return Math.max(0, r + 6 - str.getOrDefault(a.id, 0.0) - a.bonus);
    }

    /**
     * The Strategic Leader is never left alone, and gets more guards when the enemy comes near: losing him ends the
     * game (Sudden Death, rules 2.0; Mark, 4 Dec 2026, Uxbridge's cavalry killed an unguarded Napoleon in Rossomme).
     */
    double guard(Game.Block b, Data.Area from, Data.Area to) {
      if (!b.u.combat()) return 0;
      final Data.Area hq = hq(b.faction());
      if (hq == null || (!hq.equals(from) && !hq.equals(to))) return 0;
      final double before = shortfall(hq);
      final int cuBefore = cus.getOrDefault(hq.id, 0);
      moveUnit(b, from, to);
      final double after = shortfall(hq);
      final int cuAfter = cus.getOrDefault(hq.id, 0);
      moveUnit(b, to, from);
      double g = 2.5 * (before - after);
      if (cuBefore == 0 && cuAfter > 0) g += 12;
      if (cuBefore > 0 && cuAfter == 0) g -= 40;
      return g;
    }

    /** The side's Strategic Leader has no Combat Unit with him, or the enemy near could beat his guard. */
    boolean hqThreatened() {
      for (String f : Engine.factions(side)) {
        final Data.Area hq = hq(f.charAt(0));
        if (hq != null && (shortfall(hq) > 0 || cus.getOrDefault(hq.id, 0) == 0 && nearestEnemy(hq) <= 4)) return true;
      }
      return false;
    }

    /** The enemy is in a, or next to it, stronger than the side's units there and the terrain. */
    boolean danger(Data.Area a) {
      double t = enemy.getOrDefault(a.id, 0.0);
      for (String n : a.adj) t += enemy.getOrDefault(n, 0.0);
      return t > 0 && t > str.getOrDefault(a.id, 0.0) + a.bonus;
    }

    double need(Data.Area a) {
      if (a.black() || !ours(control(a)) && !contested(a)) return 0;
      final double t = threats.computeIfAbsent(a.id, k -> threat(a));
      if (t <= 0) return 0;
      final double ours = str.getOrDefault(a.id, 0.0) + a.bonus;
      return importance(a) * Math.max(0, t - ours + 2);
    }

    /** How much better a unit does in to than in from, for its faction's way of fighting. */
    double gain(Game.Block b, Data.Area from, Data.Area to) {
      final char fac = b.faction();
      if (fac == 'B' && defending) {
        final double before = need(from) + need(to);
        moveUnit(b, from, to);
        final double after = need(from) + need(to);
        moveUnit(b, to, from);
        double g = before - after - 0.5;
        // pulling out of a fight it cannot hold saves the unit (3.8)
        if (contested(from) && enemy.getOrDefault(from.id, 0.0) > str.getOrDefault(from.id, 0.0) + from.bonus) g += 2.0 * b.strength();
        // a unit one Damage from elimination leaves the front for an Area the French cannot reach at once (6.2.3.1.9)
        if (b.atMinimum() && b.u.combat() && danger(from) && !danger(to)) g += 4;
        return g + guard(b, from, to);
      }
      double g = 2.0 * (toObjective(fac, from) - toObjective(fac, to));
      if (!enemyIn(to) && !ours(control(to)) && !contested(to)) g += to.victory ? 25 : 2;     // taken over (1.5)
      if (from.victory && ours(control(from)) && cus.getOrDefault(from.id, 0) <= 1) g -= fac == 'F' ? 6 : 30;   // garrison
      g += guard(b, from, to);
      return g;
    }

    boolean movable(Game.Block b) {
      if (!b.onMap() || b.area() == null || b.u.leader() || used.contains(b.u.id) || !inLoc(b)) return false;
      return !contested(b.area()) || b.faction() == 'B' && defending;     // the British may pull out or hold on
    }

    /** The best moves for these units, none engaging, each worth at least min. */
    List<Shift> shifts(List<Game.Block> units, int bonus, double min) {
      final List<Shift> out = new ArrayList<>();
      final Set<String> moved = new HashSet<>();
      while (true) {
        Shift best = null;
        for (Game.Block b : units) {
          if (moved.contains(b.u.id) || !movable(b)) continue;
          final Data.Area from = b.area();
          for (Data.Area to : Data.AREAS.values()) {
            if (to.equals(from) || hop(from, to) > b.u.mp + bonus || !room(b.faction(), to)) continue;
            // no engaging, except the British reinforcing a fight on their side of the line in a Tactical Action
            if (enemyIn(to) && !(bonus > 0 && b.faction() == 'B' && defending && contested(to) && to.start != 'F')) continue;
            if (cost(b, to) > b.u.mp + bonus || !locAt(b, to)) continue;
            final double g = gain(b, from, to);
            if (g >= min && (best == null || g > best.gain)) best = new Shift(b, from, to, g, why(b, to));
          }
        }
        if (best == null) return out;
        moved.add(best.b.u.id);
        moveUnit(best.b, best.from, best.to);
        out.add(best);
      }
    }

    String why(Game.Block b, Data.Area to) {
      if (b.faction() == 'B' && defending) return "to strengthen the line";
      if (!enemyIn(to) && !ours(control(to)) && !contested(to)) return "to take it";
      return "to close on the enemy";
    }

    void undo(List<Shift> l) {
      for (int i = l.size() - 1; i >= 0; i--) moveUnit(l.get(i).b, l.get(i).to, l.get(i).from);
    }

    // ---------------------------------------------------------------- a Tactical Action

    List<Game.Block> commanded(Game.Block tl, Data.Area pos) {
      final java.util.Map<String, Integer> r = Game.reach(pos, tl.faction(), Game.range(tl), where, st);
      final List<Game.Block> out = new ArrayList<>();
      for (List<Game.Block> l : where.values()) for (Game.Block b : l) {
        if (b.faction() != tl.faction() || !b.u.corps.equals(tl.u.corps) || b.u.leader()) continue;
        if (r.containsKey(b.area().id) && !used.contains(b.u.id) && inLoc(b)) out.add(b);
      }
      return out;
    }

    List<Option> tactical() {
      final List<Option> out = new ArrayList<>();
      final java.util.Map<Character, Integer> left = new HashMap<>();
      for (String f : Engine.factions(side)) {
        final Game.Block sl = Game.leader(f);
        left.put(f.charAt(0), sl != null && sl.onMap() ? Engine.sv(f) : 0);
      }
      final List<Game.Block> tls = new ArrayList<>();
      for (List<Game.Block> l : where.values()) for (Game.Block b : l) {
        if ("TL".equals(b.u.type) && b.side().equals(side) && b.value() > 0 && !enemyIn(b.area()) && inLoc(b)) tls.add(b);
      }
      for (int round = 0; round < 6; round++) {
        final List<Option> cands = new ArrayList<>();
        for (Game.Block tl : tls) {
          if (used.contains(tl.u.id) || left.getOrDefault(tl.faction(), 0) <= 0) continue;
          final Option o = best(tl);
          if (o != null && o.score > 0) cands.add(o);
        }
        final Option p = pick(cands);
        if (p == null) break;
        commit(p);
        out.add(p);
        left.merge(p.tl.faction(), -1, Integer::sum);
      }
      return out;
    }

    /** The Areas a Leader may activate in: up to his MP less 1 for the reveal, free of the enemy (3.9.1). */
    List<Data.Area> positions(Game.Block tl) {
      final List<Data.Area> out = new ArrayList<>();
      out.add(tl.area());
      for (Data.Area a : Data.AREAS.values()) {
        if (a.equals(tl.area()) || hop(tl.area(), a) > tl.u.mp - 1 || enemyIn(a) || contested(a)) continue;
        if (!ours(control(a)) || !room(tl.faction(), a)) continue;
        if (cost(tl, a) <= tl.u.mp - 1 && locAt(tl, a)) out.add(a);
      }
      return out;
    }

    Option best(Game.Block tl) {
      final List<Option> atts = new ArrayList<>();
      for (Data.Area pos : positions(tl)) {
        final List<Game.Block> cmd = commanded(tl, pos);
        if (cmd.isEmpty()) continue;
        Option o = attack(tl, pos, cmd);
        if (o == null) { o = new Option(tl, pos); o.score = 0.05 * cmd.size(); }
        atts.add(o);
      }
      atts.sort((a, b) -> Double.compare(b.score, a.score));
      Option best = null;
      final double cost = 3;
      for (Option o : atts.subList(0, Math.min(3, atts.size()))) {
        // the Corps' other moves, given this attack
        final Data.Area from = tl.area();
        if (!o.pos.equals(from)) moveUnit(tl, from, o.pos);
        for (java.util.Map.Entry<Game.Block, Data.Area> e : o.movers.entrySet()) moveUnit(e.getKey(), e.getKey().area(), e.getValue());
        for (java.util.Map.Entry<Game.Block, Data.Area> e : o.guns.entrySet()) moveUnit(e.getKey(), e.getKey().area(), e.getValue());
        final List<Game.Block> rest = commanded(tl, o.pos);
        rest.removeIf(b -> o.movers.containsKey(b) || o.guns.containsKey(b));
        final List<Shift> sh = shifts(rest, 1, 1.0);
        double s = o.score;
        for (Shift x : sh) s += x.gain;
        undo(sh);
        for (java.util.Map.Entry<Game.Block, Data.Area> e : o.guns.entrySet()) moveUnit(e.getKey(), e.getValue(), e.getKey().area());
        for (java.util.Map.Entry<Game.Block, Data.Area> e : o.movers.entrySet()) moveUnit(e.getKey(), e.getValue(), e.getKey().area());
        if (!o.pos.equals(from)) moveUnit(tl, o.pos, from);
        s -= cost;
        if (best == null || s > best.score) {
          o.shifts.clear();
          for (Shift x : sh) o.shifts.put(x.b, x.to);
          o.score = s;
          best = o;
        }
      }
      return best;
    }

    /** The Leader's best attack from pos with the units he commands, or null. */
    Option attack(Game.Block tl, Data.Area pos, List<Game.Block> cmd) {
      final char fac = tl.faction();
      Option best = null;
      for (Data.Area t : Data.AREAS.values()) {
        if (!enemyIn(t) || targets.contains(t.id) || t.black()) continue;
        final boolean counter = lostVictory.contains(t.id);
        // in defence the British counter-attack with every arm on their side of the line (the French in an Area that
        // was theirs, or a fight already on); beyond it only the cavalry strikes, at French caught in the open
        final boolean ourGround = t.start != 'F' || contested(t);
        final boolean cavOnly = fac == 'B' && defending && !counter && !ourGround && !revealedEnemy(t);
        if (!room(fac, t) && !hasOwn(t, fac)) continue;
        double own = 0;
        for (Game.Block b : where.getOrDefault(t.id, new ArrayList<>())) if (b.faction() == fac && inLoc(b)) own += b.strength();
        if (!french) {
          final Character h = holder.get(t.id);
          if (h != null && h != fac && cnt.getOrDefault(t.id, 0) > 0) continue;
        }
        final List<Game.Block> can = new ArrayList<>();
        for (Game.Block b : cmd) {
          if (used.contains(b.u.id) || !movable(b)) continue;
          if (cavOnly && !(b.u.cavalry() || "HA".equals(b.u.type))) continue;
          if (hop(b.area(), t) > b.u.mp + 1 || cost(b, t) > b.u.mp + 1 || !locAt(b, t)) continue;
          if (b.area().victory && ours(control(b.area())) && cus.getOrDefault(b.area().id, 0) <= 1 && (fac != 'F' || t.victory == false)) continue;
          if (guard(b, b.area(), t) < 0) continue;                // the Strategic Leader's guard stays
          can.add(b);
        }
        can.sort((a, b) -> Integer.compare(b.strength(), a.strength()));
        final int roomLeft = Math.max(0, t.stack - cnt.getOrDefault(t.id, 0));
        final List<Game.Block> go = can.subList(0, Math.min(roomLeft, can.size()));
        if (own == 0 && go.isEmpty()) continue;
        double of = own;
        for (Game.Block b : go) of += b.strength();
        // what the line gives up for this attack: the units that leave it
        double weaken = 0;
        if (fac == 'B' && defending) {
          for (Game.Block b : go) {
            final Data.Area from = b.area();
            final double before = need(from);
            moveUnit(b, from, t);
            weaken += need(from) - before;
            moveUnit(b, t, from);
          }
        }
        if (t.adj.contains(pos.id)) of += tl.value();
        // batteries of the Corps that can reach a place next to t and still reveal (3.10.1)
        final LinkedHashMap<Game.Block, Data.Area> guns = new LinkedHashMap<>();
        if (!cavOnly) {
          for (Game.Block g : cmd) {
            if (!g.u.artillery() || g.value() == 0 || go.contains(g) || used.contains(g.u.id) || !movable(g)) continue;
            Data.Area at = null;
            int bestCost = 99;
            for (String n : t.adj) {
              final Data.Area a = Data.AREAS.get(n);
              if (a == null || enemyIn(a) || contested(a)) continue;
              if (!a.equals(g.area()) && !room(fac, a)) continue;
              final int c = cost(g, a);
              if (c <= g.u.mp && c < bestCost && locAt(g, a)) { bestCost = c; at = a; }
            }
            if (at != null) guns.put(g, at);
          }
          if (!french && guns.size() > 1) {
            Game.Block top = null;
            for (Game.Block g : guns.keySet()) if (top == null || g.value() > top.value()) top = g;
            final Data.Area a = guns.get(top);
            guns.clear();
            guns.put(top, a);
          }
        }
        for (Game.Block g : guns.keySet()) of += g.value();
        final double fr = of - defence(t, fac);
        if (fr < margin(fac, t)) continue;
        double score = value(t, fac) + 1.5 * Math.min(fr, 10) + (fr >= 6 ? 3 : 0);
        if (!french) {
          final List<Game.Block> in = new ArrayList<>();
          for (Game.Block b : where.getOrDefault(t.id, new ArrayList<>())) if (b.faction() == fac && inLoc(b)) in.add(b);
          in.addAll(go);
          score += swing(t, fr, in, fac) - 0.5 * weaken;
        }
        if (best == null || score > best.score) {
          best = new Option(tl, pos);
          best.target = t;
          best.fr = fr;
          best.score = score;
          for (Game.Block b : go) best.movers.put(b, t);
          best.guns.putAll(guns);
        }
      }
      return best;
    }

    /**
     * What a battle in t won by fr does to the two armies, as the attacker sees them: the enemy's units eliminated and
     * steps lost (6.2.3.1.6-7: |FR| hits, the strongest first) against its own, the winner's share of the hits (half,
     * a quarter or 1). Every unit eliminated moves Morale a box towards 0 (6.2.3.1.9), so units count most; the more of
     * its own Morale is gone, the more the side guards its units. A concealed enemy block counts as average.
     */
    double swing(Data.Area t, double fr, List<Game.Block> ours, char fac) {
      if (fr <= 0) return -99;
      final int hits = (int) Math.floor(fr);
      final List<Game.Block> known = new ArrayList<>();
      int unknown = 0;
      for (Game.Block b : where.getOrDefault(t.id, new ArrayList<>())) {
        if (b.side().equals(side)) continue;
        if (b.revealed()) known.add(b); else unknown++;
      }
      double dead = 0, steps = 0;
      if (unknown == 0) {
        final int il = Math.min(hits, Battle.absorb(known));
        for (Battle.Hit h : Battle.allocate(known, il)) { if (h.dead) dead++; else steps += h.steps; }
      }
      else {
        // an average block: 3 strength in about 2 steps, 4 hits in all
        final int knownAbsorb = Battle.absorb(known);
        final double all = knownAbsorb + 4.0 * unknown;
        dead = Math.max(0, hits - 2.0 * unknown) / 4.0 + (hits >= all ? unknown : 0);
        steps = Math.min(hits, all) / 1.8;
      }
      final int il = (int) Math.min(hits, unknown == 0 ? Battle.absorb(known) : 99);
      final int afr = hits;
      final int back = afr <= 5 ? (il + 1) / 2 : (afr <= 10 ? (il + 3) / 4 : 1);
      double lost = 0, hurt = 0;
      for (Battle.Hit h : Battle.allocate(ours, back)) { if (h.dead) lost++; else hurt += h.steps; }
      final int gone = Engine.eliminatedCount("French".equals(side) ? "French" : "British");
      final double guard = fac == 'P' ? 3 : 7 + (gone >= 6 ? 6 : 0);     // Prussian losses leave Morale alone
      return 7 * dead + 1.2 * steps - guard * lost - 1.2 * hurt;
    }

    boolean revealedEnemy(Data.Area t) {
      for (Game.Block b : where.getOrDefault(t.id, new ArrayList<>())) if (!b.side().equals(side) && b.revealed()) return true;
      return false;
    }

    boolean hasOwn(Data.Area t, char fac) {
      for (Game.Block b : where.getOrDefault(t.id, new ArrayList<>())) if (b.faction() == fac) return true;
      return false;
    }

    void commit(Option o) {
      used.add(o.tl.u.id);
      if (!o.pos.equals(o.tl.area())) moveUnit(o.tl, o.tl.area(), o.pos);
      if (o.target != null) targets.add(o.target.id);
      for (java.util.Map.Entry<Game.Block, Data.Area> e : o.movers.entrySet()) { used.add(e.getKey().u.id); moveUnit(e.getKey(), e.getKey().area(), e.getValue()); }
      for (java.util.Map.Entry<Game.Block, Data.Area> e : o.guns.entrySet()) { used.add(e.getKey().u.id); moveUnit(e.getKey(), e.getKey().area(), e.getValue()); }
      for (java.util.Map.Entry<Game.Block, Data.Area> e : o.shifts.entrySet()) { used.add(e.getKey().u.id); moveUnit(e.getKey(), e.getKey().area(), e.getValue()); }
    }

    // ---------------------------------------------------------------- a Pass (6.3) and Reinforcements (5.0)

    Shift passMove() {
      final List<Game.Block> mine = new ArrayList<>();
      for (List<Game.Block> l : where.values()) for (Game.Block b : l) if (b.side().equals(side)) mine.add(b);
      final List<Shift> cands = new ArrayList<>();
      for (Game.Block b : mine) {
        if (!movable(b)) continue;
        final List<Shift> one = shifts(java.util.Collections.singletonList(b), 0, 1.0);
        undo(one);
        cands.addAll(one);
      }
      return pick(cands);
    }

    Data.Area placeFor(Game.Block b) {
      Data.Area best = null;
      double bestV = -1e9;
      final String icon = b.u.icon();
      for (Data.Area a : Data.AREAS.values()) {
        final int icons = a.icons(icon);
        if (icons == 0) continue;
        if (b.u.brunswick() && "INF".equals(b.u.type) && !"13".equals(a.id)) continue;
        if (control(a) != b.faction() || contested(a)) continue;
        int same = 0, mine = 0;
        boolean other = false;
        for (Game.Block x : where.getOrDefault(a.id, new ArrayList<>())) {
          if (x.u.icon().equals(icon)) same++;
          if (x.side().equals(b.side())) mine++;
          if (x.allied() && b.allied() && x.faction() != b.faction()) other = true;
        }
        if (same >= icons || mine >= a.stack || other) continue;
        double v = b.faction() == 'B' && defending ? need(a) - 0.5 * nearestEnemy(a) : -toObjective(b.faction(), a);
        if (a.equals(hq(b.faction())) && b.u.combat() && (cus.getOrDefault(a.id, 0) == 0 || shortfall(a) > 0)) v += 100;
        if (v > bestV) { bestV = v; best = a; }
      }
      return best;
    }

    int nearestEnemy(Data.Area a) {
      int best = 99;
      for (Data.Area e : Data.AREAS.values()) if (enemyIn(e)) best = Math.min(best, hop(a, e));
      return best;
    }
  }
}
