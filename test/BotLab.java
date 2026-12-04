import VASSAL.build.GameModule;

/**
 * A developer's tool, not part of the build's checks: bot-against-bot games for measuring the bots' play.
 * Run: java ... BotLab &lt;vmod&gt; &lt;games&gt;. Prints a line per game and a summary: who won and when, the attacks each side
 * made and won, and the units each side lost.
 */
public class BotLab extends VassalTest {
  public static void main(String[] a) {
    System.setProperty("VASSAL.discord", "false");
    System.setProperty("w200.test", "true");
    System.setProperty("vmcore.logs", new java.io.File("out/logs").getAbsolutePath());
    final int games = Integer.parseInt(a[1]);
    // on Swing's event thread, as Vassal's own actions run (and as Check runs the checks)
    VassalTest.main(new String[] {a[0], "out/botlab.png"}, gm -> {
      final Exception[] err = new Exception[1];
      javax.swing.SwingUtilities.invokeAndWait(() -> { try { run(gm, games); } catch (Exception e) { err[0] = e; } });
      if (err[0] != null) throw err[0];
    });
  }

  static void run(GameModule gm, int games) throws Exception {
    CheckRules.find(gm);
    if (games == 0) { CheckBot.guardNapoleon(gm); System.out.println(fails == 0 ? "GUARD OK" : "GUARD FAILED"); System.exit(0); }
    int alliedWins = 0, done = 0, prT = 0, bEl = 0, fEl = 0;
    final int[] tot = new int[8];
    final java.util.Map<String, Integer> how = new java.util.TreeMap<>();
    final StringBuilder sample = new StringBuilder();
    for (int g = 0; g < games; g++) {
      CheckBot.newGame(gm);
      Check.side("Solitaire");
      CheckRules.act("mode", "Enforced");
      CheckRules.act("deploy");
      CheckRules.act("bot", "French,Allies");
      final StringBuilder gl = new StringBuilder();
      int k = 0;
      while (k < 5000 && !"Over".equals(CheckRules.prop("Phase"))) { gl.append(CheckRules.act("botStep")).append('\n'); k++; }
      if (!"Over".equals(CheckRules.prop("Phase"))) { System.out.println("game " + (g + 1) + ": unfinished"); continue; }
      final int[] c = new int[8];   // British TA, British passes, British attacks, won; French attacks, won; British lost, French lost
      String last = "";
      int pr = 0, bLostAtt = 0;
      for (String l : gl.toString().split("\n")) {
        if (l.contains("Bot (Allies)") && l.contains("plays a Tactical Action")) c[0]++;
        if (l.contains("Bot (Allies)") && l.contains(", passes")) c[1]++;
        if (l.contains("Battle in ") && l.contains("the British attack")) { c[2]++; last = "A"; }
        if (l.contains("Battle in ") && l.contains("the Prussians attack")) { pr++; last = "P"; }
        if (l.contains("Battle in ") && l.contains("the French attack")) { c[4]++; last = "F"; }
        if (l.contains("Final Result")) {
          final boolean fw = l.contains("the French win"), aw = l.contains("the British win") || l.contains("the Prussians win");
          if ("A".equals(last) && aw) c[3]++;
          if ("A".equals(last) && fw) bLostAtt++;
          if ("F".equals(last) && fw) c[5]++;
        }
      }
      c[6] = count(gl, "British Morale");
      c[7] = count(gl, "French Morale");
      // steps the rules refused (the bots should make none): printed with the log up to the first one
      final java.util.List<?> ref = (java.util.List<?>) CheckBot.bot("REFUSED");
      if (!ref.isEmpty()) {
        System.out.println("game " + (g + 1) + " refused: " + ref);
        if (System.getProperty("botlab.log") != null) System.out.println(gl);
        ref.clear();
      }
      final String res = CheckRules.prop("Result");
      final boolean allies = !res.contains("for the French");
      if (allies) alliedWins++;
      done++;
      for (int i = 0; i < 8; i++) tot[i] += c[i];
      prT += pr; bEl += eliminated("British"); fEl += eliminated("French");
      how.merge((allies ? "Allies " : "French ") + "turn " + CheckRules.prop("Turn"), 1, Integer::sum);
      System.out.println("game " + (g + 1) + ": " + (allies ? "Allies" : "French") + " t" + CheckRules.prop("Turn")
        + " | Allied TA " + c[0] + " pass " + c[1] + " attacks " + c[2] + " won " + c[3] + " Prussian " + pr + " | French attacks " + c[4]
        + " won " + c[5] + " | lost B/F " + eliminated("British") + "/" + eliminated("French") + " | " + res);
      if (g == 0) sample.append(gl);
    }
    java.nio.file.Files.write(java.nio.file.Paths.get("out", "botlab-game1.log"), sample.toString().getBytes("UTF-8"));
    System.out.printf("SUMMARY %d games: Allies won %d (%.0f%%); per game: British TA %.1f, passes %.1f, British attacks %.1f (won %.1f), French attacks %.1f (won %.1f)%n",
      done, alliedWins, 100.0 * alliedWins / Math.max(1, done), tot[0] / (double) done, tot[1] / (double) done,
      tot[2] / (double) done, tot[3] / (double) done, tot[4] / (double) done, tot[5] / (double) done);
    System.out.printf("SUMMARY Prussian attacks %.1f; units lost per game: British %.1f, French %.1f%n", prT / (double) done, bEl / (double) done, fEl / (double) done);
    System.out.println("SUMMARY by turn: " + how);
    System.exit(0);
  }

  static int count(StringBuilder s, String what) { int n = 0, i = 0; while ((i = s.indexOf(what, i)) >= 0) { n++; i++; } return n; }

  static int eliminated(String side) throws Exception {
    final java.lang.reflect.Method m = CheckRules.engine.getClass().getClassLoader().loadClass("waterloo200.Engine")
      .getDeclaredMethod("eliminatedCount", String.class);
    m.setAccessible(true);
    return (Integer) m.invoke(null, side);
  }
}
