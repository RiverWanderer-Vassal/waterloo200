package vmcore;

import VASSAL.build.GameModule;
import VASSAL.configure.StringEnumConfigurer;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import javax.swing.JComponent;
import javax.swing.JSplitPane;
import javax.swing.SwingUtilities;

/**
 * Where the chat sits, in a Vassal module whose main map is docked in the main window (cc-ue-core docs/standards.md,
 * "Where the chat sits"; Mark, 3 Dec 2026: "detach chat"). Vassal puts its chat above the map, in the top half of a
 * split pane whose bottom half is the map. This takes the chat out of that top half (which is then folded away, empty)
 * and hands it with the split pane to {@link ChatPlace}, which puts it below the map, in a column beside it, in a window
 * of its own or down to the typing line, as the player chooses from the chat's heading or in Preferences. Nothing of
 * Vassal's is changed but where its chat panel sits, so the chat itself, its log and its index ({@link ChatLog}) carry on.
 * From cc-ue-core ChatPlaceLink (the C&amp;C modules' own windows), for Vassal's own main window.
 *
 * <pre>  ChatDock.install("W200", "Waterloo 200");   // after the main map has docked (a module's addTo, invoked later)</pre>
 */
public final class ChatDock {
  private ChatDock() {}

  /** Vassal's split pane holding the chat over the map (its bottom half is the map). */
  static JSplitPane outer;

  /** Moves the chat to the player's place (once); false when the window is not laid out as expected (nothing moved). */
  public static boolean install(String prefix, String prefsTab) {
    if (ChatPlace.installed()) { fold(); return true; }
    final GameModule gm = GameModule.getGameModule();
    final JComponent chat = gm == null ? null : gm.getChatter();
    if (chat == null) return false;
    // the chat's split pane, then the one above it whose other half is the map
    JSplitPane top = null;
    for (Container c = chat.getParent(); c != null; c = c.getParent()) {
      if (c instanceof JSplitPane) {
        if (top == null) top = (JSplitPane) c;
        else { outer = (JSplitPane) c; break; }
      }
    }
    if (outer == null || outer.getParent() == null || outer.getTopComponent() != top) return false;
    final Container holder = outer.getParent();
    if (!(holder.getLayout() instanceof BorderLayout)) return false;
    final Object where = ((BorderLayout) holder.getLayout()).getConstraints(outer);
    ChatPlace.prefsNode = prefix.toLowerCase(java.util.Locale.ROOT) + "/chatPlace";
    holder.remove(outer);
    final JComponent root = ChatPlace.install(outer, chat, null);
    holder.add(root, where == null ? BorderLayout.CENTER : where);
    holder.revalidate();
    fold();
    preferences(gm, prefix, prefsTab);
    return true;
  }

  /** Vassal's top half, empty now, folded away (again after Vassal lays its map out at a game's start). */
  public static void fold() {
    if (outer == null) return;
    final Component t = outer.getTopComponent();
    if (outer instanceof VASSAL.tools.swing.SplitPane) ((VASSAL.tools.swing.SplitPane) outer).hideTop();
    else if (t != null) t.setVisible(false);
    outer.setDividerSize(0);
    outer.setDividerLocation(0);
    SwingUtilities.invokeLater(() -> { if (outer != null) { outer.setDividerLocation(0); outer.setDividerSize(0); } });
  }

  /** "Where the chat sits" in the module's Preferences tab; the choice itself is kept on this computer. */
  static void preferences(GameModule gm, String prefix, String tab) {
    if (tab == null) return;
    final ChatPlace.Place[] all = ChatPlace.Place.values();
    final String[] labels = new String[all.length];
    for (int i = 0; i < all.length; i++) labels[i] = ChatPlace.t("ui.chat.place." + all[i].name());
    final String key = prefix + "_ChatPlace";
    if (gm.getPrefs().getOption(key) != null) return;
    final StringEnumConfigurer pick = new StringEnumConfigurer(key, ChatPlace.t("ui.chat.place"), labels);
    gm.getPrefs().addOption(tab, pick);
    pick.setValue(labels[ChatPlace.place().ordinal()]);   // this computer's choice decides
    pick.addPropertyChangeListener(e -> {
      final String v = pick.getValueString();
      for (int i = 0; i < all.length; i++) if (labels[i].equals(v) || all[i].name().equals(v)) ChatPlace.setPlace(all[i]);
    });
    ChatPlace.onChange = p -> { final String l = labels[p.ordinal()]; if (!l.equals(pick.getValueString())) pick.setValue(l); };
  }
}
