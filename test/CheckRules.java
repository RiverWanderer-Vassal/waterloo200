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
    return log.toString().trim();
  }

  static String move(GamePiece p, String area) throws Exception {
    final StringBuilder log = new StringBuilder();
    chat((Command) moveTo.invoke(engine, p, area), log);
    return log.toString().trim();
  }

  static String prop(String name) {
    return GameModule.getGameModule().getMutableProperty(name).getPropertyValue();
  }

  static GamePiece id(String blockId) {
    for (GamePiece p : Check.blocks()) if (blockId.equals(p.getProperty("BlockId"))) return p;
    throw new RuntimeException("no block " + blockId);
  }

  static String area(GamePiece p) { return Check.where(p); }

  static int poolSize(String faction) {
    for (GamePiece p : Check.mapNamed("Pools and Losses").getAllPieces()) {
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

    // fog of war: the other side does not see a concealed block
    Check.side("Allies");
    expect("a French block is hidden from the Allies", id("France-002").getProperty(VASSAL.counters.Properties.OBSCURED_TO_ME), true);
    Check.side("French");
    expect("the French see their own block", id("France-002").getProperty(VASSAL.counters.Properties.OBSCURED_TO_ME), false);

    // ---- a French Tactical Action (6.2)
    log = act("impulse", "Tactical");
    logged("Tactical Action", log, "Turn 1: the French play a Tactical Action");
    log = key(id("France-002"), KeyEvent.VK_V);
    logged("activation", log, "d'Erlon is activated (Tactical Range 2 Areas)");
    expect("activated Tactical Leaders", prop("Activated"), "France-002");
    log = key(id("France-003"), KeyEvent.VK_V);
    logged("artillery activation", log, "I Corps Artillery is activated");

    // a move too far for an infantry: from Area 72 to Area 44 (and an engagement beyond the one allowed)
    GamePiece inf72 = null;
    for (GamePiece p : Check.blocks()) {
      final Object b = p.getProperty("BlockId");    // not one of the blocks used in the battle below
      if ("Main Map: Area 72".equals(area(p)) && inf72 == null && !"France-006".equals(b) && !"France-007".equals(b)) inf72 = p;
    }
    log = move(inf72, "44");
    logged("MP check", log, "Rules check (6.2.2)");
    expect("the move is made all the same", area(inf72), "Main Map: Area 44 (Papelotte)");

    // a battle in Area 57: Charlet and Bourgeois against Somerset, with d'Erlon and the I Corps Artillery next door
    put(id("France-006"), "Area 57", -30);
    put(id("France-007"), "Area 57", -30);
    put(id("British-004"), "Area 57", 60);
    log = act("battle", "57", "France-003");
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

    // the 3D view: on by default, a block's outline takes in its body; the flat 2D view is the face alone
    final Class<?> view = engine.getClass().getClassLoader().loadClass("waterloo200.View");
    final GamePiece som = id("British-004");
    expect("3D view on by default", view.getMethod("threeD").invoke(null), true);
    final java.awt.Rectangle b3 = som.boundingBox();
    view.getMethod("set", String.class, Object.class).invoke(null, "W200_3D", false);
    final java.awt.Rectangle b2 = som.boundingBox();
    expect("3D outline larger than 2D", b3.width > b2.width && b3.height > b2.height, true);
    view.getMethod("set", String.class, Object.class).invoke(null, "W200_3D", true);
    // a 16 x 16 x 8 mm block standing on edge, seen from the south-east at 45 degrees: 16 cos 45 + 8 sin 45 mm wide,
    // (16 sin 45 + 8 cos 45) sin 45 + 16 cos 45 mm high, at 82/16 pixels per mm
    final double k = 82.0 / 16, r = Math.sqrt(0.5);
    expect("3D width in proportion", Math.abs(b3.width - 6 - (16 * r + 8 * r) * k) <= 2, true);
    expect("3D height in proportion", Math.abs(b3.height - 6 - ((16 * r + 8 * r) * r + 16 * r) * k) <= 2, true);
    view.getMethod("set", String.class, Object.class).invoke(null, "W200_Tilt", "High");
    expect("a higher viewing angle shows less of the face", som.boundingBox().height < b3.height, true);
    view.getMethod("set", String.class, Object.class).invoke(null, "W200_Tilt", "Medium");

    // a step lost at minimum strength eliminates (3.6)
    final GamePiece bruno = id("France-004");
    key(bruno, KeyEvent.VK_R);
    log = key(bruno, KeyEvent.VK_R);
    logged("elimination at minimum", log, "Bruno is eliminated");
    expect("Bruno on the French Morale track", area(bruno), "Main Map: French Morale 10");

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
    Check.side("French");
    act("impulse", "Pass");
    log = act("endImpulse");
    logged("two passes", log, "Two consecutive passes: the Reorganization Phase");
    Check.side("Allies");
    log = act("reorganize", "British");
    logged("Wellington reorganizes", log, "Wellington is activated in Area 3 (Mont St. Jean) (Strategic Value 4)");
    logged("British reinforcements", log, "4 British Reinforcements drawn at random");
    expect("Wellington reduced", Check.block("Wellington").getProperty("Step_Facing"), 4);
    Check.side("French");
    log = act("reorganize", "French");
    logged("d'Erlon restored", log, "Tactical Leaders restored: d'Erlon");
    expect("d'Erlon back to full strength", id("France-002").getProperty("Step_Facing"), 1);
    log = act("endTurn");
    logged("unplaced reinforcements", log, "8 Reinforcements were not placed and go back to the Reserve Pool");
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

    // ---- Sudden Death: Napoleon killed
    log = key(Check.block("Napoleon"), KeyEvent.VK_E);
    logged("sudden death", log, "Sudden Death: Napoleon is killed. Decisive Victory for the Allies.");
    expect("game over", prop("Phase"), "Over");
  }

  /** The mouse-over panel's lines for an Area, joined by newlines. */
  @SuppressWarnings("unchecked")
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
