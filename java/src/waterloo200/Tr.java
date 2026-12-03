package waterloo200;

import VASSAL.build.GameModule;
import VASSAL.i18n.Resources;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

/**
 * The module's own words in the player's language (Mark, 3 Dec 2026: "support vassal languages", stage 2 of
 * "Everything, in stages"). The language is the one Vassal is set to (Preferences > General > User Interface
 * Language). The English is in data/i18n/ui/en.properties and each language in data/i18n/ui/&lt;lang&gt;.properties
 * (UTF-8), packed by src/build.py as w200/i18n/&lt;lang&gt;.properties; a text a language lacks is shown in English.
 * <p>
 * {@code t("bar.lessHelp")} gives a text; {@code t("bar.waiting", side, next)} fills {0}, {1}... (no other quoting,
 * so apostrophes are safe). Sides and factions go through {@link #side} ("French" is "Francesi" in Italian); the names
 * of leaders and places stay as printed on the board.
 */
public final class Tr {
  private Tr() { }

  private static final Map<String, Properties> TABLES = new HashMap<>();
  /** For the tests: a language to use instead of Vassal's. */
  static String forced;

  /** The player's language code (Vassal's), e.g. "it". */
  public static String lang() {
    if (forced != null) return forced;
    try { return Resources.getLocale().getLanguage(); } catch (Throwable e) { return "en"; }
  }

  /** The text for this key in the player's language, its {n} filled with args. */
  public static String t(String key, Object... args) {
    String s = table(lang()).getProperty(key);
    if (s == null) s = table("en").getProperty(key);
    if (s == null) s = key;
    for (int i = 0; i < args.length; i++) s = s.replace("{" + i + "}", String.valueOf(args[i]));
    return s;
  }

  /** The English text for this key, its {n} filled: for what every player reads alike (the shared chat log). */
  public static String en(String key, Object... args) {
    String s = table("en").getProperty(key);
    if (s == null) s = key;
    for (int i = 0; i < args.length; i++) s = s.replace("{" + i + "}", String.valueOf(args[i]));
    return s;
  }

  /** Whether the player's language has its own text for this key (else t gives the English). */
  static boolean has(String key) { return table(lang()).getProperty(key) != null; }

  /** A side or faction name (French, Allies, British, Prussian, Solitaire) in the player's language. */
  public static String side(String name) {
    if (name == null || name.isEmpty()) return "";
    final String k = "side." + name;
    return table("en").getProperty(k) == null ? name : t(k);
  }

  static synchronized Properties table(String lang) {
    return TABLES.computeIfAbsent(lang, l -> {
      final Properties p = new Properties();
      try (InputStream in = GameModule.getGameModule().getDataArchive().getInputStream("w200/i18n/" + l + ".properties")) {
        p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
      } catch (Throwable e) { /* no table for this language: English */ }
      return p;
    });
  }
}
