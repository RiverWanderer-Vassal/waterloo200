import VASSAL.build.GameModule;

import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.Channels;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/**
 * Checks of the Discord status (DiscordStatus.java): the lines for each state and level, and one status sent through
 * the transport to a stand-in for the Discord app's socket. The module's own status is off in the tests
 * (-DVASSAL.discord=false, set by Check), so a test run never changes the Discord status of whoever runs it.
 */
public class CheckDiscord extends VassalTest {

  static ClassLoader loader() { return CheckRules.engine.getClass().getClassLoader(); }

  /** The status JSON for these facts (field name, value pairs). */
  static String lines(Object... kv) throws Exception {
    final Class<?> c = loader().loadClass("waterloo200.DiscordStatus$Facts");
    final Constructor<?> k = c.getDeclaredConstructor();
    k.setAccessible(true);
    final Object f = k.newInstance();
    set(f, "version", "1.0");
    set(f, "vassalVersion", "3.8.0");
    set(f, "start", 1000L);
    for (int i = 0; i < kv.length; i += 2) set(f, (String) kv[i], kv[i + 1]);
    final java.lang.reflect.Method m = c.getDeclaredMethod("toActivity");
    m.setAccessible(true);
    final Object a = m.invoke(f);
    return (String) a.getClass().getMethod("toJson").invoke(a);
  }

  static void set(Object o, String name, Object v) throws Exception {
    final Field f = o.getClass().getDeclaredField(name);
    f.setAccessible(true);
    f.set(o, v);
  }

  static String state(String json) {
    final int i = json.indexOf("\"state\":\"");
    return i < 0 ? null : json.substring(i + 9, json.indexOf('"', i + 9));
  }

  static void run(GameModule gm) throws Exception {
    expect("Discord status off in the tests", System.getProperty("VASSAL.discord"), "false");
    final String start = lines("open", false);
    expect("Discord: line 2 is the game", start.contains("\"details\":\"Waterloo 200\""), true);
    expect("Discord: the game's picture and the Vassal badge",
           start.contains("\"large_image\":\"waterloo200\",\"large_text\":\"Waterloo 200 1.0\",\"small_image\":\"vassal\",\"small_text\":\"Vassal 3.8.0\""), true);
    expect("Discord: no buttons", start.contains("buttons"), false);
    expect("Discord: before a game", state(start), "Opening a game");
    expect("Discord: setup", state(lines("open", true)), "Setting up");
    expect("Discord: solo, turn level", state(lines("open", true, "deployed", true, "turn", 3)), "Solo · Turn 3 (15:00 to 17:00)");
    expect("Discord: vs the bot", state(lines("open", true, "deployed", true, "turn", 1, "bot", true)), "Solo vs the bot · Turn 1 (11:00 to 13:00)");
    expect("Discord: game level hides the turn and bot", state(lines("level", "game", "open", true, "deployed", true, "turn", 3, "bot", true)), "Solo");
    expect("Discord: game over", state(lines("open", true, "deployed", true, "turn", 5, "over", true)), "Solo · Game over");
    expect("Discord: online, names hidden", state(lines("open", true, "deployed", true, "turn", 2, "online", true, "otherPlayers", List.of("Bob"))),
           "Online · 2 players · Turn 2 (13:00 to 15:00)");
    expect("Discord: online, names at Everything", state(lines("level", "everything", "open", true, "deployed", true, "turn", 2, "online", true,
           "otherPlayers", List.of("Bob"))), "Online vs Bob · Turn 2 (13:00 to 15:00)");
    expect("Discord: reviewing a log", state(lines("reviewing", true, "open", true, "deployed", true, "turn", 2)), "Reviewing a log");
    final java.lang.reflect.Method level = loader().loadClass("waterloo200.DiscordStatus").getDeclaredMethod("levelOf", String.class);
    level.setAccessible(true);
    expect("Discord: level from its label", level.invoke(null, "The game only"), "game");
    expect("Discord: level Nothing", level.invoke(null, "Nothing"), "nothing");
    expect("Discord: default level", level.invoke(null, (Object) null), "battle");
    transport();
  }

  /** One status through DiscordPresence and DiscordPipe to a stand-in Discord socket: handshake, then SET_ACTIVITY. */
  static void transport() throws Exception {
    final Path dir = Files.createTempDirectory("w200discord");
    final Path sock = dir.resolve("discord-ipc-0");
    final BlockingQueue<String> got = new LinkedBlockingQueue<>();
    final ServerSocketChannel server = ServerSocketChannel.open(StandardProtocolFamily.UNIX);
    server.bind(UnixDomainSocketAddress.of(sock));
    final Thread t = new Thread(() -> {
      try (SocketChannel c = server.accept()) {
        final InputStream in = Channels.newInputStream(c);
        final OutputStream out = Channels.newOutputStream(c);
        while (true) {
          final byte[] hdr = in.readNBytes(8);
          if (hdr.length < 8) return;
          final ByteBuffer b = ByteBuffer.wrap(hdr).order(ByteOrder.LITTLE_ENDIAN);
          final int op = b.getInt();
          final String json = new String(in.readNBytes(b.getInt()), StandardCharsets.UTF_8);
          got.add(op + " " + json);
          final String nonce = op == 0 ? null : json.replaceAll(".*\"nonce\":\"([^\"]*)\".*", "$1");
          write(out, op == 0 ? "{\"cmd\":\"DISPATCH\",\"data\":{\"v\":1},\"evt\":\"READY\",\"nonce\":null}"
                             : "{\"cmd\":\"SET_ACTIVITY\",\"data\":null,\"evt\":null,\"nonce\":\"" + nonce + "\"}");
        }
      }
      catch (Exception e) { /* closed */ }
    }, "fake-discord");
    t.setDaemon(true);
    t.start();

    final Class<?> pipe = loader().loadClass("waterloo200.discord.DiscordPipe");
    final Class<?> opener = loader().loadClass("waterloo200.discord.DiscordPipe$Opener");
    final java.lang.reflect.Method openUnix = pipe.getDeclaredMethod("openUnix", List.class);
    openUnix.setAccessible(true);
    final Object op = Proxy.newProxyInstance(loader(), new Class<?>[] {opener}, (p, m, args) ->
      "open".equals(m.getName()) ? openUnix.invoke(null, List.of(dir)) : null);
    final Class<?> pres = loader().loadClass("waterloo200.discord.DiscordPresence");
    final Constructor<?> k = pres.getDeclaredConstructor(String.class, opener, long.class, long.class, long.class, long.class, LongSupplier.class);
    k.setAccessible(true);
    final LongSupplier clock = System::currentTimeMillis;
    final Object presence = k.newInstance("1575791165649715240", op, 0L, 1000L, 1000L, 5000L, clock);

    final Class<?> facts = loader().loadClass("waterloo200.DiscordStatus$Facts");
    final Constructor<?> fk = facts.getDeclaredConstructor();
    fk.setAccessible(true);
    final Object f = fk.newInstance();
    set(f, "open", true); set(f, "deployed", true); set(f, "turn", 4); set(f, "vassalVersion", "3.8.0");
    final java.lang.reflect.Method ta = facts.getDeclaredMethod("toActivity");
    ta.setAccessible(true);
    final Object activity = ta.invoke(f);
    pres.getMethod("set", activity.getClass()).invoke(presence, activity);

    final String hello = got.poll(5, TimeUnit.SECONDS);
    expect("Discord: handshake with the Vassal application", hello != null && hello.startsWith("0 ") && hello.contains("\"client_id\":\"1575791165649715240\""), true);
    final String sent = got.poll(5, TimeUnit.SECONDS);
    expect("Discord: status sent", sent != null && sent.contains("SET_ACTIVITY") && sent.contains("Solo · Turn 4 (17:00 to 19:00)"), true);
    pres.getMethod("stop").invoke(presence);
    server.close();
    Files.deleteIfExists(sock);
    Files.deleteIfExists(dir);
  }

  static void write(OutputStream out, String json) throws java.io.IOException {
    final byte[] body = json.getBytes(StandardCharsets.UTF_8);
    final ByteBuffer b = ByteBuffer.allocate(8 + body.length).order(ByteOrder.LITTLE_ENDIAN);
    b.putInt(1).putInt(body.length).put(body);
    out.write(b.array());
    out.flush();
  }
}
