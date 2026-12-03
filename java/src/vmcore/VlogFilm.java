package vmcore;

import VASSAL.Info;
import VASSAL.build.GameModule;
import VASSAL.build.module.BasicLogger;
import VASSAL.build.module.Map;
import VASSAL.build.module.PlayerRoster;
import VASSAL.build.module.map.Zoomer;
import VASSAL.command.Command;
import VASSAL.tools.DataArchive;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Properties;
import javax.swing.Action;
import javax.swing.JTextPane;
import javax.swing.SwingUtilities;
import vmcore.film.FilmCards;
import vmcore.film.FilmRun;
import vmcore.film.FilmStyle;
import vmcore.film.FilmText;
import vmcore.film.Frames;
import vmcore.film.SoundMix;

/**
 * A film of a game from its Vassal log (Mark, 3 Dec 2026: "add UE ... video functions"; cc-ue-core docs/standards.md,
 * "Films at 1440p", "Battle film title card", "A film carries its module and version", "Wrap, never truncate"). Run in a
 * Java process of its own ({@link FilmMaker} starts it), so the player's game is never touched: it loads the module as
 * Vassal does, opens the log, and steps through it as Vassal's own "Step forward" does. After each step the main map is
 * drawn whole into the frame, with the step's chat lines in a strip under it, and held long enough to be read; a step
 * that moves pieces is heard as the module's move sound. The running order (titles, the game, the result, the credits,
 * subtitles, sound track, mux) is cc-ue-core's FilmRun, the same for every module. Knows no game: its words come in a
 * properties file the module writes ({@link FilmMaker}).
 *
 * <pre>  java -cp "&lt;Vassal's jars&gt;:&lt;module.vmod&gt;" vmcore.VlogFilm &lt;module.vmod&gt; &lt;game.vlog&gt; &lt;film base&gt; &lt;ffmpeg&gt; &lt;film.properties&gt;</pre>
 *
 * Prints "PROGRESS done total" lines as it goes, and "FILM &lt;file&gt; &lt;seconds&gt;" at the end.
 */
public final class VlogFilm implements FilmRun.Host {
  final Properties p;
  final int w, h, stripH;
  final double u;
  final GameModule gm;
  final Map map;
  BasicLogger logger;
  JTextPane chatPane;
  int linesSeen;
  int size;
  long t0 = 1_000_000, now = t0;
  final List<Object[]> heard = Collections.synchronizedList(new ArrayList<>());
  final List<String> strip = new ArrayList<>();
  /** The map's own zoom for the film and where it sits in the frame. */
  double zoom = 1;
  final double stepS, readWordsS;
  final String moveSound;

  VlogFilm(GameModule gm, Properties p) {
    this.gm = gm; this.p = p;
    h = Integer.parseInt(p.getProperty("height", "1440"));
    w = h * 16 / 9;
    u = h / 1080.0;
    stripH = (int) Math.round(h * 0.17);
    map = gm.getComponentsOf(Map.class).get(0);
    stepS = Double.parseDouble(p.getProperty("stepSeconds", "0.8"));
    readWordsS = Double.parseDouble(p.getProperty("wordsPerSecond", "4"));
    moveSound = p.getProperty("sound.move", "");
  }

  // ------------------------------------------------------------------ the process

  public static void main(String[] a) {
    System.setProperty("vmcore.film", "true");
    System.setProperty("VASSAL.discord", "false");
    System.setProperty("apple.awt.UIElement", "true");   // no Dock icon on a Mac
    try {
      final File vmod = new File(a[0]), vlog = new File(a[1]), base = new File(a[2]);
      final String ffmpeg = a[3];
      final Properties p = new Properties();
      try (InputStream in = new FileInputStream(a[4])) { p.load(new InputStreamReader(in, StandardCharsets.UTF_8)); }
      final GameModule gm = load(vmod);
      final VlogFilm f = new VlogFilm(gm, p);
      f.open(vlog);
      final double s = new FilmRun(f, new FilmStyle().withProperties(), ffmpeg).run(base);
      System.out.println("FILM " + new File(base.getPath() + ".mp4").getAbsolutePath() + " " + Math.round(s));
      System.exit(0);
    } catch (Throwable t) {
      t.printStackTrace();
      System.out.println("FAILED " + t.getMessage());
      System.exit(1);
    }
  }

  /** The module, loaded as Vassal does, with Vassal's folders kept apart from the player's own (a temporary folder). */
  static GameModule load(File vmod) throws Exception {
    final java.nio.file.Path tmp = java.nio.file.Files.createTempDirectory("vmcore-film-");
    System.setProperty("VASSAL.conf", tmp.resolve("conf").toString());
    System.setProperty("VASSAL.cache", tmp.resolve("cache").toString());
    Runtime.getRuntime().addShutdownHook(new Thread(() -> {
      try (java.util.stream.Stream<java.nio.file.Path> s = java.nio.file.Files.walk(tmp)) {
        s.sorted(java.util.Comparator.reverseOrder()).forEach(x -> x.toFile().delete());
      } catch (Exception ignored) { }
    }));
    Info.setConfig(new VASSAL.launch.StandardConfig());
    final java.lang.reflect.Constructor<?> c = Class.forName("VASSAL.launch.Player$PlayerMenuManager").getDeclaredConstructor();
    c.setAccessible(true);
    c.newInstance();
    GameModule.init(new GameModule(new DataArchive(vmod.getPath())));
    final GameModule gm = GameModule.getGameModule();
    final Field wf = GameModule.class.getDeclaredField("wizardSupport");
    wf.setAccessible(true);
    wf.set(gm, new VASSAL.build.module.WizardSupport() { @Override public void showGameSetupWizard() { } });
    for (String pref : new String[] {BasicLogger.PROMPT_NEW_LOG_START, BasicLogger.PROMPT_NEW_LOG_END, BasicLogger.PROMPT_LOG_COMMENT}) {
      if (gm.getPrefs().getOption(pref) != null) gm.getPrefs().setValue(pref, Boolean.FALSE);
    }
    return gm;
  }

  /** Opens the log, ready to step through; the module's preferences for the film set (pref.&lt;key&gt;=value). */
  void open(File vlog) throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      try {
        for (String k : p.stringPropertyNames()) {
          if (k.startsWith("pref.") && gm.getPrefs().getOption(k.substring(5)) != null) gm.getPrefs().getOption(k.substring(5)).setValue(p.getProperty(k));   // as text: each setting reads its own
        }
        gm.getGameState().loadGameInForeground(vlog);
      } catch (Exception e) { throw new RuntimeException(e); }
    });
    // the log's players are back: this computer sees as the side the module names (both armies, unmasked)
    SwingUtilities.invokeAndWait(() -> {
      try {
        final String side = p.getProperty("side", "");
        if (!side.isEmpty()) seeAs(side);
        logger = gm.getBasicLogger();
        size = ((List<?>) field(BasicLogger.class, "logInput").get(logger)).size();
        final int most = Integer.parseInt(p.getProperty("maxSteps", "0"));   // a short film (tests)
        if (most > 0) size = Math.min(size, most);
        chatPane = find(gm.getChatter(), JTextPane.class);
        linesSeen = lines().size();
        fit();
      } catch (Exception e) { throw new RuntimeException(e); }
    });
    // the board's tiles are drawn in the background: wait until they are in
    for (int i = 0; i < 6; i++) { SwingUtilities.invokeAndWait(() -> board()); Thread.sleep(700); }
    System.out.println("STEPS " + size);
  }

  /** This computer sees the game as {@code side}. */
  @SuppressWarnings("unchecked")
  static void seeAs(String side) throws Exception {
    for (PlayerRoster r : GameModule.getGameModule().getComponentsOf(PlayerRoster.class)) {
      final List<PlayerRoster.PlayerInfo> ps = (List<PlayerRoster.PlayerInfo>) field(PlayerRoster.class, "players").get(r);
      ps.removeIf(x -> GameModule.getActiveUserId().equals(x.playerId));
      ps.add(new PlayerRoster.PlayerInfo(GameModule.getActiveUserId(), "Film", side));
    }
  }

  /** The map's zoom that fits the whole board above the strip. */
  void fit() {
    final List<Zoomer> zs = map.getComponentsOf(Zoomer.class);
    final Dimension d = map.getView().getPreferredSize();
    final double z0 = map.getZoom();
    final double bw = d.width / z0, bh = d.height / z0;
    zoom = Math.min(w / bw, (h - stripH) / bh);
    if (!zs.isEmpty()) zs.get(0).setZoomFactor(zoom);
    map.getView().revalidate();
    zoom = map.getZoom();
  }

  /** The map as it stands, the whole board. */
  BufferedImage board() {
    final Dimension d = map.getView().getPreferredSize();
    final BufferedImage im = new BufferedImage(Math.max(1, d.width), Math.max(1, d.height), BufferedImage.TYPE_INT_RGB);
    final Graphics2D g = im.createGraphics();
    final Rectangle r = new Rectangle(0, 0, d.width, d.height);
    g.setClip(r);
    map.paintRegion(g, r, map.getView());
    g.dispose();
    return im;
  }

  /** The frame: the board centred above the strip, the strip's lines under it. */
  BufferedImage compose(List<String> caption, boolean darkStrip) {
    final BufferedImage f = new BufferedImage(w, h, BufferedImage.TYPE_3BYTE_BGR);
    final Graphics2D g = f.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setColor(new Color(0x1c1e1a));
    g.fillRect(0, 0, w, h);
    final BufferedImage b = board();
    final double s = Math.min(w / (double) b.getWidth(), (h - stripH) / (double) b.getHeight());
    final int bw = (int) Math.round(b.getWidth() * s), bh = (int) Math.round(b.getHeight() * s);
    g.drawImage(b, (w - bw) / 2, (h - stripH - bh) / 2, bw, bh, null);
    // the strip: the step's lines, the newest at the bottom, wrapped (never cut)
    g.setColor(new Color(0x23231f));
    g.fillRect(0, h - stripH, w, stripH);
    g.setColor(new Color(0x6b5a3a));
    g.fillRect(0, h - stripH, w, Math.max(1, (int) Math.round(2 * u)));
    if (!darkStrip && caption != null) {
      final Font font = new Font(Font.SANS_SERIF, Font.PLAIN, (int) Math.round(22 * u));
      g.setFont(font);
      final FontMetrics fm = g.getFontMetrics();
      final int pad = (int) Math.round(18 * u), lh = (int) Math.round(fm.getHeight() * 1.1);
      final List<String> wrapped = new ArrayList<>();
      for (String l : caption) wrapped.addAll(FilmText.wrap(l, fm, w - 2 * pad));
      final int fit = Math.max(1, (stripH - pad) / lh);
      final List<String> show = wrapped.size() > fit ? wrapped.subList(wrapped.size() - fit, wrapped.size()) : wrapped;
      int y = h - stripH + pad / 2 + fm.getAscent();
      for (String l : show) {
        g.setColor(new Color(0xece4cf));
        g.drawString(l, pad, y);
        y += lh;
      }
    }
    g.dispose();
    return f;
  }

  /** The chat window's lines now. */
  List<String> lines() {
    final List<String> out = new ArrayList<>();
    if (chatPane == null) return out;
    try {
      for (String l : chatPane.getDocument().getText(0, chatPane.getDocument().getLength()).split("\n")) if (!l.trim().isEmpty()) out.add(l.trim());
    } catch (Exception ignored) { }
    return out;
  }

  /** The lines the step added to the chat, without their index or the film's own messages. */
  List<String> newLines() {
    final List<String> all = lines(), out = new ArrayList<>();
    for (int i = Math.min(linesSeen, all.size()); i < all.size(); i++) {
      final String l = all.get(i).replaceAll("\\s*\\[t\\d+\\.\\d+\\.(?:\\d+|-)\\]\\s*$", "").replaceFirst("^[-*]\\s+", "");
      if (!l.isEmpty()) out.add(l);
    }
    linesSeen = all.size();
    return out;
  }

  static boolean moves(Command c) {
    if (c == null) return false;
    if (c instanceof VASSAL.command.MovePiece) return true;
    if (c.getClass().getSimpleName().contains("Move")) return true;
    for (Command s : c.getSubCommands()) if (moves(s)) return true;
    return false;
  }

  // ------------------------------------------------------------------ FilmRun.Host

  @Override public int width() { return w; }
  @Override public int height() { return h; }
  @Override public double u() { return u; }
  @Override public int boardTop() { return 0; }
  @Override public int stripY() { return h - stripH; }
  @Override public long t0() { return t0; }
  @Override public long now() { return now; }
  @Override public void advance(long ms) { now += ms; }
  @Override public boolean tick() { return false; }
  @Override public boolean pending() { return false; }
  @Override public boolean drawingOn() { return false; }
  @Override public void held() { }
  @Override public boolean reading() { return false; }

  @Override public BufferedImage frame(List<String> caption, boolean first) {
    if (first) { strip.addAll(caption); while (strip.size() > 40) strip.remove(0); }
    return compose(strip, false);
  }
  @Override public BufferedImage openingFrame() { return compose(Collections.emptyList(), true); }
  @Override public BufferedImage endFrame() { return compose(Collections.emptyList(), true); }
  @Override public void battleBegins() { }
  @Override public FilmRun.Tour tour() { return null; }
  @Override public int size() { return size; }
  @Override public int opening() { return 0; }
  @Override public List<int[]> stretches() { return Collections.singletonList(new int[] {0, size}); }
  @Override public FilmRun.Interlude skip(int at, int to) { return new FilmRun.Interlude(Collections.emptyList(), Collections.emptyList()); }
  @Override public void beginInterlude(FilmRun.Interlude i, long ms) { }
  @Override public void endInterlude() { }

  /** One step of the log, as Vassal's "Step forward" makes it. */
  @Override public FilmRun.Step play(int at) {
    final Object[] r = new Object[2];
    try {
      SwingUtilities.invokeAndWait(() -> {
        try {
          final List<?> in = (List<?>) field(BasicLogger.class, "logInput").get(logger);
          final int next = (Integer) field(BasicLogger.class, "nextInput").get(logger);
          final Command c = next < in.size() ? (Command) in.get(next) : null;
          ((Action) field(BasicLogger.class, "stepAction").get(logger)).actionPerformed(null);
          r[0] = newLines();
          r[1] = moves(c);
        } catch (Exception e) { throw new RuntimeException(e); }
      });
    } catch (Exception e) { throw new RuntimeException(e); }
    @SuppressWarnings("unchecked") final List<String> caption = (List<String>) r[0];
    if (Boolean.TRUE.equals(r[1]) && !moveSound.isEmpty()) heard.add(new Object[] {now + 60, moveSound, -6f});
    return new FilmRun.Step(at + 1, caption);
  }
  @Override public void begin(FilmRun.Step s) { }
  @Override public void settle(FilmRun.Step s) { }

  /** Held long enough to read the step's lines: a quiet step is a short beat. */
  @Override public double hold(FilmRun.Step s, double played) {
    int words = 0;
    for (String l : s.caption) words += l.trim().isEmpty() ? 0 : l.trim().split("\\s+").length;
    final String pace = p.getProperty("pace", "read");
    if ("quick".equals(pace)) return words == 0 ? 0.12 : 0.35;              // the game at a glance
    final double read = words == 0 ? stepS * 0.5 : Math.max(stepS, Math.min(6, 0.6 + words / readWordsS));
    return "brisk".equals(pace) ? Math.min(read, 1.5) : read;
  }

  @Override public List<String[]> openingLines() { return cardLines("opening"); }
  @Override public List<String[]> resultLines() {
    final List<String[]> l = cardLines("result");
    final String prop = p.getProperty("resultProperty", "");
    if (!prop.isEmpty()) {
      final VASSAL.build.module.properties.MutableProperty mp = gm.getMutableProperty(prop);
      final String v = mp == null ? "" : mp.getPropertyValue();
      if (v != null && !v.isEmpty()) l.add(new String[] {"R", v});
      else l.add(new String[] {"R", p.getProperty("unfinished", "The game was not finished")});
    }
    return l;
  }
  @Override public List<String[]> creditLines() {
    final List<String[]> l = cardLines("credits");
    l.add(new String[] {"G", ""});
    l.add(new String[] {"S", gm.getGameName() + " " + gm.getGameVersion() + " for Vassal " + Info.getVersion()});
    return l;
  }
  /** A card's lines from the properties: &lt;card&gt;.1 = "T|Waterloo, 18 June 1815" (style|text[|late]), .2 … */
  List<String[]> cardLines(String card) {
    final List<String[]> l = new ArrayList<>();
    for (int i = 1; i < 40; i++) {
      final String v = p.getProperty(card + "." + i);
      if (v == null) continue;
      l.add(v.split("\\|", -1));
    }
    return l;
  }
  @Override public String music(String kind, String not) { return null; }
  @Override public float musicDb() { return -12f; }
  @Override public List<Object[]> heard() { return heard; }
  @Override public float[] decode(String name, int rate) {
    try (InputStream in = gm.getDataArchive().getInputStream(name)) {
      return SoundMix.decode(in.readAllBytes(), rate);
    } catch (Exception e) { return null; }
  }

  /** The module's short code, "for Vassal" and its version, faint in the bottom right corner (core standard). */
  @Override public void mark(BufferedImage im, double alpha, double scale) {
    final Graphics2D g = im.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, Math.max(10, (int) Math.round(h / 77.0 * scale))));
    final String t = p.getProperty("mark", gm.getGameName()) + " for Vassal " + gm.getGameVersion();
    final FontMetrics fm = g.getFontMetrics();
    g.setColor(new Color(1f, 1f, 1f, (float) (0.55 * Math.max(0, Math.min(1, alpha)))));
    g.drawString(t, w - fm.stringWidth(t) - (int) (18 * u), h - (int) (14 * u));
    g.dispose();
  }
  @Override public String title() { return p.getProperty("title", gm.getGameName()); }

  // ------------------------------------------------------------------ helpers

  static Field field(Class<?> c, String n) throws NoSuchFieldException {
    final Field f = c.getDeclaredField(n);
    f.setAccessible(true);
    return f;
  }
  static <T> T find(java.awt.Component c, Class<T> k) {
    if (k.isInstance(c)) return k.cast(c);
    if (c instanceof java.awt.Container) for (java.awt.Component x : ((java.awt.Container) c).getComponents()) { final T t = find(x, k); if (t != null) return t; }
    return null;
  }
}
