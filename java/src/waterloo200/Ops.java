package waterloo200;

import VASSAL.build.GameModule;
import VASSAL.build.module.Chatter;
import VASSAL.build.module.Map;
import VASSAL.command.ChangeTracker;
import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.counters.Decorator;
import VASSAL.counters.Deck;
import VASSAL.counters.FreeRotator;
import VASSAL.counters.GamePiece;
import VASSAL.counters.Obscurable;
import VASSAL.counters.Restricted;
import VASSAL.counters.Stack;

import java.awt.Point;
import java.awt.event.InputEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.KeyStroke;

/** Things the rules code does to blocks, each returning the Command that does it on the other players' machines. */
public final class Ops {
  private Ops() { }

  public static final int KEY_REDUCE = 82, KEY_RESTORE = 84, KEY_REVEAL = 86, KEY_ELIM = 69, KEY_POOL = 80;

  public static KeyStroke ctrl(int code) { return KeyStroke.getKeyStroke(code, InputEvent.CTRL_DOWN_MASK); }

  /** A line in the chat log (and so in the game's log file). */
  public static Command log(String msg) {
    final Command c = new Chatter.DisplayText(GameModule.getGameModule().getChatter(), "* " + msg);
    c.execute();
    return c;
  }

  /** A line only this player sees (for the toolbar's reports and refusals that change nothing). */
  public static void tell(String msg) {
    GameModule.getGameModule().warn(msg);
  }

  public static Command reveal(Game.Block b) {
    if (b.revealed()) return new NullCommand();
    final ChangeTracker t = new ChangeTracker(b.p);
    Decorator.getDecorator(b.p, Obscurable.class).setProperty(Obscurable.ID, null);
    return t.getChangeCommand();
  }

  public static Command conceal(Game.Block b) {
    if (!b.revealed()) return new NullCommand();
    final ChangeTracker t = new ChangeTracker(b.p);
    Decorator.getDecorator(b.p, Obscurable.class).setProperty(Obscurable.ID, b.u.side());
    return t.getChangeCommand();
  }

  /** Turns the block to show this many steps lost (0 full strength). */
  public static Command setStep(Game.Block b, int step) {
    step = Math.max(0, Math.min(b.u.steps() - 1, step));
    final ChangeTracker t = new ChangeTracker(b.p);
    final FreeRotator r = (FreeRotator) Decorator.getDecorator(b.p, FreeRotator.class);
    r.setAngle(-((4 - step) % 4) * 90.0);
    return t.getChangeCommand();
  }

  /** Presses a key on the block's own traits, past its owner-only restriction (the rules code acts for both sides). */
  static Command innerKey(Game.Block b, int code) {
    final Decorator r = (Decorator) Decorator.getDecorator(b.p, Restricted.class);
    final GamePiece target = r == null ? b.p : r.getInner();
    return target.keyEvent(ctrl(code));
  }

  /** Eliminated: face up onto the Morale track (French, British) or into the Prussian Eliminated box (3.6). */
  public static Command eliminate(Game.Block b) {
    final Command c = reveal(b);
    return c.append(innerKey(b, KEY_ELIM));
  }

  /** Back to the faction's Reserve Pool, concealed and at full strength. */
  public static Command toPool(Game.Block b) {
    final Command c = setStep(b, 0).append(conceal(b));
    return c.append(innerKey(b, KEY_POOL));
  }

  /** Puts the block in an Area: spot 0 for the side holding it, 1 for the side contesting it. */
  public static Command place(Game.Block b, Data.Area a, int spot) {
    final Map m = Game.main();
    final Point p = a.spots[Math.min(spot, a.spots.length - 1)];
    return m.placeOrMerge(b.p, new Point(p));
  }

  /** Where in an Area a block of this side should go: with friends already there, else the free spot. */
  public static int spotFor(Data.Area a, char faction) {
    for (Game.Block o : Game.in(a)) {
      if ((o.faction() == 'F') != (faction == 'F')) {
        final Point op = o.p.getPosition();
        return op.distance(a.spots[0]) < 30 ? 1 : 0;
      }
    }
    return 0;
  }

  /** Reinforcements wait in the faction's box on the Pools board until placed (5.0). */
  public static Command toArrivals(Game.Block b) {
    final Map m = Game.pools();
    final String box = "French".equals(b.u.faction) ? "French Army, not yet deployed" : "British Army, not yet deployed";
    final VASSAL.build.module.map.boardPicker.board.mapgrid.Zone z = m.findZone(box);
    final java.awt.Rectangle r = z.getBounds();
    return m.placeOrMerge(b.p, new Point(r.x + r.width / 2, r.y + r.height / 2));
  }

  public static Deck pool(String faction) {
    final Map m = Game.pools();
    if (m == null) return null;
    for (GamePiece p : m.getAllPieces()) {
      if (p instanceof Deck && (faction + " Reserve Pool").equals(((Deck) p).getDeckName())) return (Deck) p;
    }
    return null;
  }

  /** The blocks in a faction's Reserve Pool. */
  public static List<Game.Block> inPool(String faction) {
    final List<Game.Block> out = new ArrayList<>();
    final Deck d = pool(faction);
    if (d == null) return out;
    for (GamePiece p : d.asList()) { final Game.Block b = Game.block(p); if (b != null) out.add(b); }
    return out;
  }

  public static <T> T random(List<T> l) {
    return l.isEmpty() ? null : l.get(GameModule.getGameModule().getRNG().nextInt(l.size()));
  }

  public static boolean inStackOrDeck(Game.Block b) { return b.p.getParent() instanceof Stack; }
}
