package waterloo200;

import VASSAL.build.GameModule;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;

/**
 * The welcome window: an introduction to the module for new players (Mark, 3 Dec 2026: "provide an intro to the
 * module for new users"). It opens by itself the first time a game is started on this computer, and from the
 * Waterloo 200 menu or the map's "?" button at any time. What the game is, how to start, how this module plays it
 * (the bar, the hands, picking and moving a block and the signs, mouse-over, views and zoom, accessibility), and where
 * to learn more (the tutorial, the Help pages, the rules). All its text wraps with the window.
 */
final class Intro {
  private Intro() { }

  private static JDialog dialog;
  static final int TEXT_W = 520;

  /** At the start of a game: the welcome window, once per computer (Preferences can bring it back). */
  static void atStart() {
    if (Boolean.getBoolean("w200.test") || java.awt.GraphicsEnvironment.isHeadless()) return;
    if (Boolean.TRUE.equals(View.pref(View.PINTRO))) return;
    SwingUtilities.invokeLater(Intro::open);
  }

  static void open() {
    if (dialog == null) dialog = build();
    dialog.setVisible(true);
    dialog.toFront();
  }

  private static JDialog build() {
    final JDialog d = new JDialog(GameModule.getGameModule().getPlayerWindow(), Tr.t("intro.title"), false);
    final JPanel body = new JPanel();
    body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
    body.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
    body.setBackground(new Color(250, 246, 232));
    text(body, Tr.t("intro.about"));
    text(body, Tr.t("intro.starting"));
    text(body, Tr.t("intro.setup"));
    text(body, Tr.t("intro.playing"));
    sign(body, 0, Tr.t("intro.stop"));
    sign(body, 1, Tr.t("intro.noBattle"));
    sign(body, 2, Tr.t("intro.noActivation"));
    sign(body, 3, Tr.t("intro.noEntry"));
    text(body, Tr.t("intro.seeing"));
    text(body, Tr.t("intro.access"));
    text(body, Tr.t("intro.more"));
    final JScrollPane sp = new JScrollPane(body);
    sp.getVerticalScrollBar().setUnitIncrement(16);
    sp.setPreferredSize(new Dimension(TEXT_W + 60, 560));
    final JCheckBox again = new JCheckBox(Tr.t("intro.again"), !Boolean.TRUE.equals(View.pref(View.PINTRO)));
    again.addActionListener(e -> GameModule.getGameModule().getPrefs().setValue(View.PINTRO, !again.isSelected()));
    final JButton tut = new JButton(Tr.t("intro.startTutorial"));
    tut.addActionListener(e -> { d.setVisible(false); Guide.open(); });
    final JButton close = new JButton(Tr.t("intro.close"));
    close.addActionListener(e -> {
      d.setVisible(false);
      GameModule.getGameModule().getPrefs().setValue(View.PINTRO, !again.isSelected());
    });
    final JPanel south = new JPanel(new BorderLayout());
    south.add(again, BorderLayout.WEST);
    final JPanel b = new JPanel(new FlowLayout(FlowLayout.RIGHT));
    b.add(tut);
    b.add(close);
    south.add(b, BorderLayout.EAST);
    d.add(sp, BorderLayout.CENTER);
    d.add(south, BorderLayout.SOUTH);
    d.pack();
    d.setLocationRelativeTo(GameModule.getGameModule().getPlayerWindow());
    return d;
  }

  private static void text(JPanel body, String html) {
    final JLabel l = new JLabel("<html><body style='width:" + TEXT_W + "px'>" + html + "</body></html>");
    l.setAlignmentX(0);
    body.add(l);
    body.add(Box.createVerticalStrut(4));
  }

  /** A row of the signs' legend: the sign as the board draws it, and what it means. */
  private static void sign(JPanel body, int kind, String html) {
    final int s = 28;
    final BufferedImage img = new BufferedImage(s + 4, s + 4, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = img.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    if (kind == 0) Moves.stop(g, 2, 2, s);
    else if (kind == 1) Moves.noBattle(g, 2, 2, s);
    else if (kind == 2) Moves.noActivation(g, 2, 2, s);
    else Moves.noEntry(g, 2, 2, s);
    g.dispose();
    final JLabel l = new JLabel("<html><body style='width:" + (TEXT_W - 50) + "px'>" + html + "</body></html>", new ImageIcon(img), JLabel.LEFT);
    l.setIconTextGap(10);
    l.setAlignmentX(0);
    l.setBorder(BorderFactory.createEmptyBorder(2, 16, 2, 0));
    body.add(l);
  }
}
