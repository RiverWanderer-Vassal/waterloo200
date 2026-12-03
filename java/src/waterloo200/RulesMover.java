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

/** Vassal's piece mover (on both maps), followed by the Reserve Pool mask (Ops.poolMasks) and, on the main map, by the rules checks on each block moved and the Area control changes. */
public class RulesMover extends PieceMover {
  @Override
  public Command movePieces(Map map, Point p) {
    final List<Engine.Move> moves = new ArrayList<>();
    final List<GamePiece> dragged = new ArrayList<>(DragBuffer.getBuffer().asList());
    Engine.FIRED.clear();
    if (Engine.instance() != null && map == Game.main()) {
      for (GamePiece g : DragBuffer.getBuffer().asList()) {
        for (GamePiece q : g instanceof Stack ? ((Stack) g).asList() : java.util.Arrays.asList(g)) {
          final Engine.Move m = Engine.before(q);
          if (m != null) moves.add(m);
        }
      }
    }
    Command c = super.movePieces(map, p);
    // a block drawn from a Reserve Pool loses its pool mask only now, when the draw is complete
    final Command pm = Ops.poolMasks(dragged);
    c = c == null ? pm : c.append(pm);
    // blocks stand side by side in an Area, never stacked (Mark, 3 Dec 2026)
    if (map == Game.main()) {
      for (Engine.Move m : moves) {
        final Command t = Ops.tidy(m.b);
        c = c == null ? t : c.append(t);
      }
    }
    if (!moves.isEmpty()) {
      final Command r = Engine.instance().moved(moves);
      c = c == null ? r : c.append(r);
    }
    // rules enforced: a drag that breaks a rule is put back (Mark: hand dragging allowed, but rules enforced)
    c = Engine.vet(c);
    Engine.FIRED.clear();
    return c;
  }
}
