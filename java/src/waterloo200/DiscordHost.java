package waterloo200;

import vbase.discord.DiscordStatus;

/**
 * Waterloo 200's Discord status (Mark, 3 Dec 2026: "add discord integration"), through the shared vbase.discord
 * (docs/core-rules.md "Discord status"; Mark, 9 Dec 2026): "Playing Vassal", "Waterloo 200", then a line such as
 * "Solo vs the bot · Turn 3 (15:00 to 17:00)", with the game's picture ({@code waterloo200}) and the Vassal badge.
 * The preference keeps its key and levels, so players' settings carry over from the module's earlier status.
 */
final class DiscordHost implements DiscordStatus.Host {
  static final DiscordHost INSTANCE = new DiscordHost();

  @Override public String name() { return "Waterloo 200"; }
  @Override public String asset() { return "waterloo200"; }
  @Override public String prefsTab() { return View.TAB; }
  @Override public boolean settingUp() { return !"true".equals(Game.prop("Deployed")); }
  @Override public boolean bot() { return !Bot.sides().isEmpty(); }
  @Override public boolean over() { return "Over".equals(Game.prop("Phase")); }
  /** A turn-based game on the server: "Your move" or whose move it is (vbase.room). */
  @Override public String turnBased() { return vbase.room.TurnBased.status(); }
  @Override public String turn() {
    final int t = Game.intProp("Turn", 0);
    return t >= 1 && t <= 5 ? "Turn " + t + " " + Engine.timesOf(t) : null;
  }
}
