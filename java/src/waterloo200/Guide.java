package waterloo200;

import VASSAL.build.GameModule;
import VASSAL.command.Command;
import VASSAL.command.NullCommand;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JEditorPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;

/**
 * Helps players along: what to do next, worked out from the game's state (rule 6.0's sequence of play), and a
 * tutorial that plays the first turn one step at a time, saying at each step what happens, under which rule and how
 * to do it yourself.
 */
public final class Guide {
  private Guide() { }

  // ------------------------------------------------------------------ what next

  /** What the players do next, in a sentence or three, naming the Waterloo 200 menu's items. */
  public static String next() { return next(false); }

  /**
   * What the players do next, in the player's language (Tr, keys guide.*). For the prompt bar ({@code bar}), the menu
   * is not named: the bar shows the choices as buttons ({m} in a text is "Waterloo 200 > " or nothing; {c} the
   * invitation to choose).
   */
  public static String next(boolean bar) {
    String s = text(bar);
    s = s.replace("{m}", bar ? "" : Tr.t("guide.menuPath") + " ");
    return s.replace("{c}", Tr.t(bar ? "guide.chooseBar" : "guide.chooseMenu"));
  }

  private static String text(boolean bar) {
    if (!"true".equals(Game.prop("Deployed"))) return Tr.t("guide.setup");
    final String phase = Game.prop("Phase");
    if ("Over".equals(phase)) return Tr.t("guide.over", Game.prop("Result").replaceAll("\\.+$", ""));
    final String turn = Game.prop("Turn");
    if ("Reorganization".equals(phase)) {
      final Set<String> done = Game.setProp("Reorganized");
      final String first = Engine.other(Game.prop("Initiative"));
      final List<String> order = new ArrayList<>(Engine.factions(first));
      order.addAll(Engine.factions(Engine.other(first)));
      for (String f : order) {
        if (done.contains(f)) continue;
        final Game.Block sl = Game.leader(f);
        if ("Prussian".equals(f) && (sl == null || !sl.onMap())) continue;
        final Data.Area hq = Data.AREAS.get(Engine.HQ.get(f));
        return Tr.t("guide.reorgNext", turn, Tr.side(f), sl == null ? Tr.t("guide.theSL") : sl.u.name, hq.title);
      }
      return Tr.t("guide.reorgDone", turn);
    }
    final String impulse = Game.prop("Impulse");
    if (impulse.isEmpty() || "None".equals(impulse)) {
      final String side = Engine.nextSide();
      String s = side.equals(Game.prop("Initiative")) ? Tr.t("guide.impulseDisc", turn, Tr.side(side))
                                                      : Tr.t("guide.impulseNoDisc", turn, Tr.side(side), Tr.side(Game.prop("Initiative")));
      if (Game.intProp("Passes", 0) == 1) s += " " + Tr.t("guide.secondPass");
      return s;
    }
    final String side = Tr.side(Game.prop("ImpulseSide"));
    String s;
    switch (impulse) {
    case "Tactical":
      if (!Game.setProp("Battles").isEmpty()) { s = Tr.t("guide.combat", side, Engine.battlesLeft()); break; }   // movement is over
      s = Game.setProp("Activated").isEmpty() ? Tr.t("guide.activation", side, svOf(Game.prop("ImpulseSide")))
                                              : Tr.t("guide.movement", side, Engine.battleLimit());
      // the first unit moved ends the Activation Phase: say so while Leaders could still be activated (the review)
      if (!Game.setProp("Activated").isEmpty() && !Engine.movementBegun()
          && Engine.freeActivations(Game.prop("ImpulseSide"), Game.setProp("Activated")) > 0 && !Coach.leadersToActivate(Game.prop("ImpulseSide")).isEmpty()) {
        s += " " + Tr.t("guide.activationOpen", Game.setProp("Activated").size(), svOf(Game.prop("ImpulseSide")));
      }
      break;
    case "Strategic":
      s = Game.setProp("Battles").isEmpty() ? Tr.t("guide.strategic", side, svOf(Game.prop("ImpulseSide")))
                                            : Tr.t("guide.combat", side, Engine.battlesLeft());
      break;
    case "Reinforcements": s = Tr.t("guide.reinforcements", side); break;
    default: s = Tr.t("guide.pass", side);
    }
    final List<String> due = new ArrayList<>();
    final Set<String> fought = Game.setProp("Battles");
    for (String id : Engine.newEngagements()) if (!fought.contains(id)) due.add(Data.AREAS.get(id).title);
    if (!due.isEmpty()) s += " " + Tr.t("guide.battleDue", String.join(", ", due));
    final List<String> alone = Engine.engagedWithoutCombatUnit();
    if (!alone.isEmpty() && fought.isEmpty()) s += " " + Tr.t("guide.noCombatUnit", String.join(", ", alone));
    // still moving (no Battle yet): an Area left over its Stacking Limit must be put right before the first Battle
    // or the end of the Impulse (1.3, 6.2.2; Mark's game, 3 Dec 2026)
    if (fought.isEmpty()) {
      final List<String> over = new ArrayList<>();
      for (String[] o : Engine.overLimit(Game.prop("ImpulseSide"))) over.add(Tr.t("guide.overArea", o[0], o[1], o[2]));
      if (!over.isEmpty()) s += " " + Tr.t("guide.overstack", String.join("; ", over));
    }
    return s;
  }

  /** The side's Strategic Value: "2", or for the Allies "2 British, 1 Prussian" (each Faction's on the map). */
  static String svOf(String side) {
    final List<String> l = new ArrayList<>();
    for (String f : Engine.factions(side)) {
      final Game.Block sl = Game.leader(f);
      if (sl != null && sl.onMap()) l.add(String.valueOf(Engine.sv(f)) + ("Allies".equals(side) ? " " + Tr.side(f) : ""));
    }
    return l.isEmpty() ? "0" : String.join(", ", l);
  }

  static boolean hints() { return !Boolean.FALSE.equals(View.pref(View.PHINTS)); }

  /** After a menu action: the next step, to this player only (when hints are on). */
  static void hint() { if (hints()) Ops.tell(Tr.t("guide.next", next())); }

  // ------------------------------------------------------------------ the tutorial

  static final class Step {
    final String id;
    final Supplier<Command> act;
    Step(String id, Supplier<Command> act) { this.id = id; this.act = act; }
    /** The step's title in the player's language (the window) or in English (the shared log: part D decides). */
    String title() { return Tr.t(key("title")); }
    String titleEn() { return Tr.en(key("title")); }
    String text() { return Tr.t(key("text")); }
    /** tut.&lt;id&gt;.title or .text in data/i18n/ui (a key made here, so the build's key check skips it). */
    String key(String part) { return String.join(".", "tut", id, part); }
  }

  private static int at = -1;
  private static JDialog dialog;
  private static JEditorPane pane;
  private static JButton doIt;

  static Engine engine() { return Engine.instance(); }

  /** The first block of this faction, type and Corps in an Area (deployment is random, so found at run time). */
  static Game.Block first(String area, String type) {
    for (Game.Block b : Game.in(Data.AREAS.get(area))) if (b.faction() == 'F' && b.u.type.equals(type)) return b;
    return null;
  }

  static Command move(String fromArea, String toArea) {
    final Game.Block b = first(fromArea, "INF");
    if (b == null) return Ops.log("Tutorial: no French infantry in " + Data.AREAS.get(fromArea).title + ".");
    final Command c = Ops.log(b.u.name + " moves from " + Data.AREAS.get(fromArea).title + " to " + Data.AREAS.get(toArea).title + ".");
    return c.append(engine().moveTo(b.p, toArea));
  }

  /** The first British Reinforcement waiting, onto a matching icon in an Area the British control, with room. */
  static Command placeReinforcement() {
    final java.util.Map<String, List<Game.Block>> where = Game.byArea();
    final java.util.Map<String, Character> st = Game.stored();
    for (String id : Game.setProp("Arriving")) {
      final Game.Block b = Game.byId(id);
      if (b == null || b.onMap() || !"British".equals(b.u.faction)) continue;
      for (Data.Area a : Data.AREAS.values()) {
        if (!a.icons.contains(b.u.icon()) || Game.control(a, where, st) != 'B' || Game.contested(a, where)) continue;
        int mine = 0, same = 0;
        for (Game.Block o : where.getOrDefault(a.id, new ArrayList<>())) {
          if (o.faction() != 'F') mine++;
          if (o.u.icon().equals(b.u.icon())) same++;
        }
        if (mine < a.stack && same < a.icons(b.u.icon())) {
          return Ops.log("The British Reinforcement " + b.u.name + " is placed in " + a.title + ".").append(engine().moveTo(b.p, a.id));
        }
      }
    }
    return Ops.log("No British Reinforcement can be placed: no matching icon is free in an Area the British control. They go "
                   + "back to the Reserve Pool at the end of the turn.");
  }

  static List<Step> steps() {
    final List<Step> l = new ArrayList<>();
    l.add(new Step("welcome", () -> new NullCommand()));
    l.add(new Step("setup", () -> engine().act("deploy")));
    l.add(new Step("impulse", () -> engine().act("impulse", "Tactical")));
    l.add(new Step("activation", () -> { final Game.Block b = Game.byId("France-002"); return Ops.reveal(b).append(engine().revealed(b)); }));
    l.add(new Step("papelotte", () -> move("58", "44")));
    l.add(new Step("second", () -> move("59", "44")));
    l.add(new Step("combat", () -> engine().act("battle", "44")));
    l.add(new Step("deactivation", () -> engine().act("endImpulse")));
    l.add(new Step("alliesPass", () -> engine().act("impulse", "Pass").append(engine().act("endImpulse"))));
    l.add(new Step("frenchPass", () -> engine().act("impulse", "Pass").append(engine().act("endImpulse"))));
    l.add(new Step("reorgBritish", () -> engine().act("reorganize", "British")));
    l.add(new Step("reinforcement", Guide::placeReinforcement));
    l.add(new Step("reorgFrench", () -> engine().act("reorganize", "French")));
    l.add(new Step("endTurn", () -> engine().act("endTurn")));
    l.add(new Step("over", null));
    return l;
  }

  /** Opens the tutorial window (a new game is needed: the tutorial deploys the armies itself). */
  static void open() {
    if (at < 0 && "true".equals(Game.prop("Deployed"))) {
      Ops.tell(Tr.t("tut.newGame"));
      return;
    }
    if (at < 0) at = 0;
    if (dialog == null) {
      dialog = new JDialog(GameModule.getGameModule().getPlayerWindow(), Tr.t("tut.window"), false);
      pane = new JEditorPane("text/html", "");
      pane.setEditable(false);
      final JScrollPane sp = new JScrollPane(pane);
      sp.setPreferredSize(new Dimension(460, 300));
      doIt = new JButton(Tr.t("tut.do"));
      doIt.addActionListener(e -> GameModule.getGameModule().sendAndLog(step()));
      final JButton close = new JButton(Tr.t("tut.close"));
      close.addActionListener(e -> dialog.setVisible(false));
      final JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
      buttons.add(doIt);
      buttons.add(close);
      dialog.add(sp, BorderLayout.CENTER);
      dialog.add(buttons, BorderLayout.SOUTH);
      dialog.pack();
      dialog.setLocationRelativeTo(GameModule.getGameModule().getPlayerWindow());
    }
    show();
    dialog.setVisible(true);
  }

  private static void show() {
    if (pane == null) return;
    final List<Step> l = steps();
    final Step s = l.get(Math.min(at, l.size() - 1));
    pane.setText("<html><body style='font-family:sans-serif'><h3>" + Tr.t("tut.stepOf", at + 1, l.size(), s.title()) + "</h3>"
                 + s.text() + "</body></html>");
    pane.setCaretPosition(0);
    doIt.setText(Tr.t(s.act == null ? "tut.finish" : "tut.do"));
  }

  /** Does the current step and moves on to the next; returns the step's Command (for the other players and the log). */
  static Command step() {
    final List<Step> l = steps();
    if (at < 0) at = 0;
    if (at >= l.size()) return new NullCommand();
    final Step s = l.get(at);
    Command c = new NullCommand();
    if (s.act == null) {
      at = -1;
      if (dialog != null) dialog.setVisible(false);
      return c;
    }
    c = c.append(Ops.log("Tutorial, step " + (at + 1) + ": " + s.titleEn() + "."));
    c = c.append(s.act.get());
    at++;
    show();
    return c;
  }

  /** For the tests: the tutorial's position (-1 not started). */
  public static int position() { return at; }
}
