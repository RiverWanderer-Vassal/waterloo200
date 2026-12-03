package vmcore;

// From cc-ue-core ui/src/ccue/ui/Strings.java (main b9e0692, 3 Dec 2026), unchanged but for its package and names: the shared
// pieces of Mark's modules, kept in this package with nothing of Waterloo 200 in it so that vassal-module-core can
// take it whole (core thread, 3 Dec 2026).

/** A game's string lookup with arguments (its I18n.t): core's windows take one so their words are the game's, translated. */
@FunctionalInterface
public interface Strings {
  String t(String key, Object... args);
}
