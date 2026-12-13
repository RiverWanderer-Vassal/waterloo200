package waterloo200;

import VASSAL.build.GameModule;
import VASSAL.i18n.Resources;
import VASSAL.tools.menu.MenuItemProxy;
import VASSAL.tools.menu.MenuManager;
import VASSAL.tools.menu.MenuProxy;

import java.awt.Desktop;
import java.awt.event.ActionEvent;
import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.swing.AbstractAction;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

/**
 * Help › Rules: the publisher's rule books, opened from its own website in the browser (no publisher rule book is
 * carried inside the .vmod: core-rules "About, Start Screen and Privacy", Mark 13 Dec 2026), and the player aid the
 * module carries, opened in the computer's own PDF viewer (so it can be searched, zoomed and printed). After cc-ue-core {@code ccue.vassal.RuleBooks} (standards "Every module has
 * its rule books", "Rules in Help"); the books come from {@code w200/rulebooks.txt} (src/build.py, from
 * data/rulebooks.csv) and the PDFs from {@code rules/}.
 * <p>
 * Every book is always listed, each labelled with its language in that language, so the original is one click away
 * whatever language Vassal is set to (Mark, 3 Dec 2026: "always provide a standard option to view assets in their
 * original language"). Books in the player's language come first, then the originals, then the rest.
 */
public final class RuleBooks {
  /** One book: its file in rules/, language code, title and edition (in its own language), and whether it is the publisher's original. */
  public static final class Book {
    public final String file, lang, title, edition; public final boolean original;
    /** The publisher's own published copy online, opened in the browser; null: a PDF carried in rules/. */
    public final String url;
    Book(String file, String lang, String title, String edition, boolean original) { this(file, lang, title, edition, original, null); }
    Book(String file, String lang, String title, String edition, boolean original, String url) {
      this.file = file; this.lang = lang; this.title = title; this.edition = edition; this.original = original;
      this.url = url == null || url.isEmpty() ? null : url;
    }
    /** "Rules Manual, second edition, 2021 (English)", with "original" added when the module also has a translation. */
    public String label(boolean anyTranslation) {
      final Locale l = Locale.forLanguageTag(lang);
      String name = l.getDisplayLanguage(l);
      if (!name.isEmpty()) name = name.substring(0, 1).toUpperCase(l) + name.substring(1);
      return title + (edition.isEmpty() ? "" : ", " + edition) + " (" + name
        + (original && anyTranslation ? ", " + Tr.t("rules.original") : "") + ")";
    }
  }

  private static MenuProxy menu;

  private RuleBooks() { }

  /** The books carried, in menu order for this player's language. */
  public static List<Book> books() { return order(read(), Resources.getLocale().getLanguage()); }

  static List<Book> read() {
    final List<Book> out = new ArrayList<>();
    try {
      for (String line : Data.read("w200/rulebooks.txt")) {
        final String[] f = line.split("\\|", -1);
        if (f.length >= 5) out.add(new Book(f[0], f[1], f[2], f[3], "Y".equals(f[4]), f.length > 5 ? f[5] : null));
      }
    } catch (Exception e) { /* a module built without the books has none */ }
    return out;
  }

  /** The player's language first, then the originals, then the others, each group in the file's order. */
  static List<Book> order(List<Book> all, String lang) {
    final List<Book> out = new ArrayList<>();
    for (Book b : all) if (b.lang.equals(lang)) out.add(b);
    for (Book b : all) if (!out.contains(b) && b.original) out.add(b);
    for (Book b : all) if (!out.contains(b)) out.add(b);
    return out;
  }

  /** Puts Help › Rules in the module's part of the Help menu (nothing when the module carries no book). */
  public static void install() {
    final List<Book> books = books();
    if (books.isEmpty() || menu != null) return;
    boolean translated = false;
    for (Book b : books) translated |= !b.original;
    menu = new MenuProxy(Tr.t("rules.menu"));
    for (Book b : books) {
      final String label = b.label(translated);
      menu.add(new MenuItemProxy(new AbstractAction(label) {
        @Override public void actionPerformed(ActionEvent e) { open(b); }
      }));
    }
    MenuManager.getInstance().addToSection("Documentation.Module", menu);
  }

  public static void uninstall() {
    if (menu == null) return;
    MenuManager.getInstance().removeFromSection("Documentation.Module", menu);
    menu = null;
  }

  /** Copies the book to a temporary file (once a session) off the event thread and opens it in the system's viewer. */
  public static void open(Book b) {
    if (b.url != null) {   // the publisher's own copy (core-rules: no publisher rule book inside the .vmod)
      VASSAL.tools.BrowserSupport.openURL(b.url);
      return;
    }
    final Thread th = new Thread(() -> {
      try {
        final File f = copy(b);
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) Desktop.getDesktop().open(f);
        else VASSAL.tools.BrowserSupport.openURL(f.toURI().toString());
      } catch (Exception e) {
        SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(GameModule.getGameModule().getPlayerWindow(),
          Tr.t("rules.failed", e.getMessage()), Tr.t("rules.menu"), JOptionPane.WARNING_MESSAGE));
      }
    }, "w200-rulebook");
    th.setDaemon(true);
    th.start();
  }

  private static final java.util.Set<String> COPIED = java.util.Collections.synchronizedSet(new java.util.HashSet<>());

  /** The book's copy in the temporary folder, made afresh once a session (a newer module may carry a newer book). */
  static File copy(Book b) throws Exception {
    final File f = new File(System.getProperty("java.io.tmpdir"), "w200-" + b.file);
    if (!COPIED.contains(b.file) || !f.isFile() || f.length() == 0) {
      final File tmp = new File(f.getPath() + ".part");
      try (InputStream in = GameModule.getGameModule().getDataArchive().getInputStream("rules/" + b.file)) {
        Files.copy(in, tmp.toPath(), StandardCopyOption.REPLACE_EXISTING);
      }
      Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING);
      COPIED.add(b.file);
    }
    return f;
  }
}
