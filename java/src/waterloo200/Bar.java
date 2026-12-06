package waterloo200;

import VASSAL.build.GameModule;
import VASSAL.build.module.Map;
import VASSAL.command.Command;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLayeredPane;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.Timer;

/**
 * The prompt bar of the rules-enforced mode (Mark, 2 Dec 2026, "the touchstone here is BGA Memoir 44"): a bar across
 * the top of the main map that says whose turn it is and what to do now, with a button for each choice the rules allow
 * at this step and no others. The side not moving sees what it is waiting for. In Free play the bar says what comes
 * next (as What next?) and offers no choices. Solitaire: one player plays both sides; the bar follows the side to
 * move. The bar reads the game state twice a second, so it follows the other player's moves too.
 */
final class Bar {
  private Bar() { }

  /** A button: its label and what it does (returns the Command to send, or null when it opens a dialog). */
  static final class Choice {
    final String label;
    final Supplier<Command> run;
    /** The block this choice acts on (it is offered on the piece too), or null. */
    String block;
    Choice(String label, Supplier<Command> run) { this.label = label; this.run = run; }
    Choice on(Game.Block b) { block = b.u.id; return this; }
  }

  private static JPanel panel;
  private static JTextArea text, refusal, coach;
  private static javax.swing.JScrollPane coachScroll;
  private static JPanel buttons;
  private static Timer timer;
  private static String key = "";
  private static String refused = "";
  private static String gameKey = "";
  private static Map map;

  /** The current prompt and choices, worked out from the game (also for the tests). */
  static String prompt = "";
  /** The beginner help shown under the prompt ("" when off). */
  static String help = "";
  static final List<Choice> choices = new ArrayList<>();

  static void install(Map m) {
    if (panel != null || m == null) return;
    map = m;
    panel = new JPanel(new BorderLayout());
    panel.setBackground(new Color(250, 244, 226));
    panel.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 2, 0, new Color(90, 75, 50)),
                                                       BorderFactory.createEmptyBorder(6, 10, 6, 10)));
    text = area(Font.BOLD, new Color(30, 25, 20));
    refusal = area(Font.PLAIN, new Color(170, 20, 20));
    coach = area(Font.PLAIN, new Color(70, 58, 40));
    coach.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
    buttons = new JPanel(new VASSAL.tools.WrapLayout(FlowLayout.LEFT, 6, 2));   // buttons wrap onto more rows, never cut off
    buttons.setOpaque(false);
    final JPanel words = new JPanel(new BorderLayout());
    words.setOpaque(false);
    words.add(text, BorderLayout.NORTH);
    // long beginner help scrolls within a quarter of the map's height rather than pushing the map down (the review,
    // 4 Dec 2026)
    coachScroll = new javax.swing.JScrollPane(coach, javax.swing.ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                                              javax.swing.ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
    coachScroll.setBorder(BorderFactory.createEmptyBorder());
    coachScroll.setOpaque(false);
    coachScroll.getViewport().setOpaque(false);
    words.add(coachScroll, BorderLayout.CENTER);
    words.add(refusal, BorderLayout.SOUTH);
    panel.add(words, BorderLayout.NORTH);
    panel.add(buttons, BorderLayout.CENTER);
    // the map's layered pane overlays its children by their alignment and maximum size (Vassal's InsetLayout): the bar
    // sits at the top left, as wide as the map's window, as tall as its words and buttons need
    panel.setAlignmentX(0f);
    panel.setAlignmentY(0f);
    final JLayeredPane lp = m.getLayeredPane();
    lp.add(panel, JLayeredPane.PALETTE_LAYER);
    lp.addComponentListener(new ComponentAdapter() {
      @Override public void componentResized(ComponentEvent e) { layout(); }
    });
    // the map shows below the bar, whatever sets the bar's height
    panel.addComponentListener(new ComponentAdapter() {
      @Override public void componentResized(ComponentEvent e) { inset(); }
      @Override public void componentShown(ComponentEvent e) { inset(); }
      @Override public void componentHidden(ComponentEvent e) { inset(); }
    });
    timer = new Timer(500, e -> refresh(false));
    timer.start();
    panel.setVisible(false);
  }

  /**
   * Dialog text that wraps at this width and reports its true height, so the dialog packs to fit it and its buttons
   * are never cut off (Mark, 4 Dec 2026: a JTextArea's height was measured before its width was known).
   */
  static javax.swing.JLabel wrapped(String text, int width) {
    final String h = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>");
    final javax.swing.JLabel l = new javax.swing.JLabel("<html><body style='width:" + width + "px'>" + h + "</body></html>");
    l.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
    return l;
  }

  /** The panel as it is, or in a scroll pane when it would be taller than most of the screen. */
  static java.awt.Component fit(JPanel p) {
    final int max = (int) (java.awt.Toolkit.getDefaultToolkit().getScreenSize().height * 0.75);
    final java.awt.Dimension d = p.getPreferredSize();
    if (d.height <= max) return p;
    final javax.swing.JScrollPane sp = new javax.swing.JScrollPane(p);
    sp.setPreferredSize(new java.awt.Dimension(d.width + 24, max));
    sp.getVerticalScrollBar().setUnitIncrement(16);
    return sp;
  }

  private static JTextArea area(int style, Color c) {
    final JTextArea t = new JTextArea();
    t.setEditable(false);
    t.setFocusable(false);
    t.setOpaque(false);
    t.setLineWrap(true);
    t.setWrapStyleWord(true);    // wrap, never cut short
    t.setForeground(c);
    t.setFont(new Font(Font.SANS_SERIF, style, 13));
    return t;
  }

  private static void inset() {
    if (map instanceof W200Map) ((W200Map) map).topInset(panel != null && panel.isVisible() ? panel.getHeight() : 0);
  }

  /** The bar's height in the map window (0 when hidden): the Area panel goes below it. */
  static int height(Map m) { return panel != null && panel.isVisible() && m == map ? panel.getHeight() : 0; }

  /** Shown while a game is open. */
  static void show(boolean on) {
    if (panel == null) return;
    panel.setVisible(on);
    inset();
    key = "";
    refused = "";
    if (on) refresh(true);
  }

  /** The reason an action was refused, shown under the prompt until the game moves on. */
  static void refused(String why) {
    refused = why;
    refusedAt = gameNow();
    key = "";
    refresh(true);
  }

  /** The game as it stood when the refusal was shown: once it has moved on, the refusal goes. */
  private static String refusedAt = "";

  /** Everything of the game's state that the prompt, the help and the choices hang on. */
  private static String gameNow() {
    return Game.prop("Phase") + "|" + Game.prop("Impulse") + "|" + Game.prop("ImpulseSide") + "|"
           + Game.prop("Turn") + "|" + Game.prop("Mode") + "|" + Game.prop("Deployed") + "|"
           + Game.prop("Activated") + "|" + Game.prop("Battles") + "|" + Game.prop("Moved") + "|"
           + Game.prop("Reorganized") + "|" + Game.prop("Arriving") + "|" + Engine.mySide() + "|"
           + Game.prop("ActivatedArt") + "|" + Game.prop("Passes") + "|" + Coach.on() + "|"
           + Game.prop("Bot") + "|" + Bot.paused + "|" + Game.prop("BattleOn") + "|"
           + Game.prop("CheminAsk") + "|" + Game.prop("LastBy") + "|" + Game.prop("Moving") + "|"
           + Game.prop("Initiative") + "|" + Game.prop("Result") + "|" + Game.prop("Control");
  }

  private static int tallest;
  private static Object tallestKey;

  private static void layout() {
    if (panel == null || !panel.isVisible()) return;
    final JLayeredPane lp = map.getLayeredPane();
    int w = lp.getWidth();
    final java.awt.Container sp = javax.swing.SwingUtilities.getAncestorOfClass(javax.swing.JScrollPane.class, map.getView());
    if (sp instanceof javax.swing.JScrollPane && ((javax.swing.JScrollPane) sp).getVerticalScrollBar().isVisible()) {
      w -= ((javax.swing.JScrollPane) sp).getVerticalScrollBar().getWidth();
    }
    if (w <= 0) return;
    panel.setSize(w, 10);
    panel.doLayout();
    text.setSize(w - 20, 10);
    refusal.setSize(w - 20, 10);
    coach.setSize(w - 36, 10);
    buttons.setSize(w - 20, 10);
    final int ch = Math.min(coach.getPreferredSize().height, Math.max(60, lp.getHeight() / 4));
    coachScroll.setPreferredSize(new java.awt.Dimension(w - 20, ch));
    int h = panel.getInsets().top + panel.getInsets().bottom + text.getPreferredSize().height
            + (refused.isEmpty() ? 0 : refusal.getPreferredSize().height)
            + (help.isEmpty() ? 0 : ch + 4)
            + (buttons.isVisible() ? buttons.getPreferredSize().height : 0);
    // the bar keeps its tallest height (for this width and help setting), so that it, and the map below it, stay put
    // from one step to the next (Mark, v0.6.0: "jerking the map between turns or actions is very annoying")
    final Object key = java.util.Arrays.asList(w, help.isEmpty());
    if (!key.equals(tallestKey)) { tallestKey = key; tallest = 0; }
    tallest = Math.max(tallest, h);
    h = tallest;
    final java.awt.Dimension d = new java.awt.Dimension(w, h);
    panel.setPreferredSize(d);
    panel.setMaximumSize(d);
    panel.setBounds(0, 0, w, h);
    inset();
    lp.revalidate();
    lp.repaint();
  }

  /** Works out the prompt and the choices again if the game has moved on (or always, if forced). */
  static void refresh(boolean force) {
    final String g = gameNow();
    final String k = g + "|" + refused + "|" + selected() + "|" + undoable();
    if (!force && k.equals(key)) return;
    // the refusal stays until the game itself moves on (an accepted action), not when a block is selected or the
    // Undo state changes (the review, 4 Dec 2026)
    // (seen while recording the testers' video, 6 Dec 2026: after a bar button the red line stayed on, since a forced
    // refresh never cleared it)
    if (!refused.isEmpty() && !g.equals(refusedAt)) refused = "";
    gameKey = g;
    key = k;
    work();
    final String me = Engine.mySide();
    help = Coach.on() && Engine.instance() != null ? Coach.explain(me, "true".equals(Game.prop("Deployed")) ? actor() : null) : "";
    if (panel == null) return;
    text.setText(prompt);
    coach.setText(help);
    coach.setVisible(!help.isEmpty());
    coachScroll.setVisible(!help.isEmpty());
    refusal.setText(refused.isEmpty() ? "" : Tr.t("bar.notAllowed", refused));
    refusal.setVisible(!refused.isEmpty());
    buttons.removeAll();
    for (Choice c : choices) {
      final JButton b = new JButton(c.label);
      b.setFocusable(false);
      b.addActionListener(e -> press(c));
      buttons.add(b);
    }
    // beginner help on or off (Mark, 3 Dec 2026), for anyone who has a side
    if (!me.isEmpty()) {
      final JButton t = new JButton(Coach.on() ? Tr.t("bar.lessHelp") : Tr.t("bar.moreHelp"));
      t.setFocusable(false);
      t.setToolTipText(Tr.t("bar.helpTip"));
      t.addActionListener(e -> {
        GameModule.getGameModule().getPrefs().setValue(View.PCOACH, !Coach.on());
        key = "";
        refresh(true);
      });
      buttons.add(t);
    }
    buttons.setVisible(buttons.getComponentCount() > 0);
    layout();
  }

  /** A button pressed: its action done, sent to the others and logged. */
  static void press(Choice c) {
    final Command cmd = c.run.get();
    if (cmd != null && !cmd.isNull()) GameModule.getGameModule().sendAndLog(cmd);
    key = "";
    refresh(true);
  }

  /**
   * What may be done with this block now, offered on the piece itself when it is clicked again once selected: activate a
   * Leader, start a Tactical Action with him, reveal Artillery (Mark, 4 Dec 2026: "click on the leader (a second time)
   * and get that activation prompt right there on the piece"). The same choices as the bar's.
   */
  static List<Choice> pieceChoices(Game.Block b) {
    work();
    final List<Choice> out = new ArrayList<>();
    for (Choice c : choices) if (b.u.id.equals(c.block)) out.add(c);
    return out;
  }

  /** The labels of the choices on the piece (for the tests). */
  static List<String> pieceLabels(VASSAL.counters.GamePiece p) {
    final List<String> l = new ArrayList<>();
    final Game.Block b = Game.block(p);
    if (b != null) for (Choice c : pieceChoices(b)) l.add(c.label);
    return l;
  }

  /** Shows the piece's choices in a menu by it; true if there were any. */
  static boolean pieceMenu(Game.Block b, java.awt.Component on, java.awt.Point at) {
    final List<Choice> cs = pieceChoices(b);
    if (cs.isEmpty()) return false;
    final javax.swing.JPopupMenu m = new javax.swing.JPopupMenu();
    for (Choice c : cs) {
      final javax.swing.JMenuItem it = new javax.swing.JMenuItem(c.label);
      it.setFont(it.getFont().deriveFont(Font.BOLD));
      it.addActionListener(e -> press(c));
      m.add(it);
    }
    lastMenu = m;
    if (on != null && on.isShowing()) m.show(on, at.x, at.y);       // the tests' map is not on screen
    return true;
  }

  /** The last menu shown on a piece (for the tests). */
  static javax.swing.JPopupMenu lastMenu;

  /** The labels of the buttons now offered (for the tests). */
  static List<String> labels() {
    final List<String> l = new ArrayList<>();
    for (Choice c : choices) l.add(c.label);
    return l;
  }

  /** Presses the button with this label (for the tests); false if there is none. */
  static boolean press(String label) {
    work();
    for (Choice c : new ArrayList<>(choices)) if (c.label.equals(label)) { press(c); return true; }
    return false;
  }

  private static Command act(String action, String... args) { return Engine.instance().act(action, args); }

  /** The prompt and the choices for this player now. */
  static void work() {
    choices.clear();
    if (Engine.instance() == null) { prompt = ""; return; }
    final String me = Engine.mySide();
    final boolean solo = "Solitaire".equals(me);
    final String next = Guide.next(true);
    if (!"true".equals(Game.prop("Deployed"))) {
      prompt = Tr.t("bar.setup");
      for (String side : new String[] {"French", "Allies"}) choices.add(new Choice(Bot.label(side), () -> Bot.toggle(side)));
      choices.add(new Choice(Tr.t("bar.deployEnforced"), () -> act("mode", "Enforced").append(act("deploy"))));
      choices.add(new Choice(Tr.t("bar.deployFree"), () -> act("mode", "Free").append(act("deploy"))));
      choices.add(new Choice(Tr.t("bar.tutorial"), () -> { Guide.open(); return null; }));
      return;
    }
    final String phase = Game.prop("Phase");
    if ("Over".equals(phase)) {
      prompt = Tr.t("guide.over", Game.prop("Result").replaceAll("\\.+$", ""));   // one full stop, not two
      if (!me.isEmpty()) addUndo();                    // an ending by a slip can be taken back (the review, 4 Dec 2026)
      return;
    }
    final String bot = Bot.due();
    if (bot != null && !me.isEmpty()) {
      prompt = Bot.prompt(bot);
      Bot.choices(choices);
      return;
    }
    if (!Game.prop("BattleOn").isEmpty() && battle(me, solo)) return;
    if (!Game.prop("CheminAsk").isEmpty()) {
      // the French declared a Battle in a Chemin Creux Area: the British answer first (6.2.3.1.2)
      final Data.Area ca = Data.AREAS.get(Game.prop("CheminAsk").split("\\|")[0]);
      final String title = ca == null ? "" : ca.title;
      if (solo || "Allies".equals(Engine.sideOf(me))) {
        prompt = Tr.t("bar.cheminAsk", title);
        choices.add(new Choice(Tr.t("bar.cheminCall"), () -> act("cheminCall")));
        choices.add(new Choice(Tr.t("bar.cheminNo"), () -> act("cheminNo")));
      }
      else prompt = Tr.t("bar.waiting", Tr.side("Allies"), Tr.t("bar.cheminAsk", title));
      return;
    }
    if (!Engine.enforced()) {
      prompt = Tr.t("bar.free", next);
      if (!me.isEmpty()) {
        addReveals(me, solo);
        addTakeBacks(me, solo);
        addTakeBackActivations(me, solo);
        if ("Reorganization".equals(phase)) addDoneArriving(me, solo);
        if (Engine.canReset() && (solo || Engine.sideOf(me).equals(Game.prop("ImpulseSide")))) {
          if (Engine.canResetPhase()) choices.add(new Choice(Tr.t("bar.resetPhase"), () -> act("resetPhase")));
          choices.add(new Choice(Tr.t("bar.reset"), () -> act("reset")));
        }
        addUndo();
      }
      return;
    }
    final String actor = actor();
    final boolean mine = solo || (!me.isEmpty() && actor != null && Engine.sideOf(me).equals(actor));
    if (actor != null && !mine) {
      prompt = Tr.t("bar.waiting", Tr.side(actor), next);
      return;
    }
    prompt = next;
    if (me.isEmpty()) return;   // an observer
    if ("Reorganization".equals(phase)) {
      // 6.4: the side without the Disc first "may decide if it wishes to reorganize", then the other side. Only the side
      // whose turn it is gets buttons, each Faction may decline, and the turn ends once every Faction has gone (the
      // review, 4 Dec 2026: a side that declined had no button to say so, and End the Turn skipped the other side)
      boolean pending = false;
      addDoneArriving(me, solo);
      for (String f : new String[] {"French", "British", "Prussian"}) {
        if (Game.setProp("Reorganized").contains(f) || !leaderOn(f)) continue;
        pending = true;
        final String fs = "French".equals(f) ? "French" : "Allies";
        if (actor != null && !actor.equals(fs)) continue;
        if (!solo && !Engine.sideOf(me).equals(fs)) continue;
        choices.add(new Choice(Tr.t("bar.reorganize", Tr.side(f)), () -> reorganize(f)));
        choices.add(new Choice(Tr.t("bar.skipReorg", Tr.side(f)), () -> act("skipReorg", f)));
      }
      // with a bot still to reorganize, it ends the turn itself once it has
      if (!pending) choices.add(new Choice(Tr.t("bar.endTurn"), () -> unplacedOk() ? act("endTurn") : null));
    }
    else {
      final String impulse = Game.prop("Impulse");
      if (impulse.isEmpty() || "None".equals(impulse)) {
        final String side = Engine.nextSide();
        final boolean disc = side.equals(Game.prop("Initiative"));
        // only when a Leader above Heart Level can be activated (6.2; the review, 4 Dec 2026)
        if (Engine.canTactical(side)) {
          // a concealed Tactical Leader of one's own selected: a Tactical Action activating him (Mark, 4 Dec 2026:
          // "clicking on a leader should initiate tactical action")
          for (Game.Block b : selectedBlocks()) {
            if (!"TL".equals(b.u.type) || !b.side().equals(side) || b.revealed() || !b.onMap() || b.area() == null) continue;
            if (Game.enemyIn(b.area(), b.faction(), Game.byArea()) || !Game.inLoc(b, Game.byArea(), Game.stored())) continue;
            choices.add(new Choice(Tr.t("bar.tacticalWith", b.u.name), () -> {
              final Command c = act("impulse", "Tactical");
              if (c == null) return null;
              final Command r = reveal(b);
              return r == null ? c : c.append(r);
            }).on(b));
          }
          choices.add(new Choice(Tr.t("bar.tactical"), () -> act("impulse", "Tactical")));
        }
        if (disc) choices.add(new Choice(Tr.t("bar.strategicMove"), () -> act("impulse", "Strategic")));
        if (disc && Engine.canReinforce(side)) choices.add(new Choice(Tr.t("bar.strategicReinf"), () -> placeOk(side) ? act("impulse", "Reinforcements") : null));
        choices.add(new Choice(Tr.t("bar.pass"), () -> act("impulse", "Pass")));
      }
      else {
        // only while a Battle is left this Impulse (6.2.3; the review, 4 Dec 2026: offered, then refused)
        if (("Tactical".equals(impulse) || "Strategic".equals(impulse)) && !Engine.battleAreas().isEmpty()
            && Engine.battlesLeft() > 0) {
          choices.add(new Choice(Tr.t("bar.battle"), () -> { Engine.instance().battleDialog(); return null; }));
        }
        addReveals(me, solo);
        addTakeBacks(me, solo);
        addTakeBackActivations(me, solo);
        // the Movement Phase begins when the player says so, or by itself once every activation is used (6.2.2)
        if (Engine.inActivation() && !Game.setProp("Activated").isEmpty()) {
          choices.add(new Choice(Tr.t("bar.startMovement"), () -> act("startMovement")));
        }
        if (Engine.canMakePass()) choices.add(new Choice(Tr.t("bar.makePass"), () -> act("makePass")));
        // not while it would be refused for want of a Leader above Heart Level (6.2): the ways on are offered instead
        if (!Engine.needsLeader() || !(Engine.canMakePass() || Engine.canReset() || Engine.inActivation())) {
          choices.add(new Choice(Tr.t("bar.endImpulse"), () -> unplacedOk() ? act("endImpulse") : null));
        }
        if (Engine.canResetPhase()) choices.add(new Choice(Tr.t("bar.resetPhase"), () -> act("resetPhase")));
        if (Engine.canReset()) choices.add(new Choice(Tr.t("bar.reset"), () -> act("reset")));
      }
    }
    addUndo();
    choices.add(new Choice(Tr.t("bar.switchFree"), () -> {
      final int ok = JOptionPane.showConfirmDialog(map == null ? null : map.getView(),
          Tr.t("bar.switchFreeAsk"), "Waterloo 200",
          JOptionPane.OK_CANCEL_OPTION);
      return ok == JOptionPane.OK_OPTION ? act("mode", "Free") : null;
    }));
  }

  /** The selected pieces (a block just moved stays selected), so that the bar follows a click. */
  private static String selected() {
    final StringBuilder sb = new StringBuilder();
    try {
      for (VASSAL.counters.GamePiece q : VASSAL.counters.KeyBuffer.getBuffer().asList()) sb.append(q.getId()).append(q.getProperty(VASSAL.counters.Obscurable.ID) == null ? "+" : "-").append(',');   // revealed or not
    } catch (Exception | LinkageError e) { /* no selection */ }
    return sb.toString();
  }

  /**
   * Reveal and activate a selected block of mine, while the rules allow it and it would still help (Engine.canActivate;
   * Mark, 4 Dec 2026: "offer to reveal via a prompt" when a block is moved or clicked on). The reveal goes through the
   * rules code as one done by hand (Engine.revealed), and Undo takes it back.
   */
  /** The rules blocks now selected. */
  private static List<Game.Block> selectedBlocks() {
    final List<Game.Block> out = new ArrayList<>();
    try {
      for (VASSAL.counters.GamePiece q : VASSAL.counters.KeyBuffer.getBuffer().asList()) {
        final Game.Block b = Game.block(q);
        if (b != null && !out.contains(b)) out.add(b);
      }
    } catch (Exception | LinkageError e) { /* none */ }
    return out;
  }

  private static void addReveals(String me, boolean solo) {
    final List<Game.Block> picked = new ArrayList<>();
    try {
      for (VASSAL.counters.GamePiece q : VASSAL.counters.KeyBuffer.getBuffer().asList()) {
        final Game.Block b = Game.block(q);
        if (b != null && !picked.contains(b)) picked.add(b);
      }
    } catch (Exception | LinkageError e) { return; }
    // a Tactical Leader moved but not revealed, or the last one clicked, stays offered after the player turns to
    // another block, with the activations left (Mark, 4 Dec 2026: "prompt to activate AND say how many activations
    // remain possible, including that one")
    final String impulseKey = Game.prop("Turn") + "|" + Game.prop("Impulse") + "|" + Game.prop("ImpulseSide") + "|" + Game.prop("Passes");
    if (!impulseKey.equals(clickedKey)) { clickedKey = impulseKey; clicked = ""; }
    for (Game.Block b : picked) if ("TL".equals(b.u.type) && Engine.canActivate(b)) clicked = b.u.id;
    final List<Game.Block> offer = new ArrayList<>(picked);
    for (String id : Engine.moved().keySet()) {
      final Game.Block l = Game.byId(id);
      if (l != null && "TL".equals(l.u.type) && !offer.contains(l)) offer.add(l);
    }
    final Game.Block last = clicked.isEmpty() ? null : Game.byId(clicked);
    if (last != null && !offer.contains(last)) offer.add(last);
    for (Game.Block b : offer) {
      if (!solo && !Engine.sideOf(me).equals(b.side())) continue;
      if (!Engine.canActivate(b)) continue;
      if ("TL".equals(b.u.type)) {
        int n = 0;
        for (String id : Game.setProp("Activated")) { final Game.Block l = Game.byId(id); if (l != null && l.faction() == b.faction()) n++; }
        final int sv = Engine.sv(b.u.faction);
        choices.add(new Choice(Tr.t("bar.activateLeader", b.u.name, sv - n, sv), () -> reveal(b)).on(b));
      }
      else choices.add(new Choice(Tr.t("bar.reveal", b.u.name), () -> reveal(b)).on(b));
    }
  }

  /**
   * A move taken back: a selected block of one's own goes back to where it began this Impulse, as if it had not moved,
   * until the first Battle (Mark, 4 Dec 2026: "allow a move to be taken back"). Not for a Leader or a battery revealed
   * by its activation: what it showed stays shown. Offered on the piece, clicked again, and on the bar.
   */
  private static void addTakeBacks(String me, boolean solo) {
    if ("Combat".equals(Game.prop("Phase")) || !Game.prop("BattleOn").isEmpty() || !Game.setProp("Battles").isEmpty()) return;
    final java.util.Map<String, String> mv = Engine.moved();
    for (Game.Block b : selectedBlocks()) {
      if (!solo && !Engine.sideOf(me).equals(b.side())) continue;
      final String from = mv.get(b.u.id);
      if (from == null || b.area() == null || from.equals(b.area().id)) continue;
      if (b.revealed() && ("TL".equals(b.u.type) || b.u.artillery())) continue;
      final Data.Area a = Data.AREAS.get(from);
      if (a == null) continue;
      choices.add(new Choice(Tr.t("bar.moveBack", b.u.name, a.title), () -> {
        final Command c = Engine.instance().moveTo(b.p, from);
        if (c != null && !c.isNull()) Sounds.play(Sounds.PLACE);
        return c;
      }).on(b));
    }
  }

  /**
   * Reinforcements still to place in the Reorganization Phase: the side placing them may stop, the rest going back to
   * the pool (5.0; Mark's game, 5 Dec 2026: no icon left for them, and no way on).
   */
  private static void addDoneArriving(String me, boolean solo) {
    final List<Game.Block> waiting = Engine.waitingArrivals();
    if (waiting.isEmpty()) return;
    final String ws = waiting.get(0).side();
    int n = 0;
    for (Game.Block b : waiting) if (b.side().equals(ws)) n++;
    if (!solo && !Engine.sideOf(me).equals(ws)) return;
    choices.add(new Choice(Tr.t(n == 1 ? "bar.doneArriving1" : "bar.doneArriving", n), () -> act("doneArriving", ws)));
  }

  /**
   * An activation taken back on its own (Mark, 6 Dec 2026): offered on the piece for a selected activated Leader, and on
   * the bar for the last Leader activated, while nothing has happened since that hangs on it.
   */
  private static void addTakeBackActivations(String me, boolean solo) {
    final List<Game.Block> offer = new ArrayList<>(selectedBlocks());
    String last = null;
    for (String id : Game.setProp("Activated")) last = id;
    final Game.Block lb = last == null ? null : Game.byId(last);
    if (lb != null && !offer.contains(lb)) offer.add(lb);
    for (Game.Block b : offer) {
      if (!solo && !Engine.sideOf(me).equals(b.side())) continue;
      if (!Engine.canTakeBackActivation(b)) continue;
      choices.add(new Choice(Tr.t("bar.deactivate", b.u.name), () -> act("deactivate", b.u.id)).on(b));
    }
  }

  /** The last concealed Tactical Leader of one's own clicked this Impulse (offered for activation until then). */
  private static String clicked = "", clickedKey = "";

  /** Reveals and activates the block (3.9.1, 3.10.1), checked as a reveal by hand. */
  static Command reveal(Game.Block b0) {
    final Game.Block b = Game.byId(b0.u.id);
    if (b == null || b.revealed() || !Engine.canActivate(b)) return null;
    final List<String> outer = new ArrayList<>(Engine.FIRED);
    Engine.FIRED.clear();
    final Command c = Engine.vet(Ops.reveal(b).append(Engine.instance().revealed(b)));
    Engine.FIRED.clear();
    Engine.FIRED.addAll(outer);
    return c;
  }

  /**
   * Reorganize (6.4), choosing which Tactical Leaders get the steps the Strategic Value allows (Mark, 4 Dec 2026: "I
   * never saw an option to recover leader steps"). The dialog starts from the default (the most reduced first); with
   * no Leader to restore it reorganizes straight away. Cancel does nothing.
   */
  private static Command reorganize(String f) {
    final List<Game.Block> ls = Engine.restorable(f);
    final Game.Block sl = Game.leader(f);
    final int sv = sl == null ? 0 : Game.sv(sl);
    if (ls.isEmpty() || sv == 0) return act("reorganize", f);
    final List<String> plan = Engine.restorePlan(f, sv);
    final JPanel p = new JPanel();
    p.setLayout(new javax.swing.BoxLayout(p, javax.swing.BoxLayout.Y_AXIS));
    final java.util.Map<String, javax.swing.JSpinner> spin = new java.util.LinkedHashMap<>();
    for (Game.Block l : ls) {
      int n = 0;
      for (String id : plan) if (id.equals(l.u.id)) n++;
      final javax.swing.JSpinner sp = new javax.swing.JSpinner(new javax.swing.SpinnerNumberModel(n, 0, Math.min(l.step(), sv), 1));
      final JPanel row = new JPanel(new BorderLayout(8, 0));          // the line wraps beside its spinner (the review)
      row.add(wrapped(Tr.t("dlg.reorg.leader", l.u.name, l.area().title, l.step()), 340), BorderLayout.CENTER);
      final JPanel right = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 0, 0));
      right.add(sp);
      row.add(right, BorderLayout.EAST);
      p.add(row);
      spin.put(l.u.id, sp);
    }
    final JPanel all = new JPanel(new BorderLayout(0, 8));
    all.add(wrapped(Tr.t("dlg.reorg.steps", sv, sl.u.name), 420), BorderLayout.NORTH);
    all.add(p, BorderLayout.CENTER);
    while (true) {
      final int ok = JOptionPane.showConfirmDialog(map == null ? null : map.getView(), fit(all), Tr.t("bar.reorganize", Tr.side(f)),
                                                   JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
      if (ok != JOptionPane.OK_OPTION) return null;
      final List<String> chosen = new ArrayList<>();
      for (java.util.Map.Entry<String, javax.swing.JSpinner> e : spin.entrySet()) {
        for (int i = 0; i < (Integer) e.getValue().getValue(); i++) chosen.add(e.getKey());
      }
      if (chosen.size() <= sv) return act("reorganize", f, String.join(",", chosen));
      JOptionPane.showMessageDialog(map == null ? null : map.getView(), Tr.t("dlg.reorg.tooMany", sv, chosen.size()));
    }
  }

  /**
   * Takes back the last action (Vassal's own Undo, logged as "UNDO:" lines for everyone): an activation made by
   * mistake, a move to the wrong Area (Mark, 4 Dec 2026: "no undo when I accidentally activate (reveal) a block").
   */
  private static void addUndo() {
    // only for the player who made the last action, not the next player for the other side's (the review, 4 Dec 2026)
    final String by = Game.prop("LastBy"), me = Engine.mySide();
    if (!by.isEmpty() && !"Solitaire".equals(me) && !"Bot".equals(by) && !by.equals(Engine.sideOf(me))) return;
    final javax.swing.Action undo = undoAction();
    if (undo != null && undo.isEnabled()) {
      choices.add(new Choice(Tr.t("bar.undo"), () -> { undo.actionPerformed(null); return null; }));
    }
  }

  /**
   * Whether Vassal's Undo is enabled now. Part of the bar's refresh key: an action that changes nothing else the key
   * watches (a selected Leader revealed by accident, Mark 4 Dec 2026) must still bring up "Undo the last action".
   */
  static boolean undoable() {
    final javax.swing.Action undo = undoAction();
    return undo != null && undo.isEnabled();
  }

  /** Vassal's Undo (the logger's own action), or null. */
  static javax.swing.Action undoAction() {
    try {
      final VASSAL.build.module.BasicLogger bl = GameModule.getGameModule().getBasicLogger();
      if (bl == null || bl.isReplaying()) return null;
      final java.lang.reflect.Field f = VASSAL.build.module.BasicLogger.class.getDeclaredField("undoAction");
      f.setAccessible(true);
      return (javax.swing.Action) f.get(bl);
    } catch (Exception | LinkageError e) {
      return null;
    }
  }

  /**
   * A Battle fought step by step (Engine.battleStaged): the bar says what each side does now and offers the step to
   * the side whose turn it is; both see the revealed blocks, the losses taken, and the end (Mark, 4 Dec 2026).
   */
  private static boolean battle(String me, boolean solo) {
    final Battle bt = Engine.battleOn();
    if (bt == null) return false;
    final String stage = Engine.battleStage(), actor = Engine.battleActor();
    final boolean loser = "loser".equals(stage);
    final String text = "end".equals(stage) ? Tr.t("bar.battleOver", bt.area.title)
        : Tr.t("bar.battleHits", bt.area.title, Tr.side(faction(bt.faction(loser))), bt.hits(loser));
    final boolean mine = solo || (!me.isEmpty() && Engine.sideOf(me).equals(actor));
    if (!mine) {
      prompt = Tr.t("bar.waiting", Tr.side(actor), text);
      // one's own hits may be taken back until the other side has acted (Mark, 4 Dec 2026: "as long as no hidden
      // information has been revealed since"): the loser while the winner has not taken his, the winner before the end
      final boolean justTook = !me.isEmpty() && (("winner".equals(stage) && Engine.sideOf(me).equals(bt.sideOf(true)))
                                                 || ("end".equals(stage) && Engine.sideOf(me).equals(bt.sideOf(false))));
      if (justTook) addUndo();
      return true;
    }
    prompt = text;
    if ("end".equals(stage)) choices.add(new Choice(Tr.t("bar.endBattle"), () -> act("endBattle")));
    else choices.add(new Choice(Tr.t("bar.takeHits", bt.hits(loser)), () -> takeHits(bt, loser)));
    addUndo();
    return true;
  }

  /** A block drawn as it stands on the map now (its face, its Strength), on its side's wood, size pixels square. */
  static javax.swing.ImageIcon blockIcon(Game.Block b, int size) {
    final java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(size, size, java.awt.image.BufferedImage.TYPE_INT_ARGB);
    final java.awt.Graphics2D g = img.createGraphics();
    g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.setRenderingHint(java.awt.RenderingHints.KEY_RENDERING, java.awt.RenderingHints.VALUE_RENDER_QUALITY);
    g.setColor(Solid.wood(b.u.faction));
    g.fillRect(0, 0, size, size);
    final java.awt.Rectangle r = b.p.getShape().getBounds();
    final double z = (size - 4) / (double) Math.max(1, Math.max(r.width, r.height));
    b.p.draw(g, size / 2, size / 2, map == null ? null : map.getView(), z);
    g.dispose();
    return new javax.swing.ImageIcon(img);
  }

  private static String faction(char f) { return f == 'F' ? "French" : (f == 'B' ? "British" : "Prussian"); }

  /** The losses dialog: each different outcome the rules allow, the default (strongest first) chosen. */
  private static Command takeHits(Battle bt, boolean loser) {
    final java.util.LinkedHashMap<String, List<String>> ways = distinct(bt.units(loser), Battle.choices(bt.units(loser), bt.hits(loser), 30));
    if (ways.isEmpty() || bt.hits(loser) == 0) return act("losses");    // nothing to choose: no dialog (the review, 4 Dec 2026)
    // one result whichever units take the hits (hits absorbed without loss, say): taken at once, and the window says so
    // (Mark, 4 Dec 2026: "absorb a number of hits (such as makes no difference) ... and say so in the popup")
    if (ways.size() == 1) {
      final java.util.Map.Entry<String, List<String>> only = ways.entrySet().iterator().next();
      if (!Boolean.getBoolean("w200.test")) {
        JOptionPane.showMessageDialog(map == null ? null : map.getView(),
            wrapped(Tr.t(bt.hits(loser) == 1 ? "dlg.hits.auto1" : "dlg.hits.auto", Tr.side(faction(bt.faction(loser))), bt.hits(loser), only.getKey()), 460),
            Tr.t("dlg.hits.title", bt.area.title), JOptionPane.INFORMATION_MESSAGE);
      }
      return act("losses", String.join(",", only.getValue()));
    }
    final JPanel p = new JPanel(new BorderLayout(0, 8));
    // the result, and what the loser took when this is the winner: the loser chooses first, without knowing the
    // winner's choice; the winner then chooses knowing it (6.2.3.1.7: "First the Losing Side, and then the Winning Side")
    final String took = loser ? "" : Engine.loserTook();
    final int n = bt.hits(loser);
    p.add(wrapped(Engine.battleSummary() + (took.isEmpty() ? "" : "\n" + took) + "\n\n"
                  + Tr.t(n == 1 ? "dlg.hits.ask1" : "dlg.hits.ask", Tr.side(faction(bt.faction(loser))), n), 460),
          BorderLayout.NORTH);
    final JPanel list = new JPanel();
    list.setLayout(new javax.swing.BoxLayout(list, javax.swing.BoxLayout.Y_AXIS));
    final javax.swing.ButtonGroup g = new javax.swing.ButtonGroup();
    final List<javax.swing.JRadioButton> rs = new ArrayList<>();
    for (String k : ways.keySet()) {
      final javax.swing.JRadioButton r = new javax.swing.JRadioButton("<html><body style='width:440px'>" + k + "</body></html>", rs.isEmpty());
      g.add(r); list.add(r); rs.add(r);
    }
    // the list is cut at 30 outcomes: say so, and how to reach the others (the review, 4 Dec 2026)
    if (ways.size() >= 30) list.add(wrapped(Tr.t("dlg.hits.more", 30), 440));
    // the blocks taking the hits, as they stand now, each with what the selected outcome does to it (Mark, 4 Dec 2026:
    // "display them (in their current state) in the selection window")
    final List<List<String>> orders = new ArrayList<>(ways.values());
    final List<Game.Block> units = bt.units(loser);
    final List<javax.swing.JLabel> fates = new ArrayList<>();
    final List<javax.swing.JLabel> tiles = new ArrayList<>();
    final JPanel blocks = new JPanel(new java.awt.GridLayout(0, Math.min(5, Math.max(1, units.size())), 8, 8));
    for (Game.Block b : units) {
      final JPanel t = new JPanel(new BorderLayout(0, 2));
      final javax.swing.JLabel pic = new javax.swing.JLabel(blockIcon(b, 72));
      pic.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
      pic.setBorder(BorderFactory.createLineBorder(Color.GRAY, 3));
      t.add(pic, BorderLayout.CENTER);
      final javax.swing.JLabel fate = new javax.swing.JLabel();
      fate.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
      t.add(fate, BorderLayout.SOUTH);
      blocks.add(t); tiles.add(pic); fates.add(fate);
    }
    final Runnable show = () -> {
      int sel = 0;
      for (int k = 0; k < rs.size(); k++) if (rs.get(k).isSelected()) sel = k;
      final List<Battle.Hit> hs = Battle.play(units, orders.get(sel));
      for (int k = 0; k < units.size(); k++) {
        Battle.Hit h = null;
        if (hs != null) for (Battle.Hit x : hs) if (x.b.u.id.equals(units.get(k).u.id)) h = x;
        final String what; final Color c;
        if (h != null && h.dead) { what = Tr.t("dlg.hits.dead"); c = new Color(200, 30, 30); }
        else if (h != null && h.steps > 0) { what = Tr.t(h.steps == 1 ? "dlg.hits.step" : "dlg.hits.steps", h.steps); c = new Color(230, 140, 0); }
        else if (h != null && h.absorbed > 0) { what = Tr.t("dlg.hits.absorbs", h.absorbed); c = new Color(90, 140, 220); }
        else { what = Tr.t("dlg.hits.none"); c = Color.GRAY; }
        fates.get(k).setText("<html><body style='width:96px;text-align:center'><b>" + units.get(k).u.name + "</b><br>" + what + "</body></html>");
        tiles.get(k).setBorder(BorderFactory.createLineBorder(c, 3));
      }
    };
    for (javax.swing.JRadioButton r : rs) r.addActionListener(e -> show.run());
    show.run();
    final JPanel mid = new JPanel(new BorderLayout(0, 8));
    final JPanel bw = new JPanel(new BorderLayout(0, 4));
    bw.add(wrapped(Tr.t("dlg.hits.blocks"), 440), BorderLayout.NORTH);
    bw.add(blocks, BorderLayout.CENTER);
    mid.add(bw, BorderLayout.NORTH);
    mid.add(list, BorderLayout.CENTER);
    p.add(mid, BorderLayout.CENTER);
    final int ok = JOptionPane.showConfirmDialog(map == null ? null : map.getView(), fit(p), Tr.t("dlg.hits.title", bt.area.title),
                                                 JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
    if (ok != JOptionPane.OK_OPTION) return null;
    int i = 0;
    for (java.util.Map.Entry<String, List<String>> e : ways.entrySet()) {
      if (rs.get(i++).isSelected()) return act("losses", String.join(",", e.getValue()));
    }
    return null;
  }

  /**
   * The outcomes that differ on the board: two that reduce and eliminate the same units alike are one choice, whichever
   * unit absorbs the hits that cause no loss (6.2.3.1.7). The first (the strongest-first default) is kept.
   */
  static java.util.LinkedHashMap<String, List<String>> distinct(List<Game.Block> units, java.util.LinkedHashMap<String, List<String>> ways) {
    final java.util.LinkedHashMap<String, List<String>> out = new java.util.LinkedHashMap<>();
    final java.util.Set<String> seen = new java.util.HashSet<>();
    for (java.util.Map.Entry<String, List<String>> e : ways.entrySet()) {
      final List<Battle.Hit> hs = Battle.play(units, e.getValue());
      final java.util.TreeSet<String> k = new java.util.TreeSet<>();
      if (hs != null) for (Battle.Hit h : hs) if (h.dead || h.steps > 0) k.add(h.b.u.id + (h.dead ? "x" : ":" + h.steps));
      if (seen.add(k.toString())) out.put(e.getKey(), e.getValue());
    }
    return out;
  }

  /**
   * Reinforcements still beside the board go back to the Reserve Pool at the end (5.0): ask first (the review, 4 Dec
   * 2026: they went back without a question). True to go on.
   */
  /**
   * Before the Initiative Disc is played for Reinforcements none of which could be placed now (5.0, 6.1 B): asks first.
   * It stays legal, so it is a question, not a refusal.
   */
  static boolean placeOk(String side) {
    if (Engine.reinforcementHasPlace(side) || Boolean.getBoolean("w200.test")) return true;
    return JOptionPane.showConfirmDialog(map == null ? null : map.getView(), wrapped(Tr.t("dlg.noPlace"), 380),
                                         Tr.t("dlg.noPlace.title"), JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION;
  }

  static boolean unplacedOk() {
    final int n = Engine.waitingArrivals().size();
    if (n == 0 || Boolean.getBoolean("w200.test")) return true;
    return JOptionPane.showConfirmDialog(map == null ? null : map.getView(), wrapped(Tr.t("dlg.unplaced", n), 380),
                                         Tr.t("dlg.unplaced.title"), JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION;
  }

  /** The side whose turn it is now (French or Allies), or null when either may act. */
  static String actor() {
    if (!Game.prop("BattleOn").isEmpty()) { final String a = Engine.battleActor(); if (a != null) return a; }
    if (!Game.prop("CheminAsk").isEmpty()) return "Allies";
    final String phase = Game.prop("Phase");
    if ("Reorganization".equals(phase)) {
      // a side placing its Reinforcements keeps the turn until its box is empty (the review, 4 Dec 2026)
      for (Game.Block b : Engine.waitingArrivals()) return b.side();
      final String first = Engine.other(Game.prop("Initiative"));
      for (String f : Engine.factions(first)) if (!Game.setProp("Reorganized").contains(f) && leaderOn(f)) return first;
      for (String f : Engine.factions(Engine.other(first))) if (!Game.setProp("Reorganized").contains(f) && leaderOn(f)) return Engine.other(first);
      return null;
    }
    final String impulse = Game.prop("Impulse");
    return impulse.isEmpty() || "None".equals(impulse) ? Engine.nextSide() : Game.prop("ImpulseSide");
  }

  private static boolean leaderOn(String f) {
    if (!"Prussian".equals(f)) return true;
    final Game.Block sl = Game.leader(f);
    return sl != null && sl.onMap();
  }
}
