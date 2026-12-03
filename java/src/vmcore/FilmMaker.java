package vmcore;

import VASSAL.build.GameModule;
import java.awt.BorderLayout;
import java.awt.Desktop;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.function.Function;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;
import vmcore.film.Ffmpeg;

/**
 * Make a video of a game (Mark, 3 Dec 2026: "add UE ... video functions"; cc-ue-core docs/standards.md, films). The
 * player picks a game's log (this game's, written first, by default), the size (1440p, or 1080p) and the pace; the film
 * is made by {@link VlogFilm} in a Java process of its own, so the game on the table is not touched and Vassal stays
 * responsive (core "nothing slow on the event thread"); a window shows how far it has got and can stop it. The film is
 * saved beside the log as "&lt;log name&gt; film.mp4", with the game's chat as subtitles. ffmpeg makes the film: where it is
 * missing, the player is told how to get it and can point to it (kept on this computer).
 *
 * <p>Knows no game: the module gives the film's words for a log ({@code words}: the properties {@link VlogFilm} reads).
 */
public final class FilmMaker {
  private FilmMaker() {}

  static Ffmpeg ffmpeg;
  static Function<File, Properties> words;
  static String prefsNode;
  static Process running;
  static JDialog progress;

  /** @param prefix the module's preferences prefix ("W200"); @param words the film's words for a log */
  public static void install(String prefix, Function<File, Properties> words) {
    prefsNode = prefix.toLowerCase(java.util.Locale.ROOT) + "/film";
    ffmpeg = new Ffmpeg(prefsNode, "vmcore.ffmpeg");
    FilmMaker.words = words;
  }

  /** The menu's "Make a video of a game...". */
  public static void open() {
    final GameModule gm = GameModule.getGameModule();
    if (running != null && running.isAlive()) { if (progress != null) progress.toFront(); return; }   // one at a time
    if (!ffmpeg.available() && !findFfmpeg()) return;
    final GameLogs logs = GameLogs.get();
    if (logs != null) logs.writeNow();
    final File current = logs == null ? null : logs.current();
    final JFileChooser fc = new JFileChooser(current != null ? current.getParentFile() : logs != null ? logs.folder() : null);
    fc.setDialogTitle("Make a video of a game: choose its log");
    fc.setFileFilter(new FileNameExtensionFilter("Vassal game logs (.vlog)", "vlog"));
    if (current != null && current.isFile()) fc.setSelectedFile(current);
    if (fc.showOpenDialog(gm.getPlayerWindow()) != JFileChooser.APPROVE_OPTION) return;
    final File vlog = fc.getSelectedFile();
    final JComboBox<String> size = new JComboBox<>(new String[] {"1440p (2560 x 1440, best for YouTube)", "1080p (1920 x 1080, smaller file)"});
    final JComboBox<String> pace = new JComboBox<>(new String[] {
      "Every line held long enough to read", "Brisk: no step held more than 1.5 s", "Quick: the game at a glance"});
    final JPanel ask = new JPanel(new GridLayout(0, 1, 4, 4));
    ask.add(new JLabel("The video of " + vlog.getName() + " will be saved beside it."));
    ask.add(new JLabel("Size:")); ask.add(size);
    ask.add(new JLabel("Pace:")); ask.add(pace);
    if (JOptionPane.showConfirmDialog(gm.getPlayerWindow(), ask, "Make a video", JOptionPane.OK_CANCEL_OPTION,
        JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
    final Properties p = words.apply(vlog);
    p.setProperty("height", size.getSelectedIndex() == 0 ? "1440" : "1080");
    p.setProperty("pace", new String[] {"read", "brisk", "quick"}[pace.getSelectedIndex()]);
    start(vlog, p);
  }

  /** The film made from {@code vlog} in a process of its own; its progress shown. */
  static void start(File vlog, Properties p) {
    final GameModule gm = GameModule.getGameModule();
    try {
      final String name = vlog.getName().replaceFirst("\\.vlog$", "");
      final File base = new File(vlog.getParentFile(), name + " film");
      final File props = File.createTempFile("vmcore-film", ".properties");
      props.deleteOnExit();
      try (OutputStreamWriter o = new OutputStreamWriter(new FileOutputStream(props), StandardCharsets.UTF_8)) { p.store(o, "film"); }
      final String java = new File(new File(System.getProperty("java.home"), "bin"), "java").getPath();
      final String vmod = gm.getDataArchive().getName();
      final List<String> cmd = new ArrayList<>();
      cmd.add(java);
      cmd.add("-Xmx2g");
      cmd.add("-Dapple.awt.UIElement=true");
      cmd.add("-cp");
      cmd.add(System.getProperty("java.class.path") + File.pathSeparator + vmod);
      cmd.add(VlogFilm.class.getName());
      cmd.add(vmod); cmd.add(vlog.getPath()); cmd.add(base.getPath()); cmd.add(ffmpeg.path()); cmd.add(props.getPath());
      final ProcessBuilder pb = new ProcessBuilder(cmd).redirectErrorStream(true);
      running = pb.start();
      showProgress(name);
      final Process pr = running;
      final Thread t = new Thread(() -> follow(pr, base), "vmcore-film");
      t.setDaemon(true);
      t.start();
      gm.warn("Making a video of " + name + ". It is saved beside the log as " + base.getName() + ".mp4.");
    } catch (Exception e) {
      gm.warn("The video could not be started: " + e.getMessage());
    }
  }

  static JProgressBar bar;
  static JLabel label;

  static void showProgress(String name) {
    final GameModule gm = GameModule.getGameModule();
    progress = new JDialog(gm.getPlayerWindow(), "Making a video");
    progress.setModalityType(java.awt.Dialog.ModalityType.MODELESS);
    final JPanel c = new JPanel(new BorderLayout(8, 8));
    c.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
    label = new JLabel("<html>Making a video of " + name + ": loading the game...</html>");
    bar = new JProgressBar();
    bar.setIndeterminate(true);
    final JButton stop = new JButton("Stop");
    stop.addActionListener(e -> { if (running != null) running.destroy(); progress.dispose(); });
    final JPanel b = new JPanel(new FlowLayout(FlowLayout.RIGHT)); b.add(stop);
    c.add(label, BorderLayout.NORTH); c.add(bar, BorderLayout.CENTER); c.add(b, BorderLayout.SOUTH);
    progress.setContentPane(c);
    progress.setSize(460, 150);
    progress.setLocationRelativeTo(gm.getPlayerWindow());
    progress.setVisible(true);
  }

  /** Reads the film process's progress; tells the player when it has finished. */
  static void follow(Process pr, File base) {
    String film = null, failed = null;
    final StringBuilder tail = new StringBuilder();
    try (BufferedReader r = new BufferedReader(new InputStreamReader(pr.getInputStream(), StandardCharsets.UTF_8))) {
      for (String l; (l = r.readLine()) != null; ) {
        if (l.startsWith("PROGRESS ")) {
          final String[] x = l.split(" ");
          final int done = Integer.parseInt(x[1]), total = Math.max(1, Integer.parseInt(x[2]));
          SwingUtilities.invokeLater(() -> {
            if (bar == null) return;
            bar.setIndeterminate(false); bar.setMaximum(total); bar.setValue(done);
            label.setText("<html>Step " + done + " of " + total + "</html>");
          });
        } else if (l.startsWith("FILM ")) film = l.substring(5);
        else if (l.startsWith("FAILED ")) failed = l.substring(7);
        else { tail.append(l).append('\n'); if (tail.length() > 4000) tail.delete(0, tail.length() - 4000); }
      }
      pr.waitFor();
    } catch (Exception e) { failed = e.getMessage(); }
    final String f = film, why = failed;
    final int code = pr.isAlive() ? -1 : pr.exitValue();
    SwingUtilities.invokeLater(() -> done(f, why, code, base, tail.toString()));
  }

  static void done(String film, String failed, int code, File base, String tail) {
    final GameModule gm = GameModule.getGameModule();
    if (progress != null) progress.dispose();
    running = null;
    if (film == null) {
      if (code == 143 || code == 137 || code == 1 && failed == null) { gm.warn("The video was stopped."); return; }
      gm.warn("The video could not be made: " + (failed != null ? failed : "the film maker stopped (" + code + ")") + ".");
      System.err.println(tail);
      return;
    }
    final int sp = film.lastIndexOf(' ');
    final File mp4 = new File(film.substring(0, sp));
    final long s = Long.parseLong(film.substring(sp + 1));
    gm.warn("The video is made: " + mp4.getPath() + " (" + s / 60 + ":" + String.format("%02d", s % 60) + ").");
    final Object[] opts = {"Play it", "Show the folder", "Close"};
    final int k = JOptionPane.showOptionDialog(gm.getPlayerWindow(), "The video is made: " + mp4.getName(), "Make a video",
        JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE, null, opts, opts[0]);
    try {
      if (k == 0) Desktop.getDesktop().open(mp4);
      else if (k == 1) Desktop.getDesktop().open(mp4.getParentFile());
    } catch (Exception e) { gm.warn("It could not be opened here: " + e.getMessage()); }
  }

  /** ffmpeg is not to be found: how to get it, or point to it. True once it is found. */
  static boolean findFfmpeg() {
    final GameModule gm = GameModule.getGameModule();
    final boolean mac = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("mac");
    final String how = mac
        ? "On a Mac: install Homebrew (brew.sh), then type  brew install ffmpeg  in Terminal; or download ffmpeg from ffmpeg.org."
        : "Download ffmpeg from ffmpeg.org and put it where you keep programs.";
    final Object[] opts = {"Find ffmpeg...", "Cancel"};
    final int k = JOptionPane.showOptionDialog(gm.getPlayerWindow(),
        "<html><body style='width:380px'>Videos are made with ffmpeg, a free program, which is not on this computer.<br><br>"
            + how + "<br><br>If you have it already, find it here.</body></html>",
        "Make a video", JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE, null, opts, opts[0]);
    if (k != 0) return false;
    final JFileChooser fc = new JFileChooser();
    fc.setDialogTitle("Where is ffmpeg?");
    if (fc.showOpenDialog(gm.getPlayerWindow()) != JFileChooser.APPROVE_OPTION) return false;
    if (ffmpeg.use(fc.getSelectedFile())) return true;
    gm.warn("That is not a program that can be run: " + fc.getSelectedFile().getPath());
    return false;
  }
}
