import VASSAL.build.GameModule;

import java.io.File;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.List;

/**
 * Checks of Help › Rules (RuleBooks.java): the books the build carries (w200/rulebooks.txt), their order for a
 * player's language (the player's language first, then the originals), their labels, and that each opens: its copy in
 * the temporary folder is the PDF in the module, byte for byte. A build without the publisher's PDFs (no ART_DIR, as
 * on GitHub) carries no book, and the menu is left out.
 */
public class CheckRuleBooks extends VassalTest {

  static Class<?> rb() throws Exception { return CheckDiscord.loader().loadClass("waterloo200.RuleBooks"); }

  static String field(Object o, String n) throws Exception { return String.valueOf(o.getClass().getField(n).get(o)); }

  static void run(GameModule gm) throws Exception {
    final Class<?> c = rb();
    final Method read = c.getDeclaredMethod("read");
    read.setAccessible(true);
    final List<?> books = (List<?>) read.invoke(null);
    System.out.println("rule books carried: " + books.size());
    for (Object b : books) {
      final String file = field(b, "file");
      if (!"null".equals(field(b, "url"))) {   // the publisher's own copy online: nothing carried
        expect("rule book " + file + " is the publisher's copy online", field(b, "url").startsWith("https://"), true);
        boolean carried;
        try (java.io.InputStream in = gm.getDataArchive().getInputStream("rules/" + file)) { carried = in != null; } catch (Exception e) { carried = false; }
        expect("rule book " + file + " carried in the module", carried, false);
        continue;
      }
      final byte[] inModule = gm.getDataArchive().getInputStream("rules/" + file).readAllBytes();
      expect("rule book " + file + " is a PDF", new String(inModule, 0, 5, "ISO-8859-1"), "%PDF-");
      final Method copy = c.getDeclaredMethod("copy", b.getClass());
      copy.setAccessible(true);
      final File f = (File) copy.invoke(null, b);
      expect("rule book " + file + " opens as the module's copy", java.util.Arrays.equals(Files.readAllBytes(f.toPath()), inModule), true);
    }
    // the four publisher links always; the Player Aid only in a build with the publisher's art (not on GitHub)
    expect("Help > Rules: the publisher's English, Italian, French and Spanish rules online",
      books.stream().filter(b -> { try { return !"null".equals(field(b, "url")); } catch (Exception e) { return false; } }).count(), 4L);
    if (books.stream().anyMatch(b -> { try { return "rules-en.pdf".equals(field(b, "file")); } catch (Exception e) { return false; } })) {
      final Object en = books.stream().filter(b -> { try { return "rules-en.pdf".equals(field(b, "file")); } catch (Exception e) { return false; } }).findFirst().get();
      final Method label = en.getClass().getMethod("label", boolean.class);
      expect("the English Rules Manual's label", label.invoke(en, false), "Rules Manual, second edition, 2021 (English)");
      expect("the original is marked when a translation exists", label.invoke(en, true), "Rules Manual, second edition, 2021 (English, original)");
    }
    // order: a made-up Italian translation comes first for an Italian player, the English original next
    final Class<?> bk = CheckDiscord.loader().loadClass("waterloo200.RuleBooks$Book");
    final java.lang.reflect.Constructor<?> k = bk.getDeclaredConstructor(String.class, String.class, String.class, String.class, boolean.class);
    k.setAccessible(true);
    final Object enB = k.newInstance("rules-en.pdf", "en", "Rules Manual", "", true);
    final Object deB = k.newInstance("rules-de.pdf", "de", "Spielregel", "", false);
    final Object itB = k.newInstance("rules-it.pdf", "it", "Regolamento", "", false);
    final Method order = c.getDeclaredMethod("order", List.class, String.class);
    order.setAccessible(true);
    final List<?> it = (List<?>) order.invoke(null, List.of(enB, deB, itB), "it");
    expect("books for an Italian player", field(it.get(0), "file") + "," + field(it.get(1), "file") + "," + field(it.get(2), "file"),
      "rules-it.pdf,rules-en.pdf,rules-de.pdf");
    expect("an Italian book's label", bk.getMethod("label", boolean.class).invoke(itB, true), "Regolamento (Italiano)");
  }
}
