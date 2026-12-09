package waterloo200;

import vbase.fair.FairPlay;

/**
 * Fair Play draws for Waterloo 200 (docs/core-rules.md "Fair Play dice", vassal-base vbase.fair; Mark, 9 Dec 2026:
 * "Adopt multiplayer support (fairplay ...) for core and all vassal modules"). Waterloo 200 rolls no dice: its random
 * results are draws (the deployment 4.0, Reinforcements 5.0, the Chemin Creux 6.2.3.1.2, the Prussian arrivals 5.1 and
 * OR 10.0), made through Ops.random. Between people on different computers each is secured by the service; solo and
 * bot games draw locally. The label is the scenario only, never a player's name.
 */
final class FairHost implements FairPlay.Host {
  static final FairHost INSTANCE = new FairHost();

  @Override public String serviceModule() { return "Waterloo200"; }
  @Override public String label() { return "Waterloo, 18 June 1815"; }
  @Override public String prefsTab() { return View.TAB; }
}
