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
    final JDialog d = new JDialog(GameModule.getGameModule().getPlayerWindow(), "Welcome to Waterloo 200", false);
    final JPanel body = new JPanel();
    body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
    body.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
    body.setBackground(new Color(250, 246, 232));
    text(body, "<h2 style='margin:0'>Waterloo 200</h2>"
        + "<p>The battle of 18 June 1815 in wooden blocks (Vento Nuovo Games). The French player has Napoleon's army; the "
        + "Allied player has Wellington's British army, and Blücher's Prussians who arrive from the east on turns 3 to 5. "
        + "Five turns, 11:00 to 21:00. Your blocks stand facing you, so the enemy sees only their backs until a battle "
        + "or an activation reveals them. A side wins when the other's Morale runs out, when its commander falls, or on "
        + "Victory Areas at the end.</p>");
    text(body, "<h3>Starting a game</h3>"
        + "<p>File, New Game, then take a side: French, Allies (British and Prussians), or Solitaire to play both. "
        + "Choose <b>rules enforced</b> (the module checks every move and puts back one the rules don't allow, saying why) "
        + "or <b>free play</b> (anything goes, and rules checks are only noted in the log). "
        + "New to the game? Waterloo 200 menu, <b>Tutorial</b>, plays a first turn with you step by step.</p>");
    text(body, "<h3>Setting up</h3>"
        + "<p>Your army waits in your <b>hand</b>, along the bottom of the map. Pick a block and the places it may go "
        + "light up: click one, or drag the block there. Or let the module deploy both armies at random "
        + "(Waterloo 200 menu, Deploy the armies at random).</p>");
    text(body, "<h3>Playing</h3>"
        + "<p>The <b>bar</b> across the top of the map says whose Impulse it is and offers the choices you have now as "
        + "buttons: a Tactical Action, a Strategic Action, a Pass, a Battle, ending the Impulse. With beginner help on, "
        + "it also says what each step means and why. Everything that happens is written in the log.</p>"
        + "<p><b>Moving a block:</b> click it. The Areas it may reach now are lit; click one, or drag it there. While you "
        + "drag, a no-entry sign follows the pointer over a place it may not go. Signs on a lit Area tell you more:</p>");
    sign(body, 0, "<b>Stop:</b> it enters enemy units there and must stop (engaging, rule 3.8).");
    sign(body, 1, "<b>No battle:</b> from there it could take part in no Battle this Impulse.");
    sign(body, 2, "<b>No activation:</b> it could not be activated there (Artillery with no movement point left to "
                  + "reveal, or a Leader in an Area with enemy units).");
    sign(body, 3, "<b>No entry:</b> while dragging, a place the block may not go.");
    text(body, "<h3>Seeing the board</h3>"
        + "<p>Rest the pointer on a block or a cube to see it larger, or on an Area's numbered badge for everything about "
        + "the Area (terrain, movement cost, stacking, who holds it, neighbours). Hold Shift to see any Area's panel. "
        + "The commander's portrait at the end of the board's left edge is greyed for the side without the Initiative "
        + "Disc.</p>"
        + "<p>Waterloo 200 menu, <b>View</b>: the flat map, or the board tilted with the blocks standing up on it; and "
        + "which side of the table you see it from. Zoom with Ctrl or Cmd and the mouse wheel (or two fingers on a "
        + "trackpad); in the standing views Alt or Option and the wheel raise and lower the camera. The buttons down the "
        + "map's right edge zoom, show the whole board, save a picture, add a comment to the log, and open this window.</p>");
    text(body, "<h3>Accessibility</h3>"
        + "<p>Waterloo 200 menu, <b>Accessibility</b>: colour-blind friendly colours (the British orange and striped, "
        + "lit places yellow), and the wooden-piece sounds on or off.</p>");
    text(body, "<h3>Learning more</h3>"
        + "<p>The Tutorial (Waterloo 200 menu); <b>What next?</b> in the same menu; Help, Waterloo 200, for the module's "
        + "pages and the player aids; and the publisher's Rules Manual (second edition), whose rule numbers the module "
        + "quotes in the log.</p>");
    final JScrollPane sp = new JScrollPane(body);
    sp.getVerticalScrollBar().setUnitIncrement(16);
    sp.setPreferredSize(new Dimension(TEXT_W + 60, 560));
    final JCheckBox again = new JCheckBox("Show this window when a game starts", !Boolean.TRUE.equals(View.pref(View.PINTRO)));
    again.addActionListener(e -> GameModule.getGameModule().getPrefs().setValue(View.PINTRO, !again.isSelected()));
    final JButton tut = new JButton("Start the tutorial");
    tut.addActionListener(e -> { d.setVisible(false); Guide.open(); });
    final JButton close = new JButton("Close");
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
