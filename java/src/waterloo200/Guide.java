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

  /** What the players do next, in a sentence or three. */
  public static String next() {
    if (!"true".equals(Game.prop("Deployed"))) {
      return "Setup (4.0): each player takes a side (French or Allies; Solitaire to play both), then Waterloo 200 > "
             + "Deploy the armies at random. New to the game? Waterloo 200 > Tutorial plays a first turn with you.";
    }
    final String phase = Game.prop("Phase");
    if ("Over".equals(phase)) return "The game is over: " + Game.prop("Result") + ". Start a new game from the File menu.";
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
        return "Turn " + turn + ", Reorganization Phase (6.4): the " + f + " reorganize next with Waterloo 200 > Reorganize a "
               + "Faction (" + (sl == null ? "the Strategic Leader" : sl.u.name) + " must be in " + hq.title
               + "). Then place any Reinforcements that arrive on matching icons in Areas you control. When every Faction "
               + "has reorganized, Waterloo 200 > End the Turn.";
      }
      return "Turn " + turn + ": every Faction has reorganized. Place any Reinforcements still waiting, then Waterloo 200 > End the Turn.";
    }
    final String impulse = Game.prop("Impulse");
    if (impulse.isEmpty() || "None".equals(impulse)) {
      final String side = Engine.nextSide();
      String s = "Turn " + turn + ": the " + side + " Impulse. Choose from the Waterloo 200 menu: a Tactical Action "
                 + "(activate Tactical Leaders, move, fight), ";
      s += side.equals(Game.prop("Initiative"))
           ? "a Strategic Action (play the Initiative Disc you hold, to move units or to call Reinforcements), "
           : "(a Strategic Action needs the Initiative Disc, which the " + Game.prop("Initiative") + " hold), ";
      s += "or a Pass.";
      if (Game.intProp("Passes", 0) == 1) s += " The last Impulse was a pass: a second pass in a row ends the Impulses of this turn.";
      return s;
    }
    final String side = Game.prop("ImpulseSide");
    String s;
    switch (impulse) {
    case "Tactical":
      if (Game.setProp("Activated").isEmpty()) {
        s = "The " + side + " Tactical Action, Activation Phase (6.2.1): activate up to " + svOf(side) + " Tactical Leaders "
            + "(not Isolated, at least one above Heart Level): move each up to 3 MP (British 4) if you wish, then reveal it "
            + "(right-click > Reveal, or Ctrl+V).";
      }
      else {
        s = "The " + side + " Tactical Action. Movement Phase (6.2.2): move units of the activated Corps that are in their "
            + "Leader's Tactical Range (+1 MP Movement Boosting); reveal Artillery (Ctrl+V) to fire into an adjacent Area. "
            + "You may make up to " + Engine.battleLimit() + " new engagements. Combat Phase (6.2.3): Waterloo 200 > Resolve "
            + "a Battle for each Area you attack (up to " + Engine.battleLimit() + "). Then Waterloo 200 > End the Impulse.";
      }
      break;
    case "Strategic":
      s = "The " + side + " Strategic Action (6.1 A): move up to " + svOf(side) + " units with a Line of Communication (no "
          + "Movement Boosting), at most 1 new engagement; then up to 1 Battle per Faction (Waterloo 200 > Resolve a Battle); "
          + "then Waterloo 200 > End the Impulse.";
      break;
    case "Reinforcements":
      s = "The " + side + " Strategic Action, Reinforcements (6.1 B): drag the units waiting in the \"not yet deployed\" box "
          + "onto icons of their type and Corps colour in Areas you control, 1 per icon, without overstacking. No Battle. Then "
          + "Waterloo 200 > End the Impulse (units not placed go back to the Reserve Pool).";
      break;
    default:
      s = "The " + side + " pass (6.3): you may move one unit (no Movement Boosting, no new engagement). Then Waterloo 200 > End the Impulse.";
    }
    final List<String> due = new ArrayList<>();
    final Set<String> fought = Game.setProp("Battles");
    for (String id : Engine.newEngagements()) if (!fought.contains(id)) due.add(Data.AREAS.get(id).title);
    if (!due.isEmpty()) s += " A Battle is still due in the newly contested " + String.join(", ", due) + " (6.2.3).";
    return s;
  }

  static String svOf(String side) {
    final List<String> l = new ArrayList<>();
    for (String f : Engine.factions(side)) {
      final Game.Block sl = Game.leader(f);
      if (sl != null && sl.onMap()) l.add(String.valueOf(Engine.sv(f)) + ("Allies".equals(side) ? " " + f : ""));
    }
    return l.isEmpty() ? "your Strategic Value in" : String.join(" and ", l);
  }

  static boolean hints() { return !Boolean.FALSE.equals(View.pref(View.PHINTS)); }

  /** After a menu action: the next step, to this player only (when hints are on). */
  static void hint() { if (hints()) Ops.tell("Next: " + next()); }

  // ------------------------------------------------------------------ the tutorial

  static final class Step {
    final String title, text;
    final Supplier<Command> act;
    Step(String title, String text, Supplier<Command> act) { this.title = title; this.text = text; this.act = act; }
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
    l.add(new Step("Welcome",
      "<p>This tutorial plays the first turn of Waterloo 200 with you, one step at a time. Each step says what happens, "
      + "under which rule, and how you would do it yourself. Press <b>Do this step</b> and watch the map and the chat log, "
      + "which reports every action.</p><p>You play both sides here, so take the <b>Solitaire</b> side. Point at any Area "
      + "to see its details. At any time in a game, <b>Waterloo 200 &gt; What next?</b> tells you the next step.</p>",
      () -> new NullCommand()));
    l.add(new Step("Setup (4.0)",
      "<p>Both armies deploy at random onto the icons printed on the map: one unit per icon, matched by type and Corps "
      + "colour. Napoleon goes to Area 100 (Rossomme) and Wellington to Area 3 (Mont St. Jean). The units left over go to "
      + "each side's Reserve Pool, as Reinforcements for later. The Prussians arrive from turn 3.</p><p>Blocks stand "
      + "concealed: each side sees only its own (fog of war). The French hold the Initiative Disc and play first.</p>"
      + "<p>Yourself: <b>Waterloo 200 &gt; Deploy the armies at random</b>.</p>",
      () -> engine().act("deploy")));
    l.add(new Step("The French Impulse: a Tactical Action (6.0, 6.2)",
      "<p>In each Impulse a side plays a Tactical Action, a Strategic Action (only with the Initiative Disc) or a Pass. "
      + "The French choose a Tactical Action: activate Tactical Leaders, move the units they command, then fight.</p>"
      + "<p>Yourself: <b>Waterloo 200 &gt; Tactical Action</b>.</p>",
      () -> engine().act("impulse", "Tactical")));
    l.add(new Step("Activation: d'Erlon (6.2.1)",
      "<p>d'Erlon, leader of the French I Corps (orange), is activated in Area 73. Activating a leader means revealing "
      + "it, after an optional move. He commands only orange units, within his Tactical Range of 2 Areas, and each Tactical "
      + "Leader activated allows one Battle.</p><p>Yourself: right-click the block &gt; Reveal (Ctrl+V).</p>",
      () -> { final Game.Block b = Game.byId("France-002"); return Ops.reveal(b).append(engine().revealed(b)); }));
    l.add(new Step("Movement: into Papelotte (6.2.2, 3.8)",
      "<p>An orange infantry unit moves from Area 58 into Area 44 (Papelotte), held by a British unit. Infantry have "
      + "2 MP, +1 for Movement Boosting as it starts in d'Erlon's range. Entering a yellow Area costs 2 MP and engaging "
      + "enemy units +1 MP, so it can just reach, and must stop. The Area is now contested. Papelotte is one of "
      + "the 7 Victory Areas.</p><p>Yourself: drag the "
      + "block. The log reports the move and flags any breach of the rules.</p>",
      () -> move("58", "44")));
    l.add(new Step("Movement: a second unit (6.2.2, 1.3)",
      "<p>The orange infantry in Area 59 joins the attack on Papelotte, the same way. A yellow Area holds 2 units per "
      + "side, so the French are now at the limit. This is still one engagement (one new contested Area).</p>",
      () -> move("59", "44")));
    l.add(new Step("Combat: the Battle for Papelotte (6.2.3)",
      "<p>Both sides reveal their units (Showdown). The attacker's Offensive Fire is the strength of its units, plus "
      + "the Tactical Value of activated leaders next door and committed artillery. The defender's Defensive Fire is its "
      + "units' strength plus the Area's Terrain Bonus (5 here). The difference is the Final Result, and the hits each "
      + "side takes follow from it. Read the log: it shows every figure.</p><p>Yourself: <b>Waterloo 200 &gt; Resolve "
      + "a Battle</b>, choose the Area and any artillery to commit.</p>",
      () -> engine().act("battle", "44")));
    l.add(new Step("Deactivation (6.2.4)",
      "<p>At the end of the Impulse each activated Tactical Leader is reduced one step (rotated) and concealed again: "
      + "leaders tire as they are used.</p><p>Yourself: <b>Waterloo 200 &gt; End the Impulse</b>.</p>",
      () -> engine().act("endImpulse")));
    l.add(new Step("The Allies pass (6.3)",
      "<p>Now the Allies play their Impulse. They pass: one unit may move, without engaging. Impulses alternate until "
      + "both sides pass in a row.</p><p>Yourself: <b>Waterloo 200 &gt; Pass</b>, then End the Impulse.</p>",
      () -> engine().act("impulse", "Pass").append(engine().act("endImpulse"))));
    l.add(new Step("The French pass too",
      "<p>The French pass as well. Two passes in a row end the Impulses of the turn: the Reorganization Phase follows.</p>",
      () -> engine().act("impulse", "Pass").append(engine().act("endImpulse"))));
    l.add(new Step("Reorganization: the British (6.4, 5.0)",
      "<p>The side without the Initiative Disc reorganizes first. Wellington is activated in his General HQ Area "
      + "(Area 3): he restores reduced Tactical Leaders one step per point of his Strategic Value, and the same number of "
      + "Reinforcements is drawn at random from the British Reserve Pool. They wait in the \"British Army, not yet "
      + "deployed\" box. Wellington is then reduced and concealed.</p><p>Yourself: <b>Waterloo 200 &gt; Reorganize a "
      + "Faction</b>, British.</p>",
      () -> engine().act("reorganize", "British")));
    l.add(new Step("Placing a Reinforcement (5.0)",
      "<p>Reinforcements enter on a map icon of their type and Corps colour, in an Area their side controls, one per "
      + "icon, without overstacking. Early in the game most icons still hold the units deployed on them, so often none "
      + "is free: the tutorial places one if it can, or the log says why not. Any not placed by the end of the turn go "
      + "back to the Reserve Pool.</p><p>Yourself: drag it from its \"not yet deployed\" box, on the table beside the board, onto the icon.</p>",
      Guide::placeReinforcement));
    l.add(new Step("Reorganization: the French",
      "<p>Napoleon reorganizes the French from Area 100 (Rossomme): d'Erlon gets back the step he lost, and French "
      + "Reinforcements are drawn.</p>",
      () -> engine().act("reorganize", "French")));
    l.add(new Step("End of the turn",
      "<p>The turn ends: the Turn marker moves on, and Reinforcements not placed go back to their Reserve Pool. The "
      + "game lasts 5 turns unless a Sudden Death ends it sooner: Napoleon or Wellington killed, ten French or ten "
      + "British units eliminated (the Morale tracks), or one side holding all 7 Victory Areas.</p><p>Yourself: <b>Waterloo 200 &gt; End the Turn</b>.</p>",
      () -> engine().act("endTurn")));
    l.add(new Step("Over to you",
      "<p>That is a turn of Waterloo 200. Carry on from here, or start a new game from the File menu. <b>Waterloo 200 "
      + "&gt; What next?</b> tells you the next step at any time, and after each menu action a hint in the chat (only "
      + "you see it) says what comes next. The full guide is in Help.</p>",
      null));
    return l;
  }

  /** Opens the tutorial window (a new game is needed: the tutorial deploys the armies itself). */
  static void open() {
    if (at < 0 && "true".equals(Game.prop("Deployed"))) {
      Ops.tell("The tutorial starts from a new game: File > New Game (take the Solitaire side), then Waterloo 200 > Tutorial.");
      return;
    }
    if (at < 0) at = 0;
    if (dialog == null) {
      dialog = new JDialog(GameModule.getGameModule().getPlayerWindow(), "Waterloo 200 tutorial", false);
      pane = new JEditorPane("text/html", "");
      pane.setEditable(false);
      final JScrollPane sp = new JScrollPane(pane);
      sp.setPreferredSize(new Dimension(460, 300));
      doIt = new JButton("Do this step");
      doIt.addActionListener(e -> GameModule.getGameModule().sendAndLog(step()));
      final JButton close = new JButton("Close");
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
    pane.setText("<html><body style='font-family:sans-serif'><h3>Step " + (at + 1) + " of " + l.size() + ": " + s.title + "</h3>"
                 + s.text + "</body></html>");
    pane.setCaretPosition(0);
    doIt.setText(s.act == null ? "Finish" : "Do this step");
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
    c = c.append(Ops.log("Tutorial, step " + (at + 1) + ": " + s.title + "."));
    c = c.append(s.act.get());
    at++;
    show();
    return c;
  }

  /** For the tests: the tutorial's position (-1 not started). */
  public static int position() { return at; }
}
