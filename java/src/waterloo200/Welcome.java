package waterloo200;

import VASSAL.build.AbstractConfigurable;
import VASSAL.build.Buildable;
import VASSAL.build.GameModule;
import VASSAL.build.module.GameComponent;
import VASSAL.build.module.documentation.HelpFile;
import VASSAL.command.Command;

/**
 * Sample custom component: says hello in the chat when a game starts.
 * build.py adds {@code <waterloo200.Welcome/>} to the buildFile only when this code is compiled, so the
 * module also builds and loads as plain VASSAL. Rules for custom code (see CLAUDE.md):
 * standard Java and Vassal's public API only (no sun.*, jdk.internal.*, com.sun.*), nothing Vassal marks
 * deprecated, nothing newer than the moduledata VassalVersion. build.sh checks the first two.
 */
public class Welcome extends AbstractConfigurable implements GameComponent {

  @Override public String[] getAttributeNames() { return new String[0]; }
  @Override public String[] getAttributeDescriptions() { return new String[0]; }
  @Override public Class<?>[] getAttributeTypes() { return new Class<?>[0]; }
  @Override public void setAttribute(String key, Object value) { }
  @Override public String getAttributeValueString(String key) { return null; }
  @Override public Class<?>[] getAllowableConfigureComponents() { return new Class<?>[0]; }
  @Override public HelpFile getHelpFile() { return null; }

  @Override
  public void addTo(Buildable parent) {
    GameModule.getGameModule().getGameState().addGameComponent(this);
  }

  @Override
  public void removeFrom(Buildable parent) {
    GameModule.getGameModule().getGameState().removeGameComponent(this);
  }

  @Override
  public void setup(boolean gameStarting) {
    if (gameStarting) {
      final GameModule gm = GameModule.getGameModule();
      gm.warn("Welcome to " + gm.getGameName() + " v" + gm.getGameVersion());
    }
  }

  @Override
  public Command getRestoreCommand() { return null; }
}
