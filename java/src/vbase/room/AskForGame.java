// BASE FILE: from RiverWanderer-Vassal/vassal-base at a release tag. Change it there, not in a copy.
package vbase.room;

import VASSAL.build.GameModule;
import VASSAL.chat.ChatServerConnection;
import VASSAL.chat.Player;
import VASSAL.chat.Room;
import VASSAL.tools.BrowserSupport;
import vbase.fair.DiceService;
import vbase.ui.ReadableButton;

import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * "Anyone up for a game?" (docs/rooms.md): a player signed in with Discord asks for an opponent from the Tools menu, and
 * the Fair Play service posts it in one channel of the Vassal Integration Services Discord server, naming the game
 * (fairplay-service src/ask.js). Started by {@link TurnBased}, so every module with turn-based play has it. The channel,
 * the modules that may ask and the off switch are the service's: nothing about them is built in here.
 *
 * <p>One ask per player. It comes down after a time the service sets, when the player takes it down, or when this
 * module sees that enough players have joined: in the player's room on Vassal's server, or in their turn-based game.
 */
final class AskForGame {
  /** How often this computer looks (at its own room and game, never the network) whether the game is full. */
  private static final int WATCH_MILLIS = 20_000;
  /** What the service takes for "how", in the order of the choices shown. */
  static final String[] HOW = {"either", "live", "turns"};

  private final TurnBased tb;
  private Timer watch;

  AskForGame(TurnBased tb) { this.tb = tb; }

  // ------------------------------------------------------------ the service

  /** What the service says about asking: switched on for this module, signed in, on the Discord server. */
  static final class Status {
    boolean on, linked;
    /** False only when Discord says the player is not on the server; then join is the way in. */
    boolean member = true;
    String name, join, channelUrl;
    int hours = 2;

    static Status of(Map<?, ?> m) {
      final Status s = new Status();
      s.on = Boolean.TRUE.equals(m.get("on")); s.linked = Boolean.TRUE.equals(m.get("linked"));
      s.member = !Boolean.FALSE.equals(m.get("member"));
      s.name = (String) m.get("name"); s.join = web(m.get("join")); s.channelUrl = web(m.get("channelUrl"));
      if (m.get("hours") instanceof Number) s.hours = Math.max(1, ((Number) m.get("hours")).intValue());
      return s;
    }

    /** Only a web address is ever opened in the browser. */
    private static String web(Object o) { return o instanceof String && ((String) o).startsWith("https://") ? (String) o : null; }
  }

  private Map<String, Object> body() {
    final Map<String, Object> b = new LinkedHashMap<>();
    b.put("secret", tb.identity().notesSecret());
    b.put("module", tb.host.serviceModule());
    return b;
  }

  Status status() throws Exception {
    try { return Status.of(RoomLink.obj(RoomLink.service(DiceService.url, "/lfg/status", body()))); }
    catch (DiceService.Refused e) { if (e.status == 404) return new Status(); throw e; }   // a service without it: off
  }

  /** Posts the ask (replacing this player's last one). Empty details are left out. */
  void post(String scenario, String side, String how, String note, String room) throws Exception {
    final Map<String, Object> b = body();
    put(b, "scenario", scenario, 100); put(b, "side", side, 40); put(b, "how", how, 10); put(b, "note", note, 200); put(b, "room", room, 80);
    RoomLink.service(DiceService.url, "/lfg/post", b);
  }

  void takeDown() throws Exception { RoomLink.service(DiceService.url, "/lfg/off", body()); }

  private static void put(Map<String, Object> b, String k, String v, int max) {
    if (v == null || v.trim().isEmpty()) return;
    final String s = v.trim();
    b.put(k, s.length() > max ? s.substring(0, max) : s);
  }

  /** What to tell the player about a refusal. */
  String why(Exception e) {
    if (e instanceof DiceService.Refused) {
      final DiceService.Refused r = (DiceService.Refused) e;
      if (r.banned()) return tb.t("ask.banned");
      if (r.signIn()) return tb.t("ask.signIn");
      if (r.status == 409) return tb.t("ask.join");
      if (r.status == 429) return tb.t(String.valueOf(r.getMessage()).contains("in a day") ? "ask.tooMany" : "ask.tooSoon");
      if (r.status == 503 || r.status == 404) return tb.t("ask.off");
    }
    return tb.t("ask.failed");
  }

  // ------------------------------------------------------------ when the game is full

  /** Whether enough players are in: as many as the sides, in the room on Vassal's server or in the turn-based game. */
  static boolean full(int sides, int othersInRoom, int seatsTaken) {
    final int need = Math.max(2, sides);
    return othersInRoom + 1 >= need || seatsTaken >= need;
  }

  private boolean full() {
    int taken = 0;
    if (tb.game != null && tb.last != null) for (RoomLink.Seat s : tb.last.seats) if (s.claimed) taken++;
    final Room r = room();
    return full(tb.host.sides().size(), r == null ? 0 : r.getPlayerList().size() - 1, taken);
  }

  /** The player's own room on Vassal's server; null when not connected or in the Main Room, where no game is shared. */
  private static Room room() {
    final GameModule gm = GameModule.getGameModule();
    if (gm == null || !(gm.getServer() instanceof ChatServerConnection)) return null;
    final ChatServerConnection server = (ChatServerConnection) gm.getServer();
    final Room r = server.isConnected() ? server.getRoom() : null;
    if (r == null || r.getName() == null || ChatServerConnection.DEFAULT_ROOM_NAME.equals(r.getName())
        || VASSAL.i18n.Resources.getString("Chat.main_room").equals(r.getName())) return null;
    final List<Player> in = r.getPlayerList();
    return in == null || in.isEmpty() ? null : r;
  }

  /** After an ask: takes it down once the game fills. A game already full when asking says nothing, so it is not watched for. */
  private void startWatch() {
    stopWatch();
    final boolean[] was = {full()};
    watch = new Timer(WATCH_MILLIS, e -> {
      final boolean now = full();
      if (!now) { was[0] = false; return; }
      if (was[0]) return;
      stopWatch();
      tb.net.execute(() -> {
        try { takeDown(); } catch (Exception x) { return; }   // it still comes down by itself
        SwingUtilities.invokeLater(() -> GameModule.getGameModule().warn(tb.t("ask.full.log")));
      });
    });
    watch.start();
  }

  private void stopWatch() { if (watch != null) { watch.stop(); watch = null; } }

  // ------------------------------------------------------------ the window

  /** Tools > Anyone up for a game?… On the event thread; the network never is. */
  void show() {
    final GameModule gm = GameModule.getGameModule();
    final boolean open = gm.getGameState().isGameStarted();
    final JPanel p = new JPanel(new GridBagLayout());
    final GridBagConstraints c = new GridBagConstraints();
    c.gridx = 0; c.gridy = 0; c.gridwidth = 2; c.anchor = GridBagConstraints.WEST; c.fill = GridBagConstraints.HORIZONTAL; c.insets = new Insets(4, 4, 4, 4);
    final JLabel intro = new JLabel(wrap(tb.t("ask.intro", 2))), status = new JLabel(wrap(tb.t("tb.discord.checking")));
    p.add(intro, c); c.gridy++;

    String label = null;
    if (open) try { label = tb.host.label(); } catch (RuntimeException ignored) { }
    if (gm.getGameName().equals(label)) label = null;   // a module with no scenarios: the post names the game already
    final JTextField scenario = new JTextField(label == null ? "" : label, 28), note = new JTextField(28);
    final List<String> sides = tb.host.sides(), shown = new ArrayList<>();
    shown.add(tb.t("ask.anySide")); shown.addAll(sides);
    final JComboBox<String> side = new JComboBox<>(shown.toArray(new String[0]));
    final JComboBox<String> how = new JComboBox<>(new String[] {tb.t("ask.how.either"), tb.t("ask.how.live"), tb.t("ask.how.turns")});
    final String[] names = {"ask.scenario", "ask.side", "ask.how", "ask.note"};
    final javax.swing.JComponent[] fields = {scenario, side, how, note};
    c.gridwidth = 1;
    for (int i = 0; i < names.length; i++) {
      final JLabel l = new JLabel(tb.t(names[i])); l.setLabelFor(fields[i]);
      l.setBorder(new javax.swing.border.EmptyBorder(0, 0, 0, 8));   // room for the last letter on a scaled screen
      c.gridx = 0; c.weightx = 0; p.add(l, c); c.gridx = 1; c.weightx = 1; p.add(fields[i], c); c.gridy++;
    }
    c.gridx = 0; c.gridwidth = 2;
    p.add(status, c); c.gridy++;
    final ReadableButton post = new ReadableButton(tb.t("ask.post")), down = new ReadableButton(tb.t("ask.takeDown")), go = new ReadableButton(tb.t("ask.channel"));
    final JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
    row.add(post); row.add(down); row.add(go);
    p.add(row, c);
    post.setEnabled(false); down.setEnabled(false); go.setEnabled(false);

    // the third button is the player's next step: sign in, join the Discord server, or open the channel
    final Runnable[] next = {null};
    go.addActionListener(e -> { if (next[0] != null) next[0].run(); });
    final Runnable[] load = {null};
    load[0] = () -> tb.net.execute(() -> {
      Status got; String err = null;
      try { got = status(); } catch (Exception e) { got = null; err = why(e); }
      final Status s = got; final String msg = err;
      SwingUtilities.invokeLater(() -> {
        final boolean ready = s != null && s.on && s.linked && s.member;
        post.setEnabled(ready); down.setEnabled(s != null && s.linked);
        next[0] = null;
        if (s == null) say(status, msg);
        else if (!s.on) say(status, tb.t("ask.off"));
        else if (!s.linked) {
          say(status, tb.t("ask.signIn")); go.setText(tb.t("tb.discord.signIn"));
          next[0] = () -> { tb.discordNotes(); load[0].run(); };
        }
        else if (!s.member) {
          say(status, tb.t("ask.join"));
          if (s.join != null) { go.setText(tb.t("ask.joinButton")); next[0] = () -> { BrowserSupport.openURL(s.join); go.setText(tb.t("tb.discord.refresh")); next[0] = load[0]; }; }
        }
        else {
          intro.setText(wrap(tb.t("ask.intro", s.hours)));
          say(status, tb.t("tb.discord.signedInAs", s.name)); go.setText(tb.t("ask.channel"));
          if (s.channelUrl != null) next[0] = () -> BrowserSupport.openURL(s.channelUrl);
        }
        go.setEnabled(next[0] != null);
        repack(p);
      });
    });

    post.addActionListener(e -> {
      final Room r = open ? room() : null;
      final String room = r == null ? null : r.getName(), sc = scenario.getText(), n = note.getText();
      final String sd = side.getSelectedIndex() <= 0 ? null : (String) side.getSelectedItem(), h = HOW[Math.max(0, how.getSelectedIndex())];
      post.setEnabled(false);
      say(status, tb.t("ask.posting"));
      tb.net.execute(() -> {
        String msg; boolean ok = false; boolean again = false;
        try { post(sc, sd, h, n, room); ok = true; msg = tb.t(room == null ? "ask.posted" : "ask.postedRoom"); }
        catch (Exception x) { msg = why(x); again = x instanceof DiceService.Refused && (((DiceService.Refused) x).status == 409 || ((DiceService.Refused) x).signIn()); }
        final String m = msg; final boolean posted = ok, reload = again;
        SwingUtilities.invokeLater(() -> {
          post.setEnabled(true); say(status, m); repack(p);
          if (posted) startWatch();
          if (reload) load[0].run();
        });
      });
    });
    down.addActionListener(e -> tb.net.execute(() -> {
      String msg;
      try { takeDown(); msg = tb.t("ask.down"); SwingUtilities.invokeLater(this::stopWatch); } catch (Exception x) { msg = why(x); }
      final String m = msg;
      SwingUtilities.invokeLater(() -> { say(status, m); repack(p); });
    }));

    load[0].run();
    JOptionPane.showOptionDialog(gm.getPlayerWindow(), p, tb.t("ask.title"), JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null,
      new Object[] {tb.t("ask.close")}, null);
  }

  private static void say(JLabel l, String text) { l.setText(wrap(text)); }

  /** Wrapped to the window's width; the text (which may hold a player's name) is never read as HTML. */
  static String wrap(String s) {
    return "<html><body style='width:360px'>" + String.valueOf(s).replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;") + "</body></html>";
  }

  /** The window grows with a longer message, never cutting it off. */
  private static void repack(JPanel p) { final java.awt.Window w = SwingUtilities.getWindowAncestor(p); if (w != null) w.pack(); }
}
