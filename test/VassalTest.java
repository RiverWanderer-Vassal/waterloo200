import VASSAL.Info;
import VASSAL.build.GameModule;
import VASSAL.build.module.Chatter;
import VASSAL.build.module.Map;
import VASSAL.build.module.PlayerRoster;
import VASSAL.command.Command;
import VASSAL.counters.GamePiece;
import VASSAL.counters.Properties;
import VASSAL.counters.PropertyExporter;
import VASSAL.counters.Stack;
import VASSAL.tools.DataArchive;

import java.awt.event.InputEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.KeyStroke;

/**
 * CORE FILE (from the core repo, kept up to date by tools/sync-core.sh: change it in core, not here).
 * Shared helpers for headless tests: loads the .vmod the way Vassal does, starts a game from the setup stacks,
 * drives pieces by their key commands and reads what they write to the chat log. The game's own checks are in
 * Check.java, which calls {@link #main(String[], Body)}.
 * Usage: java -cp "out/test:$VASSAL_LIB/*" Check <module.vmod> [snapshot.png]
 * (Linux without a display: run under xvfb-run -a; build.sh does.)
 */
public class VassalTest {
  /** The game's checks, run once the module is loaded and a game started. */
  public interface Body { void run(GameModule gm) throws Exception; }

  protected static Map map;
  protected static int fails = 0;

  protected static List<GamePiece> all() {
    final List<GamePiece> l = new ArrayList<>();
    for (GamePiece p : map.getPieces()) {
      if (p instanceof Stack) l.addAll(((Stack) p).asList()); else l.add(p);
    }
    return l;
  }

  protected static GamePiece find(String name) {
    for (GamePiece p : all()) if (name.equals(p.getProperty("BasicName"))) return p;
    throw new RuntimeException("no piece " + name);
  }

  protected static String loc(GamePiece p) { return map.locationName(p.getPosition()); }

  /** Presses Ctrl+code on the piece; returns what it wrote to the chat log (the Report Action lines). */
  protected static String key(GamePiece p, int code) { return key(p, code, InputEvent.CTRL_DOWN_MASK); }

  protected static String key(GamePiece p, int code, int modifiers) {
    final StringBuilder log = new StringBuilder();
    // as Vassal does for a real key press: the snapshot lets Report Actions name the piece as it was
    p.setProperty(Properties.SNAPSHOT, ((PropertyExporter) p).getProperties());
    chat(p.keyEvent(KeyStroke.getKeyStroke(code, modifiers)), log);
    return log.toString().trim();
  }

  protected static void chat(Command c, StringBuilder log) {
    if (c == null) return;
    if (c instanceof Chatter.DisplayText) log.append(((Chatter.DisplayText) c).getMessage()).append('\n');
    for (Command s : c.getSubCommands()) chat(s, log);
  }

  protected static void expect(String what, Object got, Object want) {
    final boolean ok = String.valueOf(want).equals(String.valueOf(got));
    if (!ok) fails++;
    System.out.println((ok ? "ok   " : "FAIL ") + what + ": " + got + (ok ? "" : "   (want " + want + ")"));
  }

  /** Logs are essential: every action must say what it did in the chat log, with no grid coordinates. */
  protected static void logged(String what, String log, String want) {
    expect(what + " is logged", log.contains(want), true);
    expect(what + " log names no grid square", log.matches("(?s).*\\b[A-Z][0-9]{1,2}\\b.*"), false);
  }

  /** Vassal's own drawing of the map (boards and pieces) to a PNG, at the map's starting zoom. */
  protected static void snapshot(String file) throws Exception {
    final java.awt.Dimension d = map.getView().getPreferredSize();
    final java.awt.Rectangle r = new java.awt.Rectangle(0, 0, d.width, d.height);
    final java.awt.image.BufferedImage img =
      new java.awt.image.BufferedImage(d.width, d.height, java.awt.image.BufferedImage.TYPE_INT_RGB);
    final java.awt.Graphics2D g = img.createGraphics();
    for (int i = 0; i < 6; i++) {   // board tiles load asynchronously: repaint until they are in
      map.paintRegion(g, r, map.getView());
      Thread.sleep(1000);
    }
    map.paintRegion(g, r, map.getView());
    g.dispose();
    javax.imageio.ImageIO.write(img, "png", new java.io.File(file));
    System.out.println("snapshot " + file);
  }

  /** Loads the module, starts a game, runs the game's checks, writes the snapshot, exits 0 only if all passed. */
  public static void main(String[] a, Body body) {
    try {
      final GameModule gm = start(a[0]);
      body.run(gm);
      if (a.length > 1) snapshot(a[1]);
    }
    catch (Throwable t) {
      t.printStackTrace();
      System.out.println("FAIL " + t);
      System.exit(1);
    }
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILURES");
    System.exit(fails == 0 ? 0 : 1);
  }

  static GameModule start(String vmod) throws Exception {
    // a modal dialog would hang a headless run: give up after two minutes
    final Thread watchdog = new Thread(() -> {
      try { Thread.sleep(120_000); } catch (InterruptedException e) { return; }
      System.out.println("FAIL timed out (a dialog open?)");
      Runtime.getRuntime().halt(2);
    });
    watchdog.setDaemon(true);
    watchdog.start();
    Info.setConfig(new VASSAL.launch.StandardConfig());
    {   // the Player's menu manager, which module components expect to exist
      final java.lang.reflect.Constructor<?> c =
        Class.forName("VASSAL.launch.Player$PlayerMenuManager").getDeclaredConstructor();
      c.setAccessible(true);
      c.newInstance();
    }
    GameModule.init(new GameModule(new DataArchive(vmod)));
    final GameModule gm = GameModule.getGameModule();
    // no side-picking dialog, no new-game wizard
    for (PlayerRoster r : gm.getComponentsOf(PlayerRoster.class)) gm.getGameState().removeGameComponent(r);
    final java.lang.reflect.Field wf = GameModule.class.getDeclaredField("wizardSupport");
    wf.setAccessible(true);
    wf.set(gm, new VASSAL.build.module.WizardSupport() { @Override public void showGameSetupWizard() { } });
    // no "start a log file?" question (Vassal asks at game start if the player's preference says so)
    for (String pref : new String[] {VASSAL.build.module.BasicLogger.PROMPT_NEW_LOG_START,
                                     VASSAL.build.module.BasicLogger.PROMPT_NEW_LOG_END}) {
      if (gm.getPrefs().getOption(pref) != null) gm.getPrefs().setValue(pref, Boolean.FALSE);
    }
    // on the EDT: off it, setup can deadlock with the chat log
    javax.swing.SwingUtilities.invokeAndWait(() -> { gm.getGameState().setup(false); gm.getGameState().setup(true, false); });
    map = gm.getComponentsOf(Map.class).get(0);
    System.out.println("loaded " + gm.getGameName() + " v" + gm.getGameVersion());
    expect("game started", gm.getGameState().isGameStarted(), true);
    return gm;
  }
}
