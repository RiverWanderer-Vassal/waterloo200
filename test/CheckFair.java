import VASSAL.build.GameModule;
import VASSAL.command.Command;
import VASSAL.command.NullCommand;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

/**
 * Fair Play draws (vbase.fair through waterloo200.FairHost and Ops.random; docs/core-rules.md "Fair Play dice"): solo, a
 * draw is made here and sends nothing extra; with two people seated, the draw's roll goes first in the action's command,
 * travels as text, and its note is in the log. The tests reach no service, so the roll is made here and says so (the
 * service itself is tested in vassal-base's own ServiceTest against a local service).
 */
public class CheckFair extends VassalTest {
  static ClassLoader loader() { return CheckRules.engine.getClass().getClassLoader(); }

  static Method ops(String name, Class<?>... types) throws Exception {
    final Method m = loader().loadClass("waterloo200.Ops").getDeclaredMethod(name, types);
    m.setAccessible(true);
    return m;
  }

  static boolean hasRoll(Command c) {
    if (c == null) return false;
    if (c.getClass().getName().equals("vbase.fair.FairPlay$RollCommand")) return true;
    for (Command s : c.getSubCommands()) if (hasRoll(s)) return true;
    return false;
  }

  static void run(GameModule gm) throws Exception {
    final Class<?> fp = loader().loadClass("vbase.fair.FairPlay");
    expect("fair play: started", fp.getMethod("started").invoke(null), true);
    final Method newAction = ops("newAction"), random = ops("random", String.class, List.class), withRolls = ops("withRolls", Command.class);
    final List<String> l = Arrays.asList("a", "b", "c", "d");

    // solo: drawn here, nothing extra sent, no note
    Check.side("French");
    expect("fair play: one person seated is not a game between players", fp.getMethod("multiplayer").invoke(null), false);
    newAction.invoke(null);
    final Object pick = random.invoke(null, "Test draw, turn 1", l);
    expect("fair play: solo draw picks one", l.contains(pick), true);
    final Command solo = (Command) withRolls.invoke(null, new NullCommand().append(new NullCommand()));
    final StringBuilder sl = new StringBuilder();
    chat(solo, sl);
    expect("fair play: solo, no roll sent", hasRoll(solo), false);
    expect("fair play: solo, no note", sl.toString().trim(), "");

    // two people on different computers: the roll goes with the action and is checked on arrival
    seat(new String[][] {{"fairTestA", "French"}, {"fairTestB", "Allies"}});
    try {
      expect("fair play: two people seated", fp.getMethod("multiplayer").invoke(null), true);
      newAction.invoke(null);
      final Object p1 = random.invoke(null, "Test draw, turn 2", l);
      final Object p2 = random.invoke(null, "Test draw, turn 2", l);
      expect("fair play: draws from one roll", l.contains(p1) && l.contains(p2), true);
      final Command step = new NullCommand().append(gm.getMutableProperty("LastBy").setPropertyValue("French"));
      final Command c = (Command) withRolls.invoke(null, step);
      expect("fair play: the roll goes with the action", hasRoll(c), true);
      expect("fair play: the roll first, before the action's own commands",
             c.getSubCommands().length > 0 && c.getClass().getName().equals("vbase.fair.FairPlay$RollCommand"), true);
      final StringBuilder log = new StringBuilder();
      chat(c, log);
      final String note = log.toString();
      expect("fair play: its note in the log", note.contains("Test draw, turn 2: ") && (note.contains("Fair Play roll") || note.contains("not secured")), true);
      logged("fair play note", note, "Test draw, turn 2");
      final String text = gm.encode(c);
      expect("fair play: the roll travels as text", text != null && text.contains("vbase.fair\troll"), true);
      final Command back = gm.decode(text);
      expect("fair play: and is read back", hasRoll(back), true);
      expect("fair play: a second action starts a new roll", ((Command) withRolls.invoke(null, new NullCommand())).isNull(), true);
      gm.getMutableProperty("LastBy").setPropertyValue("");
    }
    finally { Check.side("French"); }
  }

  @SuppressWarnings("unchecked")
  static void seat(String[][] who) throws Exception {
    final VASSAL.build.module.PlayerRoster r =
      GameModule.getGameModule().getComponentsOf(VASSAL.build.module.PlayerRoster.class).get(0);
    final java.lang.reflect.Field f = VASSAL.build.module.PlayerRoster.class.getDeclaredField("players");
    f.setAccessible(true);
    final List<VASSAL.build.module.PlayerRoster.PlayerInfo> ps = (List<VASSAL.build.module.PlayerRoster.PlayerInfo>) f.get(r);
    ps.clear();
    for (String[] w : who) ps.add(new VASSAL.build.module.PlayerRoster.PlayerInfo(w[0], "Tester", w[1]));
  }
}
