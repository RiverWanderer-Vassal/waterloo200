import VASSAL.build.GameModule;
import VASSAL.i18n.Translation;

import java.io.InputStream;
import java.util.Properties;
import java.util.TreeMap;

/**
 * Checks of the module's translations (Vassal's own, Preferences > General > User Interface Language): one
 * Translation per language, each bundle loads, every key in it is one this module has (a renamed button or menu
 * would otherwise keep a dead translation and show English), and a few texts read as written in data/i18n/strings.tsv.
 * Texts players may read that have no translation yet are listed, not failed: add them to strings.tsv and run
 * test/I18nKeys.java to refresh data/i18n/keys.tsv.
 */
public class CheckI18n extends VassalTest {

  static void run(GameModule gm) throws Exception {
    final TreeMap<String, String> keys = I18nKeys.keys(gm);
    int n = 0;
    for (Translation t : gm.getAllDescendantComponentsOf(Translation.class)) {
      n++;
      final Properties p = new Properties();
      try (InputStream in = gm.getDataArchive().getInputStream(t.getBundleFileName())) { p.load(in); }
      int stale = 0;
      for (String k : p.stringPropertyNames()) if (!keys.containsKey(k)) { stale++; System.out.println("not in the module: " + t.getLanguageCode() + " " + k); }
      expect("translation " + t.getLanguageCode() + ": every key is one the module has", stale, 0);
      int missing = 0;
      for (String k : keys.keySet()) if (!p.containsKey(k)) missing++;
      if (t.getLanguageCode().equals("it")) System.out.println("texts players may read with no translation (names stay as they are): " + missing + " of " + keys.size());
    }
    expect("languages", n, 10);
    final Translation it = gm.getAllDescendantComponentsOf(Translation.class).stream()
      .filter(t -> t.getLanguageCode().equals("it")).findFirst().orElse(null);
    expect("Italian: a block command", it == null ? null : it.translate("Piece.Eliminate"), "Elimina");
    expect("Italian: the Notes button", it == null ? null : it.translate("NotesWindow.buttonText"), "Appunti");
    final Translation ja = gm.getAllDescendantComponentsOf(Translation.class).stream()
      .filter(t -> t.getLanguageCode().equals("ja")).findFirst().orElse(null);
    code(gm);
    expect("Japanese: the Player Aids tab", ja == null ? null : ja.translate("ChartWindow.Player Aids..TabWidget.Player Aids..Chart.Aid page 1.chartName"), "プレイヤーエイド 1ページ");
  }

  /** The rules code's own words (Tr.java, data/i18n/ui): each language's table, the English when a key is missing. */
  static void code(GameModule gm) throws Exception {
    final Class<?> tr;
    try { tr = CheckDiscord.loader().loadClass("waterloo200.Tr"); } catch (Throwable e) { return; }  // a build without custom code
    final java.lang.reflect.Field forced = tr.getDeclaredField("forced");
    forced.setAccessible(true);
    final java.lang.reflect.Method t = tr.getMethod("t", String.class, Object[].class);
    final java.lang.reflect.Method side = tr.getMethod("side", String.class);
    try {
      forced.set(null, "en");
      expect("English: End the Turn", t.invoke(null, "bar.endTurn", new Object[0]), "End the Turn");
      expect("English: a filled text", t.invoke(null, "bar.reorganize", new Object[] {side.invoke(null, "Prussian")}), "Reorganize the Prussian");
      forced.set(null, "it");
      expect("Italian: End the Turn", t.invoke(null, "bar.endTurn", new Object[0]), "Fine del turno");
      expect("Italian: a filled text", t.invoke(null, "bar.reorganize", new Object[] {side.invoke(null, "Prussian")}), "Riorganizza i Prussiani");
      expect("Italian: the hand", t.invoke(null, "hand.caption", new Object[] {side.invoke(null, "French"), 12}),
        "Mano dei Francesi: 12 blocchi da piazzare. Trascina un blocco sulla mappa.");
      forced.set(null, "pt");
      expect("a language with no table: English", t.invoke(null, "bar.endTurn", new Object[0]), "End the Turn");
      expect("an unknown key shows itself", t.invoke(null, "no.such.key", new Object[0]), "no.such.key");
    } finally {
      forced.set(null, null);
    }
  }
}
