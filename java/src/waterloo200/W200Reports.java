package waterloo200;

import VASSAL.build.GameModule;

import java.util.List;

/**
 * Waterloo 200's side of the reports (vmcore.Reports, which core lifts into every module): the service's id, the names,
 * the texts in the player's language (data/i18n/ui, keys report.* and test.*), where the game stands and the categories
 * of Help › Report an issue or request.
 */
final class W200Reports extends vmcore.Reports.Host {
  @Override public String module() { return "Waterloo200"; }
  @Override public String name() { return "Waterloo 200"; }
  @Override public String prefix() { return "waterloo200"; }
  @Override public String t(String key, Object... args) { return Tr.t(key, args); }
  @Override public String en(String key, Object... args) { return Tr.en(key, args); }
  @Override public String lang() { return Tr.lang(); }
  @Override public String prefsNode() { return "waterloo200/report"; }
  @Override public String relayProperty() { return "waterloo200.reportRelay"; }
  @Override public boolean testing() { return Boolean.getBoolean("w200.test") || java.awt.GraphicsEnvironment.isHeadless(); }
  @Override public List<String> categories() {
    return List.of("rules", "moves", "battle", "bot", "screen", "install", "other", "request");
  }

  /** Where the player is in the game, in English: "Turn 3, Impulse phase", or that no game is open. */
  @Override public String whereNow() {
    try {
      if (!GameModule.getGameModule().getGameState().isGameStarted()) return "No game open";
      final String t = Game.prop("Turn"), ph = Game.prop("Phase");
      return "Turn " + (t == null || t.isEmpty() ? "?" : t) + (ph == null || ph.isEmpty() ? "" : ", " + ph + " phase");
    } catch (RuntimeException e) { return ""; }
  }
}
