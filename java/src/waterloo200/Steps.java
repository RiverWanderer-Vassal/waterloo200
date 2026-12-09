package waterloo200;

import VASSAL.build.GameModule;
import VASSAL.build.module.BasicLogger;
import VASSAL.build.module.Chatter;
import VASSAL.command.Command;

import java.awt.KeyboardFocusManager;
import java.awt.Window;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import vbase.undo.Texts;
import vbase.undo.UndoRedo;
import vbase.undo.VassalSteps;

/**
 * Undo and Redo as in every module (docs/core-rules.md "Undo and Redo"; vassal-base vbase.undo, the C&amp;C UE rules;
 * Mark, 9 Dec 2026: "undo and redo follow the core rules established by ccue, including buttons"):
 * <ul>
 * <li>every step logged in this game is recorded, whatever made it (the bar, a drag, a piece's menu, the bot, a step
 *   from the other player), with whose step it was and whether it showed hidden information;</li>
 * <li>Undo takes back your own steps one at a time, never past a Showdown (6.2.3.1.3: both sides' blocks seen) or a
 *   random draw (deployment 4.0, a Reserve Pool draw 5.0), nor past the other side's step (a person's or the bot's);
 *   Solitaire with no bot has no limit; an observer never undoes;</li>
 * <li>an undo is never logged (no "UNDO:" lines), and Redo puts back what was undone, exactly as played, until a new
 *   step;</li>
 * <li>the Undo and Redo pair on the bar, the keys (Ctrl/Cmd+Z and Page Up; Ctrl+Y or Cmd+Shift+Z and Page Down), and
 *   Vassal's own toolbar Undo, all under the same limit.</li>
 * </ul>
 * Revealing one's own block (activating a Leader, 6.2.1) is not a reveal to one's own advantage, so it may be undone
 * (Mark, 4 Dec 2026: "no undo when I accidentally activate (reveal) a block").
 */
final class Steps {
  private Steps() { }

  static VassalSteps steps;
  static UndoRedo ui;
  /** Our own undo or redo is being sent: it is not a new step. */
  private static boolean quiet;
  /** The action under way showed hidden information or drew at random (Ops.noUndoPast). */
  private static boolean revealing;
  /** The side whose step is being sent, when not this player's own (the bot's), or null. */
  private static String by;

  /** Once, from Engine.addTo. */
  static void install() {
    if (steps != null) return;
    final Texts texts = Texts.or((key, args) -> Tr.t(key, args));
    steps = new VassalSteps(Steps::me).texts(texts).watching(() -> Engine.mySide().isEmpty())
        .send(c -> { quiet = true; try { GameModule.getGameModule().sendAndLog(c); } finally { quiet = false; } });
    ui = new UndoRedo(steps, texts);
    steps.onChange(() -> SwingUtilities.invokeLater(() -> { refresh(); Bar.refresh(false); }));
    hook();
    KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(ui.keys(ui.undo, Steps::keysOff, Steps::ownWindow, null));
    // Vassal's own Undo (toolbar button and key) follows the same limit, once the toolbar is built
    SwingUtilities.invokeLater(steps::claimVassalUndo);
  }

  /** The bar's Undo and Redo pair. */
  static JPanel pair() { return ui.pair(); }

  /** The pair's state and hovers again (after each step, and when this player's side changes). */
  static void refresh() {
    if (ui == null) return;
    ui.refresh(steps.size() + 1, steps.lastLabel());
  }

  /** What the bar's refresh hangs on. */
  static String state() {
    return steps == null ? "" : steps.size() + "/" + steps.canUndo() + "/" + steps.redoSteps();
  }

  /** A new game, a loaded game, or the game closed: nothing to undo or redo. */
  static void clear() {
    revealing = false;
    by = null;
    if (steps != null) steps.clear();
  }

  /** The action now being worked out shows hidden information or draws at random: once logged, it stays (Ops.noUndoPast). */
  static void revealing() { revealing = true; }

  /** The action under way was refused and taken back before anyone saw it (Engine.vet): it revealed nothing. */
  static void refused() { revealing = false; }

  /** Sends a step made for this side (the bot's), recorded as that side's. */
  static void as(String side, Runnable send) {
    final String was = by;
    by = side;
    try { send.run(); } finally { by = was; }
  }

  /** For the tests and the bar: take back one step, put one back. */
  static boolean canUndo() { return steps != null && steps.canUndo(); }
  static boolean canRedo() { return steps != null && steps.canRedo(); }
  static void undo() { if (steps != null) steps.requestUndo(); }
  static void redo() { if (steps != null) steps.requestRedo(); }
  static String whyNot() { return steps == null ? null : steps.refusal(); }

  /**
   * This player's side for Undo's limit: French or Allies; null in Solitaire with no bot (no limit); against the bot,
   * the side the bot does not play (the same limit as against a person).
   */
  static Object me() {
    final String s = Engine.mySide();
    if (s.isEmpty()) return "Observer";
    if (!"Solitaire".equals(s)) return Engine.sideOf(s);
    final Set<String> bots = Bot.sides();
    if (bots.isEmpty()) return null;
    if (bots.size() == 1) return Engine.other(bots.iterator().next());
    return "Observer";                          // the bot plays both sides: nothing is this player's to undo
  }

  // ------------------------------------------------------------------ recording every logged step

  /**
   * Every command Vassal logs passes through its logger's list (BasicLogger.log: logOutput.add), for this player's
   * own steps and for the other player's alike. The list is wrapped once, so that each one is recorded here.
   */
  @SuppressWarnings("unchecked")
  private static void hook() {
    try {
      final BasicLogger bl = GameModule.getGameModule().getBasicLogger();
      if (bl == null) return;
      final java.lang.reflect.Field f = BasicLogger.class.getDeclaredField("logOutput");
      f.setAccessible(true);
      final List<Command> was = (List<Command>) f.get(bl);
      if (was instanceof Recorder) return;
      f.set(bl, new Recorder(was));
    }
    catch (ReflectiveOperationException | RuntimeException e) {
      GameModule.getGameModule().warn("Undo could not follow the game's steps: " + e);
    }
  }

  private static final class Recorder extends ArrayList<Command> {
    private static final long serialVersionUID = 1L;
    Recorder(List<Command> from) { super(from); }
    @Override public boolean add(Command c) {
      final boolean r = super.add(c);
      try { logged(c); } catch (RuntimeException e) { e.printStackTrace(); }
      return r;
    }
  }

  private static void logged(Command c) {
    final boolean wasRevealing = revealing;
    revealing = false;
    if (quiet || c == null || c.isNull() || steps == null) return;
    final GameModule gm = GameModule.getGameModule();
    final BasicLogger bl = gm.getBasicLogger();
    if (bl != null && bl.isReplaying()) return;                   // a log being stepped through
    if (!gm.getGameState().isGameStarted()) return;
    if (VassalSteps.quietUndo(c).isNull()) return;                  // a chat line, a pointer: nothing to take back
    final Object side;
    if (incoming()) side = "Other player";                          // the other player's step (or their undo)
    else if (by != null) side = by;                                 // the bot's
    else { final Object m = me(); side = m == null ? "Solitaire" : m; }
    steps.record(c, label(c), side, wasRevealing);
  }

  /** Whether the command being logged came from the other player (Vassal's server connection decodes it). */
  private static boolean incoming() {
    return StackWalker.getInstance().walk(s -> s.anyMatch(f -> f.getClassName().startsWith("VASSAL.chat.")));
  }

  /** The step as the log says it (its first line), for Undo's hover. */
  static String label(Command c) {
    final List<Command> all = new ArrayList<>();
    flatten(c, all);
    for (Command k : all) {
      if (!(k instanceof Chatter.DisplayText)) continue;
      String m = ((Chatter.DisplayText) k).getMessage();
      if (m == null) continue;
      m = m.trim();
      if (m.startsWith("*")) m = m.replaceFirst("^\\*+\\s*", "");
      if (m.startsWith("Rules check")) continue;
      if (!m.isEmpty()) return m;
    }
    return null;
  }

  private static void flatten(Command c, List<Command> out) {
    out.add(c);
    for (Command s : c.getSubCommands()) flatten(s, out);
  }

  // ------------------------------------------------------------------ the keys

  private static boolean keysOff() {
    return Engine.instance() == null || !GameModule.getGameModule().getGameState().isGameStarted();
  }

  /** The module's own windows (the battle window, the hand): the keys work there too. */
  private static boolean ownWindow(Window w) {
    final Window main = GameModule.getGameModule().getPlayerWindow();
    for (Window o = w; o != null; o = o.getOwner()) if (o == main) return true;
    return false;
  }
}
