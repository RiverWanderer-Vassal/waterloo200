import VASSAL.build.GameModule;
import java.awt.Component;
import java.awt.Container;
import java.awt.Point;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;

/**
 * The shared pieces in java/src/vmcore (made to move into vassal-module-core whole), tested apart from the game's own
 * checks: every game logged on its own with its chat indexed and saved beside it (GameLogs, ChatLog, LogSaver), and
 * where the chat sits (ChatDock, ChatPlace). Knows no game: the module's name comes from module.json's "name".
 * The logs go under out/ (system property vmcore.logs, set by Check), never into the player's Documents.
 */
public class CheckVmcore extends VassalTest {
  static ClassLoader cl;

  static Class<?> k(String n) throws Exception { return Class.forName("vmcore." + n, true, cl); }
  static Object call(Object o, String m) throws Exception {
    final Method x = (o instanceof Class ? (Class<?>) o : o.getClass()).getDeclaredMethod(m);
    x.setAccessible(true);
    return x.invoke(o instanceof Class ? null : o);
  }
  static Object field(Class<?> c, Object o, String f) throws Exception {
    final Field x = c.getDeclaredField(f);
    x.setAccessible(true);
    return x.get(o);
  }

  static void run(GameModule gm, ClassLoader loader) throws Exception {
    cl = loader;
    logs(gm);
    chat(gm);
  }

  /** A game is logged to its own folder under the logs folder, rewritten as it goes, with its chat beside it. */
  static void logs(GameModule gm) throws Exception {
    final Class<?> gl = k("GameLogs");
    final Object logs = gl.getMethod("get").invoke(null);
    expect("vmcore logs: installed", logs != null, true);
    final File folder = (File) gl.getMethod("folder").invoke(logs);
    System.out.println("vmcore logs: folder " + folder);
    expect("vmcore logs: under the tests' own folder", folder.getPath().startsWith(System.getProperty("vmcore.logs")), true);
    call(logs, "begin");
    final File f = (File) gl.getMethod("current").invoke(logs);
    expect("vmcore logs: a game is being logged", f != null, true);
    if (f == null) return;
    System.out.println("vmcore logs: " + f);
    expect("vmcore logs: one folder per game", f.getParentFile().getParentFile().equals(folder), true);
    expect("vmcore logs: the log is in a folder of its own name", f.getName().equals(f.getParentFile().getName() + ".vlog"), true);
    // something to log: a chat line, which also goes to the chat file with its index
    gm.getChatter().send("<Test> - the logs test  [t1.0.0]");
    gm.sendAndLog(new VASSAL.build.module.Chatter.DisplayText(gm.getChatter(), "- a logged line"));
    final Object pos = ((java.util.function.Supplier<?>) field(k("ChatLog"), null, "position")).get();
    System.out.println("vmcore logs: position " + pos);
    expect("vmcore logs: the game's position for the index", pos != null && pos.toString().matches("t\\d+\\.\\d+\\.\\d+"), true);
    call(k("ChatLog"), "scan");
    gl.getMethod("writeNow").invoke(logs);
    expect("vmcore logs: the log written", f.isFile() && f.length() > 0, true);
    try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(f)) {
      expect("vmcore logs: a Vassal saved game inside", z.getEntry("savedGame") != null, true);
    }
    final File chat = (File) gl.getMethod("chatFile", File.class).invoke(null, f);
    expect("vmcore logs: the chat saved beside the log", chat.isFile(), true);
    if (chat.isFile()) {
      final String text = new String(Files.readAllBytes(chat.toPath()), StandardCharsets.UTF_8);
      System.out.println("vmcore logs: chat file:\n" + text.trim());
      expect("vmcore logs: chat lines end with their index", text.matches("(?s).*This game is logged to .*  \\[t\\d+\\.\\d+\\.\\d+\\].*"), true);
    }
    // the game closing writes it and lets it go; the next game has a log of its own
    call(logs, "end");
    expect("vmcore logs: let go when the game closes", gl.getMethod("current").invoke(logs) == null, true);
  }

  /** The chat moves between its places, and the map keeps the rest of the window. */
  static void chat(GameModule gm) throws Exception {
    final Class<?> cp = k("ChatPlace");
    // the module installs it once Vassal has docked its map (later on the event thread): here at once, as the module does
    final String json = new String(Files.readAllBytes(new File("module.json").toPath()), StandardCharsets.UTF_8);
    final String shortName = json.replaceAll("(?s).*\"short\"\\s*:\\s*\"([^\"]*)\".*", "$1"), name = json.replaceAll("(?s).*\"name\"\\s*:\\s*\"([^\"]*)\".*", "$1");
    k("ChatDock").getMethod("install", String.class, String.class).invoke(null, shortName, name);
    expect("vmcore chat: installed in the main window", (Boolean) cp.getMethod("installed").invoke(null), true);
    final JComponent chat = gm.getChatter();
    final Component map = Check.mapNamed("Main Map").getView();
    final Class<?> place = k("ChatPlace$Place");
    final Method set = cp.getMethod("setPlace", place);
    for (String p : new String[] {"BELOW", "RIGHT", "LEFT", "WINDOW", "LINE", "BELOW"}) {
      set.invoke(null, Enum.valueOf(place.asSubclass(Enum.class), p));
      gm.getPlayerWindow().validate();
      layout(gm.getPlayerWindow());
      final boolean inWindow = SwingUtilities.getWindowAncestor(chat) != gm.getPlayerWindow();
      final Component pw = gm.getPlayerWindow().getContentPane();
      final Point c = inWindow || !chat.isVisible() ? null : SwingUtilities.convertPoint(chat, 0, 0, pw), m = SwingUtilities.convertPoint(map.getParent(), 0, 0, pw);
      final String n = "vmcore chat: " + p;
      System.out.println(n + ": chat at " + c + (inWindow ? " (own window)" : "") + ", map at " + m);
      switch (p) {
        case "BELOW": expect(n + ", under the map", !inWindow && c != null && c.y > m.y, true); break;
        case "RIGHT": expect(n + ", right of the map", !inWindow && c != null && c.x > m.x, true); break;
        case "LEFT": expect(n + ", left of the map", !inWindow && c != null && c.x < m.x, true); break;
        case "WINDOW": expect(n + ", a window of its own", inWindow && SwingUtilities.getWindowAncestor(chat).isVisible(), true); break;
        default: expect(n + ", only the typing line", !inWindow, true);
      }
    }
    // Vassal's own half above the map, empty now, takes no room
    final Object outer = field(k("ChatDock"), null, "outer");
    expect("vmcore chat: Vassal's empty top half folded", outer instanceof javax.swing.JSplitPane && ((javax.swing.JSplitPane) outer).getDividerLocation() <= 1, true);
  }

  static void layout(Container c) {
    c.doLayout();
    for (Component x : c.getComponents()) if (x instanceof Container) layout((Container) x);
  }
}
