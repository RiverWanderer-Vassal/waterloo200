package waterloo200;

import VASSAL.build.module.BasicCommandEncoder;
import VASSAL.counters.Decorator;
import VASSAL.counters.GamePiece;

/** Makes the module's own piece trait ({@link Rules}) when Vassal reads a piece definition or a saved game. */
public class W200CommandEncoder extends BasicCommandEncoder {
  @Override
  public Decorator createDecorator(String type, GamePiece inner) {
    if (type.startsWith(Rules.ID)) return new Rules(type, inner);
    return super.createDecorator(type, inner);
  }
}
