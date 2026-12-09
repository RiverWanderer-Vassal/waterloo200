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
    Sounds.play(Sounds.REMOVE);
    final Command c = reveal(b);
    return c.append(innerKey(b, KEY_ELIM));
  }

  /** Back to the faction's Reserve Pool, concealed and at full strength. */
  public static Command toPool(Game.Block b) {
    final Command c = setStep(b, 0).append(conceal(b));
    return c.append(innerKey(b, KEY_POOL)).append(poolMask(b.p, true));
  }

  /**
   * The Reserve Pool mask (Mark, 2026-12-02, as in his Jour de Gloire modules): a second mask on every block, put on
   * while it is in a Reserve Pool, that hides it from everyone, its owner too. A block drawn blind from the pool is
   * then not shown to anyone until the draw is complete, so a drag that is cancelled or undone reveals nothing.
   * The mask comes off when the block leaves the pool; the block's own mask still conceals it from the enemy.
   */
  public static final String POOL_MASK = "in the Reserve Pool", NOBODY = "Reserve Pool";

  static Obscurable poolMaskOf(GamePiece p) {
    GamePiece q = Decorator.getOutermost(p);
    while (q instanceof Decorator) {
      if (q instanceof Obscurable && ((Decorator) q).myGetType().contains(POOL_MASK)) return (Obscurable) q;
      q = ((Decorator) q).getInner();
    }
    return null;
  }

  /** True while the Reserve Pool mask is on. */
  public static boolean poolMasked(GamePiece p) {
    final Obscurable o = poolMaskOf(p);
    return o != null && NOBODY.equals(o.myGetState().split(";")[0]);
  }

  /** Puts the Reserve Pool mask on or takes it off. */
  public static Command poolMask(GamePiece p, boolean on) {
    final Obscurable o = poolMaskOf(p);
    if (o == null || poolMasked(p) == on) return new NullCommand();
    final ChangeTracker t = new ChangeTracker(Decorator.getOutermost(p));
    o.setProperty(Obscurable.ID, on ? NOBODY : null);
    return t.getChangeCommand();
  }

  /** True if the piece is in one of the Reserve Pool decks. */
  public static boolean inPoolDeck(GamePiece p) {
    return p.getParent() instanceof Deck && ((Deck) p.getParent()).getDeckName().endsWith("Reserve Pool");
  }

  /** After a move by hand: the Reserve Pool mask on each block in a pool, off each block outside one. */
  public static Command poolMasks(List<GamePiece> moved) {
    Command c = new NullCommand();
    for (GamePiece g : moved) {
      for (GamePiece q : g instanceof Stack ? ((Stack) g).asList() : java.util.Arrays.asList(g)) {
        if (poolMaskOf(q) == null) continue;
        final boolean pooled = inPoolDeck(q);
        // Vassal's deck clears a drawn piece's mask (OBSCURED_BY), and the drawn block must stay concealed from the enemy
        final Game.Block b = Game.block(q);
        if (!pooled && poolMasked(q) && b != null) {
          c = c.append(conceal(b));
          noUndoPast();                       // a block drawn by hand from the Reserve Pool is seen: no draw again (5.0)
        }
        c = c.append(poolMask(q, pooled));
      }
    }
    return c;
  }

  /**
   * Puts the block in an Area, in the free place nearest spot 0 (the side holding it) or 1 (the side contesting it):
   * blocks stand side by side in the Area, never stacked (Mark, 3 Dec 2026).
   */
  public static Command place(Game.Block b, Data.Area a, int spot) {
    final Map m = Game.main();
    final Point p = slot(a, b, a.spots[Math.min(spot, a.spots.length - 1)]);
    return m.placeOrMerge(b.p, p).append(poolMask(b.p, false));
  }

  /** How close two blocks may stand before they count as on top of each other (a block is 82 wide). */
  static final int APART = 60;

  /**
   * The free place in the Area nearest to near, for this block (the other blocks in the Area stay where they are). If
   * the Area is full (a few small Areas, or overstacking during a move), the least crowded place, shifted a little
   * for each block already there, so every block still shows.
   */
  public static Point slot(Data.Area a, Game.Block b, Point near) {
    final List<Point> others = new ArrayList<>();
    for (Game.Block o : Game.in(a)) if (!o.equals(b)) others.add(o.p.getPosition());
    final List<Point> order = new ArrayList<>(java.util.Arrays.asList(a.slots));
    order.sort((s, t) -> Double.compare(s.distance(near), t.distance(near)));
    Point fewest = order.get(0);
    int least = Integer.MAX_VALUE;
    for (Point s : order) {
      int n = 0;
      for (Point o : others) if (o.distance(s) < APART) n++;
      if (n == 0) return new Point(s);
      if (n < least) { least = n; fewest = s; }
    }
    return new Point(fewest.x + 22 * least, fewest.y + 22 * least);
  }

  /**
   * A block dropped by hand in an Area goes to the free place nearest where it was dropped, so it never lands on
   * top of another block (a drop on a block would otherwise stack them).
   */
  public static Command tidy(Game.Block b) {
    final Data.Area a = b.area();
    if (a == null || !b.onMap()) return new NullCommand();
    final Point at = b.p.getPosition();
    final Point s = slot(a, b, at);
    final boolean alone = !(b.p.getParent() instanceof Stack) || ((Stack) b.p.getParent()).getPieceCount() == 1;
    return s.equals(at) && alone ? new NullCommand() : Game.main().placeOrMerge(b.p, s);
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

  /** Reinforcements wait in the faction's "not yet deployed" box beside the board until placed (5.0). */
  public static Command toArrivals(Game.Block b) {
    final Map m = Game.pools();
    final String box = "French".equals(b.u.faction) ? "French Army, not yet deployed" : "British Army, not yet deployed";
    final VASSAL.build.module.map.boardPicker.board.mapgrid.Zone z = m.findZone(box);
    final java.awt.Rectangle r = z.getBounds();
    return m.placeOrMerge(b.p, freePlace(m, r)).append(poolMask(b.p, false));
  }

  /** A hand's places on the map, as layout.py lays them (HAND_STEP, HAND_PAD): keep in step. */
  static final int HAND_STEP = 20, HAND_PAD = 20;

  /**
   * The first empty place in a hand's hidden place on the map, row by row: each block in a hand has a place of its
   * own there (the hand band shows them; Mark, 3 Dec 2026: "have the deployement window like a plalyer hand"); its
   * middle if every place is taken.
   */
  static Point freePlace(Map m, java.awt.Rectangle r) {
    final int cols = (r.width - 2 * HAND_PAD) / HAND_STEP, rows = (r.height - 2 * HAND_PAD) / HAND_STEP;
    for (int row = 0; row < rows; row++) {
      for (int col = 0; col < cols; col++) {
        final Point at = new Point(r.x + HAND_PAD + col * HAND_STEP, r.y + HAND_PAD + row * HAND_STEP);
        boolean taken = false;
        for (GamePiece p : m.getPieces()) {
          if (p.getPosition() != null && p.getPosition().distance(at) < HAND_STEP / 2.0) { taken = true; break; }
        }
        if (!taken) return at;
      }
    }
    return new Point(r.x + r.width / 2, r.y + r.height / 2);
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

  /**
   * Picks one at random, for what the description says (Fair Play dice: docs/core-rules.md "Fair Play dice", vassal-base
   * vbase.fair; Mark, 9 Dec 2026). The first draw of an action is one Fair Play roll (secured by the service in a game
   * between players on different computers, checked on every other computer); the action's further draws come from the
   * same roll's seed (roll.more()). The roll's command and its note go with the action ({@link #withRolls}), and a
   * random draw is never taken back and drawn again (the review; Undo).
   */
  public static <T> T random(String what, List<T> l) {
    if (l.isEmpty()) return null;
    noUndoPast();
    if (roll == null) {
      roll = vbase.fair.FairPlay.roll(what, 1, l.size());
      rollWhat = what;
      return l.get(roll.faces[0] - 1);
    }
    return l.get(roll.more().next(l.size()));
  }

  /** This action's Fair Play roll, or null before its first draw. */
  private static vbase.fair.FairPlay.Roll roll;
  private static String rollWhat;

  /** A new action: no roll yet (Engine.act). */
  static void newAction() { roll = null; rollWhat = null; }

  /**
   * The action's command with its roll before it (the other computers check the roll first) and the roll's note in the
   * log; the roll is dropped with an action that sends nothing (a refused one). Then a new action begins.
   */
  static Command withRolls(Command c) {
    final vbase.fair.FairPlay.Roll r = roll;
    final String what = rollWhat;
    newAction();
    if (r == null || c == null || c.isNull()) return c;
    Command out = r.command.isNull() ? new NullCommand() : r.command;
    out = out.append(c);
    if (!r.note.isEmpty()) out = out.append(log(what + ": " + r.note + "."));
    return out;
  }

  /**
   * The action under way shows something hidden or draws at random (a Showdown, a Reserve Pool draw): once it is logged,
   * Undo may not take it back (the review, 4 Dec 2026: undo and draw again; undo after seeing the enemy's blocks; the
   * core's Undo rules, Mark 9 Dec 2026). The step that logs it is recorded as revealing (Steps).
   */
  public static void noUndoPast() { Steps.revealing(); }

  public static boolean inStackOrDeck(Game.Block b) { return b.p.getParent() instanceof Stack; }
}
