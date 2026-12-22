package waterloo200;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;

import VASSAL.build.GameModule;
import vbase.about.About;
import vbase.about.Privacy;

/**
 * Help › About Waterloo 200, the standard About (core-rules "About, Start Screen and Privacy"; vassal-base
 * docs/about.md; Mark, 13 Dec 2026): the box picture with the module's version (src/build.py makes images/about.png),
 * the heading, the notice, and Credits, Find a copy, Licence, Privacy and Close. Vento Nuovo Games has published no fan
 * or electronic-module policy (docs/copyright.md), so the notice has no policy line. Credits keeps the game's credits
 * and the module's history in the player's language (Tr: about.game, about.credits, about.history).
 * <p>
 * Placed by core's Vassal fix ({@code vbase.vassalfix.VassalFix.install(GameAbout::show)} in {@link Engine#addTo}).
 */
final class GameAbout {
  private GameAbout() { }

  static final String DESIGNER = "Emanuele Santandrea";
  static final String PUBLISHER = "Vento Nuovo Games";
  /** None published (web searches 2026-12-02 and 2026-12-12; docs/copyright.md). */
  static final String POLICY_NAME = "Fan Creation Policy";
  static final String POLICY_URL = null;
  /** The publisher's shop page for the game (linked from its Waterloo 200 page, checked 13 Dec 2026). */
  static final String FIND_COPY =
    "https://ventonuovo.ventonuovo.net/epages/15417.sf/en_US/?ObjectPath=/Shops/15417/Categories/Waterloo_200";
  /** The picture: the box art with the module's version beneath it (src/build.py). */
  static final String IMAGE = "about.png";
  static final String MAKER = "Mark Benson";
  static final String PRIVACY_UPDATED = "22 December 2026";
  /** What Waterloo 200 has: Fair Play draws, Report an issue, test reports, turn-based games and Discord status. */
  static final EnumSet<Privacy.Feature> FEATURES = EnumSet.of(Privacy.Feature.SECURE_DICE, Privacy.Feature.REPORTS,
    Privacy.Feature.TEST_REPORTS, Privacy.Feature.TURN_BASED, Privacy.Feature.DISCORD_STATUS);

  /** Opens the About (Help › About; the Mac application menu's About). */
  static void show() { About.show(null, spec()); }

  static About.Spec spec() {
    final GameModule gm = GameModule.getGameModule();
    final String game = gm.getGameName();
    return new About.Spec()
      .name(gm.getLocalizedGameName())
      .picture(About.image(IMAGE))
      .heading(About.heading(DESIGNER, game))
      .notice(About.notice(PUBLISHER, POLICY_NAME, POLICY_URL, game, DESIGNER))
      .credits(credits())
      .findCopy(FIND_COPY)
      .licence(raw("LICENSE.txt"))
      .privacy(Privacy.html(MAKER, FEATURES, PRIVACY_UPDATED));
  }

  /** The Credits page in the player's language: the game, its credits, and the module's history. */
  static String credits() {
    return Tr.t("about.game") + Tr.t("about.credits") + Tr.t("about.history", GameModule.getGameModule().getGameVersion());
  }

  /** A text file of the module, or null. */
  static String raw(String file) {
    try (InputStream in = GameModule.getGameModule().getDataArchive().getInputStream(file)) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
    catch (Exception e) {
      return null;
    }
  }
}
