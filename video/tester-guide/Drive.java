import VASSAL.build.GameModule;
import VASSAL.build.module.Map;
import VASSAL.counters.GamePiece;
import VASSAL.counters.Stack;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/** Video driver: starts Vassal's Player in this JVM and takes commands on localhost:7777, one per line. */
public class Drive {
  static Robot robot;
  static long t0 = System.nanoTime();
  static PrintWriter cues;

  public static void main(String[] a) throws Exception {
    robot = new Robot();
    robot.setAutoDelay(0);
    cues = new PrintWriter(new FileWriter("/tmp/vid/cues.txt", true), true);
    Thread t = new Thread(Drive::serve); t.setDaemon(true); t.start();
    VASSAL.launch.Player.main(a);
  }

  static void serve() {
    try (ServerSocket ss = new ServerSocket(7777, 5, InetAddress.getLoopbackAddress())) {
      while (true) {
        try (Socket s = ss.accept();
             BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), "UTF-8"));
             PrintWriter out = new PrintWriter(new OutputStreamWriter(s.getOutputStream(), "UTF-8"), true)) {
          String line;
          while ((line = in.readLine()) != null) {
            String r;
            try { r = run(line.trim()); } catch (Throwable e) { StringWriter w = new StringWriter(); e.printStackTrace(new PrintWriter(w)); r = "ERR " + w; }
            out.println(r); out.println(".");
          }
        } catch (Exception e) { e.printStackTrace(); }
      }
    } catch (Exception e) { e.printStackTrace(); }
  }

  static String strip(String s) { return s == null ? "" : s.replaceAll("<[^>]*>", "").replace("&nbsp;", " ").replace("&gt;", ">").replace("&lt;", "<").replace("&amp;", "&").trim(); }

  static String text(Component c) {
    if (c instanceof AbstractButton) return strip(((AbstractButton) c).getText());
    if (c instanceof JLabel) return strip(((JLabel) c).getText());
    if (c instanceof JTextComponent0) return "";
    return null;
  }
  interface JTextComponent0 {}

  static List<Component> visible() {
    List<Component> l = new ArrayList<>();
    for (Window w : Window.getWindows()) if (w.isShowing()) walk(w, l);
    return l;
  }
  static void walk(Component c, List<Component> l) {
    if (!c.isShowing()) return;
    l.add(c);
    if (c instanceof JMenu) for (Component k : ((JMenu) c).getMenuComponents()) walk(k, l);
    if (c instanceof Container) for (Component k : ((Container) c).getComponents()) walk(k, l);
  }

  static Component find(String want, int nth) {
    int i = 0;
    if (want.startsWith("=")) { String w2 = want.substring(1); for (Component c : visible()) { String t = text(c); if (w2.equals(t) && i++ == nth) return c; } return null; }
    for (Component c : visible()) {
      String t = text(c);
      if (t != null && !t.isEmpty() && t.contains(want)) { if (i++ == nth) return c; }
    }
    // tooltips
    for (Component c : visible()) {
      if (c instanceof JComponent) { String tt = strip(((JComponent) c).getToolTipText()); if (tt.contains(want) && i++ == nth) return c; }
    }
    return null;
  }

  static Point centre(Component c) { Point p = c.getLocationOnScreen(); return new Point(p.x + c.getWidth() / 2, p.y + c.getHeight() / 2); }

  static void glide(int x, int y, int ms) {
    Point p = MouseInfo.getPointerInfo().getLocation();
    int steps = Math.max(1, ms / 15);
    for (int i = 1; i <= steps; i++) {
      double f = (double) i / steps; f = f * f * (3 - 2 * f);
      robot.mouseMove((int) Math.round(p.x + (x - p.x) * f), (int) Math.round(p.y + (y - p.y) * f));
      robot.delay(15);
    }
  }
  static void click(int x, int y) { glide(x, y, 500); robot.delay(150); robot.mousePress(InputEvent.BUTTON1_DOWN_MASK); robot.delay(60); robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK); robot.delay(250); }

  static Map map() { for (Map m : Map.getMapList()) if ("Main Map".equals(m.getMapName())) return m; return Map.getMapList().get(0); }

  static GamePiece piece(String key) {
    for (GamePiece p : map().getAllPieces()) {
      List<GamePiece> l = p instanceof Stack ? ((Stack) p).asList() : Collections.singletonList(p);
      for (GamePiece q : l) if (key.equals(q.getProperty("BlockId")) || key.equals(q.getProperty("BasicName")) || key.equals(q.getName())) return q;
    }
    return null;
  }
  static Point screenOf(Point mapPt) {
    Map m = map(); Point c = m.mapToComponent(mapPt); Point o = m.getView().getLocationOnScreen(); return new Point(o.x + c.x, o.y + c.y);
  }
  static Object engine() {
    for (VASSAL.build.AbstractConfigurable c : GameModule.getGameModule().getComponentsOf(VASSAL.build.AbstractConfigurable.class))
      if (c.getClass().getName().endsWith(".Engine")) return c;
    return null;
  }

  static String run(String line) throws Exception {
    String[] w = line.split(" ", 2); String cmd = w[0]; String arg = w.length > 1 ? w[1] : "";
    switch (cmd) {
      case "cue": cues.printf("%.3f %s%n", (System.nanoTime() - t0) / 1e9, arg); return "ok";
      case "wait": Thread.sleep(Long.parseLong(arg)); return "ok";
      case "list": {
        StringBuilder b = new StringBuilder();
        for (Component c : visible()) { String t = text(c); if (t != null && !t.isEmpty()) { Point p = c.getLocationOnScreen(); b.append(c.getClass().getSimpleName()).append(" [").append(p.x).append(',').append(p.y).append(' ').append(c.getWidth()).append('x').append(c.getHeight()).append("] ").append(t.length() > 90 ? t.substring(0, 90) : t).append('\n'); } }
        return b.toString();
      }
      case "windows": { StringBuilder b = new StringBuilder(); for (Window x : Window.getWindows()) if (x.isShowing()) b.append(x.getClass().getName()).append(' ').append(x.getBounds()).append(' ').append(x instanceof Frame ? ((Frame) x).getTitle() : x instanceof Dialog ? ((Dialog) x).getTitle() : "").append('\n'); return b.toString(); }
      case "bounds": { // title|x|y|w|h
        String[] q = arg.split("\\|"); for (Window x : Window.getWindows()) { String t = x instanceof Frame ? ((Frame) x).getTitle() : x instanceof Dialog ? ((Dialog) x).getTitle() : ""; if (x.isShowing() && t != null && t.contains(q[0])) { final Window xx = x; SwingUtilities.invokeAndWait(() -> { xx.setBounds(Integer.parseInt(q[1]), Integer.parseInt(q[2]), Integer.parseInt(q[3]), Integer.parseInt(q[4])); xx.validate(); }); return "ok " + t; } } return "none";
      }
      case "click": case "hover": { // text[#n]
        int n = 0; String t = arg; int h = arg.lastIndexOf('#'); if (h > 0) { n = Integer.parseInt(arg.substring(h + 1)); t = arg.substring(0, h); }
        Component c = find(t, n); if (c == null) return "notfound " + t;
        Point p = centre(c); if (cmd.equals("click")) click(p.x, p.y); else glide(p.x, p.y, 500); return "ok " + p;
      }
      case "menu": { for (String part : arg.split(">")) { Component c = null; for (int i = 0; i < 30 && c == null; i++) { c = find(part.trim(), 0); if (c == null) Thread.sleep(100); } if (c == null) return "notfound " + part; Point p = centre(c); click(p.x, p.y); Thread.sleep(400); } return "ok"; }
      case "xy": { String[] q = arg.split(" "); click(Integer.parseInt(q[0]), Integer.parseInt(q[1])); return "ok"; }
      case "move": { String[] q = arg.split(" "); glide(Integer.parseInt(q[0]), Integer.parseInt(q[1]), q.length > 2 ? Integer.parseInt(q[2]) : 600); return "ok"; }
      case "rclick": { String[] q = arg.split(" "); glide(Integer.parseInt(q[0]), Integer.parseInt(q[1]), 500); robot.mousePress(InputEvent.BUTTON3_DOWN_MASK); robot.delay(60); robot.mouseRelease(InputEvent.BUTTON3_DOWN_MASK); return "ok"; }
      case "drag": { String[] q = arg.split(" "); glide(Integer.parseInt(q[0]), Integer.parseInt(q[1]), 500); robot.delay(200); robot.mousePress(InputEvent.BUTTON1_DOWN_MASK); robot.delay(150);
        int x1 = Integer.parseInt(q[0]), y1 = Integer.parseInt(q[1]), x2 = Integer.parseInt(q[2]), y2 = Integer.parseInt(q[3]); int steps = 60;
        for (int i = 1; i <= steps; i++) { double f = (double) i / steps; robot.mouseMove((int) (x1 + (x2 - x1) * f), (int) (y1 + (y2 - y1) * f)); robot.delay(20); }
        robot.delay(q.length > 4 ? Integer.parseInt(q[4]) : 300); robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK); return "ok"; }
      case "key": { // e.g. ctrl+V, alt+F, ENTER
        List<Integer> codes = new ArrayList<>();
        for (String k : arg.split("\\+")) { switch (k.toLowerCase()) { case "ctrl": codes.add(KeyEvent.VK_CONTROL); break; case "alt": codes.add(KeyEvent.VK_ALT); break; case "shift": codes.add(KeyEvent.VK_SHIFT); break; default: codes.add((Integer) KeyEvent.class.getField("VK_" + k.toUpperCase()).get(null)); } }
        for (int c : codes) robot.keyPress(c); robot.delay(60); for (int i = codes.size() - 1; i >= 0; i--) robot.keyRelease(codes.get(i)); return "ok"; }
      case "type": { for (char ch : arg.toCharArray()) { boolean up = Character.isUpperCase(ch); int code = KeyEvent.getExtendedKeyCodeForChar(ch); if (ch == '#') { robot.keyPress(KeyEvent.VK_SHIFT); robot.keyPress(KeyEvent.VK_3); robot.keyRelease(KeyEvent.VK_3); robot.keyRelease(KeyEvent.VK_SHIFT); } else { if (up) robot.keyPress(KeyEvent.VK_SHIFT); robot.keyPress(code); robot.keyRelease(code); if (up) robot.keyRelease(KeyEvent.VK_SHIFT); } robot.delay(55); } return "ok"; }
      case "piece": { GamePiece p = piece(arg); if (p == null) return "none"; Point s = screenOf(p.getPosition()); return s.x + " " + s.y + " " + p.getProperty("BasicName") + " @" + map().locationName(p.getPosition()); }
      case "pieces": { StringBuilder b = new StringBuilder(); for (GamePiece p : map().getAllPieces()) { List<GamePiece> l = p instanceof Stack ? ((Stack) p).asList() : Collections.singletonList(p); for (GamePiece q : l) { Object id = q.getProperty("BlockId"); if (id != null && !"".equals(id)) b.append(id).append(" | ").append(q.getProperty("BasicName")).append(" | ").append(map().locationName(q.getPosition())).append('\n'); } } return b.toString(); }
      case "act": { String[] q = arg.split(" "); Object e = engine(); final VASSAL.command.Command[] c = new VASSAL.command.Command[1];
        SwingUtilities.invokeAndWait(() -> { try { c[0] = (VASSAL.command.Command) e.getClass().getMethod("act", String.class, String[].class).invoke(e, q[0], (Object) Arrays.copyOfRange(q, 1, q.length)); if (c[0] != null) { c[0].execute(); GameModule.getGameModule().sendAndLog(c[0]); } } catch (Exception x) { throw new RuntimeException(x); } });
        return "ok"; }
      case "center": { GamePiece p = piece(arg); final Point pos = p.getPosition(); SwingUtilities.invokeAndWait(() -> map().centerAt(pos)); return "ok"; }
      case "centerxy": { String[] q = arg.split(" "); final Point pos = new Point(Integer.parseInt(q[0]), Integer.parseInt(q[1])); SwingUtilities.invokeAndWait(() -> map().centerAt(pos)); return "ok"; }
      case "mappos": { GamePiece p = piece(arg); return p.getPosition().x + " " + p.getPosition().y; }
      case "wheel": { String[] q = arg.split(" "); int n = Integer.parseInt(q[0]); Integer mod = null; if (q.length > 1) mod = q[1].equals("ctrl") ? KeyEvent.VK_CONTROL : KeyEvent.VK_ALT; if (mod != null) robot.keyPress(mod); for (int i = 0; i < Math.abs(n); i++) { robot.mouseWheel(n > 0 ? 1 : -1); robot.delay(120); } if (mod != null) robot.keyRelease(mod); return "ok"; }
      case "zoom": { final double z = Double.parseDouble(arg); SwingUtilities.invokeAndWait(() -> map().getZoomer().setZoomFactor(z)); return "ok"; }
      case "getzoom": return String.valueOf(map().getZoom());
      case "scr": { String[] q = arg.split(" "); Point s2 = screenOf(new Point(Integer.parseInt(q[0]), Integer.parseInt(q[1]))); return s2.x + " " + s2.y; }
      case "view": { Component v = map().getView(); Point o = v.getLocationOnScreen(); Rectangle vis = ((JComponent) v).getVisibleRect(); return (o.x + vis.x) + " " + (o.y + vis.y) + " " + vis.width + " " + vis.height; }
      case "chatfind": { for (Component c : visible()) if (c instanceof javax.swing.text.JTextComponent) { final javax.swing.text.JTextComponent tc = (javax.swing.text.JTextComponent) c; String doc = tc.getDocument().getText(0, tc.getDocument().getLength()); int i = doc.indexOf(arg); if (i >= 0) { final int ii = i; final Rectangle[] r = new Rectangle[1]; SwingUtilities.invokeAndWait(() -> { try { Rectangle rr = tc.modelToView(ii); rr = new Rectangle(rr.x, rr.y - 40, rr.width, 120); tc.scrollRectToVisible(rr); r[0] = tc.modelToView(ii); } catch (Exception e) { throw new RuntimeException(e); } }); Point o = tc.getLocationOnScreen(); return (o.x + r[0].x) + " " + (o.y + r[0].y + r[0].height / 2); } } return "none"; }
      case "prop": return String.valueOf(GameModule.getGameModule().getProperty(arg));
      case "esc": robot.keyPress(KeyEvent.VK_ESCAPE); robot.keyRelease(KeyEvent.VK_ESCAPE); return "ok";
      default: return "unknown " + cmd;
    }
  }
}
