import VASSAL.build.GameModule;
import VASSAL.counters.GamePiece;

import java.awt.event.KeyEvent;

/**
 * The game's own headless checks (game file: edit freely). The shared helpers (find, key, loc, expect,
 * logged...) are in VassalTest.java, a core file. Add a check here for every command you add to build.py,
 * with logged(...) for its chat line.
 */
public class Check extends VassalTest {

  public static void main(String[] a) { VassalTest.main(a, Check::run); }

  static void run(GameModule gm) {
    expect("units on the map", all().size(), 6);

    final GamePiece inf = find("Blue 1st Inf");
    expect("Blue 1st Inf starts in", loc(inf), "B2");
    logged("flip", key(inf, KeyEvent.VK_F), "flips Blue 1st Inf");
    expect("flipped", inf.getName(), "Blue 1st Inf (reduced)");
    key(inf, KeyEvent.VK_F);
    expect("flipped back", inf.getName(), "Blue 1st Inf");

    key(inf, KeyEvent.VK_E);
    expect("1st eliminated unit", loc(inf), "Eliminated 1");
    final GamePiece cav = find("Red 1st Cav");
    logged("elimination", key(cav, KeyEvent.VK_E), "eliminates Red 1st Cav");
    expect("2nd eliminated unit fills the next slot", loc(cav), "Eliminated 2");

    final boolean custom = gm.getComponentsOf(VASSAL.build.AbstractConfigurable.class).stream()
      .anyMatch(c -> c.getClass().getName().endsWith(".Welcome"));
    expect("custom code loaded from the module", custom, !"false".equals(System.getProperty("expect.custom")));
  }
}
