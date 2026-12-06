package waterloo200;

import VASSAL.build.GameModule;
import VASSAL.tools.menu.MenuItemProxy;
import VASSAL.tools.menu.MenuManager;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.prefs.Preferences;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

/**
 * Help › Report an issue or request (Mark, 6 Dec 2026: "no github account required is the requirement"). A small window
 * to report a problem with the module or ask for something, as Weimar XE's and the C&C UE modules' are.
 * <p>
 * The report goes to the report service (POST /reports, then /reports/{id}/submit; the module carries no secret), which
 * opens an issue on the public RiverWanderer-Vassal/vassal-module-issues with the module's labels. If it can't be sent,
 * it is saved as a text file in Documents/Vassal Module Logs/Waterloo 200/Reports and put on the clipboard, and the
 * window says so. The game's logs go with it (Mark, 6 Dec 2026: "if they use the report-an-issue link it should include
 * the full logs"): the current game's log folder (or the last game's, with none open), zipped, as one file the issue
 * links to, so the game can be replayed; a tick box leaves them out. The optional email is remembered on this computer (preferences node waterloo200/report) and goes to the
 * service privately, never into the issue. Network work runs off the UI thread. The window is in the player's language;
 * what is sent (the category, where in the game, the environment) is in English, for the maintainer.
 */
final class ReportForm {
  private ReportForm() { }

  /** The service's id for this module; its address: -Dwaterloo200.reportRelay=… ("off" to only save), default below. */
  static final String MODULE = "Waterloo200";
  static final String HOME = "https://dice.commandsandcolors.workers.dev";
  static final Preferences PREFS = Preferences.userRoot().node("waterloo200/report");

  /** A category: its id (the Tr key is report.cat.&lt;id&gt;) and the service's kind for it. */
  static final class Category {
    final String id, kind;
    Category(String id, String kind) { this.id = id; this.kind = kind; }
    /** Its text's key (each listed in data/i18n/ui as report.cat.&lt;id&gt;). */
    String key() { return "report.cat." + id; }
    String label() { return Tr.t(key()); }
    String english() { return Tr.en(key()); }
    String hint() { return Tr.t(kind.equals("request") ? "report.hint.request" : "report.hint.problem"); }
    @Override public String toString() { return label(); }
  }

  static final List<Category> CATEGORIES = List.of(
    new Category("rules", "problem"), new Category("moves", "problem"), new Category("battle", "problem"),
    new Category("bot", "problem"), new Category("screen", "problem"), new Category("install", "problem"),
    new Category("other", "problem"), new Category("request", "request"));

  static Category of(String id) {
    for (Category c : CATEGORIES) if (c.id.equals(id)) return c;
    return null;
  }

  /** The last result, for the tests: "sent #N url", "saved path" or "" while sending. */
  static volatile String lastResult = "";
  static JDialog shown;
  private static MenuItemProxy item;

  /** The logs file's name in the issue, and the service's limit for a zip (src/reports.js FILE_LIMIT). */
  static final String LOGS_ZIP = "Waterloo 200 game logs.zip";
  static final int ZIP_LIMIT = 5 << 20;

  static void install() {
    if (item != null) return;
    item = new MenuItemProxy(new AbstractAction(Tr.t("report.menu")) {
      @Override public void actionPerformed(ActionEvent e) { open(); }
    });
    MenuManager.getInstance().addToSection("Documentation.Module", item);
  }

  static void uninstall() {
    if (item != null) MenuManager.getInstance().removeFromSection("Documentation.Module", item);
    item = null;
    if (shown != null) shown.dispose();
    shown = null;
  }

  static String relay() {
    final String b = System.getProperty("waterloo200.reportRelay");
    return b != null && !b.trim().isEmpty() ? b.trim().replaceAll("/+$", "") : HOME;
  }

  /** Where the player is in the game, in English: "Turn 3, Impulse phase", or that no game is open. */
  static String whereNow() {
    try {
      if (!GameModule.getGameModule().getGameState().isGameStarted()) return "No game open";
      final String t = Game.prop("Turn"), ph = Game.prop("Phase");
      return "Turn " + (t == null || t.isEmpty() ? "?" : t) + (ph == null || ph.isEmpty() ? "" : ", " + ph + " phase");
    } catch (RuntimeException e) { return ""; }
  }

  static void open() {
    final GameModule gm = GameModule.getGameModule();
    final JDialog d = new JDialog(gm.getPlayerWindow(), Tr.t("report.title"), false);
    final JPanel p = new JPanel(new GridBagLayout());
    p.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
    final GridBagConstraints c = new GridBagConstraints();
    c.gridx = 0; c.gridy = 0; c.weightx = 1; c.fill = GridBagConstraints.HORIZONTAL; c.anchor = GridBagConstraints.WEST;
    c.insets = new Insets(0, 0, 6, 0);

    p.add(label(Tr.t("report.intro")), c);
    c.gridy++; p.add(label(Tr.t("report.about")), c);
    final JComboBox<Category> kind = new JComboBox<>(CATEGORIES.toArray(new Category[0]));
    c.gridy++; p.add(kind, c);
    final JLabel hint = label(CATEGORIES.get(0).hint());
    c.gridy++; p.add(hint, c);
    final JTextArea text = new JTextArea(7, 48);
    text.setLineWrap(true); text.setWrapStyleWord(true);
    c.gridy++; c.weighty = 1; c.fill = GridBagConstraints.BOTH; p.add(new JScrollPane(text), c);
    c.weighty = 0; c.fill = GridBagConstraints.HORIZONTAL;
    final JTextArea whereBox = new JTextArea(whereNow(), 2, 48);
    whereBox.setLineWrap(true); whereBox.setWrapStyleWord(true);
    c.gridy++; p.add(label(Tr.t("report.where")), c);
    c.gridy++; p.add(new JScrollPane(whereBox), c);
    final File logs = logsFolder();
    final JCheckBox attach = new JCheckBox(wrap(logs == null ? Tr.t("report.noLogs") : Tr.t("report.attachLogs", logs.getName())), logs != null);
    attach.setEnabled(logs != null);
    c.gridy++; p.add(attach, c);
    c.gridy++; p.add(label(Tr.t("report.email")), c);
    final JTextField email = new JTextField(PREFS.get("email", ""));
    c.gridy++; p.add(email, c);
    c.gridy++; p.add(label(Tr.t("report.public")), c);
    kind.addActionListener(e -> hint.setText(wrap(((Category) kind.getSelectedItem()).hint())));

    final JButton send = new JButton(Tr.t("report.send")), cancel = new JButton(Tr.t("report.cancel"));
    final JPanel buttons = new JPanel(); buttons.add(send); buttons.add(cancel);
    cancel.addActionListener(e -> d.dispose());
    send.addActionListener(e -> {
      if (text.getText().trim().isEmpty()) { text.requestFocusInWindow(); hint.setText(wrap(Tr.t("report.empty"))); return; }
      final Category cat = (Category) kind.getSelectedItem();
      final String mail = email.getText().trim();
      if (mail.isEmpty()) PREFS.remove("email"); else PREFS.put("email", mail);
      send.setEnabled(false); send.setText(Tr.t("report.sending"));
      lastResult = "";
      final String body = text.getText(), at = whereBox.getText().trim(), env = environment();
      final File withLogs = attach.isSelected() ? logs : null;
      if (withLogs != null) writeLogNow();
      final Thread t = new Thread(() -> {
        final String outcome = deliver(cat, body, at, env, mail, withLogs);
        SwingUtilities.invokeLater(() -> { d.dispose(); answer(outcome); });
      }, "Waterloo 200 report");
      t.setDaemon(true); t.start();
    });

    d.getContentPane().add(p, BorderLayout.CENTER);
    d.getContentPane().add(buttons, BorderLayout.SOUTH);
    d.pack();
    d.setMinimumSize(new Dimension(520, d.getHeight()));
    d.setLocationRelativeTo(gm.getPlayerWindow());
    d.setVisible(true);
    shown = d;
    text.requestFocusInWindow();
  }

  /** The issue's title: "[waterloo200] &lt;category&gt;: &lt;first line of the text, up to 70 characters&gt;". */
  static String title(Category c, String text) {
    String first = text == null ? "" : text.trim().split("\\R", 2)[0].trim();
    if (first.length() > 70) first = first.substring(0, 70).replaceAll("\\s+\\S*$", "") + "...";
    return "[waterloo200] " + c.english().replaceAll(":.*", "") + (first.isEmpty() ? "" : ": " + first);
  }

  /**
   * The issue's fields as the service takes them (vassal-module-issues' forms): a problem as kind problem (what happened,
   * with its category first; where in the game; the environment), a request as kind request (the request, where it was
   * sent from; the environment). Empty values are left out by the sender.
   */
  static Map<String, String> fields(Category c, String text, String where, String environment) {
    final Map<String, String> f = new LinkedHashMap<>();
    final String t = text == null ? "" : text.trim(), w = where == null ? "" : where.trim();
    if (c.kind.equals("request")) {
      f.put("request", t + (w.isEmpty() ? "" : "\n\n(Sent from: " + w + ")"));
    } else {
      f.put("what-happened", "Category: " + c.english() + "\n\n" + t);
      f.put("game-state", w);
    }
    f.put("environment", environment == null ? "" : environment);
    return f;
  }

  /** The whole report as plain text (kept on the computer and put on the clipboard when it can't be sent). */
  static String plain(Category c, String text, String where, String environment) {
    final StringBuilder b = new StringBuilder(title(c, text)).append("\n\n");
    for (Map.Entry<String, String> e : fields(c, text, where, environment).entrySet())
      if (!e.getValue().isEmpty()) b.append(e.getKey()).append(":\n").append(e.getValue()).append("\n\n");
    return b.toString().trim() + "\n";
  }

  /** The folder a report is saved in when it can't be sent: beside the game logs. */
  static File folder() {
    return new File(new File(System.getProperty("user.home"), "Documents"), "Vassal Module Logs/Waterloo 200/Reports");
  }

  /** The game's log folder to send: the game being played, else the last game logged (newest folder); null when none. */
  static File logsFolder() {
    try {
      final vmcore.GameLogs g = vmcore.GameLogs.get();
      if (g == null) return null;
      final File cur = g.current();
      if (cur != null && cur.getParentFile() != null && !cur.getParentFile().equals(g.folder())) return cur.getParentFile();
      final File[] dirs = g.folder().listFiles(f -> f.isDirectory() && !f.getName().startsWith(".") && !f.getName().equals("Reports"));
      if (dirs == null || dirs.length == 0) return null;
      File best = dirs[0];
      for (File d : dirs) if (d.lastModified() > best.lastModified()) best = d;
      return best;
    } catch (RuntimeException e) { return null; }
  }

  /** Writes the game's log to its file now, so the zip holds the game up to this moment. */
  static void writeLogNow() {
    try { final vmcore.GameLogs g = vmcore.GameLogs.get(); if (g != null) g.writeNow(); } catch (RuntimeException e) { /* sent as it is */ }
  }

  /**
   * The game's log folder zipped (its files, not its pictures), within the service's 5 MB: if all of them are too big,
   * only the log (.vlog) and the text files (chat, battle, report); if still too big, null.
   */
  static byte[] zipLogs(File dir) throws java.io.IOException {
    if (dir == null) return null;
    final File[] files = dir.listFiles(f -> f.isFile() && !f.getName().startsWith(".") && !f.getName().matches("(?i).+\\.(jpe?g|png|gif)"));
    if (files == null || files.length == 0) return null;
    java.util.Arrays.sort(files);
    for (int pass = 0; pass < 2; pass++) {
      final ByteArrayOutputStream b = new ByteArrayOutputStream();
      try (ZipOutputStream z = new ZipOutputStream(b)) {
        for (File f : files) {
          if (pass == 1 && !f.getName().matches("(?i).+\\.(vlog|txt|md)")) continue;
          z.putNextEntry(new ZipEntry(dir.getName() + "/" + f.getName()));
          Files.copy(f.toPath(), z);
          z.closeEntry();
        }
      }
      if (b.size() <= ZIP_LIMIT) return b.toByteArray();
    }
    return null;
  }

  /** Sends the report, or saves it when it can't be sent. Returns "sent #N url" or "saved path\nwhy". Off the UI thread. */
  static String deliver(Category cat, String text, String where, String env, String email) {
    return deliver(cat, text, where, env, email, null);
  }

  /** As above, with the game's log folder (null for none) zipped and attached. */
  static String deliver(Category cat, String text, String where, String env, String email, File logs) {
    final String title = title(cat, text);
    final Map<String, String> fields = fields(cat, text, where, env);
    byte[] zip = null;
    String zipNote = "";
    try { zip = zipLogs(logs); } catch (Exception ex) { zipNote = "The game's logs could not be zipped: " + ex.getMessage(); }
    if (logs != null && zip == null && zipNote.isEmpty()) zipNote = "The game's logs were larger than 5 MB, so they were not attached.";
    if (logs == null) zipNote = "No game logs attached.";
    final String main = cat.kind.equals("request") ? "request" : "what-happened";
    if (zip == null) fields.put(main, fields.get(main) + "\n\n(" + zipNote + ")");
    String why;
    if ("off".equals(relay())) why = "sending is off";
    else {
      try {
        final StringBuilder js = new StringBuilder("{\"module\":").append(q(MODULE)).append(",\"kind\":").append(q(cat.kind))
          .append(",\"title\":").append(q(title)).append(",\"fields\":{");
        boolean first = true;
        for (Map.Entry<String, String> e : fields.entrySet()) {
          if (e.getValue() == null || e.getValue().isEmpty()) continue;
          if (!first) js.append(',');
          first = false;
          js.append(q(e.getKey())).append(':').append(q(e.getValue()));
        }
        js.append('}');
        if (email != null && !email.isEmpty()) js.append(",\"email\":").append(q(email));
        js.append(",\"files\":[").append(zip == null ? "" : "{\"name\":" + q(LOGS_ZIP) + "}").append("]}");
        final String created = call(relay() + "/reports", js.toString(), null);
        final String id = str(created, "reportId"), token = str(created, "uploadToken");
        if (id == null || token == null) throw new java.io.IOException("unexpected answer");
        if (zip != null) {
          final String up = str(created, "url");
          // a file the service won't take (its storage full) still lets the report go, without it
          try { put(up != null ? up : relay() + "/reports/" + id + "/files/" + LOGS_ZIP.replace(" ", "%20"), zip, token); } catch (java.io.IOException ignored) { }
        }
        final String done = call(relay() + "/reports/" + id + "/submit", "{}", token);
        final int n = num(done, "issue");
        final String url = str(done, "url");
        return lastResult = "sent #" + n + (url == null ? "" : " " + url);
      } catch (Exception ex) { why = ex.getMessage(); }
    }
    final String plain = plain(cat, text, where, env);
    try {
      final File dir = folder();
      dir.mkdirs();
      final File f = new File(dir, "Report " + new SimpleDateFormat("yyyy-MM-dd HHmmss").format(new Date()) + ".txt");
      Files.write(f.toPath(), plain.getBytes(StandardCharsets.UTF_8));
      if (zip != null) Files.write(new File(dir, f.getName().replace(".txt", " game logs.zip")).toPath(), zip);
      SwingUtilities.invokeLater(() -> {
        try { Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(plain), null); } catch (Exception ignored) { }
      });
      return lastResult = "saved " + f.getPath() + "\n" + why;
    } catch (Exception ex) {
      return lastResult = "saved nowhere\n" + ex.getMessage();
    }
  }

  static void answer(String outcome) {
    final java.awt.Frame w = GameModule.getGameModule().getPlayerWindow();
    if (outcome.startsWith("sent")) {
      final String[] p = outcome.split(" ", 3);
      JOptionPane.showMessageDialog(w, wrap(Tr.t("report.sent", p[1], p.length > 2 ? p[2] : "")),
        Tr.t("report.sent.title"), JOptionPane.INFORMATION_MESSAGE);
    } else {
      final String file = outcome.substring(6).split("\n", 2)[0];
      JOptionPane.showMessageDialog(w, wrap(Tr.t("report.saved", file)), Tr.t("report.saved.title"), JOptionPane.WARNING_MESSAGE);
    }
  }

  /** Module, Vassal, Java and computer. */
  static String environment() {
    return "Waterloo 200 " + GameModule.getGameModule().getGameVersion() + ", Vassal " + VASSAL.Info.getVersion()
      + ", Java " + System.getProperty("java.version") + ", " + System.getProperty("os.name") + " " + System.getProperty("os.version")
      + ", language " + Tr.lang();
  }

  static JLabel label(String html) { return new JLabel(wrap(html)); }
  /** Wraps, never truncates (Mark's standing rule). */
  static String wrap(String html) { return "<html><body style='width:420px'>" + html + "</body></html>"; }

  // ---- the service: a little HTTP and JSON, as Weimar XE's ReportForm ----
  static String call(String url, String body, String token) throws java.io.IOException {
    final HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
    try {
      c.setRequestMethod("POST");
      c.setConnectTimeout(10000); c.setReadTimeout(30000);
      c.setRequestProperty("content-type", "application/json");
      c.setRequestProperty("user-agent", "waterloo200 report client");
      if (token != null) c.setRequestProperty("x-upload-token", token);
      c.setDoOutput(true);
      final byte[] b = body.getBytes(StandardCharsets.UTF_8);
      c.setFixedLengthStreamingMode(b.length);
      try (OutputStream o = c.getOutputStream()) { o.write(b); }
      final int st = c.getResponseCode();
      final String reply = read(st >= 400 ? c.getErrorStream() : c.getInputStream());
      if (st >= 400) { final String err = str(reply, "error"); throw new java.io.IOException(err != null ? err : "HTTP " + st); }
      return reply;
    } finally { c.disconnect(); }
  }

  /** Uploads one file to the address the service gave for it. */
  static void put(String url, byte[] data, String token) throws java.io.IOException {
    final HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
    try {
      c.setRequestMethod("PUT");
      c.setConnectTimeout(10000); c.setReadTimeout(60000);
      c.setRequestProperty("content-type", "application/zip");
      c.setRequestProperty("user-agent", "waterloo200 report client");
      c.setRequestProperty("x-upload-token", token);
      c.setDoOutput(true);
      c.setFixedLengthStreamingMode(data.length);
      try (OutputStream o = c.getOutputStream()) { o.write(data); }
      final int st = c.getResponseCode();
      final String reply = read(st >= 400 ? c.getErrorStream() : c.getInputStream());
      if (st >= 400) { final String err = str(reply, "error"); throw new java.io.IOException(err != null ? err : "HTTP " + st); }
    } finally { c.disconnect(); }
  }

  static String read(InputStream in) throws java.io.IOException {
    if (in == null) return "";
    try (InputStream i = in) { final ByteArrayOutputStream b = new ByteArrayOutputStream(); i.transferTo(b); return b.toString("UTF-8"); }
  }

  static String str(String json, String key) {
    final Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(json == null ? "" : json);
    return m.find() ? m.group(1).replace("\\/", "/").replace("\\\"", "\"") : null;
  }

  static int num(String json, String key) {
    final Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*(\\d+)").matcher(json == null ? "" : json);
    return m.find() ? Integer.parseInt(m.group(1)) : 0;
  }

  static String q(String s) {
    final StringBuilder b = new StringBuilder("\"");
    for (char ch : s.toCharArray()) {
      switch (ch) {
        case '"': b.append("\\\""); break;
        case '\\': b.append("\\\\"); break;
        case '\n': b.append("\\n"); break;
        case '\r': b.append("\\r"); break;
        case '\t': b.append("\\t"); break;
        default: if (ch < 0x20) b.append(String.format("\\u%04x", (int) ch)); else b.append(ch);
      }
    }
    return b.append('"').toString();
  }
}
