import VASSAL.build.GameModule;
import VASSAL.build.module.Map;
import VASSAL.counters.GamePiece;
import VASSAL.counters.Stack;

import java.awt.Point;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;

/**
 * Waterloo 200's own headless checks (game file: edit freely). The shared helpers (key, expect, logged...) are in
 * VassalTest.java, a core file. Every command in build.py and every action of the rules code has a check here,
 * with logged(...) for its chat line.
 */
public class Check extends VassalTest {

  public static void main(String[] a) {
    System.setProperty("VASSAL.discord", "false");  // a test run never changes the Discord status of whoever runs it
    System.setProperty("w200.test", "true");       // no welcome window, no sounds
    // the games' logs go under out/, never into the player's Documents (core rule: tests never write the player's files)
    System.setProperty("vmcore.logs", new java.io.File("out/logs").getAbsolutePath());
    VassalTest.main(a, Check::run);
  }

  static Map mapNamed(String name) {
    for (Map m : Map.getMapList()) if (name.equals(m.getMapName())) return m;
    throw new RuntimeException("no map " + name);
  }

  /** Every piece on every map. */
  static List<GamePiece> pieces() {
    final List<GamePiece> l = new ArrayList<>();
    for (Map m : Map.getMapList()) {
      for (GamePiece p : m.getPieces()) {
        if (p instanceof Stack) l.addAll(((Stack) p).asList()); else l.add(p);
      }
    }
    return l;
  }

  static List<GamePiece> blocks() {
    final List<GamePiece> l = new ArrayList<>();
    for (GamePiece p : pieces()) if ("Block".equals(p.getProperty("Unit"))) l.add(p);
    return l;
  }

  static GamePiece block(String name) {
    for (GamePiece p : blocks()) if (name.equals(p.getProperty("UnitName"))) return p;
    throw new RuntimeException("no block " + name);
  }

  static String where(GamePiece p) {
    return p.getMap() == null ? "nowhere" : p.getMap().getMapName() + ": " + p.getMap().locationName(p.getPosition());
  }

  static Point centre(String areaLabel) {
    final Map m = mapNamed("Main Map");
    for (VASSAL.build.module.map.boardPicker.board.mapgrid.Zone z :
           m.getAllDescendantComponentsOf(VASSAL.build.module.map.boardPicker.board.mapgrid.Zone.class)) {
      if (z.getName().equals(areaLabel)) {
        final java.awt.Rectangle r = z.getBounds();
        // the zone's own polygon bounds are board coordinates; the board sits at the map's edge (0,0)
        for (int dy = 0; dy < r.height; dy += 4) {
          final Point p = new Point(r.x + r.width / 2, r.y + r.height / 2 + (dy % 2 == 0 ? dy / 2 : -dy / 2));
          if (z.contains(p)) return p;
        }
      }
    }
    throw new RuntimeException("no area " + areaLabel);
  }

  static void home(GamePiece p, String box) {
    final Map m = mapNamed("Main Map");
    final java.awt.Rectangle r = m.findZone(box).getBounds();
    Point at = new Point(r.x + r.width / 2, r.y + r.height / 2);
    if (box.endsWith("not yet deployed")) {
      // a hand: each block on a place of its own (Ops.freePlace: 20 apart, 20 in from the edges)
      search:
      for (int y = r.y + 20; y < r.y + r.height - 20; y += 20) {
        for (int x = r.x + 20; x < r.x + r.width - 20; x += 20) {
          boolean taken = false;
          for (GamePiece q : m.getPieces()) if (q != p && q.getPosition() != null && q.getPosition().distance(x, y) < 10) { taken = true; break; }
          if (!taken) { at = new Point(x, y); break search; }
        }
      }
    }
    m.placeOrMerge(p, at);
    expect(p.getProperty("UnitName") + " back in its box", where(p), "Main Map: " + box);
  }

  /** Plays as this side from now on (the tests have no side-picking dialog). */
  @SuppressWarnings("unchecked")
  public static void side(String side) throws Exception {
    final VASSAL.build.module.PlayerRoster r =
      GameModule.getGameModule().getComponentsOf(VASSAL.build.module.PlayerRoster.class).get(0);
    final java.lang.reflect.Field f = VASSAL.build.module.PlayerRoster.class.getDeclaredField("players");
    f.setAccessible(true);
    final List<VASSAL.build.module.PlayerRoster.PlayerInfo> ps = (List<VASSAL.build.module.PlayerRoster.PlayerInfo>) f.get(r);
    ps.clear();
    ps.add(new VASSAL.build.module.PlayerRoster.PlayerInfo(GameModule.getActiveUserId(), "Tester", side));
  }

  /** The checks run on Swing's event thread, as Vassal's own actions do (Vassal updates its piece index there). */
  static void run(GameModule gm) throws Exception {
    final Exception[] err = new Exception[1];
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      try { body(gm); } catch (Exception e) { err[0] = e; }
    });
    if (err[0] != null) throw err[0];
  }

  static void body(GameModule gm) throws Exception {
    side("Solitaire");
    // the player aid pages: a Chart that fails to build is dropped with only an error dialog
    expect("player aid pages built", gm.getAllDescendantComponentsOf(VASSAL.build.widget.Chart.class).size(), 2);
    // Help > How to use this module: Vassal unpacks help/How_to_use_this_module (a zip) and opens index.html
    for (VASSAL.build.module.documentation.BrowserHelpFile h :
           gm.getAllDescendantComponentsOf(VASSAL.build.module.documentation.BrowserHelpFile.class)) {
      final java.lang.reflect.Method ex = VASSAL.build.module.documentation.BrowserHelpFile.class.getDeclaredMethod("extractContents");
      ex.setAccessible(true);
      ex.invoke(h);
      final java.lang.reflect.Method rg = VASSAL.build.module.documentation.BrowserHelpFile.class.getDeclaredMethod("regenerateUrl");
      rg.setAccessible(true);
      final java.net.URL u = (java.net.URL) rg.invoke(h);
      expect("help page unpacked", u != null && "file".equals(u.getProtocol()) && new java.io.File(u.toURI()).isFile(), true);
    }
    final List<GamePiece> bs = blocks();
    expect("blocks", bs.size(), 116);
    int f = 0, b = 0, p = 0;
    for (GamePiece g : bs) {
      final Object fac = g.getProperty("Faction");
      if ("French".equals(fac)) f++; else if ("British".equals(fac)) b++; else if ("Prussian".equals(fac)) p++;
    }
    expect("French blocks", f, 54);
    expect("British blocks", b, 42);
    expect("Prussian blocks", p, 20);
    // the armies not yet deployed are the sides' hands (Mark, 3 Dec 2026: "have the deployement window like a plalyer
    // hand"): on the map each block keeps a place of its own in its hand's hidden place, so a click in the band finds it
    int shared = 0, waiting = 0;
    for (GamePiece q : pieces()) {
      final Object fac = q.getProperty("Faction");
      if (!"French".equals(fac) && !"British".equals(fac)) continue;
      if (q.getPosition() == null || q.getPosition().x < 4961 || q.getParent() instanceof VASSAL.counters.Deck) continue;
      waiting++;
      if (q.getParent() != null && q.getParent().getPieceCount() > 1) shared++;
    }
    expect("blocks in the hands", waiting, 96);
    expect("each block in a hand has its own place", shared, 0);
    if (System.getProperty("w200.pictures") != null && gm.getComponentsOf(VASSAL.build.AbstractConfigurable.class).stream()
          .anyMatch(c -> c.getClass().getName().endsWith(".Engine"))) {
      CheckRules.find(gm);
      CheckRules.act("view", "Standing, perspective");
      CheckRules.picture(mapNamed("Main Map"), 9);
      CheckRules.act("view", "Flat");
    }

    final GamePiece well = block("Wellington");
    expect("Wellington starts", where(well), "Main Map: British Army, not yet deployed");
    expect("Wellington starts concealed", well.getProperty("ObscuredToOthers"), true);
    expect("concealed name in logs", well.getProperty("LogName"), "a British block");
    expect("Wellington full strength", well.getProperty("Strength"), "full strength");

    // put a block on the map, in an Area, then reduce, restore, eliminate it
    final Map main = mapNamed("Main Map");
    final GamePiece som = block("Somerset");
    main.placeOrMerge(som, centre("Area 52 (Château de Goumont)"));
    expect("Somerset placed", where(som), "Main Map: Area 52 (Château de Goumont)");
    String log = key(som, KeyEvent.VK_R);
    logged("reduce", log, "a British block loses a step in Area 52 (Château de Goumont) (now one step lost)");
    expect("reduced: rotated a quarter turn", som.getProperty("Step_Facing"), 4);
    log = key(som, KeyEvent.VK_T);
    logged("restore", log, "regains a step in Area 52 (Château de Goumont) (now full strength)");
    expect("restored", som.getProperty("Step_Facing"), 1);
    log = key(som, KeyEvent.VK_E);
    logged("elimination", log, "Somerset is eliminated in Area 52 (Château de Goumont)");
    expect("eliminated British block goes to the morale track", where(som), "Main Map: British Morale 10");
    final GamePiece pon = block("Ponsonby");
    key(pon, KeyEvent.VK_E);
    expect("the next goes to the next box", where(pon), "Main Map: British Morale 9");
    // a Prussian eliminated goes under the Prussian losses icon at the board's edge (they do not count for Morale)
    final GamePiece pir = block("Pirch");
    final Point pirAt = new Point(pir.getPosition());
    key(pir, KeyEvent.VK_E);
    expect("an eliminated Prussian goes to the Prussian losses", where(pir), "Main Map: Prussian Eliminated");
    mapNamed("Main Map").placeOrMerge(pir, pirAt);
    expect("Pirch back with his corps", where(pir), "Main Map: Prussian II Corps (green), arriving on turn 4");

    final GamePiece pr = block("Blücher");
    expect("Blücher starts", where(pr), "Main Map: Prussian IV Corps (red), arriving on turn 3");
    // everything on the main map (Mark, 3 Dec 2026: "no separate window")
    expect("Pirch waits by turn 4", where(block("Pirch")), "Main Map: Prussian II Corps (green), arriving on turn 4");
    expect("Zieten waits by turn 5", where(block("Zieten")), "Main Map: Prussian I Corps (blue), arriving on turn 5");
    expect("no separate pools window", Map.getMapList().size(), 1);

    final GamePiece fr = block("Napoleon");
    log = key(fr, KeyEvent.VK_P);
    logged("to the pool", log, "a French block goes to the French Reserve Pool");
    expect("in the pool", where(fr).startsWith("Main Map: French Reserve Pool"), true);

    // back where they started, for the rules checks' game
    for (String n : new String[] {"Somerset", "Ponsonby"}) home(block(n), "British Army, not yet deployed");
    home(fr, "French Army, not yet deployed");

    final boolean custom = gm.getComponentsOf(VASSAL.build.AbstractConfigurable.class).stream()
      .anyMatch(c -> c.getClass().getName().endsWith(".Engine"));
    expect("custom code loaded from the module", custom, !"false".equals(System.getProperty("expect.custom")));
    if (custom) { CheckRules.tutorial(gm); CheckRules.run(gm); CheckBot.run(gm); CheckDiscord.run(gm); CheckFair.run(gm); CheckRuleBooks.run(gm);
      CheckVmcore.run(gm, CheckRules.engine.getClass().getClassLoader()); }
    CheckI18n.run(gm);
  }
}
