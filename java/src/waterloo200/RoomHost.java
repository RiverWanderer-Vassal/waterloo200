package waterloo200;

import java.text.MessageFormat;
import java.util.Arrays;
import java.util.List;

import vbase.room.TurnBased;

/**
 * Turn-based play on the server for Waterloo 200 (docs/core-rules.md "Turn-based play", vassal-base vbase.room; Mark,
 * 9 Dec 2026: "Adopt multiplayer support (fairplay, play by turn ...) for core and all vassal modules"). Two seats,
 * French and Allies; the room lets only the side whose decision comes next move (the bar's actor: the side to play an
 * Impulse, the side taking its Battle losses, the Allies answering the Chemin Creux, the side reorganizing). The
 * rules' check-warn-log enforcement is unchanged: the room carries whatever Vassal logs.
 */
final class RoomHost implements TurnBased.Host {
  static final RoomHost INSTANCE = new RoomHost();

  @Override public String serviceModule() { return "Waterloo200"; }
  @Override public String label() { return "Waterloo, 18 June 1815"; }
  @Override public List<String> sides() { return Arrays.asList("French", "Allies"); }
  @Override public boolean bot() { return !Bot.sides().isEmpty(); }
  /** Tools › Anyone up for a game? in the player's language (data/i18n/ui room.ask.*); the room's other words, and
   *  any language without its own, stay vbase's English. MessageFormat, as vbase formats its English. */
  @Override public String text(String key, Object... args) {
    final String k = "room." + key;
    if (!key.startsWith("ask.") || !Tr.has(k)) return null;
    final String p = Tr.t(k);
    return args.length == 0 ? p : MessageFormat.format(p.replace("'", "''"), args);
  }
  @Override public String turn() { final String t = Game.prop("Turn"); return t.isEmpty() ? null : t; }

  @Override public String awaiting() {
    final String phase = Game.prop("Phase");
    if ("Over".equals(phase)) return null;
    if (!"true".equals(Game.prop("Deployed"))) return "French";     // the deployment, then the French first Impulse (4.0)
    final String a = Bar.actor();
    if (a != null) return a;
    if ("Reorganization".equals(phase)) { final String ini = Game.prop("Initiative"); return ini.isEmpty() ? "French" : ini; }
    return "French";
  }
}
