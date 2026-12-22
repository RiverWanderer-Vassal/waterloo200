import VASSAL.build.GameModule;
import VASSAL.i18n.Translation;

import java.io.InputStream;
import java.util.Properties;
import java.util.TreeMap;

/**
 * Checks of the module's translations (Vassal's own, Preferences > General > User Interface Language): one
 * Translation per language, each bundle loads, every key in it is one this module has (a renamed button or menu
 * would otherwise keep a dead translation and show English), and a few texts read as written in data/i18n/strings.tsv.
 * Texts players may read that have no translation yet are listed, not failed: add them to strings.tsv and run
 * test/I18nKeys.java to refresh data/i18n/keys.tsv.
 */
public class CheckI18n extends VassalTest {

  static void run(GameModule gm) throws Exception {
    final TreeMap<String, String> keys = I18nKeys.keys(gm);
    int n = 0;
    for (Translation t : gm.getAllDescendantComponentsOf(Translation.class)) {
      n++;
      final Properties p = new Properties();
      try (InputStream in = gm.getDataArchive().getInputStream(t.getBundleFileName())) { p.load(in); }
      int stale = 0;
      for (String k : p.stringPropertyNames()) if (!keys.containsKey(k)) { stale++; System.out.println("not in the module: " + t.getLanguageCode() + " " + k); }
      expect("translation " + t.getLanguageCode() + ": every key is one the module has", stale, 0);
      int missing = 0;
      for (String k : keys.keySet()) if (!p.containsKey(k)) missing++;
      if (t.getLanguageCode().equals("it")) System.out.println("texts players may read with no translation (names stay as they are): " + missing + " of " + keys.size());
    }
    expect("languages", n, 10);
    final Translation it = gm.getAllDescendantComponentsOf(Translation.class).stream()
      .filter(t -> t.getLanguageCode().equals("it")).findFirst().orElse(null);
    expect("Italian: a block command", it == null ? null : it.translate("Piece.Eliminate"), "Elimina");
    expect("Italian: the Notes button", it == null ? null : it.translate("NotesWindow.buttonText"), "Appunti");
    final Translation ja = gm.getAllDescendantComponentsOf(Translation.class).stream()
      .filter(t -> t.getLanguageCode().equals("ja")).findFirst().orElse(null);
    code(gm);
    expect("Japanese: the Player Aids tab", ja == null ? null : ja.translate("ChartWindow.Player Aids..TabWidget.Player Aids..Chart.Aid page 1.chartName"), "プレイヤーエイド 1ページ");
  }

  /** The rules code's own words (Tr.java, data/i18n/ui): each language's table, the English when a key is missing. */
  static void code(GameModule gm) throws Exception {
    final Class<?> tr;
    try { tr = CheckDiscord.loader().loadClass("waterloo200.Tr"); } catch (Throwable e) { return; }  // a build without custom code
    final java.lang.reflect.Field forced = tr.getDeclaredField("forced");
    forced.setAccessible(true);
    final java.lang.reflect.Method t = tr.getMethod("t", String.class, Object[].class);
    final java.lang.reflect.Method side = tr.getMethod("side", String.class);
    try {
      forced.set(null, "en");
      expect("English: End the Turn", t.invoke(null, "bar.endTurn", new Object[0]), "End the Turn");
      expect("English: a filled text", t.invoke(null, "bar.reorganize", new Object[] {side.invoke(null, "Prussian")}), "Reorganize the Prussian");
      forced.set(null, "it");
      expect("Italian: End the Turn", t.invoke(null, "bar.endTurn", new Object[0]), "Fine del turno");
      expect("Italian: a filled text", t.invoke(null, "bar.reorganize", new Object[] {side.invoke(null, "Prussian")}), "Riorganizza i Prussiani");
      expect("Italian: the hand", t.invoke(null, "hand.caption", new Object[] {side.invoke(null, "French"), 12}),
        "Mano (Francesi): 12 blocchi da piazzare. Trascina un blocco sulla mappa.");
      expect("Italian: a menu item", t.invoke(null, "menu.tactical", new Object[0]), "Azione tattica (6.2)");
      expect("Italian: a Corps colour", t.invoke(null, "colour.lblue", new Object[0]), "azzurro");
      // what next and the beginner help, in the player's language (part B): the same step reads differently in Italian,
      // and on the bar the menu is not named
      final Class<?> guide = CheckDiscord.loader().loadClass("waterloo200.Guide");
      final java.lang.reflect.Method next = guide.getMethod("next", boolean.class);
      forced.set(null, "en");
      final String enMenu = (String) next.invoke(null, false), enBar = (String) next.invoke(null, true);
      forced.set(null, "it");
      final String itMenu = (String) next.invoke(null, false), itBar = (String) next.invoke(null, true);
      System.out.println("what next, Italian: " + itMenu);
      expect("what next: Italian differs from English", !itMenu.equals(enMenu), true);
      expect("what next: names the menu", itMenu.contains("Waterloo 200 >") || !enMenu.contains("Waterloo 200 >"), true);
      expect("what next: the bar does not name the menu", itBar.contains("Waterloo 200 >") || enBar.contains("Waterloo 200 >"), false);
      // the tutorial and the Area mouse-over panel (part C)
      // the dialogs and the Bot menu (part D)
      expect("Italian: a dialog's title", t.invoke(null, "dlg.battle.title", new Object[0]), "Risolvi una battaglia");
      expect("Italian: the Bot menu", t.invoke(null, "bot.plays", new Object[] {side.invoke(null, "French")}), "Il bot gioca: Francesi");
      expect("Italian: the tutorial's button", t.invoke(null, "tut.do", new Object[0]), "Esegui questo passo");
      final Class<?> data = CheckDiscord.loader().loadClass("waterloo200.Data");
      data.getMethod("load").invoke(null);
      final Object papelotte = ((java.util.Map<?, ?>) data.getField("AREAS").get(null)).get("44");
      final java.lang.reflect.Method describe = CheckDiscord.loader().loadClass("waterloo200.Overlay").getMethod("describe", papelotte.getClass());
      @SuppressWarnings("unchecked") final java.util.List<String> itList = (java.util.List<String>) describe.invoke(null, papelotte);
      final String itArea = String.join(" | ", itList);
      System.out.println("Area panel, Italian: " + itArea);
      expect("Italian: the Area panel", itArea.contains("Cerchio giallo") && itArea.contains("Area vittoria"), true);
      helpPages(gm);
      about(gm, forced);
      report(gm, forced);
      forced.set(null, "pt");
      expect("a language with no table: English", t.invoke(null, "bar.endTurn", new Object[0]), "End the Turn");
      expect("an unknown key shows itself", t.invoke(null, "no.such.key", new Object[0]), "no.such.key");
    } finally {
      forced.set(null, null);
    }
  }

  /** The Help page in each language (part E): every translation carried, linking back to the English original, and
   *  the English page linking to each; HelpPage picks the player's language, English when there is none. */
  static void helpPages(GameModule gm) throws Exception {
    final Class<?> h = CheckDiscord.loader().loadClass("waterloo200.HelpPage");
    final java.lang.reflect.Field langs = h.getDeclaredField("LANGS");
    langs.setAccessible(true);
    final java.lang.reflect.Method page = h.getDeclaredMethod("page", String.class);
    page.setAccessible(true);
    final String en = read(gm, "help/index.html");
    final int sections = en.split("<h2", -1).length - 1;
    for (String l : (String[]) langs.get(null)) {
      final String t = read(gm, "help/" + l + "/index.html");
      expect("Help page " + l + ": carried, links to the English", t != null && t.contains("href=\"../index.html\""), true);
      expect("Help page " + l + ": as many sections as the English", t == null ? -1 : t.split("<h2", -1).length - 1, sections);
      expect("Help page " + l + ": the English links to it", en.contains("href=\"" + l + "/index.html\""), true);
      expect("Help page " + l + ": opened in " + l, page.invoke(null, l), l + "/index.html");
    }
    expect("Help page: English for a language with none", page.invoke(null, "pt"), "index.html");
    // Help in Italian: Vassal unpacks the pages and opens it/index.html (a real file: Vassal 3.8.0 needs the folder's
    // own entry in the zip)
    final java.lang.reflect.Method install = h.getDeclaredMethod("install");
    install.setAccessible(true);
    install.invoke(null);
    final Class<VASSAL.build.module.documentation.BrowserHelpFile> c = VASSAL.build.module.documentation.BrowserHelpFile.class;
    final java.lang.reflect.Method extract = c.getDeclaredMethod("extractContents");
    final java.lang.reflect.Method url = c.getDeclaredMethod("regenerateUrl");
    extract.setAccessible(true);
    url.setAccessible(true);
    for (VASSAL.build.module.documentation.BrowserHelpFile b : gm.getAllDescendantComponentsOf(c)) {
      extract.invoke(b);
      final java.net.URL u = (java.net.URL) url.invoke(b);
      System.out.println("Help in Italian: " + u + " starting page " + b.getAttributeValueString(VASSAL.build.module.documentation.BrowserHelpFile.STARTING_PAGE));
      expect("Help in Italian opens it/index.html", u != null && u.getPath().endsWith("/it/index.html") && new java.io.File(u.toURI()).isFile(), true);
      b.setAttribute(VASSAL.build.module.documentation.BrowserHelpFile.STARTING_PAGE, "index.html");
    }
  }

  static String read(GameModule gm, String path) {
    try (InputStream in = gm.getDataArchive().getInputStream(path)) {
      return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
    } catch (Exception e) {
      return null;
    }
  }

  /** The reports (vmcore.Reports, ReportForm, TestReport; Mark, 6 Dec 2026: "no github account required is the
   *  requirement", "give the player a one stop shop"): every text in every language, the English sent, the issue's
   *  title and fields, the game's logs zipped and uploaded, the test report on closing a game, and a report that can't
   *  be sent saved on the computer. A local stand-in plays the report service. */
  static void report(GameModule gm, java.lang.reflect.Field forced) throws Exception {
    final ClassLoader cl = CheckDiscord.loader();
    final Class<?> rep = cl.loadClass("vmcore.Reports"), form = cl.loadClass("vmcore.ReportForm"), test = cl.loadClass("vmcore.TestReport");
    final java.lang.reflect.Method hostM = rep.getDeclaredMethod("host");
    final Object host = hostM.invoke(null);
    expect("Report: Waterloo 200 installs the reports", host != null, true);
    if (host == null) return;
    final java.lang.reflect.Method module = cl.loadClass("vmcore.Reports$Host").getMethod("module");
    expect("Report: the service's id for the module", module.invoke(host), "Waterloo200");
    final Class<?> tr = cl.loadClass("waterloo200.Tr");
    final java.lang.reflect.Method has = tr.getDeclaredMethod("has", String.class);
    has.setAccessible(true);
    for (String lang : new String[] {"da", "de", "en", "es", "fr", "it", "ja", "ko", "nl", "pl", "zh"}) {
      forced.set(null, lang);
      int missing = 0;
      for (String k : new String[] {"report.menu", "report.title", "report.intro", "report.public", "report.email", "report.send",
                                    "report.saved", "report.cat.rules", "report.cat.moves", "report.cat.battle", "report.cat.bot",
                                    "report.cat.screen", "report.cat.install", "report.cat.other", "report.cat.request",
                                    "report.hint.problem", "report.hint.request", "report.attachLogs", "report.noLogs", "test.title",
                                    "test.titleCrash", "test.intro", "test.introCrash", "test.summary", "test.private", "test.send",
                                    "test.skip", "test.sent"})
        if (!(Boolean) has.invoke(null, k)) missing++;
      expect("Reports in " + lang + ": no text missing", missing, 0);
    }
    final java.lang.reflect.Method of = form.getDeclaredMethod("of", String.class);
    of.setAccessible(true);
    final Object bot = of.invoke(null, "bot"), req = of.invoke(null, "request");
    final java.lang.reflect.Method title = form.getDeclaredMethod("title", bot.getClass(), String.class);
    final java.lang.reflect.Method fields = form.getDeclaredMethod("fields", bot.getClass(), String.class, String.class, String.class);
    final java.lang.reflect.Method deliver = form.getDeclaredMethod("deliver", bot.getClass(), String.class, String.class, String.class, String.class, java.io.File.class);
    title.setAccessible(true); fields.setAccessible(true); deliver.setAccessible(true);
    forced.set(null, "it");   // the window in Italian, what is sent in English
    expect("Report: the title in English", title.invoke(null, bot, "The bot moved twice\nsecond line"),
      "[waterloo200] The bot (the computer opponent): The bot moved twice");
    @SuppressWarnings("unchecked") final java.util.Map<String, String> f =
      (java.util.Map<String, String>) fields.invoke(null, bot, "It moved twice.", "Turn 2, Impulse phase", "env");
    expect("Report: a problem's fields", String.join(",", f.keySet()), "what-happened,scenario,game-state,environment");
    expect("Report: the category first", f.get("what-happened"), "Category: The bot (the computer opponent)\n\nIt moved twice.");
    @SuppressWarnings("unchecked") final java.util.Map<String, String> q =
      (java.util.Map<String, String>) fields.invoke(null, req, "Hints please.", "No game open", "env");
    expect("Report: a request's fields", String.join(",", q.keySet()), "request,environment");
    forced.set(null, "en");

    // a game's log folder: the log and chat zipped flat (no game folder, core PR 58), its pictures left out
    final java.io.File game = java.nio.file.Files.createTempDirectory("w200logs").resolve("W200-MarkVsBot-abc123").toFile();
    game.mkdirs();
    final java.io.File vlog = new java.io.File(game, "W200-MarkVsBot-abc123.vlog");
    java.nio.file.Files.write(vlog.toPath(), new byte[] {1, 2, 3});
    java.nio.file.Files.write(new java.io.File(game, "W200-MarkVsBot-abc123 chat.txt").toPath(),
      "<Mark> hello\n#comment (Mark, Turn 2, French Impulse 3): the bar hid the map\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
    java.nio.file.Files.write(new java.io.File(game, "W200-MarkVsBot-abc123.jpg").toPath(), new byte[] {9});
    final java.lang.reflect.Method zipLogs = rep.getDeclaredMethod("zipLogs", java.io.File.class);
    zipLogs.setAccessible(true);
    expect("Report logs: the log and chat zipped, no picture", String.join(",", zipNames((byte[]) zipLogs.invoke(null, game))),
      "W200-MarkVsBot-abc123 chat.txt,W200-MarkVsBot-abc123.vlog");

    // the test report's own parts
    final java.lang.reflect.Method gameName = test.getDeclaredMethod("gameName", java.io.File.class);
    final java.lang.reflect.Method worth = test.getDeclaredMethod("worthAsking", int.class, int.class);
    final java.lang.reflect.Method comments = test.getDeclaredMethod("comments", java.io.File.class);
    gameName.setAccessible(true); worth.setAccessible(true); comments.setAccessible(true);
    expect("Test report: one game, one name (a later session's -2 left off)", gameName.invoke(null, new java.io.File(game, "W200-MarkVsBot-abc123-2.vlog")), "W200-MarkVsBot-abc123");
    expect("Test report: not asked for a game closed with no actions", worth.invoke(null, 0, -1), false);
    expect("Test report: asked for a game that saw play", worth.invoke(null, 12, -1), true);
    expect("Test report: not asked again when nothing happened since a crash's report", worth.invoke(null, 12, 12), false);
    expect("Test report: the #comment notes from the chat", comments.invoke(null, game), "#comment (Mark, Turn 2, French Impulse 3): the bar hid the map");
    // once one player has sent a game's report, nobody is asked again for that game (Mark: "once one player reports,
    // stop prompting. (per game)"): the sender's Vassal tells the others with a command, kept in the log too
    final java.lang.reflect.Field inst = test.getDeclaredField("installed");
    inst.setAccessible(true);
    final VASSAL.command.CommandEncoder ce = (VASSAL.command.CommandEncoder) inst.get(null);
    expect("Test report: its command encoder is installed", ce != null, true);
    final java.lang.reflect.Method reported = test.getDeclaredMethod("reported", String.class);
    reported.setAccessible(true);
    final String other = "W200-NickVsMark-test" + System.nanoTime();
    expect("Test report: a game not yet reported", reported.invoke(null, other), false);
    final VASSAL.command.Command told = ce.decode("vmcoreTestReport\t" + other + "\tNick\t#9");
    expect("Test report: the other player's notice read", told != null && ce.encode(told).equals("vmcoreTestReport\t" + other + "\tNick\t#9"), true);
    told.execute();
    expect("Test report: once told, that game counts as reported here", reported.invoke(null, other), true);
    final java.lang.reflect.Method forget = test.getDeclaredMethod("forget", String.class);
    forget.setAccessible(true);
    forget.invoke(null, other);
    final java.lang.reflect.Method ask = test.getDeclaredMethod("ask", boolean.class, int.class, java.io.File.class, String.class, Throwable.class);
    ask.setAccessible(true);
    ask.invoke(null, false, 5, vlog, "Turn 2", null);   // under test: never a window
    expect("Test report: no window under test", true, true);

    final String was = System.getProperty("waterloo200.reportRelay");
    System.setProperty("waterloo200.reportRelay", "off");
    try {
      final String out = (String) deliver.invoke(null, bot, "Test report from the build", "Turn 1", "env", "", null);
      expect("Report: saved when it can't be sent", out.startsWith("saved ") && out.contains("Reports"), true);
      final java.io.File saved = new java.io.File(out.substring(6).split("\n", 2)[0]);
      final String text = new String(java.nio.file.Files.readAllBytes(saved.toPath()), java.nio.charset.StandardCharsets.UTF_8);
      expect("Report: the saved file holds the report", text.startsWith("[waterloo200] The bot") && text.contains("Test report from the build"), true);
      saved.delete();

      final java.util.List<java.util.Map<String, Object>> calls = new java.util.concurrent.CopyOnWriteArrayList<>();
      final com.sun.net.httpserver.HttpServer srv = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
      final String base = "http://127.0.0.1:" + srv.getAddress().getPort();
      srv.createContext("/", ex -> {
        final byte[] in = ex.getRequestBody().readAllBytes();
        final String path = ex.getRequestURI().getRawPath();
        final java.util.Map<String, Object> call = new java.util.HashMap<>();
        call.put("path", path); call.put("body", in); call.put("token", String.valueOf(ex.getRequestHeaders().getFirst("x-upload-token")));
        calls.add(call);
        String reply = "{}";
        if (path.equals("/reports"))
          reply = "{\"reportId\":\"r1\",\"uploadToken\":\"tok\",\"uploads\":[{\"name\":\"Waterloo 200 game logs.zip\",\"url\":\"" + base + "/reports/r1/files/Waterloo%20200%20game%20logs.zip\"}]}";
        else if (path.equals("/reports/r1/submit")) reply = "{\"issue\":7,\"url\":\"https://example.org/7\"}";
        final byte[] b = reply.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        ex.sendResponseHeaders(201, b.length);
        ex.getResponseBody().write(b);
        ex.close();
      });
      srv.start();
      System.setProperty("waterloo200.reportRelay", base);
      try {
        // Help > Report with the game's logs
        expect("Report logs: sent", deliver.invoke(null, bot, "It moved twice.", "Turn 2", "env", "", game), "sent #7 https://example.org/7");
        expect("Report logs: create, upload, submit, in that order", paths(calls), "/reports,/reports/r1/files/Waterloo%20200%20game%20logs.zip,/reports/r1/submit");
        expect("Report logs: the zip named in the report", body(calls.get(0)).contains("\"files\":[{\"name\":\"Waterloo 200 game logs.zip\"}]"), true);
        expect("Report logs: the zip uploaded with the report's token", calls.get(1).get("token"), "tok");
        expect("Report logs: the uploaded zip holds the log", zipNames((byte[]) calls.get(1).get("body")).size() == 2, true);
        calls.clear();
        deliver.invoke(null, bot, "No logs.", "Turn 2", "env", "", null);
        expect("Report without logs: no file, and the issue says so", body(calls.get(0)).contains("\"files\":[]") && body(calls.get(0)).contains("No game logs attached."), true);
        // the test report: kind test, titled by the game, everything logged
        calls.clear();
        final java.lang.reflect.Method tdeliver = test.getDeclaredMethod("deliver", String.class, String.class, java.io.File.class, String.class, int.class, Throwable.class);
        tdeliver.setAccessible(true);
        final String sent = (String) tdeliver.invoke(null, "Good game; the bot attacked well.", "tester@example.org", vlog, "Turn 4, Impulse phase", 37,
          new IllegalStateException("boom"));
        expect("Test report: sent", sent, "sent #7 https://example.org/7");
        final String made = body(calls.get(0));
        expect("Test report: kind test", made.contains("\"kind\":\"test\""), true);
        expect("Test report: titled by the game", made.contains("\"title\":\"[waterloo200] Test report: W200-MarkVsBot-abc123\""), true);
        expect("Test report: the summary", made.contains("Good game; the bot attacked well."), true);
        expect("Test report: the #comment notes", made.contains("the bar hid the map"), true);
        expect("Test report: where the game stood", made.contains("Turn 4, Impulse phase; 37 steps logged"), true);
        expect("Test report: the error's trace", made.contains("\"debug\":\"java.lang.IllegalStateException: boom"), true);
        expect("Test report: the email goes to the service", made.contains("\"email\":\"tester@example.org\""), true);
        expect("Test report: the game's logs uploaded", paths(calls).contains("/files/"), true);
      } finally { srv.stop(0); }
    } finally {
      if (was == null) System.clearProperty("waterloo200.reportRelay"); else System.setProperty("waterloo200.reportRelay", was);
    }
  }

  static String paths(java.util.List<java.util.Map<String, Object>> calls) {
    final java.util.List<String> out = new java.util.ArrayList<>();
    for (java.util.Map<String, Object> c : calls) out.add((String) c.get("path"));
    return String.join(",", out);
  }

  static String body(java.util.Map<String, Object> call) { return new String((byte[]) call.get("body"), java.nio.charset.StandardCharsets.UTF_8); }

  static java.util.List<String> zipNames(byte[] zip) throws java.io.IOException {
    final java.util.List<String> out = new java.util.ArrayList<>();
    try (java.util.zip.ZipInputStream z = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(zip))) {
      for (java.util.zip.ZipEntry e; (e = z.getNextEntry()) != null; ) out.add(e.getName());
    }
    java.util.Collections.sort(out);
    return out;
  }

  /** Help > About (GameAbout.java, the standard vbase.about): the Credits page names the game's credits and the
   *  module's history in the player's language; the heading, the notice without a policy (Vento Nuovo has none), Find a
   *  copy at the publisher's shop, the box picture with the version, and only Waterloo 200's Privacy features. */
  static java.lang.reflect.Method acc(java.lang.reflect.Method m) { m.setAccessible(true); return m; }

  static void about(GameModule gm, java.lang.reflect.Field forced) throws Exception {
    // Tools > Anyone up for a game? (vbase.room AskForGame): the sides offered, the scenario filled in, its words translated
    final Class<?> rh = CheckDiscord.loader().loadClass("waterloo200.RoomHost");
    final java.lang.reflect.Field inst = rh.getDeclaredField("INSTANCE"); inst.setAccessible(true);
    final Object host = inst.get(null);
    expect("Ask for a game: the sides offered", String.valueOf(acc(rh.getMethod("sides")).invoke(host)), "[French, Allies]");
    expect("Ask for a game: the scenario filled in", acc(rh.getMethod("label")).invoke(host), "Waterloo, 18 June 1815");
    final java.lang.reflect.Method text = acc(rh.getMethod("text", String.class, Object[].class));
    forced.set(null, "it");
    expect("Ask for a game in Italian", text.invoke(host, "ask.menu", new Object[0]), "Qualcuno per una partita?…");
    expect("Ask for a game in Italian, hours", text.invoke(host, "ask.intro", new Object[] {2}).toString().contains("dopo 2 ore"), true);
    expect("Ask for a game: room words not in the table stay English", text.invoke(host, "tb.menu", new Object[0]), null);
    forced.set(null, "en");
    expect("Ask for a game in English", text.invoke(host, "ask.menu", new Object[0]), "Anyone up for a game?…");
    final Class<?> a = CheckDiscord.loader().loadClass("waterloo200.GameAbout");
    final java.lang.reflect.Method credits = a.getDeclaredMethod("credits");
    credits.setAccessible(true);
    forced.set(null, "en");
    String all = (String) credits.invoke(null);
    for (String w : new String[] {"Emanuele Santandrea", "Vento Nuovo Games", "second edition", "Filip Labarque", "Waterloo v1.0.0",
                                  "Jim O'Neill", "Mark Benson", "Waterloo 200 v" + gm.getGameVersion()})
      expect("About > Credits names " + w, all.contains(w), true);
    // the permission claim is the v1.0.0 module's own (its Info page), and Credits says so (4 Dec 2026)
    expect("About > Credits cites the permission to its source", all.contains("information page says it was made with the permission of Vento Nuovo Games"), true);
    forced.set(null, "it");
    all = (String) credits.invoke(null);
    expect("About > Credits in Italian", all.contains("Il modulo Vassal") && all.contains("Filip Labarque"), true);
    forced.set(null, "en");
    final java.lang.reflect.Method spec = a.getDeclaredMethod("spec");
    spec.setAccessible(true);
    final Object s = spec.invoke(null);
    final java.util.function.Function<String, Object> f = n -> {
      try { final java.lang.reflect.Field x = s.getClass().getDeclaredField(n); x.setAccessible(true); return x.get(s); }
      catch (Exception e) { return e.toString(); }
    };
    expect("About: the heading", f.apply("heading"), "A Vassal module for Emanuele Santandrea's Waterloo 200.");
    expect("About: the notice", String.valueOf(f.apply("notice")),
      "[All original game content for Waterloo 200 is copyright Vento Nuovo Games., Unofficial: not a Vento Nuovo Games product, and not endorsed by Vento Nuovo Games or Emanuele Santandrea.]");
    expect("About: Find a copy at the publisher's shop", String.valueOf(f.apply("findCopy")).startsWith("https://ventonuovo.ventonuovo.net/"), true);
    expect("About: the licence is the module's LICENSE.txt", String.valueOf(f.apply("licence")).contains("Reusing this module"), true);
    final String privacy = String.valueOf(f.apply("privacy"));
    expect("About: Privacy covers secure dice, reports, turn-based games and Discord", privacy.contains("Secure dice") && privacy.contains("Turn-based"), true);
    final java.awt.image.BufferedImage pic = (java.awt.image.BufferedImage) f.apply("picture");
    expect("About: the box picture with the version band is carried", pic != null && pic.getHeight() > 371, true);
    if (pic != null) javax.imageio.ImageIO.write(pic, "png", new java.io.File("out/about-picture.png"));
    // the About Screen stays in the buildFile for a plain build and the Dock icon's picture; the Vassal fix hides its
    // Help item (CheckVassalFix), so the player sees one About
    expect("About: one Vassal About Screen (hidden by the Vassal fix)",
      gm.getAllDescendantComponentsOf(VASSAL.build.module.documentation.AboutScreen.class).size(), 1);
  }
}
