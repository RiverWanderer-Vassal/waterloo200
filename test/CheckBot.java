import VASSAL.build.GameModule;
import VASSAL.counters.GamePiece;

import java.awt.event.KeyEvent;
import java.util.List;

/**
 * Checks of the solitaire bots (Bot.java): a whole game with the bot playing both sides, in the rules-enforced mode,
 * none of its steps refused; then a player's French against the Allied bot, through the British switch to the attack.
 */
public class CheckBot extends VassalTest {

  static Object bot(String field) throws Exception {
    final Class<?> c = CheckRules.engine.getClass().getClassLoader().loadClass("waterloo200.Bot");
    final java.lang.reflect.Field f = c.getDeclaredField(field);
    f.setAccessible(true);
    return f.get(null);
  }

  static String prop(String n) { return CheckRules.prop(n); }

  static void newGame(GameModule gm) throws Exception {
    gm.getGameState().setModified(false);
    gm.getGameState().setup(false);
    gm.getGameState().setup(true, false);
    expect("new game: not deployed", prop("Deployed"), "false");
  }

  static void run(GameModule gm) throws Exception {
    CheckRules.find(gm);
    // ---- the bot plays both sides: whole games (the dice may end one in the first turn: then another, up to 5)
    final StringBuilder all = new StringBuilder();
    int n = 0;
    long t0 = 0;
    for (int game = 0; game < 5; game++) {
      newGame(gm);
      Check.side("Solitaire");
      CheckRules.act("mode", "Enforced");
      CheckRules.act("deploy");
      logged("bot set", CheckRules.act("bot", "French,Allies"), "The bot plays both sides");
      if (game == 0) {
        // no Reinforcements called with no icon free for them: at the start every icon is filled (5.0; Mark's game,
        // 4 Dec 2026: the French bot's first Impulse placed nothing)
        final java.lang.reflect.Method w = CheckRules.engine.getClass().getClassLoader().loadClass("waterloo200.Bot")
            .getDeclaredMethod("wantsReinforcements", String.class);
        w.setAccessible(true);
        boolean any = false;
        for (int i = 0; i < 20; i++) any |= (Boolean) w.invoke(null, "French") | (Boolean) w.invoke(null, "Allies");
        expect("no Reinforcements called with nowhere to place them", any, false);
      }
      all.setLength(0);
      n = 0;
      t0 = System.currentTimeMillis();
      while (n < 4000 && !"Over".equals(prop("Phase"))) {
        all.append(CheckRules.act("botStep")).append('\n');
        n++;
      }
      if (Integer.parseInt(prop("Turn")) >= 2) break;
    }
    final String log = all.toString();
    java.nio.file.Files.write(java.nio.file.Paths.get("out", "bot-game.log"), log.getBytes("UTF-8"));
    System.out.println("bot game: " + n + " steps in " + (System.currentTimeMillis() - t0) / 1000 + " s; turn " + prop("Turn")
                       + "; " + prop("Result"));
    int battles = 0, tactical = 0, passes = 0;
    for (String l : log.split("\n")) {
      if (l.contains("attacks in ")) battles++;
      if (l.contains("plays a Tactical Action")) tactical++;
      if (l.contains(", passes")) passes++;
    }
    int british = 0;
    for (String l : log.split("\n")) if (l.contains("Battle in ") && l.contains("the British attack")) british++;
    System.out.println("bot game: " + tactical + " Tactical Actions, " + passes + " passes, " + battles + " attacks, "
                       + british + " by the British");
    expect("bot game ends", prop("Phase"), "Over");
    final List<?> refused = (List<?>) bot("REFUSED");
    if (!refused.isEmpty()) System.out.println("refused: " + refused);
    expect("no bot step refused by the rules", refused.size(), 0);
    expect("no bot error", log.contains("something went wrong") || log.contains("it is paused"), false);
    logged("the French bot attacks", log, "Bot (French): ");
    logged("the French bot plays Tactical Actions", log, "plays a Tactical Action");
    logged("the bots fight", log, "attacks in ");
    logged("the Allied bot plays", log, "Bot (Allies): ");
    logged("the bots reorganize", log, "reorganizes the");
    expect("bot game reaches turn 2", Integer.parseInt(prop("Turn")) >= 2, true);
    // Mark, 4 Dec 2026: "does it ever actually attack?": the British counter-attack, not only the Prussians
    expect("the British bot attacks", british > 0, true);

    // more games for the statistics, when asked (W200_BOT_GAMES=n)
    final int more = System.getenv("W200_BOT_GAMES") == null ? 0 : Integer.parseInt(System.getenv("W200_BOT_GAMES"));
    final java.util.Map<String, Integer> results = new java.util.TreeMap<>();
    for (int g = 0; g < more; g++) {
      newGame(gm);
      CheckRules.act("deploy");
      CheckRules.act("bot", "French,Allies");
      int k = 0;
      final StringBuilder gl = new StringBuilder();
      while (k < 4000 && !"Over".equals(prop("Phase"))) { gl.append(CheckRules.act("botStep")).append('\n'); k++; }
      final String r = prop("Result").replaceAll("[^:]*: ", "").replaceAll("\\..*", "") + " (turn " + prop("Turn") + ")";
      int at = 0; for (String l : gl.toString().split("\n")) if (l.contains("attacks in ")) at++;
      System.out.println("bot game " + (g + 1) + ": " + prop("Result") + " turn " + prop("Turn") + ", " + at + " attacks, " + k + " steps");
      results.merge((prop("Result").contains("for the French") ? "French win" : "Allied win") + " turn " + prop("Turn"), 1, Integer::sum);
    }
    if (more > 0) System.out.println("bot games: " + results + "; refused " + ((List<?>) bot("REFUSED")).size());

    // ---- the player's French against the Allied bot: the British go over to the attack
    newGame(gm);
    Check.side("French");
    CheckRules.act("deploy");
    CheckRules.act("bot", "Allies");
    expect("the Allied bot starts in defence", prop("BotAllies"), "Defend");
    // the switch: 4 French units lost and the Prussians on the map (by hand: in free play, as the enforced mode
    // refuses a block eliminated by hand, 3.6)
    final String mode = prop("Mode");
    CheckRules.act("mode", "Free");
    int lost = 0;
    for (GamePiece p : Check.blocks()) {
      if (lost < 4 && "French".equals(p.getProperty("Faction")) && Check.where(p).startsWith("Main Map: Area")
          && !"TL".equals(p.getProperty("UnitType")) && !"SL".equals(p.getProperty("UnitType"))) {
        key(p, KeyEvent.VK_E);
        lost++;
      }
    }
    CheckRules.act("mode", mode);
    CheckRules.put(Check.block("Blücher"), "Area 50 (Bois de Paris)", 0);
    final StringBuilder l2 = new StringBuilder();
    for (int i = 0; i < 400 && !prop("BotAllies").equals("Attack") && !"Over".equals(prop("Phase")); i++) {
      l2.append(french()).append('\n');
      l2.append(CheckRules.act("botStep")).append('\n');
    }
    logged("the British switch to the attack", l2.toString(), "the British go over to the attack");
    // the bar while the Allied bot is due
    for (int i = 0; i < 40 && !"Allies".equals(dueSide()) && !"Over".equals(prop("Phase")); i++) french();
    if ("Allies".equals(dueSide())) {
      logged("bar: the bot is playing", CheckRules.barPrompt(), "The Allies bot is playing");
      expect("bar: the player can pause the bot", CheckRules.barLabels().contains("Pause the bot"), true);
    }
    expect("Allied bot in attack", prop("BotAllies"), "Attack");
    final List<?> refused2 = (List<?>) bot("REFUSED");
    if (!refused2.isEmpty()) System.out.println("refused: " + refused2);
    expect("no Allied bot step refused (playing for the Allies from the French player's Vassal)", refused2.size(), 0);
    CheckRules.act("bot", "");
    Check.side("Solitaire");
    guardNapoleon(gm);
  }

  /**
   * Mark, 4 Dec 2026: Uxbridge's cavalry rode round the French and killed Napoleon, alone in Rossomme, in 3 Impulses.
   * Napoleon alone in Rossomme, British cavalry in the next Area: the French bot's Impulse puts a guard with him (or
   * drives the raiders off), and calls no Reinforcements meanwhile.
   */
  static void guardNapoleon(GameModule gm) throws Exception {
    newGame(gm);
    Check.side("Solitaire");
    CheckRules.act("deploy");
    CheckRules.act("mode", "Free");
    for (String a : new String[] {"Area 100 (Rossomme)", "Area 82"}) {
      for (GamePiece p : Check.blocks()) {
        if (("Main Map: " + a).equals(Check.where(p)) && !"SL".equals(p.getProperty("UnitType"))) key(p, KeyEvent.VK_P);
      }
    }
    CheckRules.put(Check.block("Somerset"), "Area 82", -20);
    CheckRules.put(Check.block("Ponsonby"), "Area 82", 20);
    CheckRules.act("mode", "Enforced");
    expect("raid: Napoleon alone in Rossomme", count("Area 100 (Rossomme)", "French"), 1);
    CheckRules.act("bot", "French");
    final StringBuilder l = new StringBuilder();
    for (int i = 0; i < 200 && !"Over".equals(prop("Phase")); i++) {
      l.append(CheckRules.act("botStep")).append('\n');
      final String imp = prop("Impulse");
      if ("French".equals(prop("ImpulseSide")) && (imp.isEmpty() || "None".equals(imp)) && i > 0) break;
    }
    System.out.println("raid: the French Impulse:\n" + l.toString().trim());
    final int guards = count("Area 100 (Rossomme)", "French") - 1, raiders = count("Area 82", "British");
    System.out.println("raid: French guards with Napoleon " + guards + ", British raiders left " + raiders);
    expect("raid: the French bot guards Napoleon or drives the raiders off", guards > 0 || raiders == 0, true);
    expect("raid: no Reinforcements while Napoleon is threatened", l.toString().contains("call Reinforcements"), false);
    expect("raid: no French bot step refused", ((List<?>) bot("REFUSED")).size(), 0);
    CheckRules.act("bot", "");
  }

  static int count(String area, String faction) {
    int n = 0;
    for (GamePiece p : Check.blocks()) if (("Main Map: " + area).equals(Check.where(p)) && faction.equals(p.getProperty("Faction"))) n++;
    return n;
  }

  static String dueSide() throws Exception {
    final java.lang.reflect.Method m = CheckRules.engine.getClass().getClassLoader().loadClass("waterloo200.Bot").getDeclaredMethod("due");
    m.setAccessible(true);
    return (String) m.invoke(null);
  }

  /** The player's French: pass every Impulse, never reorganize, end the turn when due. */
  static String french() throws Exception {
    final String phase = prop("Phase");
    final String imp = prop("Impulse");
    if ("Over".equals(phase)) return "";
    if ("Reorganization".equals(phase)) {
      if (!prop("Reorganized").contains("French")) return CheckRules.act("skipReorg", "French");
      return "";
    }
    if (imp.isEmpty() || "None".equals(imp)) {
      final String last = prop("ImpulseSide");
      final String next = last.isEmpty() ? prop("Initiative") : ("French".equals(last) ? "Allies" : "French");
      if ("French".equals(next)) return CheckRules.act("impulse", "Pass") + CheckRules.act("endImpulse");
    }
    return "";
  }
}
