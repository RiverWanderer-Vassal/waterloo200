package waterloo200;

import VASSAL.Info;
import VASSAL.build.GameModule;
import VASSAL.build.module.GameComponent;
import VASSAL.chat.ChatServerConnection;
import VASSAL.chat.Player;
import VASSAL.chat.Room;
import VASSAL.command.Command;
import VASSAL.configure.StringEnumConfigurer;
import waterloo200.discord.DiscordActivity;
import waterloo200.discord.DiscordPresence;

import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * The player's Discord status (Mark, 3 Dec 2026: "add discord integration and help me establish an icon on discord for
 * that"): "Playing Vassal", then "Waterloo 200" and "Solo vs the bot · Turn 3 (15:00 to 17:00)", with the game's
 * picture and the Vassal logo as its badge.
 *
 * <p>Follows cc-ue-core's standard (docs/standards.md, "Discord status"; core v0.50.0): the one shared Discord
 * application, "Vassal", where each module has its own picture (here the key {@code waterloo200}, the splash, uploaded
 * by Mark); the module preference "Show on my Discord status" with the same keys and levels (the battle level is "the
 * game and the turn" here, as Waterloo 200 has one battle); the Player only, never the Editor; never
 * {@code getUserId()} (it is the player's password: other players' names come from the server room); the window last
 * brought to the front wins when several modules are open; silent when Discord is absent; {@code -DVASSAL.discord=false}
 * turns it off. The transport, {@code waterloo200.discord}, is cc-ue-core's {@code ccue.discord} (00e90b2) with only the
 * package changed. No buttons: the module is private, and the C&C Discord's Find a game is not for this game.
 */
public final class DiscordStatus implements GameComponent {
  /** Vassal's Discord application, "Vassal" (Mark's account). The ID is public. */
  public static final String APPLICATION_ID = "1575791165649715240";
  /** This module's picture and the Vassal logo, in the application's Rich Presence art assets. */
  public static final String ASSET = "waterloo200", VASSAL_IMAGE = "vassal";

  public static final String PREF_KEY = "DiscordStatus";
  public static final String NOTHING = "nothing", GAME = "game", TURN = "battle", EVERYTHING = "everything";
  static final String[] LEVELS = {NOTHING, GAME, TURN, EVERYTHING};
  static final String[] LABELS = {"Nothing", "The game only", "The game and the turn",
                                  "Everything, including other players’ names"};
  public static final String SYSTEM_PROPERTY = "VASSAL.discord";
  private static final int REFRESH_MILLIS = 15_000;

  private static DiscordStatus running;

  private final GameModule module;
  private StringEnumConfigurer pref;
  private DiscordPresence presence;
  private final long moduleStart = System.currentTimeMillis() / 1000;
  private long gameStart = moduleStart;

  /** Starts the status, once (Engine.addTo). Nothing in the Editor, with -DVASSAL.discord=false, or on any trouble. */
  static void start() {
    if ("false".equalsIgnoreCase(System.getProperty(SYSTEM_PROPERTY)) || running != null) return;
    try {
      final GameModule gm = GameModule.getGameModule();
      if (gm == null || gm.isEditorOpen()) return;
      running = new DiscordStatus(gm);
    }
    catch (RuntimeException | LinkageError e) {
      running = null;
    }
  }

  /** Something the status shows has changed (turn, phase, a log opened): works it out again. Any thread. */
  static void changed() {
    final DiscordStatus s = running;
    if (s == null) return;
    if (SwingUtilities.isEventDispatchThread()) s.refresh(false);
    else SwingUtilities.invokeLater(() -> s.refresh(false));
  }

  /** Clears the status and stops (the module is closing). */
  static void stop() {
    final DiscordStatus s = running;
    running = null;
    if (s != null && s.presence != null) { s.presence.clear(); s.presence.stop(); }
  }

  private DiscordStatus(GameModule gm) {
    module = gm;
    if (gm.getPrefs().getOption(PREF_KEY) == null) {
      pref = new StringEnumConfigurer(PREF_KEY, "Show on my Discord status (with the Discord app open on this computer)",
                                      LABELS);
      gm.getPrefs().addOption(View.TAB, pref);
      if (pref.getValueString() == null || pref.getValueString().isEmpty()) pref.setValue(LABELS[2]);
      pref.addPropertyChangeListener(e -> refresh(false));
    }
    gm.getGameState().addGameComponent(this);
    final JFrame frame = gm.getPlayerWindow();
    if (frame != null) frame.addWindowListener(new WindowAdapter() {
      @Override public void windowActivated(WindowEvent e) { refresh(true); }
    });
    // picks up what nothing tells us about, such as a turn ending or players joining the room
    final Timer timer = new Timer(REFRESH_MILLIS, e -> refresh(false));
    timer.setRepeats(true);
    timer.start();
    refresh(false);
  }

  @Override public void setup(boolean gameStarting) {
    gameStart = System.currentTimeMillis() / 1000;
    refresh(false);
  }

  @Override public Command getRestoreCommand() { return null; }

  /** The stored level as one of LEVELS (its label, or the level itself); the default is the turn level. */
  static String levelOf(String v) {
    for (int i = 0; i < LEVELS.length; i++) if (LEVELS[i].equalsIgnoreCase(String.valueOf(v)) || LABELS[i].equals(v)) return LEVELS[i];
    return TURN;
  }

  private void refresh(boolean reassert) {
    try {
      final String level = levelOf(pref == null ? null : pref.getValueString());
      if (NOTHING.equals(level)) {
        if (presence != null) { presence.clear(); presence.stop(); presence = null; }
        return;
      }
      final DiscordActivity a = facts(level).toActivity();
      if (presence == null) presence = new DiscordPresence(APPLICATION_ID);
      if (reassert) presence.reassert(a); else presence.set(a);
    }
    catch (RuntimeException | LinkageError e) {
      // never trouble the player with the status
    }
  }

  private Facts facts(String level) {
    final Facts f = new Facts();
    f.level = level;
    f.version = module.getGameVersion();
    f.vassalVersion = Info.getVersion();
    f.open = module.getGameState().isGameStarted();
    if (f.open) {
      f.deployed = "true".equals(Game.prop("Deployed"));
      f.turn = Game.intProp("Turn", 0);
      f.over = "Over".equals(Game.prop("Phase"));
      f.bot = !Bot.sides().isEmpty();
    }
    f.reviewing = module.getGameFileMode() == GameModule.GameFileMode.REPLAYING_GAME;
    f.online = module.isMultiplayerConnected();
    f.otherPlayers = otherPlayers();
    f.start = f.open ? gameStart : moduleStart;
    return f;
  }

  /** The other players' names in our server room, or null when not in one. Never getUserId(). */
  private List<String> otherPlayers() {
    if (!(module.getServer() instanceof ChatServerConnection)) return null;
    final ChatServerConnection server = (ChatServerConnection) module.getServer();
    if (!server.isConnected()) return null;
    final Room room = server.getRoom();
    if (room == null) return null;
    final Player me = server.getUserInfo();
    final List<String> names = new ArrayList<>();
    for (Player p : room.getPlayerList()) if (me == null || !p.equals(me)) names.add(p.getName());
    return names;
  }

  /** Everything the status is made from, apart from Vassal, so the lines can be tested on their own. */
  static final class Facts {
    String level = TURN;
    String version, vassalVersion;
    boolean open, deployed, over, bot, reviewing, online;
    int turn;
    List<String> otherPlayers;
    long start;

    DiscordActivity toActivity() {
      final boolean turnLevel = TURN.equals(level) || EVERYTHING.equals(level);
      final boolean everything = EVERYTHING.equals(level);
      String state;
      if (reviewing) state = "Reviewing a log";
      else if (!open) state = "Opening a game";
      else if (!deployed) state = "Setting up";
      else {
        final int others = otherPlayers == null ? 0 : otherPlayers.size();
        if (online) {
          if (everything && others > 0) state = "Online vs " + String.join(", ", otherPlayers);
          else if (others > 0) state = "Online · " + (others + 1) + " players";
          else state = "Online";
        }
        else state = turnLevel && bot ? "Solo vs the bot" : "Solo";
        if (turnLevel) {
          if (over) state += " · Game over";
          else if (turn >= 1 && turn <= 5) state += " · Turn " + turn + " " + Engine.timesOf(turn);
        }
      }
      final String moduleText = version == null || version.trim().isEmpty() ? "Waterloo 200" : "Waterloo 200 " + version;
      return DiscordActivity.builder().details("Waterloo 200").state(state).startTimestamp(start)
                            .largeImage(ASSET, moduleText).smallImage(VASSAL_IMAGE, "Vassal " + vassalVersion).build();
    }
  }
}
