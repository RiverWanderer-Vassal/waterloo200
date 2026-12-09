import VASSAL.build.GameModule;
import VASSAL.build.module.Map;
import VASSAL.command.Command;
import VASSAL.counters.Deck;
import VASSAL.counters.GamePiece;

import java.awt.event.KeyEvent;
import java.lang.reflect.Method;

/**
 * Checks of the rules code (run by Check when the module carries it): a game played from setup through battles,
 * passes, reorganization and the Prussian arrivals to a Sudden Death, reading the chat log at each step. The
 * rules code is called through its public entry points (Engine.act and Engine.moveTo), by reflection, as the
 * tests are compiled without it.
 */
public class CheckRules extends VassalTest {
  static Object engine;
  static Method act, moveTo;

  static String act(String action, String... args) throws Exception {
    final StringBuilder log = new StringBuilder();
    chat((Command) act.invoke(engine, action, args), log);
    unsent();
    return log.toString().trim();
  }

  static String move(GamePiece p, String area) throws Exception {
    final StringBuilder log = new StringBuilder();
    chat((Command) moveTo.invoke(engine, p, area), log);
    unsent();
    return log.toString().trim();
  }

  /** The tests' own actions are done here but never sent or logged: a draw one made is not Undo's business (Steps). */
  static void unsent() throws Exception { steps("refused"); }

  static String prop(String name) {
    return GameModule.getGameModule().getMutableProperty(name).getPropertyValue();
  }

  static GamePiece id(String blockId) {
    for (GamePiece p : Check.blocks()) if (blockId.equals(p.getProperty("BlockId"))) return p;
    throw new RuntimeException("no block " + blockId);
  }

  static String area(GamePiece p) { return Check.where(p); }

  static int poolSize(String faction) {
    for (GamePiece p : Check.mapNamed("Main Map").getAllPieces()) {
      if (p instanceof Deck && (faction + " Reserve Pool").equals(((Deck) p).getDeckName())) return ((Deck) p).getPieceCount();
    }
    return -1;
  }

  /** Puts a block in an Area directly, with no rules checks (to set up a situation). */
  static void put(GamePiece p, String areaTitle, int dx) {
    final Map m = Check.mapNamed("Main Map");
    final java.awt.Point c = Check.centre(areaTitle);
    m.placeOrMerge(p, new java.awt.Point(c.x + dx, c.y));
  }

  static void find(GameModule gm) throws Exception {
    for (VASSAL.build.AbstractConfigurable c : gm.getComponentsOf(VASSAL.build.AbstractConfigurable.class)) {
      if (c.getClass().getName().endsWith(".Engine")) engine = c;
    }
    act = engine.getClass().getMethod("act", String.class, String[].class);
    moveTo = engine.getClass().getMethod("moveTo", GamePiece.class, String.class);
  }

  static String next() throws Exception {
    return (String) engine.getClass().getClassLoader().loadClass("waterloo200.Guide").getMethod("next").invoke(null);
  }

  /** The tutorial, played through from a new game, step by step; then a new game for the rules checks. */
  static void tutorial(GameModule gm) throws Exception {
    find(gm);
    Check.side("Solitaire");
    logged("what next: setup", next(), "Setup (4.0)");
    final String[][] want = {
      {"Welcome", ""},
      {"Setup (4.0)", "35 French units deployed"},
      {"The French Impulse", "the French play a Tactical Action"},
      {"Activation: d'Erlon", "d'Erlon is activated"},
      {"Movement: into Papelotte", "to Area 44 (Papelotte)"},
      {"Movement: a second unit", "from Area 59"},
      {"Combat: the Battle for Papelotte", "Battle in Area 44 (Papelotte): the French attack the British"},
      {"Deactivation", "d'Erlon loses a step and is concealed"},
      {"The Allies pass", "Turn 1: the Allies play a Pass"},
      {"The French pass too", "Two consecutive passes: the Reorganization Phase"},
      {"Reorganization: the British", "Wellington is activated in Area 3 (Mont St. Jean)"},
      {"Placing a Reinforcement", "British Reinforcement"},
      {"Reorganization: the French", "Tactical Leaders restored: d'Erlon"},
      {"End of the turn", "Turn 2 (13:00 to 15:00) begins"},
    };
    for (int i = 0; i < want.length; i++) {
      final String log = act("tutorial");
      logged("tutorial step " + (i + 1), log, "Tutorial, step " + (i + 1) + ": " + want[i][0]);
      if (!want[i][1].isEmpty()) logged("tutorial step " + (i + 1) + " done", log, want[i][1]);
      if (log.contains("Rules check")) System.out.println(log);
      expect("tutorial step " + (i + 1) + " keeps to the rules", log.contains("Rules check"), false);
      if (i == 2) logged("what next: activation", next(), "Activation Phase (6.2.1)");
      if (i == 3) logged("what next: movement", next(), "Movement Phase (6.2.2)");
      if (i == 9) logged("what next: reorganization", next(), "the British reorganize next");
    }
    logged("what next: a new turn", next(), "Turn 2: the French Impulse");
    act("tutorial");   // Finish
    expect("tutorial finished", engine.getClass().getClassLoader().loadClass("waterloo200.Guide").getMethod("position").invoke(null), -1);
    // a new game for the rules checks
    gm.getGameState().setModified(false);
    gm.getGameState().setup(false);
    gm.getGameState().setup(true, false);
    expect("new game: not deployed", prop("Deployed"), "false");
  }

  static void run(GameModule gm) throws Exception {
    find(gm);
    act("view", "Flat");   // headless tests read the player's saved prefs (the iMac had a standing view saved)

    // ---- the hands: the armies not yet deployed, each side's own (Mark, 3 Dec 2026)
    hands();

    // ---- setup (4.0): a block from the hand may go only onto a free icon of its own kind
    final java.util.List<String> napOk = allowed(Check.block("Napoleon"));
    expect("setup: Napoleon may be placed only in Rossomme", napOk, java.util.Arrays.asList("100"));
    expect("setup: Wellington only in Mont St. Jean", allowed(Check.block("Wellington")), java.util.Arrays.asList("3"));

    // ---- setup (4.0)
    String log = act("deploy");
    logged("deployment", log, "35 French units deployed, 19 to the French Reserve Pool");
    logged("deployment", log, "33 British units deployed, 9 to the British Reserve Pool");
    expect("Napoleon in Rossomme", area(Check.block("Napoleon")), "Main Map: Area 100 (Rossomme)");
    expect("Wellington in Mont St. Jean", area(Check.block("Wellington")), "Main Map: Area 3 (Mont St. Jean)");
    expect("Brunswick cavalry in Area 13", area(id("British-001")), "Main Map: Area 13");
    expect("d'Erlon in Area 73", area(id("France-002")), "Main Map: Area 73");
    expect("French Reserve Pool", poolSize("French"), 19);
    expect("British Reserve Pool", poolSize("British"), 9);
    expect("deployed blocks are concealed", id("France-002").getProperty("ObscuredToOthers"), true);

    sideBySide("after deployment");

    // the rules-enforced mode (the default): the prompt bar, and illegal actions refused; then free play for the rest
    enforced();

    // the Reserve Pool mask: a block in a pool is hidden from everyone, its owner too, until it has left the pool
    poolMask();

    // fog of war: the other side does not see a concealed block
    Check.side("Allies");
    expect("a French block is hidden from the Allies", id("France-002").getProperty(VASSAL.counters.Properties.OBSCURED_TO_ME), true);
    Check.side("French");
    expect("the French see their own block", id("France-002").getProperty(VASSAL.counters.Properties.OBSCURED_TO_ME), false);

    // ---- a French Tactical Action (6.2)
    log = act("impulse", "Tactical");
    logged("Tactical Action", log, "Turn 1: the French play a Tactical Action");
    logged("beginner help: what activating means", barHelp(), "activating a Tactical Leader (3.9.1, 6.2.1) means two things");
    logged("beginner help: how to activate", barHelp(), "right-click him and choose Reveal");
    // an activation made by mistake is taken back with the bar's Undo (Mark, 4 Dec 2026; the core's Undo, 9 Dec 2026)
    {
      final GamePiece der = id("France-002");
      der.setProperty(VASSAL.counters.Properties.SNAPSHOT, ((VASSAL.counters.PropertyExporter) der).getProperties());
      GameModule.getGameModule().sendAndLog(der.keyEvent(javax.swing.KeyStroke.getKeyStroke(KeyEvent.VK_V, java.awt.event.InputEvent.CTRL_DOWN_MASK)));
      expect("undo: d'Erlon activated", prop("Activated"), "France-002");
      expect("undo: offered on the bar", canUndo(), true);
      final Method press = engine.getClass().getClassLoader().loadClass("waterloo200.Bar").getDeclaredMethod("press", String.class);
      press.setAccessible(true);
      undo();
      expect("undo: the activation taken back", prop("Activated"), "");
      expect("undo: d'Erlon concealed again", der.getProperty("ObscuredToOthers"), true);
    }
    coreUndo();
    // a selected block the rules let reveal now is offered on the bar (Mark, 4 Dec 2026: "offer to reveal via a prompt")
    {
      final GamePiece der = id("France-002");
      final Method press = engine.getClass().getClassLoader().loadClass("waterloo200.Bar").getDeclaredMethod("press", String.class);
      press.setAccessible(true);
      VASSAL.counters.KeyBuffer.getBuffer().clear();
      expect("reveal: not offered with nothing selected", barLabels().toString().contains("Reveal"), false);
      VASSAL.counters.KeyBuffer.getBuffer().add(der);
      String lab = null;
      for (String l : barLabels()) if (l.startsWith("Activate d'Erlon (reveal him, 1 MP): ") && l.endsWith(" activations left, his included")) lab = l;
      expect("reveal: offered for the selected Leader, with the activations left", lab != null, true);
      {
        final Method pl = engine.getClass().getClassLoader().loadClass("waterloo200.Bar").getDeclaredMethod("pieceLabels", GamePiece.class);
        pl.setAccessible(true);
        expect("on the piece: activate him, with the activations left", ((java.util.List<?>) pl.invoke(null, der)).contains(lab), true);
      }
      // still offered once the player clicks elsewhere (Mark, 4 Dec 2026: "prompt to activate AND say how many")
      VASSAL.counters.KeyBuffer.getBuffer().clear();
      expect("reveal: still offered after clicking elsewhere", barLabels().contains(lab), true);
      press.invoke(null, lab);
      expect("reveal: the bar's reveal activates him", prop("Activated"), "France-002");
      expect("reveal: revealed", der.getProperty("ObscuredToOthers"), false);
      expect("reveal: not offered once activated", barLabels().toString().contains("Activate d'Erlon"), false);
      undo();
      expect("reveal: undone", prop("Activated"), "");
      VASSAL.counters.KeyBuffer.getBuffer().clear();
    }
    // 6.2.1: at least one activated Tactical Leader above Heart Level. Checked when movement begins, never at the end of
    // the Impulse, where nothing could put it right (Mark's game, 4 Dec 2026: End the Impulse refused for good)
    {
      final ClassLoader cl = engine.getClass().getClassLoader();
      final Class<?> game = cl.loadClass("waterloo200.Game"), blk = cl.loadClass("waterloo200.Game$Block");
      final Class<?> ops = cl.loadClass("waterloo200.Ops"), eng = cl.loadClass("waterloo200.Engine");
      final Object der = game.getMethod("byId", String.class).invoke(null, "France-002");
      final Object u = blk.getField("u").get(der);
      final int steps = (Integer) u.getClass().getMethod("steps").invoke(u);
      final int was = (Integer) blk.getMethod("step").invoke(der);
      final Method ss = ops.getDeclaredMethod("setStep", blk, int.class);
      ss.setAccessible(true);
      ss.invoke(null, der, steps - 1);                                   // d'Erlon at Heart Level
      final Method ca = eng.getDeclaredMethod("canActivate", blk);
      ca.setAccessible(true);
      final Method fa = eng.getDeclaredMethod("freeActivations", String.class, java.util.Set.class);
      fa.setAccessible(true);
      final int free = (Integer) fa.invoke(null, "French", new java.util.HashSet<String>());
      expect("heart level: d'Erlon may be activated while another Leader can still be", ca.invoke(null, der), free > 1);
      final Method hc = eng.getDeclaredMethod("heartCheck");
      hc.setAccessible(true);
      expect("heart level: none activated yet, so a move is refused", hc.invoke(engine) instanceof VASSAL.command.NullCommand, false);
      final java.lang.reflect.Field fired = eng.getDeclaredField("FIRED");
      fired.setAccessible(true);
      ((java.util.List<?>) fired.get(null)).clear();                     // the trial check is not part of the next action
      ss.invoke(null, der, was);
      expect("heart level: back to full strength", blk.getMethod("step").invoke(der), was);
      expect("heart level: offered again", ca.invoke(null, der), true);
    }
    log = key(id("France-002"), KeyEvent.VK_V);
    logged("activation", log, "d'Erlon is activated (Tactical Range 2 Areas)");
    if (System.getProperty("w200.pictures") != null) {
      // revealed blocks (Mark, 4 Dec 2026): laid flat in the standing views, outlined in the Flat view
      for (String[] v : new String[][] {{"Standing, perspective", "20"}, {"Standing, isometric", "21"}, {"Flat", "22"}}) {
        act("view", v[0]);
        picture(Check.mapNamed("Main Map"), Integer.parseInt(v[1]));
      }
    }
    // a Tactical Leader who can no longer be activated is refused at the drag, by name (3.9.1, 6.2.1; Mark's game,
    // 4 Dec 2026: Milhaud moved with all 3 French activations used, and a later refusal named no one)
    {
      final ClassLoader cl = engine.getClass().getClassLoader();
      final Method svm = cl.loadClass("waterloo200.Engine").getDeclaredMethod("sv", String.class);
      svm.setAccessible(true);
      final int sv = (Integer) svm.invoke(null, "French");
      final String[] others = {"France-013", "France-028", "France-047", "France-024"};
      final StringBuilder all = new StringBuilder("France-002");
      for (int i = 0; i < sv - 1 && i < others.length; i++) all.append(',').append(others[i]);
      GameModule.getGameModule().getMutableProperty("Activated").setPropertyValue(all.toString());
      final String mode = prop("Mode");
      act("mode", "Enforced");
      final GamePiece mil = id("France-041");
      final String home = area(mil);
      final java.util.Map<?, ?> areas = (java.util.Map<?, ?>) cl.loadClass("waterloo200.Data").getField("AREAS").get(null);
      final Object a = areas.get(home.replaceFirst("^Main Map: Area (\\w+).*$", "$1"));
      final String next = String.valueOf(((java.util.List<?>) a.getClass().getField("adj").get(a)).get(0));
      move(mil, next);
      expect("a Leader who cannot be activated: his move refused", area(mil), home);
      logged("a Leader who cannot be activated: named in the bar", (String) bar("refused"), "Milhaud may not move");
      logged("a Leader who cannot be activated: the reason", (String) bar("refused"), "all their Strategic Value allows");
      act("mode", mode);
      GameModule.getGameModule().getMutableProperty("Activated").setPropertyValue("France-002");
    }
    VASSAL.counters.KeyBuffer.getBuffer().add(id("France-003"));
    expect("reveal: offered for Artillery in an activated Leader's range", barLabels().contains("Reveal I Corps Artillery to activate it (1 MP)"), true);
    VASSAL.counters.KeyBuffer.getBuffer().clear();
    // Resolve a Battle offers it too for an Area next to it, before the first Battle (3.10.1)
    {
      final ClassLoader cl = engine.getClass().getClassLoader();
      final Class<?> data = cl.loadClass("waterloo200.Data"), eng = cl.loadClass("waterloo200.Engine");
      final java.util.Map<?, ?> areas = (java.util.Map<?, ?>) data.getField("AREAS").get(null);
      final String at = area(id("France-003")).replaceFirst("^Main Map: Area (\\w+).*$", "$1");
      final Object here = areas.get(at);
      final String next = ((java.util.List<?>) here.getClass().getField("adj").get(here)).get(0).toString();
      final Method rv = eng.getDeclaredMethod("revealable", here.getClass(), String.class);
      rv.setAccessible(true);
      expect("battle dialog: the Artillery next door may be revealed", rv.invoke(null, areas.get(next), "French").toString().contains("I Corps Artillery"), true);
      expect("battle dialog: not for the other side", rv.invoke(null, areas.get(next), "Allies").toString().contains("I Corps Artillery"), false);
    }
    expect("activated Tactical Leaders", prop("Activated"), "France-002");
    logged("beginner help: after an activation", barHelp(), "activated so far: d'Erlon");
    log = key(id("France-003"), KeyEvent.VK_V);
    logged("artillery activation", log, "I Corps Artillery is activated");

    // where a picked block may go: the lit Areas, their signs, a click to move (Mark, 3 Dec 2026)
    // 6.4.1: isolation is judged where the move starts. A unit in its LOC moving into an enemy Area away from any
    // French Area was refused as isolated (Mark's game, 4 Dec 2026: "could not pass")
    {
      final ClassLoader cl = engine.getClass().getClassLoader();
      final Class<?> game = cl.loadClass("waterloo200.Game"), blk = cl.loadClass("waterloo200.Game$Block");
      final Class<?> data = cl.loadClass("waterloo200.Data"), eng = cl.loadClass("waterloo200.Engine");
      final java.util.Map<?, ?> areas = (java.util.Map<?, ?>) data.getField("AREAS").get(null);
      final Object der = game.getMethod("byId", String.class).invoke(null, "France-002");
      final Object here = blk.getMethod("area").invoke(der);
      final Method mc = eng.getDeclaredMethod("movementChecks", blk, here.getClass(), here.getClass(), java.util.Map.class);
      mc.setAccessible(true);
      final java.lang.reflect.Field fired = eng.getDeclaredField("FIRED");
      fired.setAccessible(true);
      final java.util.List<?> f = (java.util.List<?>) fired.get(null);
      f.clear();
      final GamePiece p = id("France-002");
      final java.awt.Point was = p.getPosition();
      final Map m = p.getMap();
      put(p, (String) areas.get("11").getClass().getField("title").get(areas.get("11")), 0);                                             // deep in British ground: no French Area next to it
      mc.invoke(engine, der, here, areas.get("11"), new java.util.HashMap<String, String>());
      expect("isolation: judged where the move starts, not where it ends", f.toString().contains("isolated"), false);
      f.clear();
      m.placeOrMerge(p, was);
      expect("isolation: d'Erlon back", blk.getMethod("area").invoke(game.getMethod("byId", String.class).invoke(null, "France-002")), here);
    }
    moves();

    // a move too far for an infantry: from Area 72 to Area 44 (and an engagement beyond the one allowed)
    GamePiece inf72 = null;
    for (GamePiece p : Check.blocks()) {
      final Object b = p.getProperty("BlockId");    // not one of the blocks used in the battle below
      if ("Main Map: Area 72".equals(area(p)) && inf72 == null && !"France-006".equals(b) && !"France-007".equals(b)) inf72 = p;
    }
    if (inf72 == null) {
      // deployment is random: if Area 72 drew only the battle's blocks, put a French infantry block there
      for (GamePiece p : Check.blocks()) {
        final Object b = p.getProperty("BlockId");
        if (inf72 == null && "French".equals(p.getProperty("Faction")) && "INF".equals(p.getProperty("UnitType"))
            && area(p).startsWith("Main Map: Area") && !"France-006".equals(b) && !"France-007".equals(b)) inf72 = p;
      }
      put(inf72, "Area 72", 0);
    }
    log = move(inf72, "44");
    logged("MP check", log, "Rules check (6.2.2)");
    expect("phase reset offered once units move", barLabels().contains("Back to the start of this phase (keep the Leaders activated)"), true);
    expect("impulse reset offered too", barLabels().contains("Back to the start of this Impulse"), true);
    // once units have moved, the Activation Phase is over: no Leader is offered (6.2.1, 6.2.2)
    for (GamePiece p : Check.blocks()) {
      if ("French".equals(p.getProperty("Faction")) && "TL".equals(p.getProperty("UnitType")) && !"France-002".equals(p.getProperty("BlockId"))
          && area(p).startsWith("Main Map: Area") && Boolean.TRUE.equals(p.getProperty("ObscuredToOthers"))) {
        VASSAL.counters.KeyBuffer.getBuffer().add(p);
        expect("reveal: no Leader offered after movement began", barLabels().toString().contains("Reveal"), false);
        VASSAL.counters.KeyBuffer.getBuffer().clear();
        break;
      }
    }
    expect("the move is made all the same", area(inf72), "Main Map: Area 44 (Papelotte)");
    logged("beginner help: the battle due", barHelp(), "battles due: Area 44 (Papelotte)");
    sideBySide("after a move into a held Area");

    // a battle in Area 57: Charlet and Bourgeois against Somerset, with d'Erlon and the I Corps Artillery next door
    put(id("France-006"), "Area 57", -30);
    put(id("France-007"), "Area 57", -30);
    put(id("British-004"), "Area 57", 60);
    // the Stacking Limit (1.3, 6.2.2): with the rules enforced, a move may not leave an Area over it (move a unit out
    // first); a stack left over it by hand is shown on the bar, and never stops the game later (Mark, 3-4 Dec 2026)
    {
      final java.util.Map<GamePiece, java.awt.Point> back = new java.util.LinkedHashMap<>();
      int n = 0;
      for (GamePiece p : Check.blocks()) if ("Main Map: Area 57".equals(area(p)) && "French".equals(p.getProperty("Faction"))) n++;
      GamePiece fifth = null;
      for (GamePiece p : Check.blocks()) {
        final Object b = p.getProperty("BlockId");
        if ("French".equals(p.getProperty("Faction")) && "INF".equals(p.getProperty("UnitType")) && area(p).startsWith("Main Map: Area")
            && !"Main Map: Area 57".equals(area(p)) && p != inf72 && !"France-006".equals(b) && !"France-007".equals(b)) {
          back.put(p, new java.awt.Point(p.getPosition()));
          if (n < 4) { put(p, "Area 57", 0); n++; }
          else { fifth = p; break; }
        }
      }
      final String mode = prop("Mode");
      act("mode", "Enforced");
      final String was = area(fifth);
      move(fifth, "57");
      expect("over the Stacking Limit: the move refused", area(fifth), was);
      logged("over the Stacking Limit: the reason in the bar", (String) bar("refused"), "Area 57 would hold 5 French units, over its Stacking Limit of 4 per Side: move a unit out of it first. (1.3)");
      act("mode", mode);
      put(fifth, "Area 57", 0);
      logged("over the Stacking Limit: the bar says so", barPrompt(), "Over the Stacking Limit: Area 57 (5 units, limit 4)");
      for (java.util.Map.Entry<GamePiece, java.awt.Point> e : back.entrySet()) Check.mapNamed("Main Map").placeOrMerge(e.getKey(), e.getValue());
      expect("over the Stacking Limit: nothing on the bar once put right", (barPrompt()).contains("Stacking Limit"), false);
    }
    // fought step by step, as a player's Resolve a Battle does (Mark, 4 Dec 2026): the Showdown reveals both sides, the
    // loser then the winner takes his hits, the attacker ends it
    log = act("showdown", "57", "France-003");
    expect("showdown: the defender revealed", id("British-004").getProperty("ObscuredToOthers"), false);
    expect("showdown: the attacker revealed", id("France-006").getProperty("ObscuredToOthers"), false);
    logged("showdown: the bar says so", barPrompt(), "every block in the Area is revealed. The British take 9 hits");
    expect("showdown: no losses yet", area(id("British-004")), "Main Map: Area 57");
    expect("showdown: the Impulse cannot end now", act("endImpulse").contains("Rules check (6.2.3)"), true);
    Check.side("Allies");
    expect("showdown: the loser chooses his hits", barLabels().contains("Choose which units take the hits (9)..."), true);
    Check.side("French");
    logged("showdown: the winner waits", barPrompt(), "Waiting for the Allies");
    {
      final ClassLoader cl = engine.getClass().getClassLoader();
      final Method sum = cl.loadClass("waterloo200.Engine").getDeclaredMethod("battleSummary"), took = cl.loadClass("waterloo200.Engine").getDeclaredMethod("loserTook");
      sum.setAccessible(true); took.setAccessible(true);
      logged("losses dialog: the result", (String) sum.invoke(null), "Final Result +11: the French win (Brilliant Victory).\nThe British take 9 first (6.2.3.1.7), then the French take 1.");
      expect("losses dialog: the loser sees no choice of the winner's", (String) took.invoke(null), "");
      log += act("losses");
      logged("losses dialog: the winner sees what the loser took", (String) took.invoke(null), "The British took 9 hits: Somerset is eliminated.");
    }
    expect("losses: Somerset gone before the French take theirs", area(id("British-004")), "Main Map: British Morale 10");
    expect("losses: the winner's turn", barLabels().contains("Choose which units take the hits (1)..."), true);
    {
      // the winner may put his 1 hit on either of his two Strength 4 units (6.2.3.1.7)
      final ClassLoader cl = engine.getClass().getClassLoader();
      final Method bo = cl.loadClass("waterloo200.Engine").getDeclaredMethod("battleOn");
      bo.setAccessible(true);
      final Object bt = bo.invoke(null);
      final Class<?> bc = cl.loadClass("waterloo200.Battle");
      final Object units = bc.getMethod("units", boolean.class).invoke(bt, false);
      final java.util.Map<?, ?> ways = (java.util.Map<?, ?>) bc.getMethod("choices", java.util.List.class, int.class, int.class).invoke(null, units, 1, 30);
      expect("losses: the winner has a choice", ways.size(), 2);
      expect("losses: the default first", ways.keySet().iterator().next(), "Charlet absorbs 1 hit without loss");      // hits are not spread so that nobody is reduced: two units needing 2 hits each, 2 hits (Mark's question, 4 Dec 2026)
      {
        final Class<?> game = cl.loadClass("waterloo200.Game"), blk = cl.loadClass("waterloo200.Game$Block");
        final java.util.List<Object> two = new java.util.ArrayList<>();
        for (Object b : (java.util.List<?>) game.getMethod("blocks").invoke(null)) {
          final Object u = blk.getField("u").get(b);
          final int st = (Integer) blk.getMethod("step").invoke(b);
          final int str = ((int[]) u.getClass().getField("strength").get(u))[st];
          if (((int[]) u.getClass().getField("hits").get(u))[st] != 2 || two.size() >= 2) continue;
          if (two.isEmpty()) { two.add(b); continue; }
          final Object u0 = blk.getField("u").get(two.get(0));
          if (((int[]) u0.getClass().getField("strength").get(u0))[(Integer) blk.getMethod("step").invoke(two.get(0))] == str) two.add(b);
        }
        final Method play = bc.getMethod("play", java.util.List.class, java.util.List.class);
        final String a = (String) blk.getField("u").get(two.get(0)).getClass().getField("id").get(blk.getField("u").get(two.get(0)));
        final String b2 = (String) blk.getField("u").get(two.get(1)).getClass().getField("id").get(blk.getField("u").get(two.get(1)));
        expect("losses: 2 hits on one white-dot unit reduce it", play.invoke(null, two, java.util.Arrays.asList(a, a)) != null, true);
        expect("losses: 1 hit on each of two white-dot units is refused", play.invoke(null, two, java.util.Arrays.asList(a, b2)), null);
      }
      // the dialog's text reports its wrapped height, so the dialog packs to fit and its buttons show (Mark, 4 Dec 2026)
      final Method wr = cl.loadClass("waterloo200.Bar").getDeclaredMethod("wrapped", String.class, int.class);
      wr.setAccessible(true);
      final String one = "Final Result +13: the French win.";
      final int h1 = ((java.awt.Component) wr.invoke(null, one, 460)).getPreferredSize().height;
      final int h6 = ((java.awt.Component) wr.invoke(null, String.join(" ", java.util.Collections.nCopies(30, one)) + "\n\nChoose:", 460)).getPreferredSize().height;
      expect("losses dialog: long text is measured at its wrapped height", h6 > 5 * h1, true);
      final Method t = cl.loadClass("waterloo200.Tr").getMethod("t", String.class, Object[].class);
      expect("losses dialog: 1 hit, not 1 hits", String.valueOf(t.invoke(null, "dlg.hits.ask1", new Object[] {"French", 1})).startsWith("The French take 1 hit."), true);
      // the blocks taking the hits are shown as they stand (Mark, 4 Dec 2026): a picture of the block, not blank wood
      final Class<?> blk = cl.loadClass("waterloo200.Game$Block");
      final Object der = cl.loadClass("waterloo200.Game").getMethod("byId", String.class).invoke(null, "France-002");
      final Method icon = cl.loadClass("waterloo200.Bar").getDeclaredMethod("blockIcon", blk, int.class);
      icon.setAccessible(true);
      final java.awt.image.BufferedImage im = (java.awt.image.BufferedImage) ((javax.swing.ImageIcon) icon.invoke(null, der, 56)).getImage();
      final java.util.Set<Integer> colours = new java.util.HashSet<>();
      for (int x = 0; x < im.getWidth(); x += 2) for (int y = 0; y < im.getHeight(); y += 2) colours.add(im.getRGB(x, y));
      expect("losses dialog: a block's picture is drawn", im.getWidth() == 56 && colours.size() > 8, true);
      javax.imageio.ImageIO.write(im, "png", new java.io.File("out/losses-block.png"));   // to look at
      // outcomes alike on the board are one choice; one result alone is taken at once (Mark, 4 Dec 2026)
      {
        final java.util.List<Object> two = new java.util.ArrayList<>();
        two.add(cl.loadClass("waterloo200.Game").getMethod("byId", String.class).invoke(null, "France-006"));
        two.add(cl.loadClass("waterloo200.Game").getMethod("byId", String.class).invoke(null, "France-007"));
        final Method ch = cl.loadClass("waterloo200.Battle").getMethod("choices", java.util.List.class, int.class, int.class);
        final Method di = cl.loadClass("waterloo200.Bar").getDeclaredMethod("distinct", java.util.List.class, java.util.LinkedHashMap.class);
        di.setAccessible(true);
        final java.util.Map<?, ?> w1 = (java.util.Map<?, ?>) ch.invoke(null, two, 1, 30);
        System.out.println("  one hit on two like units: " + w1.keySet());
        expect("losses: one hit absorbed by either of two like units is one choice", ((java.util.Map<?, ?>) di.invoke(null, two, w1)).size(), 1);
        final java.util.Map<?, ?> w3 = (java.util.Map<?, ?>) ch.invoke(null, two, 3, 30);
        System.out.println("  three hits: " + w3.keySet() + " -> " + ((java.util.Map<?, ?>) di.invoke(null, two, w3)).keySet());
        expect("losses: different results stay choices", ((java.util.Map<?, ?>) di.invoke(null, two, w3)).size() <= w3.size(), true);
      }
      expect("losses dialog: what each block takes, in words", String.valueOf(t.invoke(null, "dlg.hits.steps", new Object[] {2})), "loses 2 steps");
    }
    log += act("losses");
    expect("the Battle is over once both sides took their losses", prop("BattleOn"), "");
    expect("losses: no separate End the Battle step", barLabels().contains("End the Battle"), false);
    logged("battle", log, "Battle in Area 57: the French attack the British");
    logged("battle", log, "Offensive Fire 15: units 8 (Charlet 4, Bourgeois 4); Tactical Leaders 4 (d'Erlon 4); committed Artillery 3");
    logged("battle", log, "Defensive Fire 4: units 4 (Somerset 4); Terrain Bonus 0");
    logged("battle", log, "Final Result +11: the French win (Brilliant Victory)");
    logged("battle", log, "The British take 9 hits: Somerset is eliminated");
    logged("battle", log, "The French take 1 hit: Charlet absorbs 1 hit without loss");
    logged("battle", log, "I Corps Artillery fired into the Area and loses a step");
    expect("Somerset on the British Morale track", area(id("British-004")), "Main Map: British Morale 10");
    expect("Somerset face up", id("British-004").getProperty("ObscuredToOthers"), false);
    expect("committed artillery reduced", id("France-003").getProperty("Step_Facing"), 4);
    // one round only (6.2.3.1.10): Area 57 is no longer offered for a Battle this Impulse
    final Method ba = engine.getClass().getDeclaredMethod("battleAreas");
    ba.setAccessible(true);
    expect("one round: Area 57 not offered again", ((java.util.List<?>) ba.invoke(null)).contains("57"), false);

    // the Area mouse-over panel (Overlay.describe): what it says of Area 57 after the battle, and of some specials
    final String a57 = describe("57");
    expect("mouse-over: title", a57.startsWith("Area 57"), true);
    logged("mouse-over: terrain", a57, " MP to enter (1.2)");
    logged("mouse-over: stacking", a57, "per side (1.3)");
    logged("mouse-over: battle fought", a57, "A battle has been fought here this Impulse");
    logged("mouse-over: units", a57, "Units: 2 French");
    logged("mouse-over: neighbours", a57, "Next to Areas ");
    logged("mouse-over: Black Area", describe("50"), "Black Area: Prussian deployment");
    logged("mouse-over: Chemin Creux", describe("38"), "Chemin Creux: ");
    logged("mouse-over: General HQ", describe("100"), "General HQ Area of Napoleon (6.4)");
    logged("mouse-over: Brunswick", describe("13"), "Brunswick: ");
    logged("mouse-over: Victory Area", describe("3"), "Victory Area (1.6)");

    views();
    pointer();
    disc();
    zoom();

    // rules enforced: no step lost or block eliminated by hand (3.5, 3.6; Mark's game, 3 Dec 2026)
    final GamePiece bruno = id("France-004");
    if (!area(bruno).startsWith("Main Map: Area")) put(bruno, "Area 72", 0);   // deployment is random: on the board
    final Object brunoStep = bruno.getProperty("Step_Facing");
    final String mode = prop("Mode");
    act("mode", "Enforced");
    key(bruno, KeyEvent.VK_R);
    expect("rules enforced: no step lost by hand", bruno.getProperty("Step_Facing"), brunoStep);
    key(bruno, KeyEvent.VK_E);
    expect("rules enforced: no block eliminated by hand", area(bruno).startsWith("Main Map: French Morale"), false);
    logged("rules enforced: the reason in the bar", (String) bar("refused"), "switch to free play");
    // in free play: a step lost at minimum strength eliminates (3.6)
    act("mode", "Free");
    key(bruno, KeyEvent.VK_R);
    log = key(bruno, KeyEvent.VK_R);
    act("mode", mode);
    logged("elimination at minimum", log, "Bruno is eliminated in Area");
    expect("Bruno on the French Morale track", area(bruno), "Main Map: French Morale 10");
    final Method lying = Check.mapNamed("Main Map").getClass().getMethod("lying", GamePiece.class);
    expect("an eliminated block lies flat in the standing views", lying.invoke(null, bruno), true);
    expect("a block in an Area stands", lying.invoke(null, id("France-002")), false);
    expect("the Turn Track marker is a yellow cube", turnMarker().getProperty("Unit"), "TurnMarker");
    expect("the Turn Track cube is a cube", turnMarker().getShape().getBounds().width, turnMarker().getShape().getBounds().height);

    // ---- end of the Impulse: the unfought engagement and Deactivation (6.2.4)
    log = act("endImpulse");
    logged("mandatory battle", log, "a Battle is mandatory in the newly contested Area 44");
    logged("deactivation", log, "d'Erlon loses a step and is concealed");
    expect("d'Erlon reduced", id("France-002").getProperty("Step_Facing"), 4);
    expect("d'Erlon concealed", id("France-002").getProperty("ObscuredToOthers"), true);

    // ---- two passes, reorganization (6.3, 6.4)
    final int britishPool = poolSize("British");
    Check.side("Allies");
    logged("Allied pass", act("impulse", "Pass"), "Turn 1: the Allies play a Pass");
    {
      // a move taken back before any Battle (Mark, 4 Dec 2026: "ability to back and reset the current phase")
      final ClassLoader cl = engine.getClass().getClassLoader();
      final java.util.Map<?, ?> areas = (java.util.Map<?, ?>) cl.loadClass("waterloo200.Data").getField("AREAS").get(null);
      GamePiece mover = null; String to = null, from = null;
      for (GamePiece p : Check.blocks()) {
        if (mover != null || !"British".equals(p.getProperty("Faction")) || !"INF".equals(p.getProperty("UnitType"))) continue;
        final String at = area(p).replaceFirst("^Main Map: Area (\\w+).*$", "$1");
        final Object a = areas.get(at);
        if (a == null) continue;
        for (Object n : (java.util.List<?>) a.getClass().getField("adj").get(a)) {
          final Object na = areas.get(n.toString());
          if (na != null && "B".equals(String.valueOf(na.getClass().getField("start").get(na))) && to == null) { to = n.toString(); }
        }
        if (to != null) { mover = p; from = area(p); }
      }
      move(mover, to);
      expect("reset: the unit moved", area(mover).equals(from), false);
      // the MP spent add up from move to move (6.2.2; Mark, 4 Dec 2026: "decrement available moves left")
      {
        final java.util.Set<String> been = new java.util.HashSet<>(java.util.Arrays.asList(from, area(mover)));
        boolean caught = false;
        for (int i = 0; i < 8 && !caught; i++) {
          final String at = area(mover).replaceFirst("^Main Map: Area (\\w+).*$", "$1");
          final Object a = areas.get(at);
          String next = null;
          for (Object n : (java.util.List<?>) a.getClass().getField("adj").get(a)) {
            final Object na = areas.get(n.toString());
            if (next == null && na != null && "B".equals(String.valueOf(na.getClass().getField("start").get(na)))
                && !been.contains("Main Map: " + na.getClass().getField("title").get(na))) next = n.toString();
          }
          if (next == null) break;
          final String l = move(mover, next);
          been.add(area(mover));
          caught = l.contains("already spent this Impulse") || String.valueOf(bar("refused")).contains("already spent this Impulse");
        }
        expect("MP spent add up over several moves", caught, true);
      }
      expect("reset: offered on the bar", barLabels().contains("Back to the start of this Impulse"), true);
      logged("reset: logged", act("reset"), "The Allies take back their moves and activations");
      expect("reset: back where it started", area(mover), from);
      expect("reset: nothing moved now", prop("Moved"), "");
      // a Leader moved as the one unit of a Pass is not activated: he has his full MP (6.2.2 A, 3.9.1; the review)
      final Class<?> blk = cl.loadClass("waterloo200.Game$Block");
      final Method acting = engine.getClass().getDeclaredMethod("activating", blk);
      acting.setAccessible(true);
      final Object wel = cl.loadClass("waterloo200.Game").getMethod("block", GamePiece.class).invoke(null, Check.block("Wellington"));
      expect("a Leader in a Pass keeps no MP back for a reveal", acting.invoke(null, wel), false);
      // a Line of Communication may run through Areas the allied army controls (6.4.1, 2.0; the review)
      final Class<?> game = cl.loadClass("waterloo200.Game"), areaC = cl.loadClass("waterloo200.Data$Area");
      final Method reach = game.getMethod("reach", areaC, char.class, int.class, java.util.Map.class, java.util.Map.class);
      Object x = null, y = null, z = null;
      for (Object a : areas.values()) {
        if (z != null) break;
        for (Object n : (java.util.List<?>) a.getClass().getField("adj").get(a)) {
          final Object b2 = areas.get(n.toString());
          if (b2 == null || z != null) continue;
          for (Object n2 : (java.util.List<?>) b2.getClass().getField("adj").get(b2)) {
            final Object c2 = areas.get(n2.toString());
            if (c2 == null || c2 == a || ((java.util.List<?>) a.getClass().getField("adj").get(a)).contains(n2)) continue;
            x = a; y = b2; z = c2; break;
          }
        }
      }
      final java.util.Map<String, Character> st = new java.util.HashMap<>();
      for (Object k : areas.keySet()) st.put(k.toString(), 'F');
      final String xi = (String) areaC.getField("id").get(x), yi = (String) areaC.getField("id").get(y), zi = (String) areaC.getField("id").get(z);
      st.put(xi, 'B'); st.put(yi, 'P'); st.put(zi, 'B');
      final java.util.Map<String, java.util.List<?>> none = new java.util.HashMap<>();
      expect("LOC: the British trace through a Prussian Area", ((java.util.Map<?, ?>) reach.invoke(null, x, 'B', -1, none, st)).containsKey(zi), true);
      st.put(yi, 'F');
      expect("LOC: never through a French Area", ((java.util.Map<?, ?>) reach.invoke(null, x, 'B', -1, none, st)).containsKey(zi), false);
    }
    Check.side("French");
    act("impulse", "Pass");
    log = act("endImpulse");
    logged("two passes", log, "Two consecutive passes: the Reorganization Phase");
    Check.side("Allies");
    log = act("reorganize", "British");
    logged("Wellington reorganizes", log, "Wellington is activated in Area 3 (Mont St. Jean) (Strategic Value 4)");
    logged("British reinforcements", log, "4 British Reinforcements drawn at random");
    int seen = 0;
    for (String bid : prop("Arriving").split(",")) if (!bid.isEmpty() && !id(bid).getName().contains("in the Reserve Pool")) seen++;
    expect("drawn reinforcements: the pool mask is off", seen, 4);
    expect("Wellington reduced", Check.block("Wellington").getProperty("Step_Facing"), 4);
    // the Allies may stop placing: the rest go back to the pool. One put back by hand no longer holds the turn (Mark's
    // game, 5 Dec 2026: the Allies kept the turn with nothing to do, and the French bot never reorganized)
    {
      final ClassLoader cl = engine.getClass().getClassLoader();
      final Class<?> eng = cl.loadClass("waterloo200.Engine"), bar = cl.loadClass("waterloo200.Bar");
      final Method wa = eng.getDeclaredMethod("waitingArrivals");
      wa.setAccessible(true);
      final Method actor = bar.getDeclaredMethod("actor");
      actor.setAccessible(true);
      expect("arrivals: 4 waiting", ((java.util.List<?>) wa.invoke(null)).size(), 4);
      final Object one = ((java.util.List<?>) wa.invoke(null)).get(0);
      final Method tp = cl.loadClass("waterloo200.Ops").getMethod("toPool", one.getClass());
      tp.invoke(null, one);
      expect("arrivals: one put back by hand is not waiting", ((java.util.List<?>) wa.invoke(null)).size(), 3);
      expect("arrivals: the Allies still placing", actor.invoke(null), "Allies");
      Check.side("Allies");
      expect("arrivals: done placing offered", barLabels().contains("Done placing Reinforcements: the other 3 go back to the Reserve Pool"), true);
      final Method press = bar.getDeclaredMethod("press", String.class);
      press.setAccessible(true);
      press.invoke(null, "Done placing Reinforcements: the other 3 go back to the Reserve Pool");
      expect("arrivals: none waiting", ((java.util.List<?>) wa.invoke(null)).size(), 0);
      expect("arrivals: the French to reorganize", actor.invoke(null), "French");
    }
    Check.side("French");
    // an eliminated Leader, on the Morale track (on the map, in no Area), is never restored (Mark's game, 4 Dec 2026)
    {
      final GamePiece mil = id("France-002");   // d'Erlon, reduced: restored below
      final java.awt.Point was = mil.getPosition();
      final VASSAL.build.module.Map mm = mil.getMap();
      mm.placeOrMerge(mil, id("France-004").getPosition());
      expect("eliminated Leader: on the Morale track", area(mil).startsWith("Main Map: French Morale"), true);
      final Method rs = engine.getClass().getClassLoader().loadClass("waterloo200.Engine").getDeclaredMethod("restorable", String.class);
      rs.setAccessible(true);
      boolean in = false;
      for (Object o : (java.util.List<?>) rs.invoke(null, "French")) if (String.valueOf(o.getClass().getField("u").get(o).getClass().getField("id").get(o.getClass().getField("u").get(o))).equals("France-002")) in = true;
      expect("eliminated Leader: not restored", in, false);
      mm.placeOrMerge(mil, was);
    }
    // the player shares out the steps (Mark, 4 Dec 2026): here the one to d'Erlon
    log = act("reorganize", "French", "France-002");
    logged("d'Erlon restored", log, "Tactical Leaders restored: d'Erlon");
    expect("d'Erlon back to full strength", id("France-002").getProperty("Step_Facing"), 1);
    log = act("endTurn");
    logged("unplaced reinforcements", log, "4 Reinforcements were not placed and go back to the Reserve Pool");
    logged("turn 2", log, "Turn 2 (13:00 to 15:00) begins");
    expect("Turn Marker", area(Check.mapNamed("Main Map").getAllPieces().length > 0 ? turnMarker() : null),
           "Main Map: Turn 2 (13:00 to 15:00)");
    expect("British Reserve Pool again", poolSize("British"), britishPool);

    // ---- on to turn 3: the Prussians arrive (5.1)
    act("impulse", "Pass"); act("impulse", "Pass"); act("endImpulse");
    log = act("endTurn");
    logged("Prussian arrivals", log, "Prussian Scheduled Arrivals (5.1): 5 units of IV Corps (red) arrive in Area 50 (Bois de Paris)");
    expect("Blücher in the Bois de Paris", area(Check.block("Blücher")), "Main Map: Area 50 (Bois de Paris)");
    expect("Prussian Reserve Pool", poolSize("Prussian"), 5);

    // a block dropped by hand onto another goes beside it, not on top (Mark, 3 Dec 2026)
    GamePiece x = null, y = null;
    final java.util.Map<String, Integer> count = new java.util.HashMap<>();
    for (GamePiece p : Check.blocks()) count.merge(area(p), 1, Integer::sum);
    for (GamePiece p : Check.blocks()) {
      if (!"French".equals(p.getProperty("Faction")) || !area(p).startsWith("Main Map: Area")) continue;
      if (x == null) x = p;
      else if (y == null && !area(p).equals(area(x)) && count.get(area(p)) == 1) y = p;   // room beside it
    }
    final Map mm = Check.mapNamed("Main Map");
    final VASSAL.build.module.map.PieceMover mover = mm.getComponentsOf(VASSAL.build.module.map.PieceMover.class).get(0);
    VASSAL.counters.DragBuffer.getBuffer().clear();
    VASSAL.counters.DragBuffer.getBuffer().add(x);
    chat(mover.movePieces(mm, new java.awt.Point(y.getPosition())), new StringBuilder());
    VASSAL.counters.DragBuffer.getBuffer().clear();
    expect("dropped on a block: in that block's Area", area(x), area(y));
    expect("dropped on a block: beside it, not on it", x.getPosition().distance(y.getPosition()) >= 60, true);
    expect("dropped on a block: not stacked", !(x.getParent() instanceof VASSAL.counters.Stack)
           || ((VASSAL.counters.Stack) x.getParent()).getPieceCount() == 1, true);

    // ---- Sudden Death: Napoleon killed
    log = key(Check.block("Napoleon"), KeyEvent.VK_E);
    logged("sudden death", log, "Sudden Death: Napoleon is killed. Decisive Victory for the Allies.");
    expect("game over", prop("Phase"), "Over");
  }

  /** The mouse-over panel's lines for an Area, joined by newlines. */
  @SuppressWarnings("unchecked")
  /**
   * The three views of the main map (Flat, Standing perspective, Standing isometric): each can be chosen during the
   * game; map points survive the round trip to the window and back; a click on a standing block finds that block,
   * even on its upper part, which stands over the board behind it; far blocks are smaller in perspective only; the
   * camera height changes the picture; every view draws. With -Dw200.pictures=DIR, a picture of each view.
   */
  static void views() throws Exception {
    // no zoom buttons in the map's toolbar: the map's own buttons zoom (Mark, 4 Dec 2026)
    {
      final java.util.List<String> texts = new java.util.ArrayList<>();
      for (java.awt.Component c : Check.mapNamed("Main Map").getToolBar().getComponents()) {
        if (c instanceof javax.swing.AbstractButton) texts.add(((javax.swing.AbstractButton) c).getText());
      }
      expect("toolbar: no zoom buttons", texts.contains("Zoom") || texts.contains("+") || texts.contains("-"), false);
      expect("toolbar: Save image kept", texts.contains("Save image"), true);
    }
    final Map m = Check.mapNamed("Main Map");
    expect("main map draws the views", m.getClass().getName(), "waterloo200.W200Map");
    final Class<?> view = engine.getClass().getClassLoader().loadClass("waterloo200.View");
    final Method set = view.getMethod("set", String.class, Object.class);
    final Method boardPoint = m.getClass().getMethod("boardPoint", java.awt.Point.class);
    final Method scaleAt = m.getClass().getMethod("scaleAt", java.awt.Point.class);
    final String[] names = (String[]) view.getField("VIEWS").get(null);
    expect("three views", names.length, 3);
    set.invoke(null, "W200_Elevation", 45.0);
    act("view", names[0]);   // the saved prefs may hold another view (the iMac did): measure Flat from Flat
    final GamePiece som = id("France-002");   // a block standing in an Area (Somerset, eliminated above, lies flat)
    final java.awt.Rectangle face = som.getShape().getBounds();
    final java.awt.Dimension flat = m.getPreferredSize();
    final java.awt.Point near = new java.awt.Point(2500, 3300), far = new java.awt.Point(2500, 300);
    for (int i = 0; i < names.length; i++) {
      act("view", names[i]);
      expect("view " + names[i] + " chosen", view.getMethod("mode").invoke(null), i);
      for (java.awt.Point p : new java.awt.Point[] {near, far, new java.awt.Point(300, 200), new java.awt.Point(4800, 3400)}) {
        final java.awt.Point back = (java.awt.Point) boardPoint.invoke(m, m.mapToComponent(p));
        expect(names[i] + ": map point back from the window", Math.abs(back.x - p.x) <= 3 && Math.abs(back.y - p.y) <= 3, true);
      }
      final java.awt.Point pos = som.getPosition();
      final java.awt.Point c = m.mapToComponent(pos);
      final double k = (Double) scaleAt.invoke(m, pos) * m.getZoom();
      // a click a third of the way up the block's face
      final java.awt.Point up = new java.awt.Point(c.x, c.y - (int) Math.round(face.height / 3.0 * k));
      final GamePiece hit = m.findPiece(m.componentToMap(up), VASSAL.counters.PieceFinder.PIECE_IN_STACK);
      expect(names[i] + ": a click on the upper part of a block finds it", hit != null && "France-002".equals(hit.getProperty("BlockId")), true);
      // Somerset, eliminated, lies flat on the British Morale track: a click on it finds it where it lies
      final GamePiece dead = id("British-004");
      final GamePiece hd = m.findPiece(m.componentToMap(m.mapToComponent(dead.getPosition())), VASSAL.counters.PieceFinder.PIECE_IN_STACK);
      expect(names[i] + ": a click on a block lying on a track finds it", hd != null && "British-004".equals(hd.getProperty("BlockId")), true);
      // the Prussians waiting in the strip lie in a pile per corps, shown as its top block: a click on it finds the pile
      if (i > 0) {
        final GamePiece zi = Check.block("Zieten");
        final GamePiece pile = zi.getParent() != null ? zi.getParent() : zi;
        final int n2 = pile instanceof VASSAL.counters.Stack ? ((VASSAL.counters.Stack) pile).getPieceCount() : 1;
        final java.awt.Point pc = m.mapToComponent(pile.getPosition());
        final double lift = 8 * 82 / 16.0 * Math.cos(Math.toRadians(45)) * m.getZoom() * (Double) scaleAt.invoke(m, pile.getPosition());
        // the pile is drawn as its top block with the number in it (Mark, v0.10.0: "concisely")
        final java.awt.Point topAt = new java.awt.Point(pc.x, pc.y - (int) Math.round(lift));
        final GamePiece hp = m.findPiece(m.componentToMap(topAt), VASSAL.counters.PieceFinder.PIECE_IN_STACK);
        expect(names[i] + ": a click on the top of the Prussians' pile finds it (" + n2 + " blocks)",
               hp != null && "Prussian".equals(hp.getProperty("Faction")), true);
      }
      final double kn = (Double) scaleAt.invoke(m, near), kf = (Double) scaleAt.invoke(m, far);
      if (i == 0) expect("Flat: the ordinary map size", m.getPreferredSize(), flat);
      if (i == 1) expect("perspective: the near side bigger than the far side", kn > kf * 1.1, true);
      if (i == 2) expect("isometric: every piece the same size", Math.abs(kn - kf) < 1e-9, true);
      if (i > 0) expect(names[i] + ": the board foreshortened", m.getPreferredSize().height < flat.height, true);
      {
        // the map shows below the prompt bar, which lies across the top of the window, in every view
        final Method bh = engine.getClass().getClassLoader().loadClass("waterloo200.Bar").getDeclaredMethod("height", Map.class);
        bh.setAccessible(true);
        final int barH = (Integer) bh.invoke(null, m);
        final javax.swing.JViewport vp = (javax.swing.JViewport) javax.swing.SwingUtilities.getAncestorOfClass(javax.swing.JViewport.class, m.getView());
        m.getLayeredPane().validate();   // Swing lays the window out again after the bar's last change
        final int top = javax.swing.SwingUtilities.convertPoint(vp, 0, 0, m.getLayeredPane()).y;
        System.out.println(names[i] + ": bar " + barH + " px, map from " + top);
        expect(names[i] + ": the map starts below the bar", barH > 0 && top >= barH, true);
      }
      final java.awt.image.BufferedImage img = picture(m, i);
      if (i > 0) expect(names[i] + ": the board is drawn", img.getRGB(img.getWidth() / 2, img.getHeight() / 2) != 0xffffffff, true);
    }
    // seen from the Allied (north) side: the board turned half round in every view (Mark, v0.5.1)
    final String[] sides = (String[]) view.getField("SIDES").get(null);
    expect("the French side by default for a solitaire player", view.getMethod("turned").invoke(null), false);
    set.invoke(null, "W200_SeenFrom", sides[2]);
    for (int i = 0; i < names.length; i++) {
      act("view", names[i]);
      final String n = names[i] + " from the Allied side";
      expect(n + ": turned", view.getMethod("turned").invoke(null), true);
      for (java.awt.Point p : new java.awt.Point[] {near, far, new java.awt.Point(300, 200), new java.awt.Point(4800, 3400)}) {
        final java.awt.Point back = (java.awt.Point) boardPoint.invoke(m, m.mapToComponent(p));
        expect(n + ": map point back from the window", Math.abs(back.x - p.x) <= 3 && Math.abs(back.y - p.y) <= 3, true);
      }
      expect(n + ": the north edge nearest the player", m.mapToComponent(far).y > m.mapToComponent(near).y, true);
      expect(n + ": west on the right", m.mapToComponent(new java.awt.Point(300, 1800)).x > m.mapToComponent(new java.awt.Point(4800, 1800)).x, true);
      final java.awt.Point pos = som.getPosition();
      final java.awt.Point c = m.mapToComponent(pos);
      final double k = (Double) scaleAt.invoke(m, pos) * m.getZoom();
      final java.awt.Point up = new java.awt.Point(c.x, c.y - (int) Math.round(face.height / 3.0 * k));
      final GamePiece hit = m.findPiece(m.componentToMap(up), VASSAL.counters.PieceFinder.PIECE_IN_STACK);
      expect(n + ": a click on the upper part of a block finds it", hit != null && "France-002".equals(hit.getProperty("BlockId")), true);
      final GamePiece dead = id("British-004");
      final GamePiece hd = m.findPiece(m.componentToMap(m.mapToComponent(dead.getPosition())), VASSAL.counters.PieceFinder.PIECE_IN_STACK);
      expect(n + ": a click on a block lying on a track finds it", hd != null && "British-004".equals(hd.getProperty("BlockId")), true);
      if (i == 0) expect(n + ": the ordinary map size", m.getPreferredSize(), flat);
      final java.awt.image.BufferedImage img = picture(m, i + 3);
      expect(n + ": the board is drawn", img.getRGB(img.getWidth() / 2, img.getHeight() / 2) != 0xffffffff, true);
    }
    set.invoke(null, "W200_SeenFrom", sides[0]);
    expect("back to the French side", view.getMethod("turned").invoke(null), false);
    // the camera: higher shows more of the board, from 22 to 80 degrees
    act("view", names[1]);
    final int h45 = m.getPreferredSize().height;
    set.invoke(null, "W200_Elevation", 70.0);
    expect("a higher camera shows the board taller", m.getPreferredSize().height > h45, true);
    set.invoke(null, "W200_Elevation", 200.0);
    expect("the camera stops at 80 degrees", view.getMethod("elevation").invoke(null), 80.0);
    set.invoke(null, "W200_Elevation", 45.0);
    act("view", names[0]);
    expect("back to Flat", m.getPreferredSize(), flat);
    // the outline: a little outside the piece
    expect("outline round the block", som.boundingBox().width >= face.width + 4, true);
  }

  /**
   * The pointer (cc-ue-core standards.md, "The pointer"): a place on the board survives the trip to the other player's
   * screen in every view and from either side; the hand comes from the pointing player's own edge of the board as this
   * screen shows it; the place command is sent and read back the same.
   */
  static void pointer() throws Exception {
    final Map m = Check.mapNamed("Main Map");
    final ClassLoader cl = engine.getClass().getClassLoader();
    final Class<?> view = cl.loadClass("waterloo200.View"), link = cl.loadClass("waterloo200.PointerLink");
    final Class<?> ptr = cl.loadClass("waterloo200.Pointer");
    final Method set = view.getMethod("set", String.class, Object.class);
    final String[] names = (String[]) view.getField("VIEWS").get(null), sides = (String[]) view.getField("SIDES").get(null);
    final Object board = ptr.getField("board").get(null);
    expect("pointer: the board is the main map", board != null, true);
    final Method toF = board.getClass().getMethod("toFraction", java.awt.Point.class), fromF = board.getClass().getMethod("fromFraction", double.class, double.class);
    for (Method mm : new Method[] {toF, fromF}) mm.setAccessible(true);
    final java.lang.reflect.Field sf = link.getDeclaredField("SIDES");
    sf.setAccessible(true);
    @SuppressWarnings("unchecked") final java.util.Map<String, String> who = (java.util.Map<String, String>) sf.get(null);
    who.put("Anna", "French");
    who.put("Bob", "British");
    final Method top = link.getDeclaredMethod("fromTop", String.class);
    top.setAccessible(true);
    for (int s = 1; s <= 2; s++) {
      set.invoke(null, "W200_SeenFrom", sides[s]);
      for (int i = 0; i < names.length; i++) {
        act("view", names[i]);
        final String n = "pointer, " + names[i] + ", " + sides[s];
        final java.awt.Point hq = new java.awt.Point(2500, 600);   // a place on the board
        final double[] f = (double[]) toF.invoke(board, m.mapToComponent(hq));
        expect(n + ": the same place on the other screen", Math.abs(m.mapToComponent(hq).x - ((java.awt.Point) fromF.invoke(board, f[0], f[1])).x) <= 2, true);
      }
      expect("pointer, " + sides[s] + ": the French hand from the top", top.invoke(null, "Anna"), s == 2);
      expect("pointer, " + sides[s] + ": the British hand from the top", top.invoke(null, "Bob"), s == 1);
    }
    set.invoke(null, "W200_SeenFrom", sides[0]);
    act("view", names[0]);
    // the command, sent and read back
    final java.lang.reflect.Field inf = link.getDeclaredField("instance");
    inf.setAccessible(true);
    final Object enc = inf.get(null);
    final Method decode = link.getMethod("decode", String.class), encode = link.getMethod("encode", VASSAL.command.Command.class);
    final String wire = "W200PTR\tAnna\tFrench\tB\t0.25\t0.5\ttrue\ttrue\ttrue\tfalse";
    final Object c = decode.invoke(enc, wire);
    expect("pointer: the place read", c != null, true);
    expect("pointer: the place written back the same", encode.invoke(enc, c), wire);
    who.clear();
  }

  /**
   * Ctrl or Cmd + wheel (or two-finger scroll) zooms about the pointer in every view: the board point under the pointer
   * stays under it, and Vassal's own wheel zoom is off the map (Mark, v0.6.0: "trackpad / mouse zoom controls should work").
   */
  static void zoom() throws Exception {
    final Map m = Check.mapNamed("Main Map");
    final javax.swing.JComponent v = (javax.swing.JComponent) m.getView();
    expect("zoom: only the module's wheel handling on the map", v.getMouseWheelListeners().length, 1);
    final ClassLoader cl = engine.getClass().getClassLoader();
    final String[] names = (String[]) cl.loadClass("waterloo200.View").getField("VIEWS").get(null);
    final Method boardPoint = m.getClass().getMethod("boardPoint", java.awt.Point.class);
    final double z0 = m.getZoom();
    for (int i = 0; i < names.length; i++) {
      act("view", names[i]);
      for (int mask : new int[] {java.awt.event.InputEvent.META_DOWN_MASK, java.awt.event.InputEvent.CTRL_DOWN_MASK}) {
        m.getComponentsOf(VASSAL.build.module.map.Zoomer.class).get(0).setZoomFactor(0.5);
        final java.awt.Rectangle vis = v.getVisibleRect();
        final java.awt.Point at = new java.awt.Point(vis.x + vis.width / 3, vis.y + vis.height / 3);
        final java.awt.Point under = (java.awt.Point) boardPoint.invoke(m, at);
        final double before = m.getZoom();
        final java.awt.event.MouseWheelEvent e = new java.awt.event.MouseWheelEvent(v, java.awt.event.MouseEvent.MOUSE_WHEEL,
            System.currentTimeMillis(), mask, at.x, at.y, 0, false, java.awt.event.MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, -2);
        for (java.awt.event.MouseWheelListener l : v.getMouseWheelListeners()) l.mouseWheelMoved(e);
        final String n = "zoom, " + names[i] + (mask == java.awt.event.InputEvent.CTRL_DOWN_MASK ? ", Ctrl" : ", Cmd");
        expect(n + ": zoomed in", m.getZoom() > before, true);
        final java.awt.Rectangle vis2 = v.getVisibleRect();
        final java.awt.Point at2 = new java.awt.Point(at.x - vis.x + vis2.x, at.y - vis.y + vis2.y);
        final java.awt.Point still = (java.awt.Point) boardPoint.invoke(m, at2);
        System.out.println(n + ": " + under + " -> " + still + " at zoom " + m.getZoom());
        expect(n + ": the board point under the pointer stays", Math.abs(still.x - under.x) <= 6 && Math.abs(still.y - under.y) <= 6, true);
      }
    }
    // the plain wheel (or a two-finger scroll) moves the map, Shift across, in every view (Mark, 3 Dec 2026: "scroll
    // wheel is not working for the map")
    for (int i = 0; i < names.length; i++) {
      act("view", names[i]);
      m.getComponentsOf(VASSAL.build.module.map.Zoomer.class).get(0).setZoomFactor(1.0);
      final javax.swing.JViewport vp = (javax.swing.JViewport) v.getParent();
      vp.setViewPosition(new java.awt.Point(200, 200));
      for (int mask : new int[] {0, java.awt.event.InputEvent.SHIFT_DOWN_MASK}) {
        final java.awt.Point p0 = vp.getViewPosition();
        final java.awt.event.MouseWheelEvent e = new java.awt.event.MouseWheelEvent(v, java.awt.event.MouseEvent.MOUSE_WHEEL,
            System.currentTimeMillis(), mask, 300, 300, 0, false, java.awt.event.MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, 3);
        for (java.awt.event.MouseWheelListener l : v.getMouseWheelListeners()) l.mouseWheelMoved(e);
        final java.awt.Point p1 = vp.getViewPosition();
        final String n = "wheel, " + names[i] + (mask == 0 ? ": down" : ", Shift: across");
        System.out.println(n + ": " + p0 + " -> " + p1);
        expect(n, mask == 0 ? p1.y > p0.y && p1.x == p0.x : p1.x > p0.x && p1.y == p0.y, true);
      }
    }
    // the map stays put on the screen when the bar above it grows or shrinks (Mark, v0.6.0: "jerking the map")
    m.getComponentsOf(VASSAL.build.module.map.Zoomer.class).get(0).setZoomFactor(0.7);
    act("view", names[0]);
    final javax.swing.JViewport vp = (javax.swing.JViewport) javax.swing.SwingUtilities.getAncestorOfClass(javax.swing.JViewport.class, v);
    vp.setViewPosition(new java.awt.Point(200, 600));
    final java.awt.Point screen = new java.awt.Point(300, 300);   // a point in the window, below the bar
    final java.awt.Point onBoard = m.componentToMap(javax.swing.SwingUtilities.convertPoint(m.getLayeredPane(), screen, v));
    final Method inset = m.getClass().getDeclaredMethod("topInset", int.class);
    inset.setAccessible(true);
    final int barNow = ((javax.swing.JScrollPane) vp.getParent()).getViewportBorder().getBorderInsets(vp.getParent()).top;
    inset.invoke(m, barNow + 60);
    final java.awt.Point after = m.componentToMap(javax.swing.SwingUtilities.convertPoint(m.getLayeredPane(), screen, v));
    expect("the map stays put when the bar grows", Math.abs(after.x - onBoard.x) <= 2 && Math.abs(after.y - onBoard.y) <= 2, true);
    inset.invoke(m, barNow);
    final java.awt.Point back = m.componentToMap(javax.swing.SwingUtilities.convertPoint(m.getLayeredPane(), screen, v));
    expect("the map stays put when the bar shrinks", Math.abs(back.x - onBoard.x) <= 2 && Math.abs(back.y - onBoard.y) <= 2, true);
    m.getComponentsOf(VASSAL.build.module.map.Zoomer.class).get(0).setZoomFactor(z0);
  }

  /** The Initiative Disc lies at its holder's end of the Turn Track and moves when it changes hands (Mark, 3 Dec 2026). */
  static void disc() throws Exception {
    GamePiece disc = null;
    for (GamePiece p : Check.mapNamed("Main Map").getAllPieces()) {
      for (GamePiece q : p instanceof VASSAL.counters.Stack ? ((VASSAL.counters.Stack) p).asList() : java.util.Arrays.asList(p)) {
        if ("Disc".equals(q.getProperty("Unit"))) disc = q;
      }
    }
    expect("the Initiative Disc is on the main map", disc != null, true);
    final String holder = prop("Initiative");
    expect("the disc at its holder's end", Check.where(disc), "Main Map: Initiative Disc, " + holder + " end");
    final Method pass = engine.getClass().getDeclaredMethod("passDisc", String.class);
    pass.setAccessible(true);
    final String other = "French".equals(holder) ? "Allies" : "French";
    chat((Command) pass.invoke(engine, other), new StringBuilder());
    expect("the disc goes to the other end", Check.where(disc), "Main Map: Initiative Disc, " + other + " end");
    expect("the disc shows the other side", String.valueOf(disc.getProperty("DiscSide")).startsWith("French".equals(other) ? "French" : "Allied"), true);
    chat((Command) pass.invoke(engine, holder), new StringBuilder());
    expect("and back", Check.where(disc), "Main Map: Initiative Disc, " + holder + " end");
    // free play: the disc drags like any piece (Mark, 3 Dec 2026: "consistency")
    final Map mm = Check.mapNamed("Main Map");
    for (String view : new String[] {"Flat", "Standing, perspective"}) {
      act("view", view);
      final java.awt.Point c = mm.mapToComponent(disc.getPosition());
      final GamePiece hit = mm.findPiece(mm.componentToMap(c), VASSAL.counters.PieceFinder.MOVABLE);
      final GamePiece top = hit instanceof VASSAL.counters.Stack ? ((VASSAL.counters.Stack) hit).topPiece() : hit;
      expect("a click on the disc finds it (" + view + ")", top == disc || hit == disc, true);
    }
    act("view", "Flat");
    final VASSAL.build.module.map.PieceMover mover = mm.getComponentsOf(VASSAL.build.module.map.PieceMover.class).get(0);
    final java.awt.Point was = new java.awt.Point(disc.getPosition());
    VASSAL.counters.DragBuffer.getBuffer().clear();
    VASSAL.counters.DragBuffer.getBuffer().add(disc);
    chat(mover.movePieces(mm, new java.awt.Point(was.x + 40, was.y + 300)), new StringBuilder());
    VASSAL.counters.DragBuffer.getBuffer().clear();
    expect("in free play the disc drags", disc.getPosition().equals(was), false);
    chat((Command) pass.invoke(engine, holder), new StringBuilder());
  }

  static void setProp(String name, String value) {
    GameModule.getGameModule().getMutableProperty(name).setPropertyValue(value);
  }

  /**
   * The review's leftovers (v0.34.14), rules enforced, turn 1 with no Impulse yet: End the Impulse is not offered while
   * it would be refused; End the Turn waits for every Faction; the Combat Phase ends with its Impulse; Reinforcements
   * with no place. The properties are put back as they were for the checks that follow.
   */
  static void leftovers() throws Exception {
    final String[] names = {"Impulse", "ImpulseSide", "Phase", "Passes", "Reorganized", "Turn", "ContestedStart", "ControlStart", "ControlMove"};
    final String[] was = new String[names.length];
    for (int i = 0; i < names.length; i++) was[i] = prop(names[i]);
    Check.side("Solitaire");
    // a Tactical Action with no Leader activated: no End the Impulse button, since it would be refused (6.2)
    act("impulse", "Tactical");
    java.util.List<String> l = barLabels();
    expect("no Leader activated: End the Impulse not offered", l.contains("End the Impulse"), false);
    expect("no Leader activated: Make this Impulse a Pass offered", l.contains("Make this Impulse a Pass"), true);
    act("endImpulse");
    expect("no Leader activated: End the Impulse refused", prop("Impulse"), "Tactical");
    logged("no Leader activated: the reason names the way on", (String) bar("refused"), "or make this Impulse a Pass");
    // the Combat Phase ends with its Impulse (6.0)
    setProp("Impulse", "Pass"); setProp("Phase", "Combat");
    act("endImpulse");
    expect("the Combat Phase ends with the Impulse", prop("Phase"), "Impulse");
    // End the Turn waits until every Faction has reorganized or declined (6.4), from the menu too
    setProp("Phase", "Reorganization"); setProp("Reorganized", "");
    act("endTurn");
    expect("End the Turn refused while Factions have not reorganized", prop("Turn"), was[5]);
    logged("End the Turn refused: the reason", (String) bar("refused"), "have not yet reorganized or declined");
    expect("End the Turn not offered yet", barLabels().contains("End the Turn"), false);
    setProp("Reorganized", "French,British");
    expect("End the Turn offered once every Faction has gone", barLabels().contains("End the Turn"), true);
    // at the start every icon is taken: no Reinforcement could be placed (5.0)
    final Method hp = engine.getClass().getDeclaredMethod("reinforcementHasPlace", String.class);
    hp.setAccessible(true);
    expect("no place for a French Reinforcement at the start", hp.invoke(null, "French"), false);
    for (int i = 0; i < names.length; i++) setProp(names[i], was[i]);
    final java.lang.reflect.Field rf = engine.getClass().getClassLoader().loadClass("waterloo200.Bar").getDeclaredField("refused");
    rf.setAccessible(true);
    rf.set(null, "");
  }

  /**
   * A move taken back gives back the empty Area it took (1.5; the testers' video, 6 Dec 2026: the control cube stayed
   * behind). Free play, so that any block may move; the properties are put back as they were.
   */
  static void controlBack() throws Exception {
    final String[] names = {"Impulse", "ImpulseSide", "Phase", "ControlStart", "ControlMove", "ControlBy", "ContestedStart", "Moving", "Moved", "Control"};
    final String[] was = new String[names.length];
    for (int i = 0; i < names.length; i++) was[i] = prop(names[i]);
    setProp("Impulse", "Tactical"); setProp("ImpulseSide", "French"); setProp("Phase", "Impulse");
    setProp("ControlStart", prop("Control")); setProp("ControlBy", "");
    final java.util.Map<?, ?> areas = (java.util.Map<?, ?>) engine.getClass().getClassLoader().loadClass("waterloo200.Data").getField("AREAS").get(null);
    final String before = prop("Control");
    boolean found = false;
    for (GamePiece p : Check.blocks()) {
      if (found || !String.valueOf(p.getProperty("BlockId")).startsWith("France-") || !area(p).startsWith("Main Map: Area ")) continue;
      final String home = area(p), homeId = home.replaceFirst("^Main Map: Area (\\w+).*$", "$1");
      final Object a = areas.get(homeId);
      if (a == null) continue;
      for (Object n : (java.util.List<?>) a.getClass().getField("adj").get(a)) {
        move(p, String.valueOf(n));
        if (area(p).equals(home)) continue;
        final boolean took = !prop("Control").equals(before);
        final String log = move(p, homeId);
        expect("control back: the block is back", area(p), home);
        if (took) {
          found = true;
          expect("control back: the Area goes back with the move", prop("Control"), before);
          logged("control back: logged", log, "controlled again: the move was taken back");
          expect("control back: nothing left on record", prop("ControlBy"), "");
          break;
        }
      }
    }
    expect("control back: a move that took an Area was found", found, true);
    for (int i = 0; i < names.length; i++) setProp(names[i], was[i]);
  }

  /** The welcome window wraps to its width and never scrolls sideways (the testers' video, 6 Dec 2026). */
  static void welcomeWraps() throws Exception {
    final Method build = engine.getClass().getClassLoader().loadClass("waterloo200.Intro").getDeclaredMethod("build");
    build.setAccessible(true);
    final javax.swing.JDialog d = (javax.swing.JDialog) build.invoke(null);
    for (int w : new int[] {0, 420, 900}) {
      if (w > 0) d.setSize(w, 600);
      d.validate(); d.validate();
      final javax.swing.JScrollPane sp = (javax.swing.JScrollPane) d.getContentPane().getComponent(0);
      final java.awt.Container body = (java.awt.Container) sp.getViewport().getView();
      final int vw = sp.getViewport().getWidth();
      boolean fits = body.getWidth() <= vw && vw > 0;
      for (java.awt.Component c : body.getComponents()) if (c.getX() + c.getWidth() > body.getWidth()) fits = false;
      expect("welcome: wraps inside its window (" + (w == 0 ? "as it opens" : w + " wide") + ")", fits, true);
      expect("welcome: no sideways scroll bar (" + (w == 0 ? "as it opens" : w + " wide") + ")", sp.getHorizontalScrollBar().isVisible(), false);
      expect("welcome: taller than the view, so it scrolls down", body.getPreferredSize().height > sp.getViewport().getHeight(), true);
    }
    d.dispose();
  }

  // ------------------------------------------------------------------ Undo and Redo (Steps; the core's rules)

  static Object steps(String method) throws Exception {
    final Method m = engine.getClass().getClassLoader().loadClass("waterloo200.Steps").getDeclaredMethod(method);
    m.setAccessible(true);
    return m.invoke(null);
  }
  static boolean canUndo() throws Exception { return (Boolean) steps("canUndo"); }
  static boolean canRedo() throws Exception { return (Boolean) steps("canRedo"); }
  static void undo() throws Exception { steps("undo"); }
  static void redo() throws Exception { steps("redo"); }

  /** The chat lines of the last command Vassal logged. */
  @SuppressWarnings("unchecked")
  static String lastLogged() throws Exception {
    final java.lang.reflect.Field f = VASSAL.build.module.BasicLogger.class.getDeclaredField("logOutput");
    f.setAccessible(true);
    final java.util.List<Command> out = (java.util.List<Command>) f.get(GameModule.getGameModule().getBasicLogger());
    final StringBuilder sb = new StringBuilder();
    if (!out.isEmpty()) chat(out.get(out.size() - 1), sb);
    return sb.toString().trim();
  }

  /**
   * Undo and Redo as in every module (docs/core-rules.md "Undo and Redo"; Mark, 9 Dec 2026: "undo and redo follow the
   * core rules established by ccue, including buttons"): own steps one at a time, never logged; Redo puts a step back;
   * never past the other side's step or a step that showed hidden information; Solitaire has no limit; an observer
   * never undoes; the pair of buttons on the bar; Vassal's own Undo takes the same road.
   */
  static void coreUndo() throws Exception {
    final GameModule gm = GameModule.getGameModule();
    final Class<?> st = engine.getClass().getClassLoader().loadClass("waterloo200.Steps");
    final java.lang.reflect.Field uif = st.getDeclaredField("ui");
    uif.setAccessible(true);
    final Object ui = uif.get(null);
    final javax.swing.JButton ub = (javax.swing.JButton) ui.getClass().getField("undo").get(ui), rb = (javax.swing.JButton) ui.getClass().getField("redo").get(ui);
    final Method refresh = engine.getClass().getClassLoader().loadClass("waterloo200.Bar").getDeclaredMethod("refresh", boolean.class);
    refresh.setAccessible(true);
    final GamePiece der = id("France-002");
    der.setProperty(VASSAL.counters.Properties.SNAPSHOT, ((VASSAL.counters.PropertyExporter) der).getProperties());
    gm.sendAndLog(der.keyEvent(javax.swing.KeyStroke.getKeyStroke(KeyEvent.VK_V, java.awt.event.InputEvent.CTRL_DOWN_MASK)));
    expect("core undo: d'Erlon activated", prop("Activated"), "France-002");
    refresh.invoke(null, true);
    expect("core undo: the bar's Undo button is on", ub.isEnabled(), true);
    expect("core undo: its hover says what it takes back", String.valueOf(ub.getToolTipText()).contains("Takes back your last step"), true);
    expect("core undo: Redo greyed, nothing to put back", rb.isEnabled(), false);
    expect("core undo: the bar's Undo and Redo are a pair of the same size", ub.getPreferredSize().equals(rb.getPreferredSize()), true);
    expect("core undo: the bar's buttons are readable when greyed", rb.getClass().getName().equals("vbase.ui.ReadableButton"), true);
    {
      // a picture of the bar with its Undo and Redo pair, for a look (out/bar-undo.png)
      final javax.swing.JPanel bp = (javax.swing.JPanel) bar("panel");
      if (bp != null && bp.getWidth() > 0 && bp.getHeight() > 0) {
        layoutAll(bp);
        final java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(bp.getWidth(), bp.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
        final java.awt.Graphics2D g = img.createGraphics();
        bp.printAll(g);
        g.dispose();
        javax.imageio.ImageIO.write(img, "png", new java.io.File("out/bar-undo.png"));
      }
      expect("core undo: the pair is on the bar", javax.swing.SwingUtilities.isDescendingFrom(ub, bp), true);
    }
    ub.doClick();
    expect("core undo: the button takes the activation back", prop("Activated"), "");
    expect("core undo: d'Erlon concealed again", der.getProperty("ObscuredToOthers"), true);
    expect("core undo: an undo is never logged (no UNDO: line)", lastLogged(), "");
    refresh.invoke(null, true);
    expect("core redo: offered after an undo", canRedo() && rb.isEnabled(), true);
    expect("core redo: its hover", String.valueOf(rb.getToolTipText()).contains("Puts back the step you undid"), true);
    redo();
    expect("core redo: the activation put back as it was played", prop("Activated"), "France-002");
    expect("core redo: d'Erlon revealed again", der.getProperty("ObscuredToOthers"), false);
    expect("core redo: nothing more to put back", canRedo(), false);
    undo();
    expect("core undo: taken back again", prop("Activated"), "");
    // a new step clears Redo
    final VASSAL.build.module.properties.MutableProperty lb = gm.getMutableProperty("LastBy");
    final String lb0 = lb.getPropertyValue();
    expect("core redo: there before a new step", canRedo(), true);
    gm.sendAndLog(lb.setPropertyValue("French"));
    expect("core redo: a new step clears it", canRedo(), false);
    undo();
    expect("core undo: the step taken back", lb.getPropertyValue(), lb0);
    // an observer never undoes
    gm.sendAndLog(lb.setPropertyValue("French"));
    Check.side("");
    expect("core undo: an observer cannot undo", canUndo(), false);
    expect("core undo: an observer is told why", steps("whyNot"), "ui.undo.watching");
    Check.side("French");
    undo();
    // the other side's step: the French may not undo past it; the Allies may
    Check.side("Allies");
    gm.sendAndLog(lb.setPropertyValue("Allies"));
    Check.side("French");
    expect("core undo: not past the other side's step", canUndo(), false);
    expect("core undo: told it was the opponent's", steps("whyNot"), "ui.undo.ownOnly");
    Check.side("Allies");
    expect("core undo: the Allies may take back their own step", canUndo(), true);
    undo();
    expect("core undo: the Allies' step taken back", lb.getPropertyValue(), lb0);
    Check.side("French");
    // a step that showed hidden information or drew at random stays (a Showdown, a Reserve Pool draw)
    final Method nup = engine.getClass().getClassLoader().loadClass("waterloo200.Ops").getDeclaredMethod("noUndoPast");
    nup.invoke(null);
    gm.sendAndLog(lb.setPropertyValue("French"));
    expect("core undo: not past a reveal or a random draw", canUndo(), false);
    expect("core undo: told why", steps("whyNot"), "ui.undo.revealed");
    refresh.invoke(null, true);
    expect("core undo: the button greyed", ub.isEnabled(), false);
    expect("core undo: its hover says why", String.valueOf(ub.getToolTipText()).contains("showed hidden information, so it stays"), true);
    // Vassal's own toolbar Undo takes the same road: it does nothing past the limit
    gm.getBasicLogger();
    final java.lang.reflect.Method vu = VASSAL.build.module.BasicLogger.class.getDeclaredMethod("undo");
    vu.setAccessible(true);
    vu.invoke(gm.getBasicLogger());
    expect("core undo: Vassal's own undo cannot take it back", lb.getPropertyValue(), "French");
    // Solitaire with no bot: no limit
    Check.side("Solitaire");
    expect("core undo: Solitaire has no limit", canUndo(), true);
    undo();
    expect("core undo: Solitaire took it back", lb.getPropertyValue(), lb0);
    Check.side("French");
  }

  static void layoutAll(java.awt.Container c) {
    c.doLayout();
    for (java.awt.Component k : c.getComponents()) if (k instanceof java.awt.Container) layoutAll((java.awt.Container) k);
  }

  static Object bar(String field) throws Exception {
    final java.lang.reflect.Field f = engine.getClass().getClassLoader().loadClass("waterloo200.Bar").getDeclaredField(field);
    f.setAccessible(true);
    return f.get(null);
  }

  @SuppressWarnings("unchecked")
  static java.util.List<String> barLabels() throws Exception {
    final Class<?> c = engine.getClass().getClassLoader().loadClass("waterloo200.Bar");
    final Method work = c.getDeclaredMethod("work"), labels = c.getDeclaredMethod("labels");
    work.setAccessible(true);
    labels.setAccessible(true);
    work.invoke(null);
    return (java.util.List<String>) labels.invoke(null);
  }

  static String barPrompt() throws Exception { barLabels(); return (String) bar("prompt"); }

  /** The beginner help the bar shows this player now. */
  static String barHelp() throws Exception {
    final Method r = engine.getClass().getClassLoader().loadClass("waterloo200.Bar").getDeclaredMethod("refresh", boolean.class);
    r.setAccessible(true);
    r.invoke(null, true);
    return (String) bar("help");
  }

  /** Blocks stand side by side in their Area, never stacked (Mark, 3 Dec 2026). */
  static void sideBySide(String when) {
    int stacked = 0, close = 0;
    final java.util.Map<String, java.util.List<GamePiece>> by = new java.util.HashMap<>();
    for (GamePiece p : Check.blocks()) {
      final String a = area(p);
      if (!a.startsWith("Main Map: Area")) continue;
      if (p.getParent() instanceof VASSAL.counters.Stack && ((VASSAL.counters.Stack) p.getParent()).getPieceCount() > 1) stacked++;
      by.computeIfAbsent(a, k -> new java.util.ArrayList<>()).add(p);
    }
    for (java.util.List<GamePiece> l : by.values()) {
      for (int i = 0; i < l.size(); i++) for (int j = i + 1; j < l.size(); j++) {
        if (l.get(i).getPosition().distance(l.get(j).getPosition()) < 60) close++;
      }
    }
    expect(when + ": no blocks stacked", stacked, 0);
    expect(when + ": blocks in an Area stand apart", close <= 2, true);   // a few small Areas may be full
  }

  /** Rules enforced (Mark, 2 Dec 2026, after BGA Memoir '44): the bar offers only legal choices; illegal acts are refused. */
  static void enforced() throws Exception {
    final String was = VASSAL.build.module.PlayerRoster.getMySide();
    expect("rules enforced by default", prop("Mode"), "Enforced");
    Check.side("French");
    logged("bar: the French to play", barPrompt(), "Turn 1: the French Impulse");
    logged("beginner help: the choice of Impulse", barHelp(), "What it means: the turn is a series of Impulses");
    logged("beginner help: leaders to activate, by name and Area", barHelp(), "d'Erlon in Area 73");
    final java.util.List<String> l = barLabels();
    expect("bar: Tactical Action offered", l.contains("Tactical Action"), true);
    expect("bar: Strategic Action offered to the side with the Initiative Disc", l.contains("Strategic Action: move"), true);
    expect("bar: Pass offered", l.contains("Pass"), true);
    expect("bar: switch to free play offered", l.contains("Switch to free play..."), true);
    Check.side("Allies");
    logged("bar: the Allies wait", barPrompt(), "Waiting for the French");
    logged("beginner help: waiting", barHelp(), "it is the French Impulse");
    expect("bar: nothing to press while waiting", barLabels().isEmpty(), true);
    Check.side("Solitaire");
    expect("bar: solitaire plays the side to move", barLabels().contains("Tactical Action"), true);
    // an Impulse out of turn: refused, nothing changes
    Check.side("Allies");
    String log = act("impulse", "Tactical");
    expect("out of turn: not sent", log.contains("the Allies play"), false);
    expect("out of turn: no Impulse begun", prop("Impulse").isEmpty() || "None".equals(prop("Impulse")), true);
    logged("out of turn: the reason in the bar", (String) bar("refused"), "(6.0)");
    // a block moved outside an Impulse (by the rules code and by hand): refused, the block stays
    Check.side("French");
    final GamePiece b = id("France-002");
    final String home = area(b);
    final String to = "72";
    move(b, to);
    expect("move outside an Impulse refused: the block stays", area(b), home);
    expect("refused move leaves no Moved record", prop("Moved"), "");
    final Map mm = Check.mapNamed("Main Map");
    final VASSAL.build.module.map.PieceMover mover = mm.getComponentsOf(VASSAL.build.module.map.PieceMover.class).get(0);
    VASSAL.counters.DragBuffer.getBuffer().clear();
    VASSAL.counters.DragBuffer.getBuffer().add(b);
    mover.movePieces(mm, Check.centre("Area " + to));
    VASSAL.counters.DragBuffer.getBuffer().clear();
    expect("drag outside an Impulse refused: the block is put back", area(b), home);
    // rules enforced: the Initiative Disc is the game's to move
    GamePiece disc = null;
    for (GamePiece p : mm.getAllPieces()) {
      for (GamePiece q : p instanceof VASSAL.counters.Stack ? ((VASSAL.counters.Stack) p).asList() : java.util.Arrays.asList(p)) {
        if ("Disc".equals(q.getProperty("Unit"))) disc = q;
      }
    }
    final java.awt.Point dwas = new java.awt.Point(disc.getPosition());
    VASSAL.counters.DragBuffer.getBuffer().clear();
    VASSAL.counters.DragBuffer.getBuffer().add(disc);
    mover.movePieces(mm, new java.awt.Point(dwas.x + 40, dwas.y + 300));
    VASSAL.counters.DragBuffer.getBuffer().clear();
    expect("rules enforced: the disc is put back", disc.getPosition(), dwas);
    logged("rules enforced: the reason", (String) bar("refused"), "moved by the game while the rules are enforced");
    // the refusal stays when a block is selected; only an accepted action clears it (the review, 4 Dec 2026)
    {
      final Method rf = engine.getClass().getClassLoader().loadClass("waterloo200.Bar").getDeclaredMethod("refresh", boolean.class);
      rf.setAccessible(true);
      VASSAL.counters.KeyBuffer.getBuffer().add(b);
      rf.invoke(null, false);
      logged("refusal kept while a block is selected", (String) bar("refused"), "moved by the game while the rules are enforced");
      VASSAL.counters.KeyBuffer.getBuffer().clear();
    }
    // revealing a Tactical Leader of the side to play, with no Impulse chosen, starts a Tactical Action with him
    // (Mark, 4 Dec 2026: "clicking on a leader should initiate tactical action"); undone here
    {
      final Method press = engine.getClass().getClassLoader().loadClass("waterloo200.Bar").getDeclaredMethod("press", String.class);
      press.setAccessible(true);
      VASSAL.counters.KeyBuffer.getBuffer().clear();
      VASSAL.counters.KeyBuffer.getBuffer().add(b);
      expect("a Leader selected: a Tactical Action with him offered", barLabels().contains("Tactical Action: activate d'Erlon"), true);
      // and on the piece itself, clicked again (Mark, 4 Dec 2026: "get that activation prompt right there on the piece")
      final Method pl = engine.getClass().getClassLoader().loadClass("waterloo200.Bar").getDeclaredMethod("pieceLabels", GamePiece.class);
      pl.setAccessible(true);
      expect("on the piece: a Tactical Action with him", String.valueOf(pl.invoke(null, b)), "[Tactical Action: activate d'Erlon]");
      expect("on the piece: nothing for another's block", ((java.util.List<?>) pl.invoke(null, id("British-035"))).isEmpty(), true);
      {   // the clicks themselves: press and release on the selected Leader open the menu by him
        final VASSAL.build.module.Map m = b.getMap();
        final java.awt.Point c = m.mapToComponent(b.getPosition());
        final long t = System.currentTimeMillis();
        m.getView().dispatchEvent(new java.awt.event.MouseEvent(m.getView(), java.awt.event.MouseEvent.MOUSE_PRESSED, t, 0, c.x, c.y, 1, false, java.awt.event.MouseEvent.BUTTON1));
        m.getView().dispatchEvent(new java.awt.event.MouseEvent(m.getView(), java.awt.event.MouseEvent.MOUSE_RELEASED, t + 80, 0, c.x, c.y, 1, false, java.awt.event.MouseEvent.BUTTON1));
        final java.lang.reflect.Field lm = engine.getClass().getClassLoader().loadClass("waterloo200.Bar").getDeclaredField("lastMenu");
        lm.setAccessible(true);
        final javax.swing.JPopupMenu menu = (javax.swing.JPopupMenu) lm.get(null);
        expect("on the piece: clicked again, the menu opens by him", menu != null
               && ((javax.swing.JMenuItem) menu.getComponent(0)).getText().equals("Tactical Action: activate d'Erlon"), true);
        if (menu != null) menu.setVisible(false);
        VASSAL.counters.KeyBuffer.getBuffer().clear();
        VASSAL.counters.KeyBuffer.getBuffer().add(b);
      }
      VASSAL.counters.KeyBuffer.getBuffer().clear();
      b.setProperty(VASSAL.counters.Properties.SNAPSHOT, ((VASSAL.counters.PropertyExporter) b).getProperties());
      GameModule.getGameModule().sendAndLog(b.keyEvent(javax.swing.KeyStroke.getKeyStroke(KeyEvent.VK_V, java.awt.event.InputEvent.CTRL_DOWN_MASK)));
      expect("a Leader revealed with no Impulse: a Tactical Action", prop("Impulse"), "Tactical");
      expect("a Leader revealed with no Impulse: he is activated", prop("Activated"), "France-002");
      // his activation taken back on its own, on the piece, then made again (Mark, 6 Dec 2026)
      {
        final Method plx = engine.getClass().getClassLoader().loadClass("waterloo200.Bar").getDeclaredMethod("pieceLabels", GamePiece.class);
        plx.setAccessible(true);
        VASSAL.counters.KeyBuffer.getBuffer().clear();
        VASSAL.counters.KeyBuffer.getBuffer().add(b);
        final String tb = "Take back d'Erlon's activation (he is concealed again)";
        expect("take back activation: on the piece", ((java.util.List<?>) plx.invoke(null, b)).contains(tb), true);
        press.invoke(null, tb);
        expect("take back activation: not activated", prop("Activated"), "");
        expect("take back activation: concealed", b.getProperty("ObscuredToOthers"), true);
        expect("take back activation: still the Tactical Action", prop("Impulse"), "Tactical");
        VASSAL.counters.KeyBuffer.getBuffer().clear();
        b.setProperty(VASSAL.counters.Properties.SNAPSHOT, ((VASSAL.counters.PropertyExporter) b).getProperties());
        GameModule.getGameModule().sendAndLog(b.keyEvent(javax.swing.KeyStroke.getKeyStroke(KeyEvent.VK_V, java.awt.event.InputEvent.CTRL_DOWN_MASK)));
        expect("take back activation: activated again", prop("Activated"), "France-002");
      }
      // the Activation Phase: no other unit moves until the Movement Phase begins (6.2.1, 6.2.2)
      expect("activation phase: Start the Movement Phase offered", barLabels().contains("Start the Movement Phase"), true);
      final ClassLoader cl = engine.getClass().getClassLoader();
      final java.util.Map<?, ?> areas = (java.util.Map<?, ?>) cl.loadClass("waterloo200.Data").getField("AREAS").get(null);
      GamePiece inf = null; Object a = null;
      for (int i = 4; i <= 12 && a == null; i++) {
        inf = id(String.format("France-%03d", i));
        a = areas.get(area(inf).replaceFirst("^Main Map: Area (\\w+).*$", "$1"));
      }
      final String wasA = area(inf);
      final String next = String.valueOf(((java.util.List<?>) a.getClass().getField("adj").get(a)).get(0));
      move(inf, next);
      expect("activation phase: a unit's move refused", area(inf), wasA);
      logged("activation phase: the reason", (String) bar("refused"), "Activation Phase comes first");
      press.invoke(null, "Start the Movement Phase");
      expect("activation phase: Start the Movement Phase", prop("Moving"), "true");
      // the red line goes once the game has moved on, after a bar button too; the help follows the phase (the testers'
      // video, 6 Dec 2026)
      expect("the refusal goes once the game moves on", bar("refused"), "");
      logged("beginner help: the Movement Phase once it has started", barHelp(), "the Movement Phase (6.2.2)");
      expect("movement phase: the button is gone", barLabels().contains("Start the Movement Phase"), false);
      for (int i = 0; i < 6 && canUndo(); i++) undo();
      expect("undone: no Impulse", prop("Impulse").isEmpty() || "None".equals(prop("Impulse")), true);
      expect("undone: d'Erlon concealed", b.getProperty("ObscuredToOthers"), true);
      // the last activation the Strategic Value allows starts the Movement Phase by itself (6.2.1, 6.2.2)
      int n = 0;
      for (String tl : new String[] {"France-002", "France-013", "France-024", "France-028", "France-041", "France-047"}) {
        if ("true".equals(prop("Moving"))) break;
        final GamePiece tlp = id(tl);
        if (!Boolean.TRUE.equals(tlp.getProperty("ObscuredToOthers"))) continue;
        tlp.setProperty(VASSAL.counters.Properties.SNAPSHOT, ((VASSAL.counters.PropertyExporter) tlp).getProperties());
        GameModule.getGameModule().sendAndLog(tlp.keyEvent(javax.swing.KeyStroke.getKeyStroke(KeyEvent.VK_V, java.awt.event.InputEvent.CTRL_DOWN_MASK)));
        n++;
      }
      expect("activation limit: the Movement Phase begins by itself", prop("Moving"), "true");
      expect("activation limit: no Start button", barLabels().contains("Start the Movement Phase"), false);
      for (int i = 0; i < n + 2 && canUndo(); i++) undo();
      expect("activation limit: undone", prop("Activated"), "");
      // a Leader moved to be activated holds his place (6.2.1; Mark's game, 4 Dec 2026: Drouot moved with three
      // activated, then Milhaud was revealed as the fourth and Drouot was stuck, unnamed)
      {
        final Method svm = cl.loadClass("waterloo200.Engine").getDeclaredMethod("sv", String.class);
        svm.setAccessible(true);
        final int sv = (Integer) svm.invoke(null, "French");
        final java.util.List<GamePiece> rest = new java.util.ArrayList<>();
        int on = 0, logged0 = 0;
        for (String tl : new String[] {"France-002", "France-013", "France-024", "France-028", "France-041", "France-047"}) {
          final GamePiece tlp = id(tl);
          if (on < sv - 1) {
            tlp.setProperty(VASSAL.counters.Properties.SNAPSHOT, ((VASSAL.counters.PropertyExporter) tlp).getProperties());
            GameModule.getGameModule().sendAndLog(tlp.keyEvent(javax.swing.KeyStroke.getKeyStroke(KeyEvent.VK_V, java.awt.event.InputEvent.CTRL_DOWN_MASK)));
            if (!Boolean.TRUE.equals(tlp.getProperty("ObscuredToOthers"))) { on++; logged0++; }
          }
          else rest.add(tlp);
        }
        expect("pending Leader: " + (sv - 1) + " activated first", on, sv - 1);
        final GamePiece walker = rest.get(0), late = rest.get(1);
        final String whome = area(walker);
        final Object wa = areas.get(whome.replaceFirst("^Main Map: Area (\\w+).*$", "$1"));
        String dest = null;
        for (Object n2 : (java.util.List<?>) wa.getClass().getField("adj").get(wa)) {
          move(walker, String.valueOf(n2));
          if (!area(walker).equals(whome)) { dest = String.valueOf(n2); break; }
        }
        expect("pending Leader: he moves to be activated", dest != null, true);
        late.setProperty(VASSAL.counters.Properties.SNAPSHOT, ((VASSAL.counters.PropertyExporter) late).getProperties());
        GameModule.getGameModule().sendAndLog(late.keyEvent(javax.swing.KeyStroke.getKeyStroke(KeyEvent.VK_V, java.awt.event.InputEvent.CTRL_DOWN_MASK)));
        expect("pending Leader: another's reveal refused", late.getProperty("ObscuredToOthers"), true);
        logged("pending Leader: the refusal names him", (String) bar("refused"), "has moved to be activated: reveal him, or move him back");
        final String lhome = area(late);
        final Object la = areas.get(lhome.replaceFirst("^Main Map: Area (\\w+).*$", "$1"));
        move(late, String.valueOf(((java.util.List<?>) la.getClass().getField("adj").get(la)).get(0)));
        expect("pending Leader: another's move refused", area(late), lhome);
        logged("pending Leader: the move's refusal says why", (String) bar("refused"), "moved to be activated");
        expect("pending Leader: the Movement Phase not started", prop("Moving"), "");
        // taken back on the piece (Mark, 4 Dec 2026: "allow a move to be taken back")
        VASSAL.counters.KeyBuffer.getBuffer().clear();
        VASSAL.counters.KeyBuffer.getBuffer().add(walker);
        final Method plb = cl.loadClass("waterloo200.Bar").getDeclaredMethod("pieceLabels", GamePiece.class);
        plb.setAccessible(true);
        String back = null;
        for (Object o : (java.util.List<?>) plb.invoke(null, walker)) if (String.valueOf(o).startsWith("Take the move back: ")) back = String.valueOf(o);
        expect("take back: offered on the piece", back != null && back.contains(" returns to Area "), true);
        expect("take back: on the bar too", barLabels().contains(back), true);
        press.invoke(null, back);
        expect("take back: he is back", area(walker), whome);
        VASSAL.counters.KeyBuffer.getBuffer().clear();
        for (int i = 0; i < logged0 + 2 && canUndo(); i++) undo();
        expect("pending Leader: undone", prop("Activated"), "");
      }
    }
    // an activation out of turn: refused, the Leader stays concealed
    Check.side("Allies");
    final GamePiece pic = id("British-035");
    key(pic, KeyEvent.VK_V);
    expect("activation out of turn refused: still concealed", pic.getProperty("ObscuredToOthers"), true);
    leftovers();
    Check.side("French");
    // free play for the rest of the checks
    logged("free play", act("mode", "Free"), "the game is in free play");
    logged("bar: free play", barPrompt(), "Free play");
    expect("bar: no choices in free play", barLabels().isEmpty(), true);
    controlBack();
    welcomeWraps();
    Check.side(was == null ? "Solitaire" : was);
  }


  /** Blocks in a Reserve Pool show their owner only the back; a block drawn by hand shows its face once dropped. */
  /** The hand band: each side sees its own hand only; a click on a block in it finds that block. */
  static void hands() throws Exception {
    final String was = VASSAL.build.module.PlayerRoster.getMySide();
    final Map m = Check.mapNamed("Main Map");
    final ClassLoader cl = engine.getClass().getClassLoader();
    final Class<?> handClass = cl.loadClass("waterloo200.Hand");
    final Method whose = handClass.getDeclaredMethod("whose", Map.class), blocks = handClass.getDeclaredMethod("blocks", Map.class, String.class);
    final Method centreOf = handClass.getDeclaredMethod("centreOf", GamePiece.class);
    whose.setAccessible(true); blocks.setAccessible(true); centreOf.setAccessible(true);
    final java.lang.reflect.Field hf = m.getClass().getDeclaredField("hand");
    hf.setAccessible(true);
    final Object hand = hf.get(m);
    for (String[] c : new String[][] {{"French", "French"}, {"Allies", "British"}, {"British", "British"}, {"Prussian", null}}) {
      Check.side(c[0]);
      expect("the " + c[0] + " player sees the hand of", whose.invoke(null, m), c[1]);
    }
    expect("the French hand before deployment", ((java.util.List<?>) blocks.invoke(null, m, "French")).size(), 54);
    expect("the British hand before deployment", ((java.util.List<?>) blocks.invoke(null, m, "British")).size(), 42);
    Check.side("French");
    picture(m, 8);   // paints the band
    screen(m, "hand-flat");
    act("view", "Standing, perspective");
    screen(m, "hand-standing");
    act("view", "Flat");
    screen(m, "hand-flat");
    final GamePiece nap = Check.block("Napoleon");
    final java.awt.Point at = (java.awt.Point) centreOf.invoke(hand, nap);
    expect("Napoleon is drawn in the French hand", at != null, true);
    expect("the British blocks are not in the French player's band", centreOf.invoke(hand, Check.block("Wellington")), null);
    if (at != null) {
      final java.awt.Point mp = m.componentToMap(at);
      expect("a click on Napoleon in the band is his own place", mp, nap.getPosition());
      final GamePiece hit = m.findPiece(mp, VASSAL.counters.PieceFinder.PIECE_IN_STACK);
      expect("and finds him", hit == nap, true);
    }
    // the hidden place itself: a click there finds nothing
    m.componentToMap(new java.awt.Point(-5, -5));
    expect("a block in a hand is not found at its hidden place", m.findPiece(nap.getPosition(), VASSAL.counters.PieceFinder.PIECE_IN_STACK), null);
    Check.side(was == null ? "Solitaire" : was);
  }

  /** Engine.judge for a block and an Area: {allowed, stop, noBattle, noActivation} and the reasons. */
  static Object[] judge(GamePiece p, String areaId) throws Exception {
    final ClassLoader cl = engine.getClass().getClassLoader();
    final Class<?> game = cl.loadClass("waterloo200.Game"), data = cl.loadClass("waterloo200.Data");
    final Object b = game.getMethod("block", GamePiece.class).invoke(null, p);
    final Object a = ((java.util.Map<?, ?>) data.getField("AREAS").get(null)).get(areaId);
    final Method j = engine.getClass().getDeclaredMethod("judge", b.getClass(), a.getClass());
    j.setAccessible(true);
    final Object v = j.invoke(null, b, a);
    final Object[] out = new Object[5];
    int i = 0;
    for (String f : new String[] {"allowed", "stop", "noBattle", "noActivation", "why"}) {
      final java.lang.reflect.Field fl = v.getClass().getDeclaredField(f);
      fl.setAccessible(true);
      out[i++] = fl.get(v);
    }
    return out;
  }

  /** The Areas a block may move or be placed into now (Moves.allowed), by id. */
  static java.util.List<String> allowed(GamePiece p) throws Exception {
    final ClassLoader cl = engine.getClass().getClassLoader();
    final Map m = Check.mapNamed("Main Map");
    final java.lang.reflect.Field mf = m.getClass().getDeclaredField("moves");
    mf.setAccessible(true);
    final Object mv = mf.get(m);
    final Object b = cl.loadClass("waterloo200.Game").getMethod("block", GamePiece.class).invoke(null, p);
    final Method al = mv.getClass().getDeclaredMethod("allowed", b.getClass());
    al.setAccessible(true);
    final java.util.List<String> out = new java.util.ArrayList<>();
    for (Object a : (java.util.List<?>) al.invoke(mv, b)) out.add((String) a.getClass().getField("id").get(a));
    return out;
  }

  /** The places lit for a picked block, their signs, a click on one to move there, and the No Entry sign. */
  static void moves() throws Exception {
    final String was = VASSAL.build.module.PlayerRoster.getMySide();
    Check.side("French");
    final Map m = Check.mapNamed("Main Map");
    // an infantry block of d'Erlon's I Corps next to him: 3 MP, +1 for Movement Boosting
    GamePiece inf = null;
    for (GamePiece p : Check.blocks()) {
      if ("French".equals(p.getProperty("Faction")) && "INF".equals(p.getProperty("UnitType"))
          && area(p).equals(area(id("France-002"))) && inf == null) inf = p;
    }
    if (inf == null) {
      for (GamePiece p : Check.blocks()) {
        if (inf == null && "France-006".equals(p.getProperty("BlockId"))) inf = p;
      }
      put(inf, area(id("France-002")).replace("Main Map: ", "").replaceAll(" \\(.*", ""), 30);
    }
    final ClassLoader cl = engine.getClass().getClassLoader();
    final java.util.List<String> ok = allowed(inf);
    expect("an infantry block of an activated Corps has places to go", ok.isEmpty(), false);
    // each lit place is one the move itself accepts; each other one it refuses with a reason
    int lit = 0, refused = 0, signs = 0;
    for (Object id : ((java.util.Map<?, ?>) cl.loadClass("waterloo200.Data").getField("AREAS").get(null)).keySet()) {
      final Object[] v = judge(inf, (String) id);
      if (Boolean.TRUE.equals(v[0])) { lit++; if (Boolean.TRUE.equals(v[1]) || Boolean.TRUE.equals(v[2])) signs++; }
      else if (!((java.util.List<?>) v[4]).isEmpty()) refused++;
    }
    expect("lit places counted", lit, ok.size());
    expect("places refused, each with its rule", refused > 50, true);
    expect("some lit places carry a sign", signs > 0, true);
    // a trial changes nothing and logs nothing
    expect("trials leave no Moved record", prop("Moved").contains(String.valueOf(inf.getProperty("BlockId"))), false);
    // artillery: a place reached with all its MP cannot then reveal it (3.10.1)
    // the picture: the block picked, its places lit
    VASSAL.counters.KeyBuffer.getBuffer().clear();
    VASSAL.counters.KeyBuffer.getBuffer().add(inf);
    screen(m, "moves-flat", inf.getPosition());
    GameModule.getGameModule().getPrefs().setValue("W200_ColourBlind", Boolean.TRUE);
    screen(m, "moves-colourblind", inf.getPosition());
    GameModule.getGameModule().getPrefs().setValue("W200_ColourBlind", Boolean.FALSE);
    if (System.getProperty("w200.pictures") != null) {
      // the welcome window, as a picture
      final Method build = cl.loadClass("waterloo200.Intro").getDeclaredMethod("build");
      build.setAccessible(true);
      final javax.swing.JDialog d = (javax.swing.JDialog) build.invoke(null);
      d.setSize(620, 1500);
      d.validate();
      final java.awt.Container cp = d.getContentPane();
      final javax.swing.JScrollPane sp = (javax.swing.JScrollPane) cp.getComponent(0);
      final java.awt.Component body = sp.getViewport().getView();
      body.setSize(body.getPreferredSize());
      body.doLayout();
      final java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(body.getWidth(), body.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
      final java.awt.Graphics2D g = img.createGraphics();
      body.printAll(g);
      g.dispose();
      javax.imageio.ImageIO.write(img, "png", new java.io.File(System.getProperty("w200.pictures"), "welcome.png"));
      d.dispose();
    }
    act("view", "Standing, perspective");
    screen(m, "moves-standing", inf.getPosition());
    act("view", "Flat");
    // a click on an empty lit Area moves the block there, as a drag would
    final java.lang.reflect.Field mf = m.getClass().getDeclaredField("moves");
    mf.setAccessible(true);
    final Object mv = mf.get(m);
    String target = null;
    for (String id : ok) {
      boolean empty = true;
      for (GamePiece p : Check.blocks()) if (area(p).startsWith("Main Map: Area " + id + " ") || area(p).equals("Main Map: Area " + id)) empty = false;
      if (empty && target == null) target = id;
    }
    expect("an empty lit Area to click", target != null, true);
    if (target != null) {
      final java.awt.Point c = m.mapToComponent(Check.centre("Area " + target));
      final java.awt.event.MouseEvent press = new java.awt.event.MouseEvent(m.getView(), java.awt.event.MouseEvent.MOUSE_PRESSED,
          0, 0, c.x, c.y, 1, false, java.awt.event.MouseEvent.BUTTON1);
      final java.awt.event.MouseEvent rel = new java.awt.event.MouseEvent(m.getView(), java.awt.event.MouseEvent.MOUSE_RELEASED,
          0, 0, c.x, c.y, 1, false, java.awt.event.MouseEvent.BUTTON1);
      final Method pr = mv.getClass().getDeclaredMethod("press", java.awt.event.MouseEvent.class);
      final Method re = mv.getClass().getDeclaredMethod("release", java.awt.event.MouseEvent.class);
      pr.setAccessible(true); re.setAccessible(true);
      expect("a click on a lit Area is taken", pr.invoke(mv, press), true);
      re.invoke(mv, rel);
      expect("and the block moves there", area(inf).startsWith("Main Map: Area " + target), true);
    }
    // dragging over a place it may not go: the No Entry sign at the pointer (in the picture)
    final Method over = mv.getClass().getDeclaredMethod("dragOver", java.awt.Point.class);
    over.setAccessible(true);
    VASSAL.counters.DragBuffer.getBuffer().clear();
    VASSAL.counters.DragBuffer.getBuffer().add(inf);
    // a place it may not go, near it: the first Area two steps away that is refused
    java.awt.Point no = null;
    for (Object id : ((java.util.Map<?, ?>) cl.loadClass("waterloo200.Data").getField("AREAS").get(null)).keySet()) {
      if (no != null || Boolean.TRUE.equals(judge(inf, (String) id)[0])) continue;
      final Object a = ((java.util.Map<?, ?>) cl.loadClass("waterloo200.Data").getField("AREAS").get(null)).get(id);
      final java.awt.Point c = new java.awt.Point(a.getClass().getField("x").getInt(a), a.getClass().getField("y").getInt(a));
      if (c.distance(inf.getPosition()) < 700 && c.distance(inf.getPosition()) > 250) no = c;
    }
    expect("a refused place near the block", no != null, true);
    over.invoke(mv, m.mapToComponent(no));
    screen(m, "moves-noentry", inf.getPosition());
    final Method end = mv.getClass().getDeclaredMethod("dragEnd");
    end.setAccessible(true);
    end.invoke(mv);
    VASSAL.counters.DragBuffer.getBuffer().clear();
    VASSAL.counters.KeyBuffer.getBuffer().clear();

    // the map's buttons (CCN UE's, where they fit): zoom in, zoom out, the whole board
    final java.lang.reflect.Field bf = m.getClass().getDeclaredField("buttons");
    bf.setAccessible(true);
    final Object bt = bf.get(m);
    final Method at = bt.getClass().getDeclaredMethod("at", int.class), press = bt.getClass().getDeclaredMethod("press", java.awt.Point.class);
    at.setAccessible(true); press.setAccessible(true);
    final double z0 = m.getZoom();
    final java.awt.Rectangle zin = (java.awt.Rectangle) at.invoke(bt, 0);
    expect("a press on the zoom-in button is taken", press.invoke(bt, new java.awt.Point(zin.x + 5, zin.y + 5)), true);
    expect("and zooms in", m.getZoom() > z0, true);
    final java.awt.Rectangle zout = (java.awt.Rectangle) at.invoke(bt, 1);
    press.invoke(bt, new java.awt.Point(zout.x + 5, zout.y + 5));
    expect("zoom out comes back", Math.abs(m.getZoom() - z0) < 0.05, true);
    expect("a press off the buttons is not theirs", press.invoke(bt, new java.awt.Point(zin.x - 50, zin.y + 5)), false);
    // the Area panel opens only over a badge (Overlay.badgeAt): on an Area's circle, not elsewhere in the Area
    final Method badge = cl.loadClass("waterloo200.Overlay").getDeclaredMethod("badgeAt", java.awt.Point.class);
    badge.setAccessible(true);
    final Object a57 = ((java.util.Map<?, ?>) cl.loadClass("waterloo200.Data").getField("AREAS").get(null)).get("57");
    final int ax = a57.getClass().getField("x").getInt(a57), ay = a57.getClass().getField("y").getInt(a57);
    expect("mouse-over: on Area 57's badge", badge.invoke(null, new java.awt.Point(ax + 10, ay - 10)) == a57, true);
    expect("mouse-over: not 150 px away in the Area", badge.invoke(null, new java.awt.Point(ax + 150, ay + 150)) == null, true);
    Check.side(was == null ? "Solitaire" : was);
  }

  /** The map window as the player sees it (the hand band included), saved with the pictures when asked. */
  static void screen(Map m, String name) throws Exception { screen(m, name, null); }

  /** As {@link #screen(Map, String)}, the window centred on this map point (when not on a screen). */
  static void screen(Map m, String name, java.awt.Point centre) throws Exception {
    final javax.swing.JComponent v = (javax.swing.JComponent) m.getView();
    final java.awt.Rectangle vis = centre == null ? v.getVisibleRect() : new java.awt.Rectangle();
    final java.lang.reflect.Field seen = engine.getClass().getClassLoader().loadClass("waterloo200.Hand").getDeclaredField("seen");
    seen.setAccessible(true);
    if (vis.width <= 0 || vis.height <= 0) {
      // a window not on a screen: the part a 1440 x 860 window would show, at the board's middle right
      final java.awt.Dimension d = v.getPreferredSize();
      vis.setBounds(Math.max(0, d.width - 1440), Math.max(0, d.height / 2 - 430), Math.min(1440, d.width), Math.min(860, d.height));
      if (centre != null) {
        final java.awt.Point c = m.mapToComponent(centre);
        vis.x = Math.max(0, Math.min(d.width - vis.width, c.x - vis.width / 2));
        vis.y = Math.max(0, Math.min(d.height - vis.height, c.y - vis.height / 2));
      }
      seen.set(null, vis);
    }
    final java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(vis.width, vis.height, java.awt.image.BufferedImage.TYPE_INT_RGB);
    final java.awt.Graphics2D g = img.createGraphics();
    g.translate(-vis.x, -vis.y);
    g.setClip(vis);
    try { m.paintRegion(g, vis, v); } finally { seen.set(null, null); }
    g.dispose();
    final String dir = System.getProperty("w200.pictures");
    if (dir != null) javax.imageio.ImageIO.write(img, "png", new java.io.File(dir, name + ".png"));
  }

  static void poolMask() throws Exception {
    final String was = VASSAL.build.module.PlayerRoster.getMySide();
    Check.side("Allies");
    final Deck d = pool("British");
    final GamePiece top = d.getPieceAt(d.getPieceCount() - 1);
    for (GamePiece p : d.asList()) expect("in the pool, hidden from its owner too", p.getName().contains("in the Reserve Pool"), true);
    // drawn by hand into its box on the table beside the board
    final Map pm = Check.mapNamed("Main Map");
    final java.awt.Rectangle box = pm.findZone("British Army, not yet deployed").getBounds();
    final VASSAL.build.module.map.PieceMover mover = pm.getComponentsOf(VASSAL.build.module.map.PieceMover.class).get(0);
    expect("the main map uses the rules mover", mover.getClass().getName(), "waterloo200.RulesMover");
    VASSAL.counters.DragBuffer.getBuffer().clear();
    VASSAL.counters.DragBuffer.getBuffer().add(top);
    mover.movePieces(pm, new java.awt.Point(box.x + box.width / 2, box.y + box.height / 2));
    VASSAL.counters.DragBuffer.getBuffer().clear();
    expect("drawn by hand: the owner sees it", top.getName().contains("in the Reserve Pool") || top.getName().endsWith("block"), false);
    expect("drawn by hand: still concealed from the enemy", top.getProperty("ObscuredToOthers"), true);
    screen(pm, "hand-drawn");   // the block drawn, in the British hand band
    // and back by its own command
    final String log = key(top, KeyEvent.VK_P);
    logged("back to the pool by hand", log, "a British block goes to the British Reserve Pool");
    expect("back in the pool, hidden again", top.getName().contains("in the Reserve Pool"), true);
    expect("British Reserve Pool after the round trip", poolSize("British"), 9);
    Check.side(was == null ? "Solitaire" : was);
  }

  static Deck pool(String faction) {
    for (GamePiece p : Check.mapNamed("Main Map").getAllPieces()) {
      if (p instanceof Deck && (faction + " Reserve Pool").equals(((Deck) p).getDeckName())) return (Deck) p;
    }
    return null;
  }

  /** The whole main map drawn in a view, at zoom 0.25; saved for the pictures when asked. */
  static java.awt.image.BufferedImage picture(Map m, int i) throws Exception {
    final double z0 = m.getZoom();
    final VASSAL.build.module.map.Zoomer zoomer = m.getComponentsOf(VASSAL.build.module.map.Zoomer.class).get(0);
    zoomer.setZoomFactor(Double.parseDouble(System.getProperty("w200.pictureZoom", "0.25")));
    final java.awt.Dimension d = m.getPreferredSize();
    final java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(d.width, d.height, java.awt.image.BufferedImage.TYPE_INT_RGB);
    final java.awt.Graphics2D g = img.createGraphics();
    g.setColor(java.awt.Color.WHITE);
    g.fillRect(0, 0, d.width, d.height);
    g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
    m.paintRegion(g, new java.awt.Rectangle(0, 0, d.width, d.height), m.getView());
    g.dispose();
    zoomer.setZoomFactor(z0);
    final String dir = System.getProperty("w200.pictures");
    if (dir != null) javax.imageio.ImageIO.write(img, "png", new java.io.File(dir, "view-" + i + ".png"));
    return img;
  }

  static String describe(String areaId) throws Exception {
    final ClassLoader cl = engine.getClass().getClassLoader();
    final Object areas = cl.loadClass("waterloo200.Data").getField("AREAS").get(null);
    final Object a = ((java.util.Map<String, Object>) areas).get(areaId);
    final Class<?> areaClass = cl.loadClass("waterloo200.Data$Area");
    return String.join("\n", (java.util.List<String>) cl.loadClass("waterloo200.Overlay").getMethod("describe", areaClass).invoke(null, a));
  }

  static GamePiece turnMarker() {
    for (GamePiece p : Check.pieces()) if ("TurnMarker".equals(p.getProperty("Unit"))) return p;
    return null;
  }
}
