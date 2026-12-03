package waterloo200;

import VASSAL.build.GameModule;

import java.io.BufferedInputStream;
import java.io.InputStream;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;

/**
 * Wooden-piece sounds (Mark, 3 Dec 2026: "sound effects for selecting / moving / removed blocks ? wooden piece effects
 * rather than historical real-world sounds"): a light tick when a block is picked up, a knock when it is set down, a
 * tip and slide when it is removed. Made by src/sounds.py (no recordings). Played on this computer only; off in the
 * Waterloo 200 menu, Accessibility, or Preferences. Never in the headless tests.
 */
final class Sounds {
  private Sounds() { }

  static final String PICK = "pick", PLACE = "place", REMOVE = "remove";
  private static final java.util.Map<String, byte[]> DATA = new java.util.HashMap<>();
  private static long last;

  static boolean on() { return !Boolean.FALSE.equals(View.pref(View.PSOUND)); }

  /** Plays one of the sounds, off the event thread; silently nothing where sound cannot play. */
  static void play(String name) {
    if (!on() || java.awt.GraphicsEnvironment.isHeadless() || Boolean.getBoolean("w200.test")) return;
    final long now = System.currentTimeMillis();
    if (PICK.equals(name) && now - last < 60) return;           // one tick, not a rattle
    last = now;
    final Thread t = new Thread(() -> {
      try {
        byte[] b;
        synchronized (DATA) {
          b = DATA.get(name);
          if (b == null) {
            try (InputStream in = GameModule.getGameModule().getDataArchive().getInputStream("sounds/" + name + ".wav")) {
              b = in.readAllBytes();
            }
            DATA.put(name, b);
          }
        }
        try (AudioInputStream a = AudioSystem.getAudioInputStream(new BufferedInputStream(new java.io.ByteArrayInputStream(b)))) {
          final Clip c = AudioSystem.getClip();
          c.addLineListener(e -> { if (e.getType() == javax.sound.sampled.LineEvent.Type.STOP) c.close(); });
          c.open(a);
          c.start();
        }
      }
      catch (Exception | LinkageError e) { /* no sound here: nothing */ }
    }, "W200 sound");
    t.setDaemon(true);
    t.start();
  }
}
