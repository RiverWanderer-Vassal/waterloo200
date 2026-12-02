package waterloo200;

import VASSAL.build.module.Map;
import VASSAL.build.module.map.PieceMover;
import VASSAL.command.Command;
import VASSAL.counters.DragBuffer;
import VASSAL.counters.GamePiece;
import VASSAL.counters.Stack;

import java.awt.Point;
import java.util.ArrayList;
import java.util.List;

/** Vassal's piece mover, followed by the rules checks on each block moved and the Area control changes. */
public class RulesMover extends PieceMover {
  @Override
  public Command movePieces(Map map, Point p) {
    final List<Engine.Move> moves = new ArrayList<>();
    if (Engine.instance() != null) {
      for (GamePiece g : DragBuffer.getBuffer().asList()) {
        for (GamePiece q : g instanceof Stack ? ((Stack) g).asList() : java.util.Arrays.asList(g)) {
          final Engine.Move m = Engine.before(q);
          if (m != null) moves.add(m);
        }
      }
    }
    Command c = super.movePieces(map, p);
    if (!moves.isEmpty()) {
      final Command r = Engine.instance().moved(moves);
      c = c == null ? r : c.append(r);
    }
    return c;
  }
}
