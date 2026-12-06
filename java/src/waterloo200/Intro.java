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
import javax.swing.JEditorPane;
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
 * to learn more (the tutorial, the Help pages, the rules). All its text wraps with the window: the body is as wide as
 * the window's view and never scrolls sideways (seen at 1920 x 1080 while recording the testers' video, 6 Dec 2026:
 * the labels had a fixed width, wider than the window).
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
    final Body body = new Body();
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
    sp.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
    sp.setPreferredSize(new Dimension(TEXT_W + 120, 560));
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

  /** The window's body: its rows one under the other, each as wide as the view and as tall as its wrapped text. */
  static final class Body extends JPanel implements javax.swing.Scrollable {
    private static final long serialVersionUID = 1L;
    Body() {
      setLayout(null);
      addComponentListener(new java.awt.event.ComponentAdapter() {
        @Override public void componentResized(java.awt.event.ComponentEvent e) { revalidate(); }
      });
    }

    /** Lays the rows out for this width (or only measures them); returns the height they need. */
    private int rows(int width, boolean place) {
      final java.awt.Insets in = getInsets();
      final int w = Math.max(120, width - in.left - in.right);
      int y = in.top;
      for (java.awt.Component c : getComponents()) {
        int h;
        if (c instanceof Row) h = ((Row) c).height(w, place);
        else { c.setSize(w, Short.MAX_VALUE); h = c.getPreferredSize().height; }
        if (place) c.setBounds(in.left, y, w, h);
        y += h + 4;
      }
      return y + in.bottom;
    }

    @Override public void doLayout() { rows(getWidth(), true); }
    @Override public Dimension getPreferredSize() {
      final int w = getWidth() > 0 ? getWidth() : TEXT_W + 100;
      return new Dimension(w, rows(w, false));
    }
    @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
    @Override public int getScrollableUnitIncrement(java.awt.Rectangle r, int o, int d) { return 16; }
    @Override public int getScrollableBlockIncrement(java.awt.Rectangle r, int o, int d) { return Math.max(16, r.height - 32); }
    @Override public boolean getScrollableTracksViewportWidth() { return true; }
    @Override public boolean getScrollableTracksViewportHeight() { return false; }
  }

  /** A sign and what it means, the text wrapping beside the sign. */
  static final class Row extends JPanel {
    private static final long serialVersionUID = 1L;
    private static final int INDENT = 16, GAP = 10;
    private final JLabel icon;
    private final JEditorPane words;
    Row(ImageIcon i, JEditorPane words) {
      setLayout(null);
      setOpaque(false);
      icon = new JLabel(i);
      this.words = words;
      add(icon);
      add(words);
    }
    int height(int w, boolean place) {
      final Dimension is = icon.getPreferredSize();
      final int tw = Math.max(80, w - INDENT - is.width - GAP);
      words.setSize(tw, Short.MAX_VALUE);
      final int th = words.getPreferredSize().height, h = Math.max(is.height, th) + 4;
      if (place) {
        icon.setBounds(INDENT, 2 + Math.max(0, (h - 4 - is.height) / 2), is.width, is.height);
        words.setBounds(INDENT + is.width + GAP, 2 + Math.max(0, (h - 4 - th) / 2), tw, th);
      }
      return h;
    }
    @Override public void doLayout() { height(getWidth(), true); }
  }

  /** Words that wrap to whatever width they are given. */
  private static JEditorPane words(String html) {
    final JEditorPane p = new JEditorPane();
    p.setContentType("text/html");
    p.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
    p.setFont(javax.swing.UIManager.getFont("Label.font"));
    p.setText("<html><body>" + html + "</body></html>");
    p.setEditable(false);
    p.setFocusable(false);
    p.setOpaque(false);
    p.setBorder(BorderFactory.createEmptyBorder());
    return p;
  }

  private static void text(JPanel body, String html) { body.add(words(html)); }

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
    body.add(new Row(new ImageIcon(img), words(html)));
  }
}
