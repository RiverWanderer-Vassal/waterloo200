package waterloo200;

import VASSAL.build.AbstractConfigurable;
import VASSAL.build.Buildable;
import VASSAL.build.GameModule;
import VASSAL.build.module.GameComponent;
import VASSAL.build.module.PlayerRoster;
import VASSAL.build.module.documentation.HelpFile;
import VASSAL.build.module.properties.MutableProperty;
import VASSAL.command.Command;
import VASSAL.command.NullCommand;
import VASSAL.counters.GamePiece;
import VASSAL.counters.Stack;

import java.awt.Point;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;

/**
 * The rules of Waterloo 200 (Vento Nuovo, second edition rules 2021): the toolbar menu, the turn and Impulse
 * sequence, the rules checks on every move and reveal, battles, reorganization, reinforcements, Prussian
 * arrivals and victory. Breaches of the rules are written to the chat log as "Rules check" lines and never
 * blocked (Mark's choice, December 2026). All state is in the module's global properties, so it is saved
 * with the game and sent to the other players.
 */
public class Engine extends AbstractConfigurable implements GameComponent {
  private static Engine instance;
  private JButton button;

  public static Engine instance() { return instance; }

  // ------------------------------------------------------------------ Vassal plumbing

  @Override public String[] getAttributeNames() { return new String[0]; }
  @Override public String[] getAttributeDescriptions() { return new String[0]; }
  @Override public Class<?>[] getAttributeTypes() { return new Class<?>[0]; }
  @Override public void setAttribute(String key, Object value) { }
  @Override public String getAttributeValueString(String key) { return null; }
  @Override public Class<?>[] getAllowableConfigureComponents() { return new Class<?>[0]; }
  @Override public HelpFile getHelpFile() { return null; }

  @Override
  public void addTo(Buildable parent) {
    // VASSAL FIX, TO BE REMOVED with vbase.vassalfix (docs/core-rules.md "Vassal fixes"): About in the
    // system's place, the module's icon and name in the Mac Dock. First: on a Mac this Player may restart itself under
    // the module's name, and then it stops here (true) before setting anything else up.
    if (vbase.vassalfix.VassalFix.install(About::open)) return;
    // pending-moves badge (core-rules, "Pending-moves badge")
    vbase.badge.PendingBadge.start(() -> "waterloo200");
    instance = this;
    vbase.fair.FairPlay.start(FairHost.INSTANCE);   // Fair Play draws between players (Mark, 9 Dec 2026)
    vbase.room.TurnBased.start(RoomHost.INSTANCE);  // turn-based play on the server, after Fair Play (Mark, 9 Dec 2026)
    Data.load();
    Steps.install();                    // Undo and Redo, the core's rules (Mark, 9 Dec 2026)
    View.install();
    PointerLink.install();
    vbase.discord.DiscordStatus.start(DiscordHost.INSTANCE);
    RuleBooks.install();
    vmcore.Reports.install(new W200Reports());
    HelpPage.install();
    // every game logged, its chat indexed and saved beside it (C&C UE standard; Mark, 3 Dec 2026)
    vmcore.GameLogs.install(new vmcore.GameLogs.Setup("Waterloo 200", "W200", View.TAB, Engine::position, Engine::players));
    vmcore.FilmMaker.install("W200", Engine::filmWords);
    GameModule.getGameModule().getGameState().addGameComponent(this);
    button = new JButton("Waterloo 200");
    button.setToolTipText("Waterloo 200 rules: Impulses, battles, reorganization, reports");
    button.addActionListener(e -> menu().show(button, 0, button.getHeight()));
    GameModule.getGameModule().getToolBar().add(button);
  }

  @Override
  public void removeFrom(Buildable parent) {
    if (button == null) return;   // addTo stopped early (the Vassal fix's Dock-name restart)
    vbase.discord.DiscordStatus.stop();
    vbase.badge.PendingBadge.stop();
    RuleBooks.uninstall();
    About.uninstall();
    vmcore.Reports.uninstall();
    GameModule.getGameModule().getGameState().removeGameComponent(this);
    GameModule.getGameModule().getToolBar().remove(button);
    instance = null;
  }

  @Override
  public void setup(boolean gameStarting) {
    Steps.clear();                      // a new or loaded game, or the end of one: nothing to undo or redo
    Bar.install(Game.main());
    if (Game.main() instanceof W200Map) ((W200Map) Game.main()).ownWheel();
    Bar.show(gameStarting);
    Bot.install();
    if (gameStarting) Intro.atStart();
    // the chat below the map, beside it, in its own window or down to its typing line (C&C UE standard; Mark, 3 Dec
    // 2026): once Vassal has docked its map in the main window, and again after it lays the map out for a game
    javax.swing.SwingUtilities.invokeLater(() -> vmcore.ChatDock.install("W200", View.TAB));
    if (gameStarting) {
      for (String p : new String[] {"Control"}) {
        final MutableProperty mp = GameModule.getGameModule().getMutableProperty(p);
        if (mp != null) mp.addMutablePropertyChangeListener(e -> { if (Game.main() != null) Game.main().repaint(); });
      }
    }
  }

  @Override public Command getRestoreCommand() { return null; }

  /** The phases in order, for the chat index. */
  static final java.util.List<String> PHASES = java.util.Arrays.asList("Setup", "Impulse", "Combat", "Reorganization", "Over");

  /**
   * The game's position for the chat index (cc-ue-core ChatLog: t&lt;a&gt;.&lt;b&gt;.&lt;c&gt;): t&lt;Turn&gt;.&lt;phase: 0
   * Setup, 1 Impulse, 2 Combat, 3 Reorganization, 4 Over&gt;.&lt;step of the game's log&gt;; null with no game.
   */
  static String position() {
    if (!GameModule.getGameModule().getGameState().isGameStarted()) return null;
    final String t = Game.prop("Turn");
    final int ph = PHASES.indexOf(Game.prop("Phase"));
    final vmcore.GameLogs g = vmcore.GameLogs.get();
    return "t" + (t.matches("\\d+") ? t : "0") + "." + Math.max(0, ph) + "." + (g == null ? 0 : g.steps());
  }

  /**
   * A film's words for a game's log (vmcore.VlogFilm; cc-ue-core "Battle film title card": the battle and its date, the
   * sides, then who played and when, coming in late). The film sees both armies unmasked (Solitaire), in the player's
   * own view.
   */
  static java.util.Properties filmWords(java.io.File vlog) {
    final java.util.Properties p = new java.util.Properties();
    p.setProperty("side", "Solitaire");
    p.setProperty("mark", "w200");
    p.setProperty("title", "Waterloo, 18 June 1815");
    p.setProperty("opening.1", "T|Waterloo, 18 June 1815");
    p.setProperty("opening.2", "D|French v Allies");
    final java.util.regex.Matcher m = java.util.regex.Pattern.compile("W200-(.+)Vs(.+)-(\\d\\d)(\\d\\d)(\\d\\d)\\d\\d+\\.vlog").matcher(vlog.getName());
    if (m.matches()) {
      final String[] months = {"January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"};
      final int mo = Integer.parseInt(m.group(4));
      final String who = m.group(1).equals(m.group(2)) ? m.group(1) + " (both sides)" : m.group(1) + " (French) v " + m.group(2) + " (Allies)";
      p.setProperty("opening.3", "G||late");
      p.setProperty("opening.4", "S|" + who + ", " + Integer.parseInt(m.group(5)) + " " + (mo >= 1 && mo <= 12 ? months[mo - 1] : "") + " 20" + m.group(3) + "|late");
    }
    p.setProperty("result.1", "H|Waterloo, 18 June 1815");
    p.setProperty("resultProperty", "Result");
    p.setProperty("unfinished", "The game was left before its end");
    p.setProperty("credits.1", "H|Waterloo 200");
    p.setProperty("credits.2", "B|Designed by Emanuele Santandrea, published by Vento Nuovo Games");
    p.setProperty("credits.3", "G|");
    p.setProperty("credits.4", "S|Module by Mark Benson");
    p.setProperty("sound.move", "sounds/place.wav");
    p.setProperty("pref." + View.PVIEW, View.VIEWS[View.mode()]);
    p.setProperty("pref." + View.PCB, String.valueOf(View.colourBlind()));
    return p;
  }

  /** The two players for a log's name: the French player, then the Allied (one name twice when one plays both). */
  static String[] players() {
    String fr = null, al = null;
    final PlayerRoster r = GameModule.getGameModule().getPlayerRoster();
    if (r != null) {
      for (PlayerRoster.PlayerInfo p : r.getPlayers()) {
        final String side = p.getSide();
        if ("French".equals(side)) fr = p.playerName;
        else if ("Solitaire".equals(side)) { fr = p.playerName; al = p.playerName; }
        else if (side != null && !side.isEmpty() && al == null) al = p.playerName;
      }
    }
    return new String[] {fr, al};
  }

  private JPopupMenu menu() {
    final JPopupMenu m = new JPopupMenu();
    final String phase = Game.prop("Phase");
    final JMenuItem nx = new JMenuItem(Tr.t("menu.next"));
    nx.addActionListener(e -> Ops.tell(Tr.t("guide.next", Guide.next())));
    m.add(nx);
    final JMenuItem tu = new JMenuItem(Tr.t("menu.tutorial"));
    tu.addActionListener(e -> Guide.open());
    m.add(tu);
    m.addSeparator();
    if (!"true".equals(Game.prop("Deployed"))) item(m, Tr.t("menu.deploy"), "deploy");
    item(m, Tr.t("menu.tactical"), "impulse", "Tactical");
    item(m, Tr.t("menu.strategicMove"), "impulse", "Strategic");
    item(m, Tr.t("menu.strategicReinf"), "impulse", "Reinforcements");
    item(m, Tr.t("menu.pass"), "impulse", "Pass");
    m.addSeparator();
    final JMenuItem b = new JMenuItem(Tr.t("menu.battle"));
    b.addActionListener(e -> battleDialog());
    m.add(b);
    final JMenuItem cc = new JMenuItem(Tr.t("menu.chemin"));
    cc.addActionListener(e -> cheminDialog());
    m.add(cc);
    item(m, Tr.t("menu.endImpulse"), "endImpulse");
    m.addSeparator();
    final JMenuItem r = new JMenuItem(Tr.t("menu.reorganize"));
    r.addActionListener(e -> reorganizeDialog());
    m.add(r);
    item(m, Tr.t("menu.endTurn"), "endTurn");
    m.addSeparator();
    m.add(Bot.menu());
    m.addSeparator();
    final JMenuItem s = new JMenuItem(Tr.t("menu.situation"));
    s.addActionListener(e -> Ops.tell(situation()));
    m.add(s);
    final JMenuItem l = new JMenuItem(Tr.t("menu.isolated"));
    l.addActionListener(e -> Ops.tell(isolatedReport(mySide())));
    m.add(l);
    final JMenuItem c = new JMenuItem(Tr.t("menu.control"));
    c.addActionListener(e -> controlDialog());
    m.add(c);
    final javax.swing.JMenu v = new javax.swing.JMenu(Tr.t("menu.view"));
    final javax.swing.ButtonGroup vg = new javax.swing.ButtonGroup();
    for (String name : View.VIEWS) {
      final javax.swing.JRadioButtonMenuItem rv = new javax.swing.JRadioButtonMenuItem(name, name.equals(View.VIEWS[View.mode()]));
      rv.addActionListener(e -> View.set(View.PVIEW, name));
      vg.add(rv);
      v.add(rv);
    }
    v.addSeparator();
    final javax.swing.ButtonGroup sg = new javax.swing.ButtonGroup();
    for (int i = 0; i < View.SIDES.length; i++) {
      final String name = View.SIDES[i];
      final javax.swing.JRadioButtonMenuItem rs = new javax.swing.JRadioButtonMenuItem(name, i == View.seenFrom());
      rs.addActionListener(e -> View.set(View.PSIDE, name));
      sg.add(rs);
      v.add(rs);
    }
    v.addSeparator();
    final JMenuItem cu = new JMenuItem(Tr.t("menu.cameraUp"));
    cu.addActionListener(e -> View.setElevation(View.elevation() + 5));
    cu.setEnabled(View.mode() != 0);
    v.add(cu);
    final JMenuItem cd = new JMenuItem(Tr.t("menu.cameraDown"));
    cd.addActionListener(e -> View.setElevation(View.elevation() - 5));
    cd.setEnabled(View.mode() != 0);
    v.add(cd);
    v.addSeparator();
    final javax.swing.JCheckBoxMenuItem vi = new javax.swing.JCheckBoxMenuItem(Tr.t("menu.areaInfo"), View.areaInfo());
    vi.addActionListener(e -> View.set(View.PINFO, vi.isSelected()));
    v.add(vi);
    final javax.swing.JCheckBoxMenuItem vh = new javax.swing.JCheckBoxMenuItem(Tr.t("menu.hints"), Guide.hints());
    vh.addActionListener(e -> View.set(View.PHINTS, vh.isSelected()));
    v.add(vh);
    m.add(v);
    // Accessibility (Mark, 3 Dec 2026): colour-blind friendly colours, the wooden-piece sounds
    final javax.swing.JMenu ac = new javax.swing.JMenu(Tr.t("menu.access"));
    final javax.swing.JCheckBoxMenuItem cb = new javax.swing.JCheckBoxMenuItem(
        Tr.t("menu.colourBlind"), View.colourBlind());
    cb.addActionListener(e -> View.set(View.PCB, cb.isSelected()));
    ac.add(cb);
    final javax.swing.JCheckBoxMenuItem so = new javax.swing.JCheckBoxMenuItem(Tr.t("menu.sounds"), Sounds.on());
    so.addActionListener(e -> View.set(View.PSOUND, so.isSelected()));
    ac.add(so);
    m.add(ac);
    final JMenuItem in = new JMenuItem(Tr.t("menu.welcome"));
    in.addActionListener(e -> Intro.open());
    m.insert(in, 2);
    final JMenuItem o = new JMenuItem(Tr.t("menu.options"));
    o.addActionListener(e -> optionsDialog());
    m.add(o);
    m.addSeparator();
    // a video of a game from its log (C&C UE standard; Mark, 3 Dec 2026: "add UE logfile an video functions")
    final JMenuItem fv = new JMenuItem(Tr.t("menu.film"));
    fv.addActionListener(e -> vmcore.FilmMaker.open());
    m.add(fv);
    // where the chat sits, also here (the chat's heading has the same choice)
    m.add(vmcore.ChatPlace.submenu());
    if ("Over".equals(phase)) m.insert(new JLabel("<html><body style='width:300px'>" + Tr.t("guide.over", Game.prop("Result").replaceAll("\\.+$", "")) + "</body></html>"), 0);
    return m;
  }

  private void item(JPopupMenu m, String text, String action, String... args) {
    final JMenuItem i = new JMenuItem(text);
    i.addActionListener(e -> { GameModule.getGameModule().sendAndLog(act(action, args)); Guide.hint(); });
    m.add(i);
  }

  /** The player's side: French, Allies, British, Prussian, Solitaire, or "" for an observer. */
  static String mySide() {
    if (Bot.acting != null) return "Solitaire";             // the bot acts for its side, whoever runs it
    final String s = PlayerRoster.getMySide();
    return s == null ? "" : s;
  }

  /** French or Allies for a player side. */
  static String sideOf(String playerSide) { return "French".equals(playerSide) ? "French" : "Allies"; }

  static String other(String side) { return "French".equals(side) ? "Allies" : "French"; }

  /** A line of dialog text that wraps at 320 pixels, never cut off (the review, 4 Dec 2026). */
  static String html(String t) {
    return "<html><body style='width:320px'>" + t.replace("&", "&amp;").replace("<", "&lt;").replace("\n", "<br>") + "</body></html>";
  }

  /**
   * As check, but the player told in the bar reads mine (it may name his own concealed block), while the shared log
   * reads msg (Mark, 4 Dec 2026: "Drouot is revealed": the message did not say which Leader).
   */
  static Command check(String rule, String msg, String mine) {
    FIRED.add(mine.substring(0, 1).toUpperCase() + mine.substring(1) + " (" + rule + ")");
    if (dry) return new NullCommand();
    return Ops.log("Rules check (" + rule + "): " + msg);
  }

  static Command check(String rule, String msg) {
    FIRED.add(msg.substring(0, 1).toUpperCase() + msg.substring(1) + " (" + rule + ")");
    if (dry) return new NullCommand();                             // a trial move (judge): nothing logged
    return Ops.log("Rules check (" + rule + "): " + msg);
  }

  // ------------------------------------------------------------------ the rules-enforced mode

  /** The rules checks made by the action under way (each also a "Rules check" line in the log). */
  static final List<String> FIRED = new ArrayList<>();
  /** True while {@link #judge} tries a move: the checks are collected, never logged. */
  private static boolean dry;

  /** True unless the game is in free play (Mode: the players' choice at setup; Mark, 2 Dec 2026). */
  public static boolean enforced() { return !"Free".equals(Game.prop("Mode")); }

  /**
   * Rules enforced: an action that broke a rule (one or more rules checks) is taken back here and not sent; the
   * reason goes to the prompt bar and to this player's chat. In free play the action stands, with its checks logged.
   */
  static Command vet(Command c) {
    if (!enforced() || FIRED.isEmpty() || c == null) return c;
    final List<String> why = new ArrayList<>(FIRED);
    FIRED.clear();
    Steps.refused();
    final Command undo = c.getUndoCommand();
    if (undo != null) undo.execute();
    final String msg = String.join("; ", why) + ".";
    Ops.tell(Tr.t("tell.notAllowed", msg));
    Bot.refused(msg);
    Bar.refused(msg);
    if (Game.main() != null) Game.main().repaint();
    return new NullCommand();
  }

  /** Whether this Faction's Strategic Leader is in his General HQ Area, free of enemy units (5.0). */
  static boolean canReinforceFaction(String f) {
    final Game.Block sl = Game.leader(f);
    final Data.Area hq = Data.AREAS.get(HQ.get(f));
    return sl != null && sl.onMap() && hq.equals(sl.area()) && !Game.enemyIn(hq, sl.faction(), Game.byArea());
  }

  /** Whether a side may call Reinforcements now: its Strategic Leader in his General HQ Area, free of enemy (5.0). */
  static boolean canReinforce(String side) {
    for (String f : factions(side)) {
      if ("Prussian".equals(f)) continue;
      final Game.Block sl = Game.leader(f);
      final Data.Area hq = Data.AREAS.get(HQ.get(f));
      // nothing to draw from an empty Reserve Pool (5.0; the review, 4 Dec 2026)
      if (sl != null && hq.equals(sl.area()) && !Game.enemyIn(hq, sl.faction(), Game.byArea()) && !Ops.inPool(f).isEmpty()) return true;
    }
    return false;
  }

  /**
   * Whether a Reinforcement this side could draw now has a place: a free icon of its Corps colour and type in an Area
   * its Faction controls, with room (5.0), judged as the placement itself is. With none, every unit drawn goes straight
   * back to the Reserve Pool and the Initiative Disc is spent for nothing (6.1 B; the review).
   */
  static boolean reinforcementHasPlace(String side) {
    final Engine e = instance();
    if (e == null) return true;
    final List<String> saved = new ArrayList<>(FIRED);
    final boolean was = dry;
    dry = true;
    try {
      for (String f : factions(side)) {
        if (!canReinforceFaction(f)) continue;
        if ("Prussian".equals(f)) { if (!Ops.inPool(f).isEmpty()) return true; continue; }   // their Black Area (5.0)
        for (Game.Block b : Ops.inPool(f)) {
          final Set<String> arriving = new LinkedHashSet<>(Arrays.asList(b.u.id));
          for (Data.Area a : Data.AREAS.values()) {
            if (a.icons(b.u.icon()) == 0) continue;
            FIRED.clear();
            e.arrivalChecks(b, a, arriving);
            if (FIRED.isEmpty()) return true;
          }
        }
      }
      return false;
    }
    finally {
      dry = was;
      FIRED.clear();
      FIRED.addAll(saved);
    }
  }

  // ------------------------------------------------------------------ the entry point (menu and tests)

  /** Does one rules action and returns its Command (already done here, to send to the others). */
  public Command act(String action, String... a) {
    Data.load();
    switch (action) {
    case "view": case "next": case "tutorial": case "options": case "control": case "mode": case "bot":
      return doAct(action, a);
    case "botStep":
      Bot.manual = true;                                      // the tests step the bot themselves
      return Bot.step();
    default:
      FIRED.clear();
      Ops.newAction();
      // the action's Fair Play roll, if it drew at random, goes first and its note into the log (vbase.fair)
      final Command c = Ops.withRolls(vet(doAct(action, a)));
      FIRED.clear();
      return marked(c);
    }
  }

  /** The command, marked with who made it (Undo is offered to that player only; the review, 4 Dec 2026). */
  static Command marked(Command c) {
    if (c == null || c.isNull()) return c;
    final String me = mySide();
    return me.isEmpty() ? c : c.append(Game.set("LastBy", "Solitaire".equals(me) ? me : sideOf(me)));
  }

  Command doAct(String action, String... a) {
    switch (action) {
    case "mode": return mode(a[0]);
    case "deploy": return deploy();
    case "impulse": return startImpulse(a[0]);
    case "battle": return battle(Data.AREAS.get(a[0]), a.length > 1 && !a[1].isEmpty() ? Arrays.asList(a[1].split(",")) : new ArrayList<>());
    case "showdown": return battleStaged(Data.AREAS.get(a[0]), a.length > 1 && !a[1].isEmpty() ? Arrays.asList(a[1].split(",")) : new ArrayList<>());
    case "losses": return battleLosses(a.length > 0 ? (a[0].isEmpty() ? new ArrayList<>() : Arrays.asList(a[0].split(","))) : null);
    case "endBattle": return endBattle();
    case "reset": return resetImpulse();
    case "resetPhase": return reset(true);
    case "deactivate": return takeBackActivation(a[0]);
    case "startMovement": {
      if (!inActivation()) return check("6.2.2", "the Movement Phase starts once, after the Activation Phase of a Tactical Action.");
      return beginMovement();
    }
    case "battleRevealing": return battleRevealing(Data.AREAS.get(a[0]), a[1].isEmpty() ? new ArrayList<>() : Arrays.asList(a[1].split(",")),
                                                   a[2].isEmpty() ? new ArrayList<>() : Arrays.asList(a[2].split(",")));
    case "chemin":
      // by the menu: only as the answer to a Battle the French have declared there (6.2.3.1.2; the review)
      if (!Game.prop("CheminAsk").startsWith(a[0] + "|")) {
        return check("6.2.3.1.2", "the Chemin Creux reserve is called when the French declare a Battle in that Area: the bar"
                                  + " then asks the British.");
      }
      return cheminAnswer(true);
    case "cheminCall": return cheminAnswer(true);
    case "cheminNo": return cheminAnswer(false);
    case "endImpulse": return endImpulse();
    case "makePass": return makePass();
    case "reorganize": return reorganize(a[0], a.length > 1 ? Arrays.asList(a[1].isEmpty() ? new String[0] : a[1].split(",")) : null);
    case "skipReorg": return skipReorganization(a[0]);
    case "bot": return Bot.set(a.length > 0 ? a[0] : "");
    case "endTurn": return endTurn();
    case "doneArriving": return doneArriving(a[0]);
    case "control": return setControl(Data.AREAS.get(a[0]), a[1].charAt(0));
    case "view": View.set(View.PVIEW, a[0]); return new NullCommand();
    case "next": Ops.tell(Tr.t("guide.next", Guide.next())); return new NullCommand();
    case "tutorial": return Guide.step();
    case "options": return options(new LinkedHashSet<>(Arrays.asList(a.length > 0 ? a[0].split(",") : new String[0])));
    default: throw new IllegalArgumentException(action);
    }
  }

  /** Rules enforced or free play, logged (a game may leave the enforced mode at any time; Mark, 2 Dec 2026). */
  Command mode(String m) {
    final String to = "Free".equals(m) ? "Free" : "Enforced";
    if (to.equals(Game.prop("Mode"))) return new NullCommand();
    final String who = mySide().isEmpty() ? "" : mySide() + ": ";
    return Game.set("Mode", to).append(Ops.log(who + ("Free".equals(to)
        ? "the game is in free play: the rules are checked and logged, never enforced."
        : "the rules are enforced: only legal actions are allowed.")));
  }

  // ------------------------------------------------------------------ setup (4.0, 4.1)

  Command deploy() {
    if ("true".equals(Game.prop("Deployed"))) {
      Ops.tell(Tr.t("tell.deployed"));
      return new NullCommand();
    }
    Command c = Ops.log("Setup (rule 4.0): the French and British armies are deployed at random onto the map's icons.");
    for (String fac : new String[] {"French", "British"}) {
      final List<Game.Block> waiting = new ArrayList<>();
      for (Game.Block b : Game.blocks()) if (b.u.faction.equals(fac) && !b.onMap()) waiting.add(b);
      int placed = 0;
      for (Data.Area a : Data.AREAS.values()) {
        for (String icon : a.icons) {
          final List<Game.Block> fit = new ArrayList<>();
          for (Game.Block b : waiting) if (b.u.icon().equals(icon)) fit.add(b);
          final Game.Block pick = Ops.random("Setup (4.0): the French and British armies deployed at random", fit);
          if (pick == null) continue;
          waiting.remove(pick);
          c = c.append(Ops.setStep(pick, 0)).append(Ops.conceal(pick)).append(Ops.place(pick, a, 0));
          placed++;
        }
      }
      for (Game.Block b : waiting) c = c.append(Ops.toPool(b));
      c = c.append(Ops.log(placed + " " + fac + " units deployed, " + waiting.size() + " to the " + fac + " Reserve Pool."));
    }
    c = c.append(Game.set("Deployed", "true")).append(Game.set("Phase", "Impulse")).append(Game.set("Turn", "1"))
         .append(Game.set("Initiative", "French"));
    c = c.append(Ops.log("Turn 1 (11:00 to 13:00): the French hold the Initiative Disc and play the first Impulse."));
    return c;
  }

  // ------------------------------------------------------------------ Impulses (6.0 to 6.3)

  /** The side due to play the next Impulse: the one with the Initiative first in a turn, then alternately. */
  static String nextSide() {
    final String last = Game.prop("ImpulseSide");
    return last.isEmpty() ? Game.prop("Initiative") : other(last);
  }

  static int sv(String faction) { return Game.sv(Game.leader(faction)); }

  static List<String> factions(String side) {
    return "French".equals(side) ? Arrays.asList("French") : Arrays.asList("British", "Prussian");
  }

  Command startImpulse(String type) {
    Command c = new NullCommand();
    if (!"None".equals(Game.prop("Impulse")) && !Game.prop("Impulse").isEmpty()) {
      // rules enforced: an Impulse under way is ended by End the Impulse, never by starting the next one from the menu
      // (the review, 4 Dec 2026: menu > Pass in the middle of a French Tactical Action ended it and began an Allied Pass)
      if (enforced() && !Bot.plays(Game.prop("ImpulseSide"))) {
        return check("6.0", "the " + Game.prop("ImpulseSide") + " Impulse is still under way: End the Impulse first.");
      }
      c = c.append(endImpulse());
    }
    if ("Over".equals(Game.prop("Phase"))) return c.append(check("2.0", "the game is over (" + Game.prop("Result") + ")."));
    final String side = nextSide();
    final String me = mySide();
    if (!me.isEmpty() && !"Solitaire".equals(me) && !sideOf(me).equals(side)) {
      c = c.append(check("6.0", "it is the " + side + " Impulse, but a " + me + " player started it."));
    }
    if ("Reorganization".equals(Game.prop("Phase"))) {
      c = c.append(check("6.0", "after two consecutive passes the turn goes to the Reorganization Phase; end the turn first."));
    }
    final String turn = Game.prop("Turn");
    final String what;
    switch (type) {
    case "Tactical": what = "a Tactical Action: activate Tactical Leaders, then move, then fight (6.2)"; break;
    case "Strategic": what = "a Strategic Action, playing the Initiative Disc to move units (6.1 A)"; break;
    case "Reinforcements": what = "a Strategic Action, playing the Initiative Disc to call Reinforcements (6.1 B)"; break;
    default: what = "a Pass: one unit may move, without engaging (6.3)"; break;
    }
    c = c.append(Ops.log("Turn " + turn + ": the " + side + " play " + what + "."));
    if (("Strategic".equals(type) || "Reinforcements".equals(type)) && !side.equals(Game.prop("Initiative"))) {
      c = c.append(check("6.1", "only the Side holding the Initiative Disc may play a Strategic Action; the "
                                + Game.prop("Initiative") + " hold it."));
    }
    c = c.append(Game.set("ImpulseSide", side)).append(Game.set("Impulse", type))
         .append(Game.set("Phase", "Impulse"))
         .append(Game.set("ContestedStart", Game.contestedNow())).append(Game.set("ControlStart", Game.prop("Control"))).append(Game.set("ControlMove", Game.prop("Control"))).append(Game.set("ControlBy", "")).append(Game.set("CheminDone", "")).append(Game.set("CheminAsk", ""))
         .append(Game.set("Activated", "")).append(Game.set("ActivatedArt", "")).append(Game.set("Moved", ""))
         .append(Game.set("Battles", "")).append(Game.set("Moving", ""));
    if ("Reinforcements".equals(type)) {
      // each Faction whose Strategic Leader is in his General HQ Area calls its own (5.0); if none can, the check says so
      boolean any = false;
      for (String f : factions(side)) if (canReinforceFaction(f)) { c = c.append(reinforce(f, "6.1 B")); any = true; }
      if (!any) for (String f : factions(side)) c = c.append(reinforce(f, "6.1 B"));
    }
    return c;
  }

  /** The Area each block moved this Impulse started from. */
  static java.util.Map<String, String> moved() {
    final java.util.Map<String, String> m = new LinkedHashMap<>();
    for (String t : Game.prop("Moved").split(",")) {
      final int i = t.indexOf(':');
      if (i > 0) { final String v = t.substring(i + 1); final int k = v.indexOf(';'); m.put(t.substring(0, i), k < 0 ? v : v.substring(0, k)); }
    }
    return m;
  }

  /**
   * The MP each block has spent on its moves so far this Impulse, move after move (Mark, 4 Dec 2026: "crazy ability
   * to move and keep moving as long as within full-MP range of the origin. Decrement available moves left").
   */
  static java.util.Map<String, Integer> spent() {
    final java.util.Map<String, Integer> m = new LinkedHashMap<>();
    for (String t : Game.prop("Moved").split(",")) {
      final int i = t.indexOf(':'), k = t.indexOf(';');
      if (i > 0 && k > i) { try { m.put(t.substring(0, i), Integer.parseInt(t.substring(k + 1))); } catch (NumberFormatException e) { /* none */ } }
    }
    return m;
  }

  /** MP spent in the moves being checked now, to be saved with them (setMoved). */
  private static final java.util.Map<String, Integer> SPENT = new LinkedHashMap<>();

  static Command setMoved(java.util.Map<String, String> m) {
    final List<String> l = new ArrayList<>();
    final java.util.Map<String, Integer> sp = spent();
    sp.putAll(SPENT);
    SPENT.clear();
    for (java.util.Map.Entry<String, String> e : m.entrySet()) {
      final Integer n = sp.get(e.getKey());
      l.add(e.getKey() + ":" + e.getValue() + (n == null || n == 0 ? "" : ";" + n));
    }
    return Game.set("Moved", l);
  }

  /** Newly contested Areas this Impulse: new engagements (6.2.3). */
  static Set<String> newEngagements() {
    final Set<String> s = Game.contestedNow();
    s.removeAll(Game.setProp("ContestedStart"));
    return s;
  }

  /** The new engagements with this block in that Area (where: the blocks without it). */
  static Set<String> engagementsWith(Game.Block b, Data.Area to, java.util.Map<String, List<Game.Block>> where) {
    final java.util.Map<String, List<Game.Block>> after = new java.util.HashMap<>();
    for (java.util.Map.Entry<String, List<Game.Block>> e : where.entrySet()) after.put(e.getKey(), new ArrayList<>(e.getValue()));
    after.computeIfAbsent(to.id, k -> new ArrayList<>()).add(b);
    final Set<String> s = new java.util.LinkedHashSet<>();
    for (Data.Area a : Data.AREAS.values()) if (Game.contested(a, after)) s.add(a.id);
    s.removeAll(Game.setProp("ContestedStart"));
    return s;
  }

  /**
   * How many Battles the phasing side may resolve this Impulse: one per activated Tactical Leader in a Tactical Action
   * (6.2.3); in a Strategic Action "a maximum of 1 Battle per Faction" (6.1 A), counting the Factions with units on
   * the map (no Prussian Battle before the Prussians arrive).
   */
  static int battleLimit() {
    switch (Game.prop("Impulse")) {
    case "Tactical": return Game.setProp("Activated").size();
    case "Strategic": {
      int n = 0;
      for (String f : factions(Game.prop("ImpulseSide"))) {
        for (Game.Block b : Game.blocks()) if (b.u.faction.equals(f) && b.area() != null) { n++; break; }
      }
      return n;
    }
    default: return 0;
    }
  }

  /**
   * How many new engagements the phasing side may make this Impulse: one per activated Tactical Leader (6.2.3); in a
   * Strategic Action 1 for the whole Side ("without making more than 1 new engagement", 6.1 A; 6.2.3: "1 if he has
   * chosen to play the Initiative Disc").
   */
  static int engagementLimit() {
    switch (Game.prop("Impulse")) {
    case "Tactical": return Game.setProp("Activated").size();
    case "Strategic": return 1;
    default: return 0;
    }
  }

  /** Battles still to fight: the new engagements not yet resolved (mandatory, 6.2.3). */
  static List<String> battlesDue() {
    final List<String> due = new ArrayList<>();
    final Set<String> fought = Game.setProp("Battles");
    for (String id : newEngagements()) if (!fought.contains(id)) due.add(id);
    return due;
  }

  /**
   * Whether this side can play a Tactical Action: a Tactical Leader above Heart Level it could activate, on the map,
   * concealed, not with enemy, not isolated (6.2, 6.2.1).
   */
  static boolean canTactical(String side) {
    final java.util.Map<String, List<Game.Block>> where = Game.byArea();
    final java.util.Map<String, Character> st = Game.stored();
    for (Game.Block b : Game.blocks()) {
      if (!"TL".equals(b.u.type) || !factions(side).contains(b.u.faction) || b.value() == 0) continue;
      final Data.Area a = b.area();
      if (a != null && !Game.enemyIn(a, b.faction(), where) && Game.inLoc(b, where, st)) return true;
    }
    return false;
  }

  /**
   * Whether this Tactical Action may be made a Pass instead (6.3): no Leader above Heart Level activated, no Battle,
   * at most one block moved and no new engagement.
   */
  static boolean canMakePass() {
    if (!"Tactical".equals(Game.prop("Impulse")) || !Game.setProp("Battles").isEmpty()) return false;
    for (String id : Game.setProp("Activated")) { final Game.Block l = Game.byId(id); if (l != null && l.value() > 0) return false; }
    return moved().size() <= 1 && newEngagements().isEmpty() && Game.setProp("ActivatedArt").isEmpty();
  }

  /** The Tactical Action becomes a Pass (6.3): the Leaders revealed are concealed again without loss, then it ends. */
  Command makePass() {
    if (!canMakePass()) return check("6.3", "a Pass moves at most one unit, without engaging, and fights no Battle.");
    Command c = new NullCommand();
    for (String id : Game.setProp("Activated")) {
      final Game.Block l = Game.byId(id);
      if (l != null && l.onMap() && l.revealed()) c = c.append(Ops.conceal(l));
    }
    c = c.append(Game.set("Activated", "")).append(Game.set("Impulse", "Pass"))
         .append(Ops.log("The " + Game.prop("ImpulseSide") + " make this Impulse a Pass (6.3): no Tactical Leader above Heart Level"
                         + " was activated (6.2)."));
    return c.append(endImpulse());
  }

  /** Whether the phasing side's Movement Phase has begun: a unit other than a Leader moved, or Artillery activated. */
  static boolean movementBegun() {
    if ("true".equals(Game.prop("Moving"))) return true;
    if (!Game.setProp("ActivatedArt").isEmpty()) return true;
    for (String id : moved().keySet()) {
      final Game.Block x = Game.byId(id);
      if (x != null && x.side().equals(Game.prop("ImpulseSide")) && !"TL".equals(x.u.type)) return true;
    }
    return false;
  }

  /**
   * The Movement Phase of a Tactical Action begins (6.2.2): by the bar's button, or by itself once every activation
   * is used (Mark, 4 Dec 2026: "don't allow movement of units until leader activation is completed"). 6.2.1 (a Leader
   * above Heart Level, no Leader moved and not revealed) is checked here.
   */
  Command beginMovement() {
    if (!"Tactical".equals(Game.prop("Impulse")) || "true".equals(Game.prop("Moving"))) return new NullCommand();
    return Game.set("Moving", "true").append(Game.set("ControlMove", Game.prop("Control"))).append(heartCheck())
               .append(Ops.log("The " + Game.prop("ImpulseSide") + " begin the Movement Phase (6.2.2): "
                               + String.join(", ", activatedNames()) + " activated."));
  }

  private static List<String> activatedNames() {
    final List<String> out = new ArrayList<>();
    for (String id : Game.setProp("Activated")) { final Game.Block l = Game.byId(id); if (l != null) out.add(l.u.name); }
    if (out.isEmpty()) out.add("no Tactical Leader");
    return out;
  }

  /** A unit moved or Artillery revealed in the Activation Phase: refused (rules enforced, a player) or the Movement Phase begins. */
  private Command movementNeeded(String what) {
    if (movementBegun()) return new NullCommand();
    if (enforced() && Bot.acting == null) {
      return check("6.2.1", "the Activation Phase comes first: " + what + " once it is over. Activate your Tactical Leaders, then"
                            + " press Start the Movement Phase (it starts by itself when every activation is used).");
    }
    return beginMovement();
  }

  /**
   * Whether this Leader's activation may be taken back now, on its own: he is activated in his side's Tactical Action and
   * nothing has happened since that hangs on it (no unit moved, no Artillery revealed, no Battle). Mark, 6 Dec 2026: "a
   * leader's activation can be taken back immediately, and not require restarting the entire impulse".
   */
  static boolean canTakeBackActivation(Game.Block l) {
    if (l == null || !"TL".equals(l.u.type) || !l.revealed() || !Game.setProp("Activated").contains(l.u.id)) return false;
    if (!"Tactical".equals(Game.prop("Impulse")) || !"Impulse".equals(Game.prop("Phase"))) return false;
    if (!Game.prop("BattleOn").isEmpty() || !Game.setProp("Battles").isEmpty() || !Game.setProp("ActivatedArt").isEmpty()) return false;
    for (String id : moved().keySet()) {
      final Game.Block x = Game.byId(id);
      if (x != null && x.side().equals(Game.prop("ImpulseSide")) && !"TL".equals(x.u.type)) return false;
    }
    return true;
  }

  /** The activation taken back: the Leader concealed again and no longer activated; the Activation Phase again (6.2.1). */
  Command takeBackActivation(String id) {
    final Game.Block l = Game.byId(id);
    if (!canTakeBackActivation(l)) {
      return check("6.2.1", "an activation is taken back only before any unit moves, Artillery is revealed or a Battle is fought.");
    }
    final Set<String> act = Game.setProp("Activated");
    act.remove(id);
    Command c = Ops.conceal(l).append(Game.set("Activated", act)).append(Game.set("Moving", ""));
    final Data.Area from = Data.AREAS.get(moved().getOrDefault(id, l.area() == null ? "" : l.area().id));
    return c.append(Ops.log(l.u.name + "'s activation is taken back: he is concealed again"
                            + (from != null && !from.equals(l.area()) ? " (he may move back to " + from.title + ")" : "") + "."));
  }

  /** Whether the phasing side is in the Activation Phase of a Tactical Action, with the Movement Phase still to start. */
  static boolean inActivation() {
    return "Tactical".equals(Game.prop("Impulse")) && "Impulse".equals(Game.prop("Phase")) && !movementBegun()
           && Game.prop("BattleOn").isEmpty() && Game.setProp("Battles").isEmpty();
  }

  /**
   * The new engagements where the phasing side has no Combat Unit (Infantry or Cavalry): Support Units "can never
   * attack (but can defend) without a CU" (3.4). Titles.
   */
  static List<String> engagedWithoutCombatUnit() {
    final List<String> out = new ArrayList<>();
    final String side = Game.prop("ImpulseSide");
    final java.util.Map<String, List<Game.Block>> where = Game.byArea();
    for (String id : newEngagements()) {
      boolean cu = false;
      for (Game.Block x : where.getOrDefault(id, new ArrayList<>())) if (x.side().equals(side) && x.u.combat()) cu = true;
      if (!cu) out.add(Data.AREAS.get(id).title);
    }
    return out;
  }

  /**
   * Whether End the Impulse would be refused because this Tactical Action has no activated Leader above Heart Level and
   * no Battle (6.2): the bar then leaves the button out and offers the ways on instead.
   */
  static boolean needsLeader() {
    if (!enforced() || !"Tactical".equals(Game.prop("Impulse")) || !Game.setProp("Battles").isEmpty()) return false;
    return !aboveHeart(Game.setProp("Activated"));
  }

  /** Battles left this Impulse. */
  static int battlesLeft() { return Math.max(0, battleLimit() - Game.setProp("Battles").size()); }

  Command endImpulse() {
    final String type = Game.prop("Impulse");
    if (type.isEmpty() || "None".equals(type)) return new NullCommand();
    final String side = Game.prop("ImpulseSide");
    Command c = new NullCommand();
    if (!Game.prop("BattleOn").isEmpty()) return check("6.2.3", "the Battle in progress must be finished before the Impulse ends.");
    if (!Game.prop("CheminAsk").isEmpty()) return check("6.2.3.1.2", "the British have not yet answered about the Chemin Creux reserve.");
    // Support Units engaged alone cannot attack (3.4), so their mandatory Battle could never be fought: refused while
    // the moves can still be put right (the review, 4 Dec 2026)
    if (Game.setProp("Battles").isEmpty() && !engagedWithoutCombatUnit().isEmpty() && enforced()) {
      return check("3.4", "Leaders and Artillery can never attack without a Combat Unit, and "
                          + String.join(", ", engagedWithoutCombatUnit()) + " holds none of yours: move one in, or move them"
                          + " back (or take the Impulse back).");
    }
    final java.util.Map<String, List<Game.Block>> where = Game.byArea();
    // mandatory battles (6.2.3)
    final Set<String> fought = Game.setProp("Battles");
    for (String id : newEngagements()) {
      if (!fought.contains(id)) {
        c = c.append(check("6.2.3", "a Battle is mandatory in the newly contested " + Data.AREAS.get(id).title
                                    + ", and none was resolved there."));
      }
    }
    // a Tactical Action needs a Tactical Leader with a Tactical Value above 0 (6.2)
    if ("Tactical".equals(type)) {
      boolean ok = false;
      for (String id : Game.setProp("Activated")) { final Game.Block l = Game.byId(id); if (l != null && l.value() > 0) ok = true; }
      // logged, never refused: by now nothing can put it right (Mark's game, 4 Dec 2026: End the Impulse refused for
      // good after two Heart Level Leaders had moved and fought). It is enforced when the Movement Phase begins.
      // With no Battle fought, the Impulse may not end as a Tactical Action: a Tactical Action without such a Leader
      // is no Tactical Action (6.2), and ending it would quietly undo the other side's Pass (6.0; the review, 4 Dec
      // 2026). The bar then offers to make it a Pass, or to take it back.
      if (!ok && Game.setProp("Battles").isEmpty() && enforced()) {
        return check("6.2", "a Tactical Action needs at least one activated Tactical Leader above Heart Level: activate"
                            + " one, " + (canMakePass() ? "or make this Impulse a Pass." : "or take your moves back (Back to the start of this Impulse)."));
      }
      if (!ok) c = c.append(note("6.2.1", "a Tactical Action needs at least one activated Tactical Leader above Heart Level."));
    }
    // stacking at the end of movement (1.3, 6.2.2: "Units can overstack during movement, but not at the end"). With a
    // Battle fought, the Movement Phase ended at the first Battle and was checked there (battle()); nothing can be
    // moved now to put it right, so it is not checked again (Mark's game, 3 Dec 2026: a stop at the end of the
    // Impulse that nothing could clear)
    if (Game.setProp("Battles").isEmpty()) c = c.append(stackingChecks(where));   // logged only (see stackingChecks)
    // Deactivation Phase (6.2.4): Tactical Leaders reduced (not at Heart Level) and concealed, Artillery concealed
    for (String id : Game.setProp("Activated")) {
      final Game.Block l = Game.byId(id);
      if (l == null || !l.onMap()) continue;
      if (l.u.heartOrPawn[l.step()]) c = c.append(Ops.conceal(l)).append(Ops.log("Deactivation: " + l.u.name
                                                                     + " is at Heart Level, so is concealed without loss (3.9.3)."));
      else c = c.append(Ops.setStep(l, l.step() + 1)).append(Ops.conceal(l))
                .append(Ops.log("Deactivation: " + l.u.name + " loses a step and is concealed (6.2.4)."));
    }
    for (String id : Game.setProp("ActivatedArt")) {
      final Game.Block g = Game.byId(id);
      if (g != null && g.onMap() && g.revealed() && !Game.contested(g.area(), where)) {
        c = c.append(Ops.conceal(g)).append(Ops.log("Deactivation: " + g.u.name + " is concealed (6.2.4)."));
      }
    }
    c = c.append(returnArrivals());
    // the Initiative Disc changes hands after a Strategic Action (6.1)
    if ("Strategic".equals(type) || "Reinforcements".equals(type)) c = c.append(passDisc(other(side)));
    final int passes = "Pass".equals(type) ? Game.intProp("Passes", 0) + 1 : 0;
    c = c.append(Game.set("Passes", String.valueOf(passes)))
         .append(Game.set("Impulse", "None")).append(Game.set("Activated", "")).append(Game.set("ActivatedArt", ""))
         .append(Game.set("Moved", "")).append(Game.set("Battles", ""));
    c = c.append(Ops.log("End of the " + side + " Impulse."));
    // the Combat Phase ends with the Impulse (6.0): it is not left standing until the next Impulse starts
    if ("Combat".equals(Game.prop("Phase"))) c = c.append(Game.set("Phase", "Impulse"));
    if (passes >= 2) {
      final String first = other(Game.prop("Initiative"));
      c = c.append(Game.set("Phase", "Reorganization"))
           .append(Ops.log("Two consecutive passes: the Reorganization Phase (6.4). The " + first
                           + ", without the Initiative Disc, reorganize first; then end the turn."));
    }
    return c.append(victory());
  }

  /**
   * Stacking at the end of movement, logged but never refused: moves are checked one by one (movementChecks), so this
   * finds only what free play, a hand placement or an older saved game left; refusing here would leave a game with
   * nothing able to put it right (Mark, 3 and 4 Dec 2026).
   */
  Command stackingChecks(java.util.Map<String, List<Game.Block>> where) {
    Command c = new NullCommand();
    for (String[] o : overstacked(where)) c = c.append(note(o[0], o[1]));
    return c;
  }

  /** A rules check that is logged but never refused, even with the rules enforced. */
  static Command note(String rule, String msg) {
    if (dry) return new NullCommand();
    return Ops.log("Rules check (" + rule + "): " + msg);
  }

  /**
   * The Areas breaking the Stacking Limit (1.3: Leaders and Artillery are units too, 3.0) or holding British and
   * Prussians together (2.0), each as {rule, sentence}. Counts only: the names of concealed blocks are private.
   */
  static List<String[]> overstacked(java.util.Map<String, List<Game.Block>> where) {
    final List<String[]> l = new ArrayList<>();
    for (Data.Area a : Data.AREAS.values()) {
      final List<Game.Block> bs = where.getOrDefault(a.id, new ArrayList<>());
      int f = 0, al = 0; boolean br = false, pr = false;
      for (Game.Block b : bs) { if (b.faction() == 'F') f++; else { al++; if (b.faction() == 'B') br = true; else pr = true; } }
      if (!a.black()) {
        if (f > a.stack) l.add(new String[] {"1.3", a.title + " holds " + f + " French units; its Stacking Limit is " + a.stack + " per Side."});
        if (al > a.stack) l.add(new String[] {"1.3", a.title + " holds " + al + " Allied units; its Stacking Limit is " + a.stack + " per Side."});
      }
      if (br && pr) l.add(new String[] {"2.0", "British and Prussian units may not stack together, as they do in " + a.title + "."});
    }
    return l;
  }

  /** For the prompt bar: each Area over its Stacking Limit, as {Area, units, limit} for one Side (1.3). */
  static List<String[]> overLimit(String side) {
    final List<String[]> l = new ArrayList<>();
    final java.util.Map<String, List<Game.Block>> where = Game.byArea();
    for (Data.Area a : Data.AREAS.values()) {
      if (a.black()) continue;
      int n = 0;
      for (Game.Block b : where.getOrDefault(a.id, new ArrayList<>())) if (side.equals(b.side())) n++;
      if (n > a.stack) l.add(new String[] {a.title, String.valueOf(n), String.valueOf(a.stack)});
    }
    return l;
  }

  /** The Initiative Disc's place: the space at its holder's end of the Turn Track (layout.py DISC_AT). */
  static final Point DISC_ALLIES = new Point(125, 1399), DISC_FRENCH = new Point(125, 2147);

  /** Moves the disc to the space at its new holder's end of the Turn Track (Mark, 3 Dec 2026). */
  static Command discTo(GamePiece disc, String to) {
    final VASSAL.build.module.Map m = Game.main();
    if (m == null) return new NullCommand();
    final Point at = "French".equals(to) ? DISC_FRENCH : DISC_ALLIES;
    final GamePiece top = disc.getParent() != null ? disc.getParent() : disc;
    if (disc.getMap() == m && at.equals(top.getPosition())) return new NullCommand();
    return m.placeOrMerge(disc, new Point(at));
  }

  Command passDisc(String to) {
    Command c = Game.set("Initiative", to);
    for (VASSAL.build.module.Map m : VASSAL.build.module.Map.getMapList()) {
      for (GamePiece p : m.getAllPieces()) {
        for (GamePiece q : p instanceof Stack ? ((Stack) p).asList() : Arrays.asList(p)) {
          if ("Disc".equals(q.getProperty("Unit"))) {
            final String shows = String.valueOf(q.getProperty("DiscSide"));
            if (!shows.startsWith("French".equals(to) ? "French" : "Allied")) c = c.append(q.keyEvent(Ops.ctrl(73)));
            c = c.append(discTo(q, to));
          }
        }
      }
    }
    return c.append(Ops.log("The Initiative Disc goes to the " + to + "."));
  }

  // ------------------------------------------------------------------ rules checks on moves (RulesMover) and reveals (Rules)

  /** A block's move, as RulesMover saw it. */
  static final class Move {
    final Game.Block b; final String fromMap; final Data.Area from;
    /** It came from off the board: a hand, a Reserve Pool or a pile beside the board (or another map). */
    final boolean off;
    Move(Game.Block b, String fromMap, Data.Area from, boolean off) { this.b = b; this.fromMap = fromMap; this.from = from; this.off = off; }
  }

  /** Checks and logs the moves just made, and updates Area control. */
  Command moved(List<Move> moves) {
    Data.load();
    Command c = new NullCommand();
    final boolean playing = "true".equals(Game.prop("Deployed"));
    final java.util.Map<String, String> movedFrom = moved();
    final Set<String> arriving = Game.setProp("Arriving");
    boolean changed = false;
    for (Move mv : moves) {
      final Game.Block b = mv.b;
      final Data.Area to = b.area();
      if (to == null) {                                           // not into an Area of the main map
        // a block taken out of an Area by hand and dropped in a gap, on a track or beside the board (the review, 4 Dec
        // 2026): blocks move from Area to Area (1.2, 6.2.2); elimination and the Reserve Pool are the game's to do
        if (playing && mv.from != null && !mv.off) {
          c = c.append(check("1.2", (b.revealed() ? b.u.name : "a " + b.u.faction + " block")
                                    + " was dropped outside the Areas of the map; drop it inside an Area's outline."));
        }
        continue;
      }
      if (mv.off) {                                               // onto the board from beside it
        if (playing) c = c.append(arrivalChecks(b, to, arriving));
        else c = c.append(setupChecks(b, to));
        if (arriving.remove(b.u.id)) changed = true;
        c = c.append(updateControl(b, Arrays.asList(to)));
        continue;
      }
      if (mv.from == null || mv.from.equals(to)) continue;
      if (!playing) { c = c.append(updateControl(b, Arrays.asList(to))); continue; }
      final String startId = movedFrom.getOrDefault(b.u.id, mv.from.id);
      final Data.Area start = Data.AREAS.get(startId);
      if (start.equals(to)) {
        // back to where it started this Impulse: as if it had not moved (its MP are its own again)
        movedFrom.remove(b.u.id);
        SPENT.put(b.u.id, 0);
        c = c.append(controlBack(b));
        continue;
      }
      if ("Tactical".equals(Game.prop("Impulse")) && !"TL".equals(b.u.type)) {
        c = c.append(movementNeeded("units move"));                 // the Movement Phase begins (6.2.2)
      }
      movedFrom.putIfAbsent(b.u.id, startId);
      final int before = mv.from.equals(start) ? 0 : spent().getOrDefault(b.u.id, 0);
      final Game.Path path = movementChecks(b, start, mv.from, before, to, movedFrom);
      if (path != null) SPENT.put(b.u.id, before + path.cost);
      c = c.append(lastChecks);
      c = c.append(updateControl(b, path == null ? Arrays.asList(to) : path.areas));
    }
    if (changed) c = c.append(Game.set("Arriving", arriving));
    if (playing) c = c.append(setMoved(movedFrom));
    return c.append(victory());
  }

  private Command lastChecks = new NullCommand();

  /** The movement rules for one block (1.2 to 1.4, 2.0, 3.7 to 3.9, 6.1 to 6.3). Logs breaches; returns the path used. */
  Game.Path movementChecks(Game.Block b, Data.Area start, Data.Area to, java.util.Map<String, String> movedFrom) {
    return movementChecks(b, start, start, 0, to, movedFrom);
  }

  /**
   * As above, for a move from where the block is now (from), having spent spentBefore MP this Impulse on its moves
   * since it left start: the MP it has left are its allowance less what it has spent (6.2.2), and once it has engaged
   * it must stop (3.8).
   */
  Game.Path movementChecks(Game.Block b, Data.Area start, Data.Area from, int spentBefore, Data.Area to,
                           java.util.Map<String, String> movedFrom) {
    Command c = new NullCommand();
    final String impulse = Game.prop("Impulse");
    final String side = Game.prop("ImpulseSide");
    final String who = b.revealed() ? b.u.name : "a " + b.u.faction + " block";
    final String route = " from " + from.title + " to " + to.title;
    // a Tactical Leader moves only to be activated (3.9.1): refused at the drag when he can no longer be activated, not
    // flagged later (Mark, 4 Dec 2026: Milhaud moved with all 3 French activations used, and the refusal named no one)
    if ("Tactical".equals(impulse) && "TL".equals(b.u.type) && b.side().equals(side) && !Game.setProp("Activated").contains(b.u.id)) {
      int n = 0;
      for (String id : Game.setProp("Activated")) { final Game.Block l = Game.byId(id); if (l != null && l.faction() == b.faction()) n++; }
      // Leaders already moved to be activated, not yet revealed, count too (Mark's game, 4 Dec 2026: Drouot moved with
      // three activated, Milhaud was then revealed as the fourth, and Drouot could neither be revealed nor go on)
      final List<String> going = new ArrayList<>();
      for (Game.Block l : pendingLeaders(side)) if (!l.u.id.equals(b.u.id) && l.faction() == b.faction()) going.add(l.u.name);
      final int sv = sv(b.u.faction);
      final String why = n >= sv ? "the " + b.u.faction + " have already activated " + n + " Tactical Leaders, all their Strategic Value allows (6.2.1)"
          : n + going.size() >= sv ? "the " + b.u.faction + " have activated " + n + " Tactical Leaders and " + String.join(", ", going)
                                     + " moved to be activated: " + (n + going.size()) + ", all their Strategic Value allows (6.2.1)"
          : movementBegun() ? "the Activation Phase is over: units have moved or Artillery has been revealed (6.2.1)" : null;
      if (why != null) {
        c = c.append(check("3.9.1", "a " + b.u.faction + " Tactical Leader may not move" + route + ": Leaders move only to be activated, and " + why + ".",
                           b.u.name + " may not move" + route + ": Leaders move only to be activated, and " + why + "."));
      }
    }
    // the blocks as they were before this move
    final java.util.Map<String, List<Game.Block>> where = Game.byArea();
    for (List<Game.Block> l : where.values()) l.removeIf(x -> x.u.id.equals(b.u.id));
    final java.util.Map<String, List<Game.Block>> before = new java.util.HashMap<>();
    for (java.util.Map.Entry<String, List<Game.Block>> e : where.entrySet()) before.put(e.getKey(), new ArrayList<>(e.getValue()));
    before.computeIfAbsent(start.id, k -> new ArrayList<>()).add(b);
    final java.util.Map<String, Character> st = Game.stored();

    if ("None".equals(impulse) || impulse.isEmpty()) {
      if (!"Reorganization".equals(Game.prop("Phase")) || !"SL".equals(b.u.type)) {
        c = c.append(check("6.0", who + " moved" + route + " outside an Impulse: start one from the Waterloo 200 menu."));
      }
    }
    else if (!b.side().equals(side)) {
      c = c.append(check("2.2", who + " moved" + route + " in the " + side + " Impulse."));
    }
    if ("Combat".equals(Game.prop("Phase"))) {
      c = c.append(check("6.2.3", who + " moved" + route + " after a Battle was resolved this Impulse."));
    }
    // judged where the move started, the blocks as they were (6.4.1: Isolated units cannot move), not where it ended
    if (!Game.inLoc(b, start, before, st)) {
      c = c.append(check("6.4.1", who + " is isolated (no Line of Communication to its Strategic Leader) and may not move."));
    }
    // how many units may move
    int count = 0;
    for (String id : movedFrom.keySet()) { final Game.Block x = Game.byId(id); if (x != null && x.faction() == b.faction()) count++; }
    if ("Strategic".equals(impulse)) {
      // Artillery revealed in a Strategic Action counts as one of the units moved (Mark's ruling, 4 Dec 2026)
      for (String id : Game.setProp("ActivatedArt")) {
        final Game.Block x = Game.byId(id);
        if (x != null && x.faction() == b.faction() && !movedFrom.containsKey(id)) count++;
      }
    }
    boolean boost = false;
    if ("Pass".equals(impulse)) {
      int all = 0;
      for (String id : movedFrom.keySet()) { final Game.Block x = Game.byId(id); if (x != null && x.side().equals(b.side())) all++; }
      if (all > 1) c = c.append(check("6.3", "only one unit may move in a Pass."));
    }
    else if ("Strategic".equals(impulse)) {
      final int sv = sv(b.u.faction);
      if (count > sv) c = c.append(check("6.1", "a Strategic Action moves up to " + sv + " " + b.u.faction
                                                + " units (the Strategic Value)."));
    }
    else if ("Reinforcements".equals(impulse)) {
      c = c.append(check("6.1", "no unit moves in a Strategic Action that calls Reinforcements."));
    }
    else if ("Tactical".equals(impulse) && "TL".equals(b.u.type)) {
      if (Game.setProp("Activated").contains(b.u.id)) {
        c = c.append(check("3.9.1", who + " moved after being activated (revealed): a Leader moves first, then reveals."));
      }
    }
    else if ("Tactical".equals(impulse) && "SL".equals(b.u.type)) {
      c = c.append(check("3.9.4", "a Strategic Leader moves only when activated in the Reorganization Phase."));
    }
    else if ("Tactical".equals(impulse)) {
      Game.Block cmd = null;
      for (String id : Game.setProp("Activated")) {
        final Game.Block l = Game.byId(id);
        if (l == null || l.faction() != b.faction() || !l.u.corps.equals(b.u.corps) || l.area() == null) continue;
        if (Game.reach(l.area(), l.faction(), Game.range(l), before, st).containsKey(start.id)) cmd = l;
      }
      if (cmd == null) {
        c = c.append(check("6.2.2", who + " moved" + route + " but was not in the Tactical Range of an activated Tactical"
                                    + " Leader of its Corps."));
      }
      else boost = true;
    }
    // the cost of the move, from where the block is now
    final java.util.Map<String, List<Game.Block>> now = new java.util.HashMap<>();
    for (java.util.Map.Entry<String, List<Game.Block>> e : where.entrySet()) now.put(e.getKey(), new ArrayList<>(e.getValue()));
    now.computeIfAbsent(from.id, k -> new ArrayList<>()).add(b);
    if (!from.equals(start) && Game.enemyIn(from, b.faction(), now)) {
      c = c.append(check("3.8", who + " engaged the enemy in " + from.title + " this Impulse and had to stop there."));
    }
    final Game.Path path = Game.path(b, from, to, now, st);
    if (path == null) {
      c = c.append(check("1.4, 3.8", who + " has no legal route" + route + "."));
    }
    else {
      int allowance = b.u.mp + (boost ? 1 : 0);
      if (activating(b)) allowance = b.u.mp - 1;                 // 3 MP (4 British), keeping 1 to reveal (3.9.1)
      int cost = path.cost;
      if (b.u.artillery() && Game.setProp("ActivatedArt").contains(b.u.id)) cost += 1;    // revealing (6.2.2)
      if (spentBefore + cost > allowance) {
        c = c.append(check("6.2.2", spentBefore == 0
            ? who + " needs " + cost + " MP" + route + " but has " + allowance + (boost ? " (with Movement Boosting)" : "") + "."
            : who + " needs " + cost + " MP" + route + " but has " + (allowance - spentBefore) + " left (" + allowance
              + (boost ? " with Movement Boosting" : "") + ", " + spentBefore + " already spent this Impulse)."));
      }
      if ("Pass".equals(impulse) && Game.enemyIn(to, b.faction(), before)) {
        c = c.append(check("6.3", "a unit moving in a Pass may not engage."));
      }
    }
    // new engagements against what this Impulse allows (6.2.3)
    if (Game.enemyIn(to, b.faction(), where) && !Game.setProp("ContestedStart").contains(to.id)) {
      final Set<String> ne = engagementsWith(b, to, where);
      final int lim = engagementLimit();
      if (ne.size() > lim) {
        c = c.append(check("6.2.3", "this Impulse allows " + lim + " new engagement" + (lim == 1 ? "" : "s")
                                    + "; there are now " + ne.size() + "."));
      }
    }
    // the Stacking Limit (1.3) at the end of each move: rule 6.2.2 lets units overstack during movement, but not at its
    // end, and once a Battle starts or the Impulse ends nothing may move to put it right. So a move may not leave its
    // Area over the limit: move a unit out first (the same end position, in a different order). Mark, 4 Dec 2026:
    // "still letting me exceed the stacking limit and then challenging me later, causing the game to break"
    if (!to.black()) {
      int n = 1;
      for (Game.Block x : where.getOrDefault(to.id, new ArrayList<>())) if (x.side().equals(b.side())) n++;
      if (n > to.stack) {
        c = c.append(check("1.3", to.title + " would hold " + n + " " + ("French".equals(b.side()) ? "French" : "Allied")
                                  + " units, over its Stacking Limit of " + to.stack + " per Side: move a unit out of it first."));
      }
    }
    // British and Prussian units "may never stack together in the same Area (but may cross that Area without
    // stopping)" (2.0): refused at the move, not noted later when nothing can move (the review, 4 Dec 2026)
    if (b.allied()) {
      for (Game.Block x : where.getOrDefault(to.id, new ArrayList<>())) {
        if (x.allied() && x.faction() != b.faction()) {
          c = c.append(check("2.0", "British and Prussian units may never stop in the same Area: " + to.title + " holds "
                                    + ("P".equals(String.valueOf(x.faction())) ? "Prussian" : "British") + " units."));
          break;
        }
      }
    }
    lastChecks = c;
    return path;
  }

  // ------------------------------------------------------------------ trial moves: the places lit for a picked block

  /**
   * What the rules say of moving a block to an Area now, worked out as the move itself would be checked (nothing
   * changed, nothing logged): allowed or not and why, and, where allowed, the signs for that Area (Mark, 3 Dec 2026:
   * "show the allowed places ... if no battle from the allowed space or no activiation allow (used all MP) show a
   * symbol for those things too").
   */
  static final class Verdict {
    final boolean allowed;
    final List<String> why;
    /** Engaging: the block must stop there (3.8). */
    final boolean stop;
    /** It could take part in no Battle this Impulse from there (6.2.3, 3.9.5.4, 3.10.1, 6.4.1). */
    final boolean noBattle;
    /** It could not then be activated there: no MP left to reveal (3.10.1, 6.2.2), or enemy there (3.9.1). */
    final boolean noActivation;
    Verdict(boolean allowed, List<String> why, boolean stop, boolean noBattle, boolean noActivation) {
      this.allowed = allowed; this.why = why; this.stop = stop; this.noBattle = noBattle; this.noActivation = noActivation;
    }
  }

  /** The rules on moving (or placing) this block into that Area now; see {@link Verdict}. */
  static Verdict judge(Game.Block b, Data.Area to) {
    final Engine e = instance();
    final Data.Area at = b.area();
    if (e == null || to == null || to.equals(at)) return new Verdict(false, new ArrayList<>(), false, false, false);
    final List<String> saved = new ArrayList<>(FIRED);
    final Command keep = e.lastChecks;
    FIRED.clear();
    dry = true;
    try {
      final boolean playing = "true".equals(Game.prop("Deployed"));
      final boolean off = Game.offBoard(b.p.getPosition()) || at == null;
      final java.util.Map<String, List<Game.Block>> where = Game.byArea();
      for (List<Game.Block> l : where.values()) l.removeIf(x -> x.u.id.equals(b.u.id));
      final java.util.Map<String, Character> st = Game.stored();
      int left = 99;
      if (off) {
        if (playing) e.arrivalChecks(b, to, Game.setProp("Arriving"));
        else e.setupChecks(b, to);
      }
      else if (playing) {
        final java.util.Map<String, String> movedFrom = moved();
        final String startId = movedFrom.getOrDefault(b.u.id, at.id);
        movedFrom.putIfAbsent(b.u.id, startId);
        final Data.Area start = Data.AREAS.get(startId);
        if (start.equals(to)) {
          // back to where it started this Impulse: as if it had not moved
          FIRED.clear();
          return new Verdict(true, new ArrayList<>(), false, true, false);
        }
        final int before = at.equals(start) ? 0 : spent().getOrDefault(b.u.id, 0);
        final Game.Path path = e.movementChecks(b, start, at, before, to, movedFrom);
        if (path != null) left = allowance(b, start, where, st) - before - path.cost;
      }
      final List<String> why = new ArrayList<>(FIRED);
      if (!why.isEmpty()) return new Verdict(false, why, false, false, false);
      if (!playing) return new Verdict(true, why, false, false, false);
      // the signs
      final String impulse = Game.prop("Impulse");
      final boolean enemy = Game.enemyIn(to, b.faction(), where);
      final java.util.Map<String, List<Game.Block>> after = new java.util.HashMap<>();
      for (java.util.Map.Entry<String, List<Game.Block>> x : where.entrySet()) after.put(x.getKey(), new ArrayList<>(x.getValue()));
      after.computeIfAbsent(to.id, k -> new ArrayList<>()).add(b);
      final boolean activatedArt = Game.setProp("ActivatedArt").contains(b.u.id);
      boolean noActivation = false;
      if ("Tactical".equals(impulse) && "TL".equals(b.u.type) && !Game.setProp("Activated").contains(b.u.id)) {
        noActivation = enemy;                                     // never revealed with enemy there (3.9.1)
      }
      else if ("Tactical".equals(impulse) && b.u.artillery() && !activatedArt && !off) {
        noActivation = !enemy && left < 1;                        // revealing costs 1 MP (3.10.1)
      }
      boolean battle;
      if (!"Tactical".equals(impulse) && !"Strategic".equals(impulse)) battle = false;
      else if (!isolatedFree(b, to, after, st)) battle = false; // isolated units cannot attack (6.4.1)
      else if (enemy) {
        // a new engagement is a Battle; one already contested only while new Battles remain (6.2.3)
        battle = !Game.setProp("ContestedStart").contains(to.id)
                 || engagementsWith(b, to, where).size() < battleLimit();
      }
      else {
        // support from beside a Battle: an activated Tactical Leader above Heart Level, or activated Artillery above
        // Pawn Level (3.9.5.4, 3.10.1, 3.10.2), with enemy in an adjacent Area
        boolean support = false;
        if ("TL".equals(b.u.type) && b.value() > 0) support = "Tactical".equals(impulse);
        if (b.u.artillery() && b.value() > 0) support = "Tactical".equals(impulse) && (activatedArt || left >= 1);
        boolean near = false;
        for (String id : to.adj) { final Data.Area n = Data.AREAS.get(id); if (n != null && Game.enemyIn(n, b.faction(), where)) near = true; }
        battle = support && near;
      }
      return new Verdict(true, why, enemy, !battle, noActivation);
    }
    finally {
      dry = false;
      FIRED.clear();
      FIRED.addAll(saved);
      e.lastChecks = keep;
    }
  }

  /**
   * True if this Leader moves to be activated: a Tactical Leader in a Tactical Action, a Strategic Leader in the
   * Reorganization Phase. He keeps 1 MP to be revealed (3.9.1). A Leader moved as one unit in a Pass or a Strategic
   * Action is not activated and has his full MP (6.2.2 A, B).
   */
  static boolean activating(Game.Block b) {
    if (!b.u.leader()) return false;
    if ("Reorganization".equals(Game.prop("Phase"))) return true;
    final String imp = Game.prop("Impulse");
    return !"Pass".equals(imp) && !"Strategic".equals(imp);
  }

  /** The MP this block has for its move this Impulse, as {@link #movementChecks} counts them (6.2.2, 3.9.1, 3.9.5.3). */
  private static int allowance(Game.Block b, Data.Area start, java.util.Map<String, List<Game.Block>> where,
                               java.util.Map<String, Character> st) {
    if (activating(b)) return b.u.mp - 1;
    int mp = b.u.mp;
    if ("Tactical".equals(Game.prop("Impulse"))) {
      final java.util.Map<String, List<Game.Block>> before = new java.util.HashMap<>();
      for (java.util.Map.Entry<String, List<Game.Block>> x : where.entrySet()) before.put(x.getKey(), new ArrayList<>(x.getValue()));
      before.computeIfAbsent(start.id, k -> new ArrayList<>()).add(b);
      for (String id : Game.setProp("Activated")) {
        final Game.Block l = Game.byId(id);
        if (l == null || l.faction() != b.faction() || !l.u.corps.equals(b.u.corps) || l.area() == null) continue;
        if (Game.reach(l.area(), l.faction(), Game.range(l), before, st).containsKey(start.id)) return mp + 1;
      }
    }
    return mp;
  }

  /** Not isolated with the block in that Area (6.4.1). */
  private static boolean isolatedFree(Game.Block b, Data.Area to, java.util.Map<String, List<Game.Block>> after,
                                      java.util.Map<String, Character> st) {
    final Game.Block sl = Game.leader(b.u.faction);
    final Data.Area sa = sl == null ? null : ("SL".equals(b.u.type) ? to : sl.area());
    if (sa == null) return false;
    return Game.reach(to, b.faction(), -1, after, st).containsKey(sa.id);
  }

  /** Reinforcements and Prussian arrivals onto the map (5.0, 5.1, 6.1 B, 4.1). */
  Command arrivalChecks(Game.Block b, Data.Area to, Set<String> arriving) {
    Command c = new NullCommand();
    final String who = b.u.name;
    if (!arriving.contains(b.u.id)) {
      if (b.faction() == 'P' && to.black()) return c;            // scheduled arrivals, placed by the rules code
      return check("5.0", "a " + b.u.faction + " block came onto the map in " + to.title + " but is not a Reinforcement.");
    }
    if (b.faction() == 'P') {
      if (!to.black()) c = c.append(check("5.0", "Prussian Reinforcements arrive in their Black Area."));
      return c;
    }
    if (b.u.brunswick() && "INF".equals(b.u.type) && !"13".equals(to.id)) {
      c = c.append(check("4.1", "the Brunswick infantry may enter only in Area 13."));
    }
    final java.util.Map<String, List<Game.Block>> where = Game.byArea();
    for (List<Game.Block> l : where.values()) l.removeIf(x -> x.u.id.equals(b.u.id));
    if (Game.control(to, where, Game.stored()) != b.faction() || Game.enemyIn(to, b.faction(), where)) {
      c = c.append(check("5.0", "Reinforcements enter in an Area the " + b.u.faction + " control, not in " + to.title + "."));
    }
    int same = 1, mine = 1;                                       // the block itself, and those there already
    for (Game.Block x : where.getOrDefault(to.id, new ArrayList<>())) {
      if (x.u.icon().equals(b.u.icon())) same++;
      if (x.side().equals(b.side())) mine++;
    }
    if (same > to.icons(b.u.icon())) {
      c = c.append(check("5.0", to.title + " has no free icon for " + who + " (Corps colour and type must match, 1 unit per icon)."));
    }
    if (mine > to.stack) c = c.append(check("1.3", "Reinforcements may not overstack " + to.title + "."));
    return c;
  }

  /** A block placed by hand before the game starts: on an icon of its own colour and type, 1 unit per icon (4.0). */
  Command setupChecks(Game.Block b, Data.Area to) {
    if (b.faction() == 'P') return new NullCommand();
    int same = 1;
    for (Game.Block x : Game.in(to)) if (!x.u.id.equals(b.u.id) && x.u.icon().equals(b.u.icon())) same++;
    if (to.icons(b.u.icon()) == 0) {
      return check("4.0", "a " + b.u.faction + " block is set up on an icon of its own Corps colour and type; "
                          + to.title + " has none for it.");
    }
    if (same > to.icons(b.u.icon())) {
      return check("4.0", to.title + " has no free icon for this block (1 unit per icon).");
    }
    return new NullCommand();
  }

  /** Units need not stop to take control of an empty Area (1.5); British and Prussians take it from each other (2.0). */
  Command updateControl(Game.Block b, List<Data.Area> path) {
    final java.util.Map<String, List<Game.Block>> where = Game.byArea();
    final java.util.Map<String, Character> st = Game.stored();
    Command c = new NullCommand();
    final String imp = Game.prop("Impulse");
    final boolean inImpulse = !imp.isEmpty() && !"None".equals(imp);
    final Set<String> by = Game.setProp("ControlBy");
    for (Data.Area a : path) {
      if (Game.contested(a, where)) continue;
      boolean others = false;
      for (Game.Block x : where.getOrDefault(a.id, new ArrayList<>())) if (x.faction() != b.faction()) others = true;
      if (others) continue;
      final char was = st.getOrDefault(a.id, a.start);
      if (was != b.faction()) {
        st.put(a.id, b.faction());
        c = c.append(Ops.log(a.title + " is now " + Game.factionName(b.faction()) + " controlled."));
      }
      // which block's move holds an Area taken this Impulse, so that the move taken back gives the Area back
      if (inImpulse && controlAt("ControlStart", a) != b.faction()) by.add(a.id + ":" + b.u.id);
    }
    if (inImpulse) c = c.append(Game.set("ControlBy", by));
    return c.append(Game.set("Control", Game.encodeControl(st)));
  }

  /** Who held the Area as recorded in this property (Control, ControlStart or ControlMove). */
  static char controlAt(String prop, Data.Area a) {
    for (String t : Game.prop(prop).split(",")) {
      final int i = t.indexOf(':');
      if (i > 0 && i + 1 < t.length() && t.substring(0, i).equals(a.id)) return t.charAt(i + 1);
    }
    return a.start;
  }

  /**
   * A block's move taken back (it is where it began the Impulse again): the empty Areas it took on the way go back to
   * whoever held them when the Impulse began, unless another block's move this Impulse holds them too (1.5; seen
   * while recording the testers' video, 6 Dec 2026: the control cube stayed behind).
   */
  Command controlBack(Game.Block b) {
    final Set<String> by = Game.setProp("ControlBy"), mine = new LinkedHashSet<>();
    for (java.util.Iterator<String> it = by.iterator(); it.hasNext();) {
      final String t = it.next();
      final int i = t.indexOf(':');
      if (i > 0 && t.substring(i + 1).equals(b.u.id)) { mine.add(t.substring(0, i)); it.remove(); }
    }
    if (mine.isEmpty()) return new NullCommand();
    final java.util.Map<String, List<Game.Block>> where = Game.byArea();
    final java.util.Map<String, Character> st = Game.stored();
    Command c = new NullCommand();
    for (String id : mine) {
      final Data.Area a = Data.AREAS.get(id);
      if (a == null) continue;
      boolean held = false;
      for (String t : by) if (t.startsWith(id + ":")) held = true;
      // units in the Area decide by themselves; the block itself may still be counted there while its move is handled
      for (Game.Block x : where.getOrDefault(id, new ArrayList<>())) if (x != b && !x.u.id.equals(b.u.id)) held = true;
      final char was = controlAt("ControlStart", a);
      if (held || st.getOrDefault(id, a.start) == was) continue;
      st.put(id, was);
      c = c.append(Ops.log(a.title + " is " + Game.factionName(was) + " controlled again: the move was taken back."));
    }
    return c.append(Game.set("ControlBy", by)).append(Game.set("Control", Game.encodeControl(st)));
  }

  /** After a battle or elimination: Areas held by one faction alone are theirs (1.5). */
  Command syncControl() {
    final java.util.Map<String, List<Game.Block>> where = Game.byArea();
    final java.util.Map<String, Character> st = Game.stored();
    Command c = new NullCommand();
    for (Data.Area a : Data.AREAS.values()) {
      if (Game.contested(a, where)) continue;
      final char now = Game.control(a, where, st);
      if (now != st.getOrDefault(a.id, a.start)) {
        st.put(a.id, now);
        c = c.append(Ops.log(a.title + " is now " + Game.factionName(now) + " controlled."));
      }
    }
    return c.append(Game.set("Control", Game.encodeControl(st)));
  }

  /** A block was just revealed by its owner: activations (3.9.1, 3.10.1, 6.2.1). */
  /** Whether one of these activated Tactical Leaders is above Heart Level (Tactical Value above 0, 6.2.1). */
  static boolean aboveHeart(Set<String> activated) {
    for (String id : activated) { final Game.Block l = Game.byId(id); if (l != null && l.value() > 0) return true; }
    return false;
  }

  /** How many more Tactical Leaders this side may still activate (each Faction up to its Strategic Value, 6.2.1). */
  static int freeActivations(String side, Set<String> activated) {
    int free = 0;
    for (String f : factions(side)) {
      int n = 0;
      for (String id : activated) { final Game.Block l = Game.byId(id); if (l != null && l.u.faction.equals(f)) n++; }
      free += Math.max(0, sv(f) - n);
    }
    return free;
  }

  /**
   * 6.2.1: "at least one of which must have a Tactical Value greater than 0". Checked when the Movement Phase begins
   * (the first unit moved or Artillery activated) and at the first Battle, while another Leader can still be activated.
   */
  /** The side's Tactical Leaders who moved this Impulse to be activated but are not yet revealed (3.9.1). */
  static List<Game.Block> pendingLeaders(String side) {
    final List<Game.Block> out = new ArrayList<>();
    if (!"Tactical".equals(Game.prop("Impulse"))) return out;
    final Set<String> act = Game.setProp("Activated");
    for (String id : moved().keySet()) {
      final Game.Block l = Game.byId(id);
      if (l != null && "TL".equals(l.u.type) && !act.contains(id) && l.side().equals(side) && !l.revealed()) out.add(l);
    }
    return out;
  }

  Command heartCheck() {
    if (!"Tactical".equals(Game.prop("Impulse"))) return new NullCommand();
    Command c = new NullCommand();
    if (!aboveHeart(Game.setProp("Activated"))) {
      c = c.append(check("6.2.1", "a Tactical Action needs at least one activated Tactical Leader above Heart Level: activate"
                                  + " one before moving units or fighting."));
    }
    // a Leader moves as part of activating, then is revealed (3.9.1): one moved but never revealed must be revealed or
    // moved back before the Movement Phase (the review, 4 Dec 2026: Kellermann moved, never activated, lost no step)
    final Set<String> act = Game.setProp("Activated");
    for (String id : moved().keySet()) {
      final Game.Block l = Game.byId(id);
      if (l == null || !"TL".equals(l.u.type) || act.contains(id) || !l.side().equals(Game.prop("ImpulseSide"))) continue;
      final Data.Area from = Data.AREAS.get(moved().get(id));
      final String where = (from == null ? "" : " from " + from.title) + (l.area() == null ? "" : " to " + l.area().title);
      c = c.append(check("3.9.1", "a " + l.u.faction + " Tactical Leader moved" + where + " but was not revealed: reveal him to activate"
                                  + " him, or move him back, before the Movement Phase.",
                         l.u.name + " moved" + where + " but was not revealed: reveal him to activate him, or move him back"
                         + (from == null ? "" : " to " + from.title) + ", before the Movement Phase."));
      break;
    }
    return c;
  }

  Command revealed(Game.Block b) {
    Data.load();
    if (!"true".equals(Game.prop("Deployed")) || !b.onMap()) return new NullCommand();
    Command c = new NullCommand();
    // a Tactical Leader of the side to play revealed before any Impulse is chosen: that is a Tactical Action, the only
    // one that activates Tactical Leaders (3.9.1, 6.2; Mark, 4 Dec 2026: "clicking on a leader should initiate tactical action")
    if ("TL".equals(b.u.type) && ("None".equals(Game.prop("Impulse")) || Game.prop("Impulse").isEmpty())
        && "Impulse".equals(Game.prop("Phase")) && b.side().equals(nextSide())) {
      c = c.append(startImpulse("Tactical"));
    }
    final String impulse = Game.prop("Impulse");
    final java.util.Map<String, List<Game.Block>> where = Game.byArea();
    final Data.Area a = b.area();
    final String start = moved().getOrDefault(b.u.id, a.id);
    final Game.Path p = Game.path(b, Data.AREAS.get(start), a, where, Game.stored());
    final int spent = start.equals(a.id) ? 0 : spent().getOrDefault(b.u.id, p == null ? 0 : p.cost);
    if ("TL".equals(b.u.type)) {
      if (!"Tactical".equals(impulse) || !b.side().equals(Game.prop("ImpulseSide"))) {
        return check("3.9.1", "a Tactical Leader is activated only in the Activation Phase of its side's Tactical Action.");
      }
      final Set<String> act = Game.setProp("Activated");
      act.add(b.u.id);
      int n = 0;
      for (String id : act) { final Game.Block l = Game.byId(id); if (l != null && l.faction() == b.faction()) n++; }
      final int sv = sv(b.u.faction);
      c = c.append(Game.set("Activated", act)).append(Ops.log(b.u.name + " is activated (Tactical Range " + Game.range(b)
                   + (Game.range(b) == 1 ? " Area" : " Areas") + ")."));
      if (n > sv) c = c.append(check("6.2.1", "the " + b.u.faction + " may activate up to " + sv
                                               + " Tactical Leaders (their Strategic Value); this is number " + n + "."));
      else {
        // a Leader moved to be activated but not yet revealed holds his place (3.9.1, 6.2.1): name him (Mark's game,
        // 4 Dec 2026: Drouot)
        final List<Game.Block> going = new ArrayList<>();
        for (Game.Block l : pendingLeaders(b.side())) if (!l.u.id.equals(b.u.id) && l.faction() == b.faction()) going.add(l);
        if (n + going.size() > sv) {
          final Game.Block l = going.get(0);
          final Data.Area from = Data.AREAS.get(moved().get(l.u.id));
          c = c.append(check("6.2.1", "the " + b.u.faction + " may activate up to " + sv + " Tactical Leaders (their Strategic"
                                      + " Value), and " + l.u.name + " has moved to be activated: reveal him, or move him back"
                                      + (from == null ? "" : " to " + from.title) + ", before activating " + b.u.name + "."));
        }
      }
      if (Game.enemyIn(a, b.faction(), where)) c = c.append(check("3.9.1", "a Leader cannot be revealed in an Area with enemy units."));
      if (!Game.inLoc(b, where, Game.stored())) c = c.append(check("6.2.1", b.u.name + " is isolated and may not be activated."));
      if (spent + 1 > b.u.mp) c = c.append(check("3.9.1", b.u.name + " moved " + spent + " MP and revealing costs 1 more: the"
                                                       + " most is " + (b.u.mp - 1) + " MP then the reveal."));
      if ("Combat".equals(Game.prop("Phase"))) c = c.append(check("6.2.1", "Tactical Leaders are activated before movement and combat."));
      else {
        // the Activation Phase ends when the first unit moves or the first Artillery is revealed (6.0, 6.2.1; the review,
        // 4 Dec 2026: Ctrl+V on a Leader was accepted after movement had begun)
        boolean moving = !Game.setProp("ActivatedArt").isEmpty();
        for (String id : moved().keySet()) {
          final Game.Block x = Game.byId(id);
          if (x != null && x.side().equals(b.side()) && !"TL".equals(x.u.type)) moving = true;
        }
        if (moving) {
          c = c.append(check("6.2.1", "the Activation Phase ended when the first unit moved: Tactical Leaders are activated"
                                      + " before movement. \"Back to the start of this phase\" takes the moves back."));
        }
      }
      if (!aboveHeart(act) && freeActivations(b.side(), act) == 0) {
        c = c.append(check("6.2.1", "at least one activated Tactical Leader must be above Heart Level; with " + b.u.name
                                    + " every activation is used and none is."));
      }
      // every activation used: the Movement Phase begins by itself (Mark, 4 Dec 2026)
      else if (freeActivations(b.side(), act) == 0 && FIRED.isEmpty() && !movementBegun() && pendingLeaders(b.side()).isEmpty()) {
        c = c.append(beginMovement());
      }
    }
    else if (b.u.artillery()) {
      if ("Pass".equals(impulse) || "None".equals(impulse) || !b.side().equals(Game.prop("ImpulseSide"))) {
        return c;                                                  // revealed for another reason (a battle, by hand)
      }
      final Set<String> act = Game.setProp("ActivatedArt");
      if ("Tactical".equals(impulse)) c = c.append(movementNeeded("Artillery is revealed"));   // in the Movement Phase (3.10.1)
      act.add(b.u.id);
      c = c.append(Game.set("ActivatedArt", act)).append(Ops.log(b.u.name + " is activated and may be committed to a Battle in an adjacent Area (3.10.1)."));
      if (b.value() == 0) c = c.append(check("3.10.2", "at Pawn Level, Artillery cannot fire into adjacent Areas."));
      // a Strategic Action may reveal Artillery, as one of the units it moves (6.1 A, 3.10.1; Mark's ruling, 4 Dec 2026)
      if ("Strategic".equals(impulse)) {
        if ("Combat".equals(Game.prop("Phase"))) {
          c = c.append(check("3.10.1", "Artillery is activated in the Movement Phase, before the first Battle."));
        }
        if (Game.enemyIn(a, b.faction(), where)) {
          c = c.append(check("3.10.1", b.u.name + " has enemy units in its Area: it fires there, not into adjacent Areas."));
        }
        if (spent + 1 > b.u.mp) c = c.append(check("3.10.1", b.u.name + " has spent " + spent + " of its " + b.u.mp + " MP: revealing it costs 1 MP more."));
        if (!Game.inLoc(b, Data.AREAS.get(start), where, Game.stored())) {
          c = c.append(check("6.1", b.u.name + " has no Line of Communication to its Strategic Leader."));
        }
        int n = 0;
        final java.util.Map<String, String> mf = moved();
        for (String id : mf.keySet()) { final Game.Block x = Game.byId(id); if (x != null && x.faction() == b.faction()) n++; }
        for (String id : act) { final Game.Block x = Game.byId(id); if (x != null && x.faction() == b.faction() && !mf.containsKey(id)) n++; }
        final int sv = sv(b.u.faction);
        if (n > sv) c = c.append(check("6.1", "a Strategic Action moves up to " + sv + " " + b.u.faction + " units (the Strategic"
                                              + " Value); revealing Artillery counts as one of them."));
      }
      // the tests the bar's Reveal button makes (canActivate), each with its reason (the review, 4 Dec 2026: Ctrl+V
      // skipped them)
      if ("Tactical".equals(impulse)) {
        if ("Combat".equals(Game.prop("Phase"))) {
          c = c.append(check("3.10.1", "Artillery is activated in the Movement Phase, before the first Battle."));
        }
        if (Game.enemyIn(a, b.faction(), where)) {
          c = c.append(check("3.10.1", b.u.name + " has enemy units in its Area: it fires there, not into adjacent Areas."));
        }
        final java.util.Map<String, List<Game.Block>> others = new java.util.HashMap<>();
        for (java.util.Map.Entry<String, List<Game.Block>> x : where.entrySet()) {
          final List<Game.Block> l = new ArrayList<>(x.getValue());
          l.removeIf(y -> y.u.id.equals(b.u.id));
          others.put(x.getKey(), l);
        }
        final int mp = allowance(b, Data.AREAS.get(start), others, Game.stored());
        if (mp <= b.u.mp) {
          c = c.append(check("6.2.2", b.u.name + " is not in the Tactical Range of an activated Tactical Leader of its Corps."));
        }
        else if (mp - spent < 1) {
          c = c.append(check("3.10.1", b.u.name + " has spent " + spent + " of its " + mp + " MP: revealing it costs 1 MP more."));
        }
      }
    }
    else if ("SL".equals(b.u.type)) {
      if (!"Reorganization".equals(Game.prop("Phase"))) {
        c = c.append(check("3.9.4", "a Strategic Leader is activated only in the Reorganization Phase."));
      }
    }
    return c;
  }

  /**
   * Whether this block may be revealed now to activate it, and the activation would still do something (Mark, 4 Dec
   * 2026: offer Reveal "at a legal point according to the game rules ... providing the benefit of the action has not
   * been taken"). The bar then offers it while the block is selected, after a move or a click.
   * A Tactical Leader: in his side's Tactical Action, before any other unit of that side has moved (the Activation
   * Phase comes before the Movement Phase, 6.2.1, 6.2.2), not with enemy in his Area (3.9.1), not isolated (6.2.1), with
   * 1 MP left for the reveal (3.9.1), within the Strategic Value's count of activations (6.2.1).
   * Artillery: in its side's Tactical Action before the first Battle (3.10.1: activated in the Movement Phase), able to
   * move (in the Tactical Range of an activated Tactical Leader of its Corps, 6.2.2 C), with 1 MP left (6.2.2), not with
   * enemy in its Area and above Pawn Level, else it could not fire into an adjacent Area (Final Notes, 3.10.2).
   */
  static boolean canActivate(Game.Block b) {
    final Engine e = instance();
    if (e == null || b == null || !"true".equals(Game.prop("Deployed")) || !b.onMap() || b.revealed()) return false;
    final boolean sa = "Strategic".equals(Game.prop("Impulse")) && b.u.artillery();   // Mark's ruling, 4 Dec 2026
    if ((!"Tactical".equals(Game.prop("Impulse")) && !sa) || !b.side().equals(Game.prop("ImpulseSide"))) return false;
    if ("Combat".equals(Game.prop("Phase"))) return false;
    final java.util.Map<String, List<Game.Block>> where = Game.byArea();
    final java.util.Map<String, Character> st = Game.stored();
    final Data.Area a = b.area();
    if (a == null || Game.enemyIn(a, b.faction(), where)) return false;
    final java.util.Map<String, String> movedFrom = moved();
    final Data.Area start = Data.AREAS.get(movedFrom.getOrDefault(b.u.id, a.id));
    if (start == null) return false;
    final Game.Path p = start.equals(a) ? null : Game.path(b, start, a, where, st);
    if (!start.equals(a) && p == null) return false;
    final int spent = p == null ? 0 : spent().getOrDefault(b.u.id, p.cost);
    if ("TL".equals(b.u.type)) {
      if (Game.setProp("Activated").contains(b.u.id)) return false;
      for (String id : movedFrom.keySet()) {
        final Game.Block x = Game.byId(id);
        if (x != null && x.side().equals(b.side()) && !"TL".equals(x.u.type)) return false;   // movement has begun
      }
      int n = 0;
      for (String id : Game.setProp("Activated")) { final Game.Block l = Game.byId(id); if (l != null && l.faction() == b.faction()) n++; }
      if (n >= sv(b.u.faction)) return false;
      final Set<String> act = Game.setProp("Activated");
      if (b.value() == 0 && !aboveHeart(act) && freeActivations(b.side(), act) <= 1) return false;   // 6.2.1
      if (!Game.inLoc(b, where, st)) return false;
      return spent + 1 <= b.u.mp;
    }
    if (b.u.artillery()) {
      if (Game.setProp("ActivatedArt").contains(b.u.id) || b.value() == 0) return false;
      final java.util.Map<String, List<Game.Block>> others = new java.util.HashMap<>();
      for (java.util.Map.Entry<String, List<Game.Block>> x : where.entrySet()) {
        final List<Game.Block> l = new ArrayList<>(x.getValue());
        l.removeIf(y -> y.u.id.equals(b.u.id));
        others.put(x.getKey(), l);
      }
      if (sa) {
        // one of the units the Strategic Action moves (6.1 A), with a LOC, 1 MP left for the reveal (no Boosting)
        int n = 0;
        for (String id : movedFrom.keySet()) { final Game.Block x = Game.byId(id); if (x != null && x.faction() == b.faction()) n++; }
        for (String id : Game.setProp("ActivatedArt")) {
          final Game.Block x = Game.byId(id);
          if (x != null && x.faction() == b.faction() && !movedFrom.containsKey(id)) n++;
        }
        if (!movedFrom.containsKey(b.u.id) && n >= sv(b.u.faction)) return false;
        return Game.inLoc(b, start, where, st) && spent + 1 <= b.u.mp;
      }
      final int mp = allowance(b, start, others, st);
      if (mp <= b.u.mp) return false;                              // not in an activated Leader's Tactical Range
      return mp - spent >= 1;
    }
    return false;
  }

  /**
   * Whether the side may take back its moves and activations this Impulse: something was moved or activated, and no
   * Battle has been fought yet, so nothing hidden has been shown (Mark, 4 Dec 2026: "movement and activation until a
   * battle is fought").
   */
  static boolean canReset() {
    final String imp = Game.prop("Impulse");
    if (!("Tactical".equals(imp) || "Strategic".equals(imp) || "Pass".equals(imp))) return false;
    if (!Game.setProp("Battles").isEmpty() || !Game.prop("BattleOn").isEmpty()) return false;
    return !Game.prop("Moved").isEmpty() || !Game.prop("Activated").isEmpty() || !Game.prop("ActivatedArt").isEmpty();
  }

  /**
   * Whether the Movement Phase of a Tactical Action has begun after Leaders were activated, so that it can be taken
   * back on its own (Mark, 4 Dec 2026: "reset to start of current activation or phase").
   */
  static boolean canResetPhase() {
    if (!canReset() || !"Tactical".equals(Game.prop("Impulse")) || Game.setProp("Activated").isEmpty()) return false;
    for (String id : moved().keySet()) { final Game.Block b = Game.byId(id); if (b != null && !"TL".equals(b.u.type)) return true; }
    return !Game.setProp("ActivatedArt").isEmpty();
  }

  /** Takes back the Impulse's moves and activations: blocks back where they started, concealed, control as it was. */
  Command resetImpulse() { return reset(false); }

  /**
   * Takes back the moves and activations: all of the Impulse's, or (phaseOnly) the Movement Phase's only, keeping the
   * Tactical Leaders activated in the Activation Phase. Blocks go back where they started, concealed; control as it was.
   */
  Command reset(boolean phaseOnly) {
    if (!canReset() || (phaseOnly && !canResetPhase())) {
      return check("6.2", "moves and activations can be taken back only before the first Battle of the Impulse.");
    }
    Command c = new NullCommand();
    final java.util.Map<String, String> keep = new LinkedHashMap<>();
    final java.util.Map<String, Integer> sp = spent();
    for (java.util.Map.Entry<String, String> e : moved().entrySet()) {
      final Game.Block b = Game.byId(e.getKey());
      if (phaseOnly && b != null && "TL".equals(b.u.type)) { keep.put(e.getKey(), e.getValue()); continue; }
      final Data.Area start = Data.AREAS.get(e.getValue());
      if (b == null || start == null || start.equals(b.area())) continue;
      c = c.append(Ops.place(b, start, Ops.spotFor(start, b.faction())));
    }
    final Set<String> act = Game.setProp("ActivatedArt");
    if (!phaseOnly) act.addAll(Game.setProp("Activated"));
    for (String id : act) { final Game.Block b = Game.byId(id); if (b != null) c = c.append(Ops.conceal(b)); }
    final List<String> kept = new ArrayList<>();
    for (java.util.Map.Entry<String, String> e : keep.entrySet()) {
      final Integer n = sp.get(e.getKey());
      kept.add(e.getKey() + ":" + e.getValue() + (n == null || n == 0 ? "" : ";" + n));
    }
    c = c.append(Game.set("ActivatedArt", "")).append(Game.set("Moved", kept));
    if (!phaseOnly) c = c.append(Game.set("Activated", "")).append(Game.set("Moving", ""));
    c = c.append(Game.set("Control", Game.prop(phaseOnly ? "ControlMove" : "ControlStart")));
    final List<String> byKept = new ArrayList<>();   // the Leaders' own moves stay when only the Movement Phase goes back
    if (phaseOnly) for (String t : Game.setProp("ControlBy")) if (keep.containsKey(t.substring(t.indexOf(':') + 1))) byKept.add(t);
    c = c.append(Game.set("ControlBy", byKept));
    return c.append(Ops.log(phaseOnly
        ? "The " + Game.prop("ImpulseSide") + " take back their Movement Phase: every unit is back where it started;"
          + " the Tactical Leaders stay activated."
        : "The " + Game.prop("ImpulseSide") + " take back their moves and activations this Impulse:"
          + " every block is back where it started."));
  }

  /** After a block is eliminated (by hand or by a battle). */
  Command eliminated(Game.Block b) {
    return syncControl().append(victory());
  }

  // ------------------------------------------------------------------ battles (6.2.3)

  Command battle(Data.Area a, List<String> committed) {
    if (a == null) return new NullCommand();
    final String side = Game.prop("ImpulseSide").isEmpty() ? sideOf(mySide()) : Game.prop("ImpulseSide");
    Command c = new NullCommand();
    final java.util.Map<String, List<Game.Block>> where = Game.byArea();
    if (!Game.contested(a, where)) {
      Ops.tell(Tr.t("tell.notContested", a.title));
      return c;
    }
    final String impulse = Game.prop("Impulse");
    if ("Pass".equals(impulse) || "Reinforcements".equals(impulse) || "None".equals(impulse)) {
      c = c.append(check("6.0", "Battles are fought only in a Tactical Action or a Strategic Action that moves units."));
    }
    final Set<String> fought = Game.setProp("Battles");
    // the first Battle ends the Movement Phase: no Area may be left over its Stacking Limit (1.3, 6.2.2)
    if (fought.isEmpty()) {
      for (String[] o : overstacked(where)) c = c.append(note(o[0], o[1] + " Units may not overstack at the end of movement."));
    }
    if (fought.isEmpty() && "Tactical".equals(impulse)) c = c.append(heartCheck());
    // the Movement Phase ends here: no new engagement may be left with Support Units alone (3.4; the review, 4 Dec 2026)
    if (fought.isEmpty()) {
      final List<String> alone = engagedWithoutCombatUnit();
      if (!alone.isEmpty()) {
        c = c.append(check("3.4", "Leaders and Artillery can never attack without a Combat Unit (Infantry or Cavalry), and "
                                  + String.join(", ", alone) + " holds none of yours: move one in, or move them back."));
      }
    }
    if (!fought.contains(a.id) && !newEngagements().contains(a.id)) {
      final List<String> due = battlesDue();
      if (!due.isEmpty() && battlesLeft() <= due.size()) {
        final List<String> names = new ArrayList<>();
        for (String id : due) names.add(Data.AREAS.get(id).title);
        c = c.append(check("6.2.3", "a Battle is still due in the newly contested " + String.join(", ", names) + ", and this"
                                    + " Impulse has " + battlesLeft() + " Battle" + (battlesLeft() == 1 ? "" : "s")
                                    + " left: " + a.title + " was already contested, so its Battle is optional."));
      }
    }
    if ("Strategic".equals(impulse) && !fought.contains(a.id)) {
      // "a maximum of 1 Battle per Faction" (6.1 A): the attacking Faction may not have fought already this Impulse
      final Set<Character> used = new java.util.HashSet<>();
      for (String id : fought) for (Game.Block x : where.getOrDefault(id, new ArrayList<>())) if (x.side().equals(side)) used.add(x.faction());
      for (Game.Block x : where.getOrDefault(a.id, new ArrayList<>())) {
        if (x.side().equals(side) && used.contains(x.faction())) {
          c = c.append(check("6.1", "a Strategic Action resolves at most 1 Battle per Faction, and the " + x.u.faction
                                    + " have already fought this Impulse."));
          break;
        }
      }
    }
    if (fought.contains(a.id)) c = c.append(check("6.2.3.1.10", "a Battle lasts one round: " + a.title + " has already fought this Impulse."));
    fought.add(a.id);
    if (fought.size() > battleLimit()) {
      c = c.append(check("6.2.3", "this Impulse allows " + battleLimit() + " Battle" + (battleLimit() == 1 ? "" : "s")
                                  + "; this is number " + fought.size() + "."));
    }
    // Le Chemin Creux (6.2.3.1.2): "when the French declare a Battle there", the British may add a unit before the
    // Showdown. A player is asked on the bar first (the review, 4 Dec 2026: nobody was asked); a bot answers at once.
    if (staged && !cheminAnswered && FIRED.isEmpty() && cheminDue(a) && !Bot.plays("Allies")) {
      return c.append(Game.set("CheminAsk", a.id + "|" + String.join(",", committed)))
              .append(Ops.log("The French declare a Battle in " + a.title + ": the British may first call the Chemin Creux"
                              + " reserve (6.2.3.1.2)."));
    }
    c = c.append(Bot.beforeBattle(a));                      // the Chemin Creux reserve, when a bot plays
    final Battle bt = Battle.compute(a, side, committed);
    if (!staged) {
      c = c.append(bt.apply());
      c = c.append(Game.set("Battles", fought)).append(Game.set("Phase", "Combat"));
      return c.append(syncControl()).append(victory());
    }
    // step by step (Mark, 4 Dec 2026: "a stop per battle so that each side is able to see all involved blocks ...
    // and to adjust their own blocks and to see this happen for the opponent too"): the Showdown now; then the
    // loser, then the winner, each takes his own hits (6.2.3.1.7); then the Battle ends by itself (6.2.3.1.10)
    c = c.append(bt.showdown());
    c = c.append(Game.set("Battles", fought)).append(Game.set("Phase", "Combat"));
    c = c.append(Game.set("BattleOn", String.join("|", a.id, side, String.join(",", committed), String.valueOf(bt.fr),
                                                   String.valueOf(bt.lossLoser), String.valueOf(bt.lossWinner),
                                                   bt.fr == 0 ? "end" : "loser", bt.summary().replace('|', '/').replace('\n', '~'), "")));
    if (bt.fr == 0) return c.append(endBattle());                 // no hits to take: over at once
    return c.append(botBattleSteps());
  }

  /** A Battle fought step by step by players (Resolve a Battle); the bots and the tests' "battle" fight it at once. */
  private boolean staged;

  /** True while the British have answered the Chemin Creux question for the Battle being started. */
  private boolean cheminAnswered;

  /** Whether the British may call the Chemin Creux reserve into this Area now (6.2.3.1.2), once per Battle. */
  static boolean cheminDue(Data.Area a) {
    if (a == null || a.chemin.isEmpty() || !"French".equals(Game.prop("ImpulseSide"))) return false;
    if (Game.setProp("CheminDone").contains(a.id)) return false;
    final java.util.Map<String, List<Game.Block>> where = Game.byArea();
    if (Game.setProp("ContestedStart").contains(a.id) || Game.control(a, where, Game.stored()) != 'B' || !Game.contested(a, where)) return false;
    int mine = 0;
    for (Game.Block x : where.getOrDefault(a.id, new ArrayList<>())) if (x.allied()) mine++;
    if (mine >= a.stack) return false;
    for (Game.Block b : Ops.inPool("British")) if (b.u.corps.equals(a.chemin) && !b.u.brunswick()) return true;
    return false;
  }

  /** The British answer the Chemin Creux question: call the reserve or not; then the Battle goes on to the Showdown. */
  Command cheminAnswer(boolean call) {
    final String[] f = Game.prop("CheminAsk").split("\\|", -1);
    final Data.Area a = Data.AREAS.get(f[0]);
    if (a == null) return new NullCommand();
    final List<String> committed = f.length > 1 && !f[1].isEmpty() ? Arrays.asList(f[1].split(",")) : new ArrayList<>();
    Command c = Game.set("CheminAsk", "");
    c = c.append(call ? Ops.log("The British call the Chemin Creux reserve into " + a.title + ".").append(chemin(a))
                      : Ops.log("The British do not call the Chemin Creux reserve."));
    cheminAnswered = true;
    try { return c.append(battleStaged(a, committed)); }
    finally { cheminAnswered = false; }
  }

  Command battleStaged(Data.Area a, List<String> committed) {
    if (!Game.prop("BattleOn").isEmpty()) return check("6.2.3", "finish the Battle in progress first.");
    if (!Game.prop("CheminAsk").isEmpty() && !cheminAnswered) return check("6.2.3.1.2", "the British have not yet answered about the Chemin Creux reserve.");
    staged = true;
    try { return battle(a, committed); }
    finally { staged = false; }
  }

  /** The Battle being fought step by step (from BattleOn), with its stored numbers, or null. */
  static Battle battleOn() {
    final String[] f = Game.prop("BattleOn").split("\\|", -1);
    if (f.length < 7) return null;
    final Data.Area a = Data.AREAS.get(f[0]);
    if (a == null) return null;
    final Battle bt = Battle.compute(a, f[1], f[2].isEmpty() ? new ArrayList<>() : Arrays.asList(f[2].split(",")));
    bt.fr = Integer.parseInt(f[3]);
    bt.lossLoser = Integer.parseInt(f[4]);
    bt.lossWinner = Integer.parseInt(f[5]);
    return bt;
  }

  /** The step of the Battle being fought: loser, winner or end; "" when none. */
  static String battleStage() {
    final String[] f = Game.prop("BattleOn").split("\\|", -1);
    return f.length < 7 ? "" : f[6];
  }

  /** The Side whose turn it is in the Battle being fought (the one to take hits, or the attacker to end it), or null. */
  static String battleActor() {
    final Battle bt = battleOn();
    if (bt == null) return null;
    switch (battleStage()) {
      case "loser": return bt.sideOf(true);
      case "winner": return bt.sideOf(false);
      default: return bt.attackerSide;
    }
  }

  private static Command setStage(String stage) { return setStage(stage, null); }

  /** The next step of the Battle, with what the loser took (once he has) for the winner to see. */
  private static Command setStage(String stage, String loserTook) {
    final String[] f = java.util.Arrays.copyOf(Game.prop("BattleOn").split("\\|", -1), 9);
    for (int i = 0; i < f.length; i++) if (f[i] == null) f[i] = "";
    f[6] = stage;
    if (loserTook != null) f[8] = loserTook.replace('|', '/');
    return Game.set("BattleOn", String.join("|", f));
  }

  /** The Battle's result as worked out at the Showdown (Fire, Final Result, hits each side), for the losses dialog. */
  static String battleSummary() {
    final String[] f = Game.prop("BattleOn").split("\\|", -1);
    return f.length > 7 ? f[7].replace('~', '\n') : "";
  }

  /** What the loser took, once he has: shown to the winner, who chooses second (6.2.3.1.7). */
  static String loserTook() {
    final String[] f = Game.prop("BattleOn").split("\\|", -1);
    return f.length > 8 ? f[8] : "";
  }

  /**
   * A side takes its hits in the Battle being fought (6.2.3.1.7): order is the units hit, one block id per hit, as the
   * player chose; null for the default (the strongest first).
   */
  Command battleLosses(List<String> order) {
    final Battle bt = battleOn();
    final String stage = battleStage();
    if (bt == null || !("loser".equals(stage) || "winner".equals(stage))) return new NullCommand();
    final boolean loser = "loser".equals(stage);
    final List<Game.Block> units = bt.units(loser);
    List<Battle.Hit> hs = order == null ? null : Battle.play(units, order);
    if (hs != null && order.size() < bt.hits(loser)) {                 // every hit placed, unless all are eliminated
      for (Game.Block b : units) { boolean d = false; for (Battle.Hit h : hs) if (h.b.equals(b) && h.dead) d = true; if (!d) { hs = null; break; } }
    }
    Command c = new NullCommand();
    if (order != null && hs == null) {
      c = c.append(check("6.2.3.1.7", "the strongest units must be reduced first; a unit with white or red dots or the Heart"
                                      + " may shield others of the same Strength."));
      hs = Battle.allocate(units, bt.hits(loser));
    }
    if (hs == null) hs = Battle.allocate(units, bt.hits(loser));
    c = c.append(bt.losses(loser, hs));
    c = c.append(setStage(loser && bt.hits(false) > 0 ? "winner" : "end",
                          loser ? "The " + bt.side(bt.faction(true)) + " took " + bt.hits(true) + (bt.hits(true) == 1 ? " hit: " : " hits: ")
                                  + Battle.describe(hs) + "." : null));
    if (loser && bt.hits(false) == 0) c = c.append(Ops.log("The " + bt.side(bt.faction(false)) + " take no hits."));
    // both sides' losses are in: the Battle ends at once, nothing is left to choose (Mark, 4 Dec 2026: no separate
    // End the Battle step). Undo still takes back the last losses and the end together.
    if ("end".equals(battleStage())) return c.append(endBattle());
    return c.append(botBattleSteps());
  }

  /** The attacker ends the Battle being fought: Artillery reduced, blocks concealed (3.10.1, 6.2.3.1.10). */
  Command endBattle() {
    final Battle bt = battleOn();
    if (bt == null) return new NullCommand();
    final Command c = bt.finish().append(Game.set("BattleOn", ""));
    return c.append(syncControl()).append(victory());
  }

  /** A bot's own steps in a Battle fought by a player: it takes its hits as the default allocates them, at once. */
  private Command botBattleSteps() {
    Command c = new NullCommand();
    for (int i = 0; i < 3; i++) {
      final String who = battleActor();
      if (who == null || !Bot.plays(who)) break;
      if ("end".equals(battleStage())) { c = c.append(endBattle()); break; }
      c = c.append(battleLosses(null));
    }
    return c;
  }

  /** Le Chemin Creux (1.7, 6.2.3.1.2): the British add a random unit of the right colour from their Reserve Pool. */
  Command chemin(Data.Area a) {
    if (a == null || a.chemin.isEmpty()) {
      Ops.tell(Tr.t("tell.cheminChoose"));
      return new NullCommand();
    }
    Command c = new NullCommand();
    final java.util.Map<String, List<Game.Block>> where = Game.byArea();
    if (!"French".equals(Game.prop("ImpulseSide"))) c = c.append(check("6.2.3.1.2", "the Chemin Creux helps the British only against a French attack."));
    if (Game.setProp("ContestedStart").contains(a.id) || Game.control(a, where, Game.stored()) != 'B'
        || !Game.contested(a, where)) {
      c = c.append(check("6.2.3.1.2", a.title + " must have been British controlled and uncontested at the start of the Impulse,"
                                     + " and be under French attack now."));
    }
    if (Game.setProp("CheminDone").contains(a.id)) {
      c = c.append(check("6.2.3.1.2", "the Chemin Creux reserve adds one unit per Battle, and it was already called into " + a.title + "."));
    }
    int mine = 0;
    for (Game.Block x : where.getOrDefault(a.id, new ArrayList<>())) if (x.allied()) mine++;
    if (mine >= a.stack) return c.append(check("6.2.3.1.2", "a Chemin Creux unit may not overstack " + a.title + "."));
    final List<Game.Block> fit = new ArrayList<>();
    for (Game.Block b : Ops.inPool("British")) if (b.u.corps.equals(a.chemin) && !b.u.brunswick()) fit.add(b);
    final Game.Block pick = Ops.random("Chemin Creux at " + a.title + ", turn " + Game.prop("Turn") + ": a British unit from the Reserve Pool", fit);
    if (pick == null) return c.append(Ops.log("Chemin Creux: no " + ("orange".equals(a.chemin) ? "orange" : "light blue")
                                              + " unit is left in the British Reserve Pool."));
    final Set<String> done = Game.setProp("CheminDone");
    done.add(a.id);
    c = c.append(Game.set("CheminDone", done));
    c = c.append(Ops.place(pick, a, Ops.spotFor(a, 'B')))
         .append(Ops.log("Chemin Creux: the British add a unit from their Reserve Pool to " + a.title + " (6.2.3.1.2)."));
    return c;
  }

  // ------------------------------------------------------------------ reinforcements (5.0) and Prussian arrivals (5.1)

  static final java.util.Map<String, String> HQ = new LinkedHashMap<>();
  static final java.util.Map<String, String> BLACK = new LinkedHashMap<>();
  static {
    HQ.put("French", "100"); HQ.put("British", "3"); HQ.put("Prussian", "50");
    BLACK.put("red", "50"); BLACK.put("green", "79"); BLACK.put("blue", "10");
  }

  /** Draws Reinforcements at random from the Reserve Pool, up to the Strategic Value (5.0). */
  Command reinforce(String faction, String rule) {
    Command c = new NullCommand();
    final Game.Block sl = Game.leader(faction);
    final Data.Area hq = Data.AREAS.get(HQ.get(faction));
    final java.util.Map<String, List<Game.Block>> where = Game.byArea();
    if (sl == null || !hq.equals(sl.area()) || Game.enemyIn(hq, sl.faction(), where)) {
      return c.append(check("5.0", "Reinforcements arrive only while " + (sl == null ? "the Strategic Leader" : sl.u.name)
                                   + " is in his General HQ Area (" + hq.title + ") free of enemy units: none called for the "
                                   + faction + "."));
    }
    final int sv = Game.sv(sl);
    final List<Game.Block> pool = Ops.inPool(faction);
    final Set<String> arriving = Game.setProp("Arriving");
    int n = 0;
    for (int i = 0; i < sv && !pool.isEmpty(); i++) {
      final Game.Block b = Ops.random(faction + " Reinforcements, turn " + Game.prop("Turn") + ": drawn from the Reserve Pool", pool);
      pool.remove(b);
      n++;
      if (b.faction() == 'P') {
        final Data.Area black = Data.AREAS.get(BLACK.get(b.u.corps));
        c = c.append(Ops.place(b, black, 0));
        continue;
      }
      arriving.add(b.u.id);
      c = c.append(Ops.toArrivals(b));
    }
    c = c.append(Game.set("Arriving", arriving));
    if (n == 0) return c.append(Ops.log("The " + faction + " Reserve Pool is empty: no Reinforcements."));
    if ("Prussian".equals(faction)) return c.append(Ops.log(n + " Prussian Reinforcements arrive in their Black Areas (" + rule + ")."));
    return c.append(Ops.log(n + " " + faction + " Reinforcement" + (n == 1 ? "" : "s") + " drawn at random (" + rule
                            + "): they wait in the \"not yet deployed\" box on the table beside the board; place each on an icon of its Corps colour and type in an Area the "
                            + faction + " control. Any not placed go back to the pool."));
  }

  /**
   * The Reinforcements still waiting beside the board: drawn, not yet placed, and not since put back in the Reserve
   * Pool by hand (Mark's game, 5 Dec 2026: a block put back by hand kept the turn with the Allies, and nobody could go on).
   */
  static List<Game.Block> waitingArrivals() {
    final List<Game.Block> out = new ArrayList<>();
    for (String id : Game.setProp("Arriving")) {
      final Game.Block b = Game.byId(id);
      if (b == null || b.onMap()) continue;
      boolean pooled = false;
      for (Game.Block x : Ops.inPool(b.u.faction)) if (x.u.id.equals(id)) pooled = true;
      if (!pooled) out.add(b);
    }
    return out;
  }

  /** A side's player is done placing: its Reinforcements still waiting go back to the Reserve Pool (5.0). */
  Command doneArriving(String side) {
    Command c = new NullCommand();
    final Set<String> arriving = Game.setProp("Arriving");
    int n = 0;
    for (Game.Block b : waitingArrivals()) {
      if (!b.side().equals(side)) continue;
      c = c.append(Ops.toPool(b));
      arriving.remove(b.u.id);
      n++;
    }
    for (String id : new ArrayList<>(arriving)) {                 // put back by hand or placed: no longer waiting
      final Game.Block b = Game.byId(id);
      if (b == null || b.side().equals(side)) arriving.remove(id);
    }
    if (n > 0) c = c.append(Ops.log("The " + side + " place no more Reinforcements: " + n + (n == 1 ? " goes" : " go")
                                    + " back to the Reserve Pool (5.0)."));
    return c.append(Game.set("Arriving", arriving));
  }

  /** Reinforcements not placed go back to the Reserve Pool (5.0). */
  Command returnArrivals() {
    Command c = new NullCommand();
    final Set<String> arriving = Game.setProp("Arriving");
    if (arriving.isEmpty()) return c;
    int n = 0;
    for (String id : arriving) {
      final Game.Block b = Game.byId(id);
      if (b != null && !b.onMap()) { c = c.append(Ops.toPool(b)); n++; }
    }
    if (n > 0) c = c.append(Ops.log(n + " Reinforcement" + (n == 1 ? " was" : "s were") + " not placed and go" + (n == 1 ? "es" : "")
                                    + " back to the Reserve Pool (5.0)."));
    return c.append(Game.set("Arriving", ""));
  }

  /** Scheduled Prussian Arrivals at the start of turns 3, 4 and 5 (5.1, OR 10.0). */
  Command prussians(int turn) {
    final Set<String> done = Game.setProp("Prussians");
    if (turn < 3 || turn > 5 || done.contains(String.valueOf(turn))) return new NullCommand();
    Command c = new NullCommand();
    String corps = new String[] {"red", "green", "blue"}[turn - 3];
    if (Game.option("OR10")) {
      // OR 10.0: one of the corps not yet arrived, chosen at random
      final List<String> left = new ArrayList<>();
      for (String k : new String[] {"red", "green", "blue"}) {
        boolean arrived = false;
        for (Game.Block b : Game.blocks()) if (b.faction() == 'P' && "TL".equals(b.u.type) && k.equals(b.u.corps) && b.onMap()) arrived = true;
        if (!arrived) left.add(k);
      }
      final String pick = Ops.random("Prussian Scheduled Arrivals, turn " + turn + ": the corps (OR 10.0)", left);
      if (pick != null) corps = pick;
    }
    final Data.Area area = Data.AREAS.get(BLACK.getOrDefault(corps, "50"));
    final List<Game.Block> mine = new ArrayList<>();
    final List<Game.Block> pooled0 = Ops.inPool("Prussian");
    for (Game.Block b : Game.blocks()) if (b.faction() == 'P' && corps.equals(b.u.corps) && !b.onMap() && !pooled0.contains(b)) mine.add(b);
    final List<Game.Block> go = new ArrayList<>();
    if (turn == 3) { final Game.Block bl = Game.leader("Prussian"); if (bl != null && !bl.onMap()) go.add(bl); }
    final List<Game.Block> inf = new ArrayList<>(), cav = new ArrayList<>();
    for (Game.Block b : mine) {
      if (b.u.leader() || b.u.artillery()) go.add(b);
      else if ("INF".equals(b.u.type)) inf.add(b); else cav.add(b);
    }
    if ("blue".equals(corps)) { go.addAll(inf); go.addAll(cav); inf.clear(); cav.clear(); }
    else {
      final Game.Block i = Ops.random("Prussian Scheduled Arrivals, turn " + turn + ": an infantry and a cavalry unit", inf);
      final Game.Block k = Ops.random("Prussian Scheduled Arrivals, turn " + turn + ": an infantry and a cavalry unit", cav);
      if (i != null) { go.add(i); inf.remove(i); }
      if (k != null) { go.add(k); cav.remove(k); }
    }
    final Data.Area blArea = Data.AREAS.get("50");
    for (Game.Block b : go) c = c.append(Ops.setStep(b, 0)).append(Ops.conceal(b)).append(Ops.place(b, "SL".equals(b.u.type) ? blArea : area, 0));
    int pooled = 0;
    for (Game.Block b : inf) { c = c.append(Ops.toPool(b)); pooled++; }
    for (Game.Block b : cav) { c = c.append(Ops.toPool(b)); pooled++; }
    done.add(String.valueOf(turn));
    c = c.append(Game.set("Prussians", done));
    final String names = corps.isEmpty() ? "" : ("red".equals(corps) ? "IV Corps (red)" : ("green".equals(corps) ? "II Corps (green)" : "I Corps (blue)"));
    return c.append(Ops.log("Prussian Scheduled Arrivals (5.1): " + go.size() + " units of " + names + " arrive in " + area.title
                            + (turn == 3 ? ", with Blücher in " + blArea.title : "") + "; " + pooled + " go to the Prussian Reserve Pool."));
  }

  // ------------------------------------------------------------------ reorganization (6.4) and the end of the turn

  Command reorganize(String faction) { return reorganize(faction, null); }

  /** The Tactical Leaders the faction's Strategic Leader may restore now: reduced, on the map, in LOC (6.4, 6.4.1). */
  static List<Game.Block> restorable(String faction) {
    final java.util.Map<String, List<Game.Block>> where = Game.byArea();
    final java.util.Map<String, Character> st = Game.stored();
    final List<Game.Block> out = new ArrayList<>();
    for (Game.Block l : Game.blocks()) {
      // in an Area: an eliminated Leader lies on his side's Morale track, on the map but in no Area, and is never
      // restored (6.4; Mark's game, 4 Dec 2026: the Reorganize window failed on one)
      if ("TL".equals(l.u.type) && l.u.faction.equals(faction) && l.onMap() && l.area() != null && l.step() > 0
          && Game.inLoc(l, where, st)) out.add(l);
    }
    return out;
  }

  /** The steps restored when the player does not choose: one at a time to the most reduced, up to the SV (ids). */
  static List<String> restorePlan(String faction, int sv) {
    final java.util.Map<String, Integer> step = new java.util.LinkedHashMap<>();
    for (Game.Block l : restorable(faction)) step.put(l.u.id, l.step());
    final List<String> plan = new ArrayList<>();
    for (int left = sv; left > 0; left--) {
      String best = null;
      for (java.util.Map.Entry<String, Integer> e : step.entrySet()) {
        if (e.getValue() > 0 && (best == null || e.getValue() > step.get(best))) best = e.getKey();
      }
      if (best == null) break;
      plan.add(best);
      step.put(best, step.get(best) - 1);
    }
    return plan;
  }

  /**
   * Reorganization (6.4). plan: the Tactical Leaders to restore, one id per step (an id twice for two steps), as the
   * player shared them out (Mark, 4 Dec 2026: "I never saw an option to recover leader steps"); null for the default
   * ({@link #restorePlan}).
   */
  Command reorganize(String faction, List<String> plan) {
    Command c = new NullCommand();
    if (!"Reorganization".equals(Game.prop("Phase"))) {
      c = c.append(check("6.4", "reorganization happens after two consecutive passes, at the end of the turn."));
    }
    final Set<String> done = Game.setProp("Reorganized");
    if (done.contains(faction)) return c.append(check("6.4", "the " + faction + " have already reorganized this turn."));
    final String first = other(Game.prop("Initiative"));
    if (!sideOf("French".equals(faction) ? "French" : "Allies").equals(first)) {
      boolean firstDone = false;
      for (String f : factions(first)) if (done.contains(f)) firstDone = true;
      if (!firstDone) c = c.append(check("6.4", "the side without the Initiative Disc (the " + first + ") reorganizes first."));
    }
    done.add(faction);
    c = c.append(Game.set("Reorganized", done));
    final Game.Block sl = Game.leader(faction);
    final Data.Area hq = Data.AREAS.get(HQ.get(faction));
    final java.util.Map<String, List<Game.Block>> where = Game.byArea();
    final java.util.Map<String, Character> st = Game.stored();
    if (sl == null || !hq.equals(sl.area())) {
      return c.append(check("6.4", (sl == null ? "the Strategic Leader" : sl.u.name) + " must be in his General HQ Area ("
                                   + hq.title + ") to reorganize."));
    }
    if (Game.enemyIn(hq, sl.faction(), where) || !Game.friendly(sl.faction(), Game.control(hq, where, st))) {
      return c.append(check("6.4", hq.title + " must be friendly controlled and free of enemy units to reorganize."));
    }
    final int sv = Game.sv(sl);
    c = c.append(Ops.reveal(sl)).append(Ops.log(sl.u.name + " is activated in " + hq.title + " (Strategic Value " + sv + ") to reorganize the "
                                                 + faction + " (6.4)."));
    // restore Tactical Leaders in LOC, one step per point of Strategic Value: as the player chose, else the most
    // reduced first
    final List<String> steps = plan == null ? restorePlan(faction, sv) : plan;
    final List<String> ok = new ArrayList<>();
    for (Game.Block l : restorable(faction)) ok.add(l.u.id);
    if (steps.size() > sv) c = c.append(check("6.4", "the Strategic Leader restores up to " + sv + " steps (his Strategic Value); "
                                                     + steps.size() + " were chosen."));
    final List<String> restored = new ArrayList<>();
    final java.util.Map<String, Integer> now = new java.util.HashMap<>();
    for (String id : steps) {
      final Game.Block l = Game.byId(id);
      if (l == null || !ok.contains(id)) {
        c = c.append(check("6.4, 6.4.1", (l == null ? id : l.u.name) + " cannot be restored: only reduced Tactical Leaders of the "
                                         + faction + " in LOC can."));
        continue;
      }
      final int st0 = now.getOrDefault(id, l.step());
      if (st0 == 0) { c = c.append(check("6.4", l.u.name + " is already at full strength.")); continue; }
      now.put(id, st0 - 1);
      c = c.append(Ops.setStep(l, st0 - 1));
      restored.add(l.u.name);
    }
    c = c.append(Ops.log(restored.isEmpty() ? (ok.isEmpty() ? "No Tactical Leader needs restoring." : "No Tactical Leader restored.")
                                            : "Tactical Leaders restored: "
                                                + String.join(", ", restored) + "."));
    c = c.append(reinforce(faction, "6.4"));
    // the Strategic Leader is deactivated: reduced (not at Heart Level) and concealed
    if (sl.u.heartOrPawn[sl.step()]) c = c.append(Ops.conceal(sl)).append(Ops.log(sl.u.name + " is at Heart Level: concealed without loss."));
    else c = c.append(Ops.setStep(sl, sl.step() + 1)).append(Ops.conceal(sl)).append(Ops.log(sl.u.name + " is deactivated and loses a step (6.4)."));
    return c;
  }

  /** A faction that chooses not to reorganize this turn (6.4: "may decide if it wishes to reorganize"). */
  Command skipReorganization(String faction) {
    final Set<String> done = Game.setProp("Reorganized");
    if (done.contains(faction)) return new NullCommand();
    done.add(faction);
    return Game.set("Reorganized", done).append(Ops.log("The " + faction + " do not reorganize this turn (6.4)."));
  }

  /** The Factions still to reorganize or decline this turn (6.4): not yet done, their Strategic Leader in the game. */
  static List<String> reorganizationDue() {
    final List<String> due = new ArrayList<>();
    final Set<String> done = Game.setProp("Reorganized");
    for (String f : new String[] {"French", "British", "Prussian"}) {
      if (done.contains(f)) continue;
      if ("Prussian".equals(f)) { final Game.Block sl = Game.leader(f); if (sl == null || !sl.onMap()) continue; }
      due.add(f);
    }
    return due;
  }

  Command endTurn() {
    Command c = new NullCommand();
    if (!"None".equals(Game.prop("Impulse")) && !Game.prop("Impulse").isEmpty()) {
      // rules enforced: an Impulse under way is ended by End the Impulse, never by starting the next one from the menu
      // (the review, 4 Dec 2026: menu > Pass in the middle of a French Tactical Action ended it and began an Allied Pass)
      if (enforced() && !Bot.plays(Game.prop("ImpulseSide"))) {
        return check("6.0", "the " + Game.prop("ImpulseSide") + " Impulse is still under way: End the Impulse first.");
      }
      c = c.append(endImpulse());
    }
    if ("Over".equals(Game.prop("Phase"))) return c.append(check("2.0", "the game is over (" + Game.prop("Result") + ")."));
    if (!"Reorganization".equals(Game.prop("Phase"))) {
      c = c.append(check("6.0", "a turn ends after two consecutive passes and the Reorganization Phase."));
    }
    // 6.4: every Faction reorganizes or declines before the turn ends. The bar offers End the Turn only then; the menu's
    // End the Turn skipped whoever had not gone (the review, checked again on v0.34.9)
    if ("Reorganization".equals(Game.prop("Phase")) && enforced() && Bot.acting == null && !reorganizationDue().isEmpty()) {
      return c.append(check("6.4", "the " + String.join(" and the ", reorganizationDue()) + " have not yet reorganized or declined:"
                                   + " each Faction chooses Reorganize or Do not reorganize before the turn ends."));
    }
    c = c.append(returnArrivals());
    // OR 9.0 Demoralization: isolated units in contested Areas lose a step
    if (Game.option("OR9")) {
      final java.util.Map<String, List<Game.Block>> where = Game.byArea();
      final java.util.Map<String, Character> st = Game.stored();
      for (Game.Block b : Game.blocks()) {
        final Data.Area a = b.area();
        if (a == null || !Game.contested(a, where) || Game.inLoc(b, where, st)) continue;
        if (b.atMinimum()) c = c.append(Ops.eliminate(b)).append(Ops.log("Demoralization (OR 9.0): an isolated " + b.u.faction
                                                                      + " unit in " + a.title + " is eliminated."));
        else c = c.append(Ops.setStep(b, b.step() + 1)).append(Ops.log("Demoralization (OR 9.0): an isolated " + b.u.faction
                                                                       + " unit in " + a.title + " loses a step."));
      }
      c = c.append(syncControl());
    }
    final int turn = Game.intProp("Turn", 1);
    if (turn >= 5) {
      c = c.append(Game.set("Reorganized", ""));
      return c.append(finalResult());
    }
    final int next = turn + 1;
    c = c.append(Game.set("Turn", String.valueOf(next))).append(Game.set("Passes", "0")).append(Game.set("ImpulseSide", ""))
         .append(Game.set("Impulse", "None")).append(Game.set("Phase", "Impulse")).append(Game.set("Reorganized", ""));
    c = c.append(moveTurnMarker(next));
    final String[] times = {"", "11:00 to 13:00", "13:00 to 15:00", "15:00 to 17:00", "17:00 to 19:00", "19:00 to 21:00"};
    c = c.append(Ops.log("Turn " + next + " (" + times[next] + ") begins. The " + Game.prop("Initiative")
                         + " hold the Initiative Disc and play the first Impulse."));
    c = c.append(prussians(next));
    return c.append(syncControl()).append(victory());
  }

  Command moveTurnMarker(int turn) {
    final VASSAL.build.module.Map m = Game.main();
    for (GamePiece p : m.getAllPieces()) {
      for (GamePiece q : p instanceof Stack ? ((Stack) p).asList() : Arrays.asList(p)) {
        if ("TurnMarker".equals(q.getProperty("Unit"))) {
          final VASSAL.build.module.map.boardPicker.board.Region r = m.findRegion("Turn " + turn + " " + timesOf(turn));
          if (r != null) return m.placeOrMerge(q, r.getOrigin());
        }
      }
    }
    return new NullCommand();
  }

  static String timesOf(int turn) {
    return new String[] {"", "(11:00 to 13:00)", "(13:00 to 15:00)", "(15:00 to 17:00)", "(17:00 to 19:00)", "(19:00 to 21:00)"}[turn];
  }

  // ------------------------------------------------------------------ victory (How to win the game)

  /** The units of a side eliminated so far: those on its Morale track. */
  static int eliminatedCount(String faction) {
    int n = 0;
    final VASSAL.build.module.Map m = Game.main();
    for (Game.Block b : Game.blocks()) {
      if (!b.u.faction.equals(faction) || b.p.getMap() != m) continue;
      final String loc = m.locationName(b.p.getPosition());
      if (loc != null && loc.startsWith(faction + " Morale")) n++;
    }
    return n;
  }

  /** Morale: 10 less the units eliminated (6.2.3.1.9). The Prussians count as British for OR 9.0. */
  static int morale(String faction) { return Math.max(0, 10 - eliminatedCount("French".equals(faction) ? "French" : "British")); }

  static char controller(Data.Area a, java.util.Map<String, List<Game.Block>> where, java.util.Map<String, Character> st) {
    return Game.control(a, where, st);
  }

  Command victory() {
    if ("Over".equals(Game.prop("Phase")) || !"true".equals(Game.prop("Deployed"))) return new NullCommand();
    String result = null;
    for (String f : new String[] {"French", "British"}) {
      final Game.Block sl = Game.leader(f);
      // killed: eliminated onto his Morale track (6.2.3.1.9), not merely lying outside an Area (the review, 4 Dec 2026:
      // a Strategic Leader dropped between two Area outlines ended the game)
      final String at = sl == null || sl.p.getMap() != Game.main() ? null : Game.main().locationName(sl.p.getPosition());
      if (at != null && at.startsWith(f + " Morale")) {
        result = "Sudden Death: " + sl.u.name + " is killed. Decisive Victory for the " + ("French".equals(f) ? "Allies" : "French") + ".";
      }
      if (result == null && eliminatedCount(f) >= 10) {
        result = "Sudden Death: ten " + f + " units are eliminated and " + f + " Morale falls to 0. Decisive Victory for the "
                 + ("French".equals(f) ? "Allies" : "French") + ".";
      }
    }
    if (result == null) {
      final java.util.Map<String, List<Game.Block>> where = Game.byArea();
      final java.util.Map<String, Character> st = Game.stored();
      int fr = 0, al = 0;
      for (Data.Area a : Data.AREAS.values()) {
        if (!a.victory) continue;
        if (Game.control(a, where, st) == 'F') fr++; else al++;
      }
      if (fr == 7) result = "Sudden Death: the French control all seven Victory Areas. Decisive Victory for the French.";
      if (al == 7) result = "Sudden Death: the Allies control all seven Victory Areas. Decisive Victory for the Allies.";
    }
    if (result == null) return new NullCommand();
    return Game.set("Phase", "Over").append(Game.set("Result", result)).append(Ops.log(result));
  }

  Command finalResult() {
    final java.util.Map<String, List<Game.Block>> where = Game.byArea();
    final java.util.Map<String, Character> st = Game.stored();
    int fr = 0, al = 0;
    final List<String> fa = new ArrayList<>(), aa = new ArrayList<>();
    for (Data.Area a : Data.AREAS.values()) {
      if (!a.victory) continue;
      if (Game.control(a, where, st) == 'F') { fr++; fa.add(a.title); } else { al++; aa.add(a.title); }
    }
    final String result = "End of turn 5: the French control " + fr + " Victory Areas, the Allies " + al + ". "
                          + (fr > al ? "Marginal Victory for the French." : "Marginal Victory for the Allies.");
    return Game.set("Phase", "Over").append(Game.set("Result", result)).append(Ops.log(result))
               .append(Ops.log("French: " + (fa.isEmpty() ? "none" : String.join(", ", fa)) + ". Allies: "
                               + (aa.isEmpty() ? "none" : String.join(", ", aa)) + "."));
  }

  // ------------------------------------------------------------------ reports and settings

  String situation() {
    final java.util.Map<String, List<Game.Block>> where = Game.byArea();
    final java.util.Map<String, Character> st = Game.stored();
    int fr = 0, al = 0;
    for (Data.Area a : Data.AREAS.values()) if (a.victory) { if (Game.control(a, where, st) == 'F') fr++; else al++; }
    final String imp = Game.prop("Impulse");
    final String result = "Over".equals(Game.prop("Phase")) ? " " + Game.prop("Result") : "";
    final String now = "None".equals(imp) || imp.isEmpty() ? Tr.t("report.noImpulse", Tr.side(nextSide()))
                                                           : Tr.t("report.impulse", Tr.side(Game.prop("ImpulseSide")), impulseName(imp));
    return Tr.t("report.situation", Game.prop("Turn"), Tr.side(Game.prop("Initiative")), now, Game.prop("Passes"),
                phaseName(Game.prop("Phase")), morale("French"), morale("British"), fr, al) + result;
  }

  /** An Impulse or Phase as the player reads it (keys impulse.* and phase.*), the game's own word if none. */
  static String impulseName(String imp) { final String k = "impulse." + imp, t = Tr.t(k); return t.equals(k) ? imp : t; }
  static String phaseName(String ph) { final String k = "phase." + ph, t = Tr.t(k); return t.equals(k) ? ph : t; }

  String isolatedReport(String playerSide) {
    final java.util.Map<String, List<Game.Block>> where = Game.byArea();
    final java.util.Map<String, Character> st = Game.stored();
    final String side = sideOf(playerSide);
    final List<String> out = new ArrayList<>();
    for (Game.Block b : Game.blocks()) {
      if (!b.onMap() || b.area() == null || !b.side().equals(side)) continue;
      if (!Game.inLoc(b, where, st)) out.add(Tr.t("report.unitIn", b.u.name, b.area().title));
    }
    return out.isEmpty() ? Tr.t("report.noIsolated", Tr.side(side)) : Tr.t("report.isolated", Tr.side(side), String.join("; ", out));
  }

  Command setControl(Data.Area a, char faction) {
    if (a == null) return new NullCommand();
    final java.util.Map<String, Character> st = Game.stored();
    st.put(a.id, faction);
    return Game.set("Control", Game.encodeControl(st)).append(Ops.log(a.title + " is set to " + Game.factionName(faction)
                                                                      + " control by hand."));
  }

  static final String[][] OPTIONS = {
    {"OR2", "OR 2.0 Cavalry Charge"}, {"OR6", "OR 6.0 Languages"}, {"OR8", "OR 8.0 Combined Attack"},
    {"OR9", "OR 9.0 Morale (and Demoralization)"}, {"OR10", "OR 10.0 Prussian Arrivals vary"}};

  Command options(Set<String> on) {
    on.remove("");
    final List<String> names = new ArrayList<>();
    for (String[] o : OPTIONS) if (on.contains(o[0])) names.add(o[1]);
    return Game.set("Options", on).append(Ops.log("Optional rules in use: " + (names.isEmpty() ? "none" : String.join(", ", names)) + "."));
  }

  // ------------------------------------------------------------------ dialogs (the menu's)

  /**
   * The contested Areas that may still fight this Impulse: a Battle lasts one round only (6.2.3.1.10: "Battle lasts for
   * 1 round only"), so an Area that has fought this Impulse is not offered again (Mark, 3 Dec 2026: "you seem to allow
   * multiple rounds of battle").
   */
  static List<String> battleAreas() {
    final List<String> out = new ArrayList<>();
    final Set<String> fought = Game.setProp("Battles");
    // when the Battles left are only enough for the mandatory ones, only those are offered (6.2.3; the review, 4 Dec
    // 2026: an optional Battle fought first left a new engagement that could never be resolved)
    final List<String> due = battlesDue();
    final boolean onlyDue = !due.isEmpty() && battlesLeft() <= due.size();
    for (String id : Game.contestedNow()) if (!fought.contains(id) && (!onlyDue || due.contains(id))) out.add(id);
    return out;
  }

  void battleDialog() {
    final List<String> titles = new ArrayList<>();
    for (String id : battleAreas()) titles.add(Data.AREAS.get(id).title);
    if (titles.isEmpty()) {
      final String why = Game.contestedNow().isEmpty() ? "tell.noContested" : "tell.allFought";
      Ops.tell(Tr.t(why));
      return;
    }
    final JComboBox<String> area = new JComboBox<>(titles.toArray(new String[0]));
    final JPanel p = new JPanel();
    p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
    p.add(new JLabel(Tr.t("dlg.battle.in")));
    p.add(area);
    // the first Battle ends the Movement Phase for good (6.0; the review, 4 Dec 2026)
    if (Game.setProp("Battles").isEmpty()) p.add(Bar.wrapped(Tr.t("dlg.battle.endsMovement"), 380));
    final JPanel guns = new JPanel();
    guns.setLayout(new BoxLayout(guns, BoxLayout.Y_AXIS));
    p.add(new JLabel("<html><body style='width:320px'>" + Tr.t("dlg.battle.guns") + "</body></html>"));
    p.add(guns);
    final List<JCheckBox> boxes = new ArrayList<>();
    final Runnable fill = () -> {
      guns.removeAll(); boxes.clear();
      final Data.Area a = Data.byTitle((String) area.getSelectedItem());
      final String side = Game.prop("ImpulseSide").isEmpty() ? sideOf(mySide()) : Game.prop("ImpulseSide");
      for (Game.Block g : Battle.eligibleGuns(a, side)) {
        final JCheckBox cb = new JCheckBox(html(Tr.t("dlg.battle.gun", g.u.name, g.value(), g.area().title)));   // wrapped (the review)
        cb.putClientProperty("id", g.u.id);
        boxes.add(cb); guns.add(cb);
      }
      // Artillery or Leaders beside the Area that may still be revealed to activate them (before the first Battle
      // only: 3.10.1 Artillery in the Movement Phase, 3.9.1 Leaders in the Activation Phase; Mark, 4 Dec 2026)
      for (Game.Block g : revealable(a, side)) {
        final JCheckBox cb = new JCheckBox(html(Tr.t(g.u.artillery() ? "dlg.battle.revealGun" : "dlg.battle.revealLeader",
                                                     g.u.name, g.area().title)));
        cb.putClientProperty("id", g.u.id);
        cb.putClientProperty("reveal", Boolean.TRUE);
        boxes.add(cb); guns.add(cb);
      }
      if (boxes.isEmpty()) guns.add(new JLabel(html(Tr.t("dlg.none"))));
      guns.revalidate(); guns.repaint();
      Moves.battleArea = a;                       // the Area lit on the map while it is chosen (Mark, 4 Dec 2026)
      Moves.repaintAll();
    };
    area.addActionListener(e -> { fill.run(); javax.swing.SwingUtilities.getWindowAncestor(p).pack(); });
    fill.run();
    final int ok;
    try {
      ok = JOptionPane.showConfirmDialog(GameModule.getGameModule().getPlayerWindow(), p, Tr.t("dlg.battle.title"),
                                         JOptionPane.OK_CANCEL_OPTION);
    }
    finally {
      Moves.battleArea = null;
      Moves.repaintAll();
    }
    if (ok != JOptionPane.OK_OPTION) return;
    final List<String> ids = new ArrayList<>(), reveal = new ArrayList<>();
    for (JCheckBox cb : boxes) {
      if (!cb.isSelected()) continue;
      final String id = (String) cb.getClientProperty("id");
      if (cb.getClientProperty("reveal") != null) reveal.add(id);
      if (cb.getClientProperty("reveal") == null || Game.byId(id).u.artillery()) ids.add(id);
    }
    final Data.Area a = Data.byTitle((String) area.getSelectedItem());
    GameModule.getGameModule().sendAndLog(battleRevealing(a, reveal, ids));
    Guide.hint();
  }

  /** The attacker's blocks beside the Area that may be revealed now to add to its Battle (see {@link #canActivate}). */
  static List<Game.Block> revealable(Data.Area a, String side) {
    final List<Game.Block> out = new ArrayList<>();
    if (a == null) return out;
    final java.util.Map<String, List<Game.Block>> where = Game.byArea();
    for (String n : a.adj) {
      for (Game.Block g : where.getOrDefault(n, new ArrayList<>())) {
        if (!g.side().equals(side) || !(g.u.artillery() || "TL".equals(g.u.type))) continue;
        if (canActivate(g)) out.add(g);
      }
    }
    return out;
  }

  /** Reveals (activates) these blocks first, then fights the Battle with the committed Artillery. */
  Command battleRevealing(Data.Area a, List<String> reveal, List<String> committed) {
    Command c = new NullCommand();
    for (String id : reveal) {
      final Command r = Bar.reveal(Game.byId(id));
      if (r != null) c = c.append(r);
    }
    return c.append(battleStaged(a, committed));
  }

  private void cheminDialog() {
    final List<String> titles = new ArrayList<>();
    for (Data.Area a : Data.AREAS.values()) if (!a.chemin.isEmpty()) titles.add(a.title);
    final Object pick = JOptionPane.showInputDialog(GameModule.getGameModule().getPlayerWindow(),
      Tr.t("dlg.chemin.ask"), Tr.t("dlg.chemin.title"), JOptionPane.QUESTION_MESSAGE, null,
      titles.toArray(), titles.get(0));
    if (pick != null) GameModule.getGameModule().sendAndLog(act("chemin", Data.byTitle((String) pick).id));
  }

  private void reorganizeDialog() {
    final String[] fs = {"French", "British", "Prussian"};
    final String[] shown = sideNames(fs);
    final Object pick = JOptionPane.showInputDialog(GameModule.getGameModule().getPlayerWindow(),
      "<html><body style='width:320px'>" + Tr.t("dlg.reorg.ask") + "</body></html>",
      Tr.t("dlg.reorg.title"), JOptionPane.QUESTION_MESSAGE, null, shown, "French".equals(sideOf(mySide())) ? shown[0] : shown[1]);
    final int i = Arrays.asList(shown).indexOf(pick);
    if (i >= 0) { GameModule.getGameModule().sendAndLog(reorganize(fs[i])); Guide.hint(); }
  }

  private void controlDialog() {
    final List<String> titles = new ArrayList<>();
    for (Data.Area a : Data.AREAS.values()) titles.add(a.title);
    final JComboBox<String> area = new JComboBox<>(titles.toArray(new String[0]));
    final String[] fs = {"French", "British", "Prussian"};
    final JComboBox<String> who = new JComboBox<>(sideNames(fs));
    final JPanel p = new JPanel();
    p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
    p.add(new JLabel(Tr.t("dlg.control.area"))); p.add(area); p.add(new JLabel(Tr.t("dlg.control.by"))); p.add(who);
    if (JOptionPane.showConfirmDialog(GameModule.getGameModule().getPlayerWindow(), p, Tr.t("dlg.control.title"),
                                      JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
    GameModule.getGameModule().sendAndLog(setControl(Data.byTitle((String) area.getSelectedItem()),
                                                     fs[who.getSelectedIndex()].charAt(0)));
  }

  /** Side or Faction names as the player reads them (the dialogs' lists; the choice is matched by position). */
  static String[] sideNames(String[] fs) {
    final String[] out = new String[fs.length];
    for (int i = 0; i < fs.length; i++) out[i] = Tr.side(fs[i]);
    return out;
  }

  /** An optional rule's name in the player's language (keys opt.OR2 ...), English if none. */
  static String optionName(String[] o) {
    final String k = "opt." + o[0], t = Tr.t(k);
    return t.equals(k) ? o[1] : t;
  }

  private void optionsDialog() {
    final Set<String> on = Game.setProp("Options");
    final JPanel p = new JPanel();
    p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
    final List<JCheckBox> boxes = new ArrayList<>();
    for (String[] o : OPTIONS) {
      final JCheckBox cb = new JCheckBox(optionName(o), on.contains(o[0]));
      cb.putClientProperty("id", o[0]);
      boxes.add(cb); p.add(cb);
    }
    p.add(new JLabel("<html><body style='width:320px'>" + Tr.t("dlg.options.byHand") + "</body></html>"));
    if (JOptionPane.showConfirmDialog(GameModule.getGameModule().getPlayerWindow(), p, Tr.t("dlg.options.title"),
                                      JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
    final Set<String> set = new LinkedHashSet<>();
    for (JCheckBox cb : boxes) if (cb.isSelected()) set.add((String) cb.getClientProperty("id"));
    GameModule.getGameModule().sendAndLog(options(set));
  }

  /** Moves a block into an Area as a drag onto the map would, with the rules checks (used by the tests). */
  public Command moveTo(GamePiece p, String areaId) {
    final Move m = before(p);
    final Data.Area a = Data.AREAS.get(areaId);
    final Game.Block b = Game.block(p);
    FIRED.clear();
    Command c = Ops.place(b, a, Ops.spotFor(a, b.faction()));
    c = vet(c.append(moved(Arrays.asList(m))));
    FIRED.clear();
    return c;
  }

  /** For RulesMover: where each dragged block was before the move. */
  static Move before(GamePiece p) {
    final Game.Block b = Game.block(p);
    if (b == null) return null;
    final String map = p.getMap() == null ? "" : p.getMap().getMapName();
    return new Move(b, map, Game.areaOf(b.p), !Game.MAIN.equals(map) || Game.offBoard(p.getPosition()));
  }
}
