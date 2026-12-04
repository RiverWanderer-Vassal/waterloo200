package waterloo200;

import VASSAL.build.GameModule;
import VASSAL.tools.menu.MenuItemProxy;
import VASSAL.tools.menu.MenuManager;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Desktop;
import java.awt.FlowLayout;
import java.awt.Image;
import java.awt.event.ActionEvent;
import java.io.InputStream;
import javax.imageio.ImageIO;
import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

/**
 * Help › About Waterloo 200 (Mark, 3 Dec 2026: "about - publisher, designer, module history - original by, this one
 * by..." and "button link to publisher website"): the game and its credits (from the Rules Manual, second edition), the
 * module's history (the earlier Waterloo v1.0.0 of 2015, by Filip Labarque with VentoNuovo's permission per its Info page, then this one), the unofficial-module line, and a button
 * to the publisher's website. Every word goes through {@link Tr}.
 * <p>
 * Placed as the C&amp;C UE modules place theirs (cc-ue-core {@code ccue.vassal.ModuleAbout}): on a Mac the "About" of
 * the application menu opens it; elsewhere it is the last item of Help. It replaces Vassal's AboutScreen, which showed
 * the box picture alone.
 */
final class About {
  private About() { }

  /** The publisher's website (checked 3 Dec 2026). */
  static final String PUBLISHER_URL = "https://ventonuovo.net/";
  /** The picture at the top (the box art from the v1.0.0 module; a drawn placeholder without the publisher's art). */
  static final String IMAGE = "splash.jpg";
  /** Vassal's key for its About entry (the application menu's on a Mac). */
  static final String VASSAL_ABOUT_KEY = "AboutScreen.about_vassal";
  static final int TEXT_W = 480;
  /** The picture's greatest width, so the page fits a small laptop's screen. */
  static final int PIC_W = 300;

  private static MenuItemProxy item;
  private static JDialog dialog;

  static void install() {
    if (item != null) return;
    final Action act = new AbstractAction(Tr.t("about.title")) {
      @Override public void actionPerformed(ActionEvent e) { open(); }
    };
    if (inAppMenu()) {
      final Runnable claim = () -> {
        try { MenuManager.getInstance().addAction(VASSAL_ABOUT_KEY, act); } catch (RuntimeException | LinkageError e) { /* below */ }
        try { Desktop.getDesktop().setAboutHandler(e -> open()); } catch (RuntimeException | LinkageError e) { /* Vassal's stays */ }
      };
      claim.run();
      SwingUtilities.invokeLater(claim);   // Vassal may set its own once the module is built
      SwingUtilities.invokeLater(() -> {
        final java.awt.Window w = GameModule.getGameModule().getPlayerWindow();
        if (w != null) w.addWindowListener(new java.awt.event.WindowAdapter() {
          @Override public void windowActivated(java.awt.event.WindowEvent e) { claim.run(); }
        });
      });
      return;
    }
    item = new MenuItemProxy(act);
    MenuManager.getInstance().addToSection("Documentation.Module", item);
  }

  static void uninstall() {
    if (item != null) MenuManager.getInstance().removeFromSection("Documentation.Module", item);
    item = null;
    if (dialog != null) dialog.dispose();
    dialog = null;
  }

  /** Whether the system has an application menu with its own About (a Mac). */
  static boolean inAppMenu() {
    try {
      return System.getProperty("os.name", "").toLowerCase().startsWith("mac") && Desktop.isDesktopSupported()
        && Desktop.getDesktop().isSupported(Desktop.Action.APP_ABOUT);
    } catch (RuntimeException | LinkageError e) { return false; }
  }

  static void open() {
    if (dialog == null) dialog = build();
    dialog.setVisible(true);
    dialog.toFront();
  }

  /** The page's sections, in order, as HTML (for the window and the tests). */
  static String[] sections() {
    final String v = GameModule.getGameModule().getGameVersion();
    return new String[] { Tr.t("about.game"), Tr.t("about.credits"), Tr.t("about.history", v), Tr.t("about.licence") };
  }

  private static JDialog build() {
    final GameModule gm = GameModule.getGameModule();
    final JDialog d = new JDialog(gm.getPlayerWindow(), Tr.t("about.title"), false);
    final JPanel body = new JPanel();
    body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
    body.setBorder(BorderFactory.createEmptyBorder(12, 14, 8, 14));
    body.setBackground(new Color(250, 246, 232));
    final ImageIcon pic = picture();
    if (pic != null) {
      final JPanel row = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));   // centred across the page
      row.setOpaque(false);
      row.add(new JLabel(pic));
      row.setAlignmentX(0);
      row.setMaximumSize(new java.awt.Dimension(Integer.MAX_VALUE, pic.getIconHeight()));
      body.add(row);
      body.add(Box.createVerticalStrut(6));
    }
    for (String html : sections()) {
      final JLabel l = new JLabel("<html><body style='width:" + TEXT_W + "px'>" + html + "</body></html>");
      l.setAlignmentX(0);
      body.add(l);
      body.add(Box.createVerticalStrut(4));
    }
    final JButton site = new JButton(Tr.t("about.website"));
    site.setToolTipText(PUBLISHER_URL);
    site.addActionListener(e -> VASSAL.tools.BrowserSupport.openURL(PUBLISHER_URL));
    final JButton close = new JButton(Tr.t("about.close"));
    close.addActionListener(e -> d.setVisible(false));
    final JPanel south = new JPanel(new FlowLayout(FlowLayout.RIGHT));
    south.add(site);
    south.add(close);
    final javax.swing.JScrollPane sp = new javax.swing.JScrollPane(body);
    sp.setBorder(null);
    sp.getVerticalScrollBar().setUnitIncrement(16);
    final java.awt.Dimension pref = body.getPreferredSize();
    sp.setPreferredSize(new java.awt.Dimension(pref.width + 20, Math.min(pref.height, 640)));
    d.add(sp, BorderLayout.CENTER);
    d.add(south, BorderLayout.SOUTH);
    d.getRootPane().setDefaultButton(close);
    d.pack();
    d.setLocationRelativeTo(gm.getPlayerWindow());
    return d;
  }

  /** The box picture, at most {@link #PIC_W} wide, never enlarged. */
  private static ImageIcon picture() {
    try (InputStream in = GameModule.getGameModule().getDataArchive().getInputStream("images/" + IMAGE)) {
      final java.awt.image.BufferedImage im = ImageIO.read(in);
      if (im == null) return null;
      if (im.getWidth() <= PIC_W) return new ImageIcon(im);
      return new ImageIcon(im.getScaledInstance(PIC_W, im.getHeight() * PIC_W / im.getWidth(), Image.SCALE_SMOOTH));
    } catch (Exception e) { return null; }
  }
}
