package waterloo200;

import VASSAL.build.GameModule;
import VASSAL.build.module.documentation.BrowserHelpFile;

import java.io.InputStream;

/**
 * Help > How to use this module in the player's language (stage 2, part E). The English page is help/index.html;
 * each translation is help/&lt;lang&gt;/index.html (help/README.md). At startup the Browser Help File's starting page
 * is pointed at the player's language when the module carries it. Every translated page links to the English
 * original, and the English page lists the translations (Mark, 3 Dec 2026: always a standard way to see the original).
 */
final class HelpPage {
  private HelpPage() { }

  /** The languages the module's help comes in besides English (the folders under help/). */
  static final String[] LANGS = {"da", "de", "es", "fr", "it", "ja", "ko", "nl", "pl", "zh"};

  /** The starting page for this language: "&lt;lang&gt;/index.html" when carried, else "index.html". */
  static String page(String lang) {
    for (String l : LANGS) {
      if (!l.equals(lang)) continue;
      try (InputStream in = GameModule.getGameModule().getDataArchive().getInputStream("help/" + l + "/index.html")) {
        if (in != null) return l + "/index.html";
      } catch (Exception e) {
        return "index.html";
      }
    }
    return "index.html";
  }

  static void install() {
    final String page = page(Tr.lang());
    if ("index.html".equals(page)) return;
    for (BrowserHelpFile h : GameModule.getGameModule().getAllDescendantComponentsOf(BrowserHelpFile.class)) {
      // the module's one Browser Help File (its contents attribute cannot be read back, so known by its starting page)
      if ("index.html".equals(h.getAttributeValueString(BrowserHelpFile.STARTING_PAGE))) h.setAttribute(BrowserHelpFile.STARTING_PAGE, page);
    }
  }
}
