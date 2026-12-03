package waterloo200;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Arrays;
import java.util.stream.IntStream;

/**
 * The camera of the standing views: the board seen from the south, from a chair at the table, with the pieces standing
 * up on it. The same camera as Mark's Commands &amp; Colors UE modules ("Tilted 3D battlefield", cc-ue-core
 * ui/src/ccue/ui/TiltView.java): a pinhole camera 1.45 board widths from the board's centre, 45 degrees above the table
 * by default, raised or lowered with Alt (Option) + mouse wheel between 22 and 80 degrees.
 *
 * <p>Two projections: perspective (the far side smaller, as the eye sees it) and isometric (a parallel projection: the
 * board foreshortened top to bottom only, every piece the same size wherever it stands).
 *
 * <p>Coordinates: map units go through {@link #H} to "tilt units", a plane as wide as the board; the map's zoom is then
 * applied to tilt units, so zooming and scrolling work as on the flat map.
 */
final class Tilt {
  static final double MIN_ELEVATION = 22, MAX_ELEVATION = 80, DEFAULT_ELEVATION = 45;
  /** The camera's distance from the board's centre, in board widths (the UE modules' value). */
  static final double DISTANCE = 1.45;

  /** Map units to tilt units (row-major 3x3) and back. */
  final double[] H = new double[9], Hinv = new double[9];
  private double tw, th, bw, bh;
  private Object key;

  /**
   * Sets the camera for a board of bw x bh map units; headroom: tilt units above the far edge (for the pieces standing
   * there), footroom below the near edge.
   */
  void setup(double bw, double bh, double headroom, double footroom, double elevation, boolean perspective) {
    setup(bw, bh, headroom, footroom, elevation, perspective, false, false);
  }

  /**
   * As above; flat: the board seen from straight above (the Flat view drawn by this camera, for the Allied side);
   * turned: the board seen from its north side, from the Allied chair (Mark, v0.5.1: "Can I have Allies view if I am
   * playing allies?"), that is, turned half round before the camera looks at it.
   */
  void setup(double bw, double bh, double headroom, double footroom, double elevation, boolean perspective,
             boolean flat, boolean turned) {
    final Object k = Arrays.asList(bw, bh, headroom, footroom, elevation, perspective, flat, turned);
    if (k.equals(key)) return;
    key = k; this.bw = bw; this.bh = bh;
    final double el = Math.toRadians(Math.max(MIN_ELEVATION, Math.min(MAX_ELEVATION, elevation)));
    double[] P;
    if (flat) {
      P = new double[] {1, 0, 0, 0, 1, headroom, 0, 0, 1};
      th = bh + headroom + footroom;
    }
    else if (perspective) {
      final double D = DISTANCE * Math.max(bw, bh);
      final double tx = bw / 2, ty = bh / 2 + bh * 0.02;
      final double cx = tx, cy = ty + D * Math.cos(el), cz = D * Math.sin(el);
      final double[] f = {tx - cx, ty - cy, -cz};
      final double fn = Math.sqrt(f[0] * f[0] + f[1] * f[1] + f[2] * f[2]);
      for (int i = 0; i < 3; i++) f[i] /= fn;
      final double[] r = {1, 0, 0};
      final double[] up = {r[1] * f[2] - r[2] * f[1], r[2] * f[0] - r[0] * f[2], r[0] * f[1] - r[1] * f[0]};
      if (up[2] < 0) for (int i = 0; i < 3; i++) up[i] = -up[i];
      // for a point (x, y, 0): d = (x - cx, y - cy, -cz); screen = (r.d / f.d, -up.d / f.d)
      final double[] M = {
        r[0], r[1], -(r[0] * cx + r[1] * cy + r[2] * cz),
        -up[0], -up[1], (up[0] * cx + up[1] * cy + up[2] * cz),
        f[0], f[1], -(f[0] * cx + f[1] * cy + f[2] * cz)};
      double minx = 1e18, maxx = -1e18, miny = 1e18, maxy = -1e18;
      for (double[] c : new double[][] {{0, 0}, {bw, 0}, {bw, bh}, {0, bh}}) {
        final double[] p = apply(M, c[0], c[1]);
        minx = Math.min(minx, p[0]); maxx = Math.max(maxx, p[0]); miny = Math.min(miny, p[1]); maxy = Math.max(maxy, p[1]);
      }
      final double k0 = bw / (maxx - minx);
      P = mul(new double[] {k0, 0, -k0 * minx, 0, k0, -k0 * miny + headroom, 0, 0, 1}, M);
      th = k0 * (maxy - miny) + headroom + footroom;
    }
    else {
      final double s = Math.sin(el);
      P = new double[] {1, 0, 0, 0, s, headroom, 0, 0, 1};
      th = bh * s + headroom + footroom;
    }
    if (turned) P = mul(P, new double[] {-1, 0, bw, 0, -1, bh, 0, 0, 1});
    System.arraycopy(P, 0, H, 0, 9);
    System.arraycopy(inv(P), 0, Hinv, 0, 9);
    tw = bw;
    warped = null;
  }

  double width() { return tw; }
  double height() { return th; }

  Point2D.Double toTilt(double x, double y) { final double[] p = apply(H, x, y); return new Point2D.Double(p[0], p[1]); }
  Point2D.Double toMap(double x, double y) { final double[] p = apply(Hinv, x, y); return new Point2D.Double(p[0], p[1]); }

  /** Tilt units per map unit across, at this map point: the size a piece standing there is drawn at (1 in isometric). */
  double scaleAt(double x, double y) {
    final double[] a = apply(H, x - 1, y), b = apply(H, x + 1, y);
    return Math.hypot(b[0] - a[0], b[1] - a[1]) / 2;
  }

  /** A point on the upright picture of a piece standing at map point a (in tilt units), back in map units. */
  Point2D.Double toMapUpright(double tx, double ty, Point2D a) {
    final Point2D.Double t = toTilt(a.getX(), a.getY());
    final double k = scaleAt(a.getX(), a.getY());
    return new Point2D.Double(a.getX() + (tx - t.x) / k, a.getY() + (ty - t.y) / k);
  }

  /** The tilted outline of the map area x0..x1, y0..y1, as a box in tilt units. */
  Rectangle2D tiltBounds(double x0, double y0, double x1, double y1) {
    double minx = 1e18, maxx = -1e18, miny = 1e18, maxy = -1e18;
    for (double[] c : new double[][] {{x0, y0}, {x1, y0}, {x1, y1}, {x0, y1}}) {
      final double[] p = apply(H, c[0], c[1]);
      minx = Math.min(minx, p[0]); maxx = Math.max(maxx, p[0]); miny = Math.min(miny, p[1]); maxy = Math.max(maxy, p[1]);
    }
    return new Rectangle2D.Double(minx, miny, maxx - minx, maxy - miny);
  }

  // ------------------------------------------------------------------ the board picture

  /** The flat board, at full size and at halves (so a small zoom samples a smaller picture and stays smooth). */
  private BufferedImage[] mips;
  private BufferedImage mipSource;
  /** The warped picture, where it lies (tilt units), and the drawing scale it was made for. */
  private BufferedImage warped;
  private Rectangle2D warpRect;
  private double warpScale;
  int warps;

  /**
   * Draws the board picture (the whole board, flat, map units) into g, whose transform is drawing pixels: dz drawing
   * pixels per tilt unit; view: the visible part, in drawing pixels. Only the part in view (and a margin) is warped,
   * on every core; the warped picture is kept until the view leaves it, the zoom or the camera changes.
   */
  void paintBoard(Graphics2D g, BufferedImage board, double dz, Rectangle2D view) {
    if (board == null || dz <= 0) return;
    if (board != mipSource) { mips = null; warped = null; mipSource = board; }
    final Rectangle2D whole = tiltBounds(0, 0, bw, bh);
    final Rectangle2D inView = new Rectangle2D.Double(view.getX() / dz, view.getY() / dz, view.getWidth() / dz,
                                                      view.getHeight() / dz).createIntersection(whole);
    if (inView.isEmpty()) return;
    if (warped == null || warpScale != dz || !warpRect.contains(inView)) {
      final double mx = inView.getWidth() * 0.5, my = inView.getHeight() * 0.5;
      final Rectangle2D want = new Rectangle2D.Double(inView.getX() - mx, inView.getY() - my,
          inView.getWidth() + 2 * mx, inView.getHeight() + 2 * my).createIntersection(whole);
      // the source: as sharp as the nearest part of the board needs
      final double need = dz * scaleAt(bw / 2, bh);
      int level = 0;
      while (level < 4 && need <= Math.pow(0.5, level + 1)) level++;
      final BufferedImage src = mip(level);
      warped = warp(src, (double) src.getWidth() / board.getWidth(), want, dz);
      warpRect = want;
      warpScale = dz;
      warps++;
    }
    final AffineTransform saved = g.getTransform();
    final Object ip = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
    g.translate(Math.round(warpRect.getX() * dz), Math.round(warpRect.getY() * dz));
    g.drawImage(warped, 0, 0, null);
    g.setTransform(saved);
    if (ip != null) g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, ip);
  }

  private BufferedImage mip(int level) {
    if (mips == null) {
      mips = new BufferedImage[5];
      final BufferedImage m0 = new BufferedImage(mipSource.getWidth(), mipSource.getHeight(), BufferedImage.TYPE_INT_ARGB_PRE);
      final Graphics2D g = m0.createGraphics();
      g.drawImage(mipSource, 0, 0, null);
      g.dispose();
      mips[0] = m0;
    }
    for (int i = 1; i <= level; i++) {
      if (mips[i] != null) continue;
      final BufferedImage p = mips[i - 1];
      final BufferedImage m = new BufferedImage(Math.max(1, p.getWidth() / 2), Math.max(1, p.getHeight() / 2), BufferedImage.TYPE_INT_ARGB_PRE);
      final Graphics2D g = m.createGraphics();
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
      g.drawImage(p, 0, 0, m.getWidth(), m.getHeight(), null);
      g.dispose();
      mips[i] = m;
    }
    return mips[level];
  }

  /** The source picture (sres pixels per map unit) warped into the tilt-unit rectangle rect, at ps pixels per tilt unit. */
  private BufferedImage warp(BufferedImage source, double sres, Rectangle2D rect, double ps) {
    final int w = Math.max(1, (int) Math.ceil(rect.getWidth() * ps)), h = Math.max(1, (int) Math.ceil(rect.getHeight() * ps));
    final BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
    final int[] dst = ((DataBufferInt) im.getRaster().getDataBuffer()).getData();
    final int[] src = ((DataBufferInt) source.getRaster().getDataBuffer()).getData();
    final int sw = source.getWidth(), sh = source.getHeight();
    final double[] hi = Hinv.clone();
    final double ox = rect.getX(), oy = rect.getY();
    IntStream.range(0, h).parallel().forEach(j -> {
      final double ty = oy + (j + 0.5) / ps;
      for (int i = 0; i < w; i++) {
        final double tx = ox + (i + 0.5) / ps;
        final double z = hi[6] * tx + hi[7] * ty + hi[8];
        final double bx = (hi[0] * tx + hi[1] * ty + hi[2]) / z, by = (hi[3] * tx + hi[4] * ty + hi[5]) / z;
        dst[j * w + i] = sample(src, sw, sh, bx * sres - 0.5, by * sres - 0.5);
      }
    });
    return im;
  }

  /** Bilinear, premultiplied. */
  private static int sample(int[] src, int sw, int sh, double x, double y) {
    if (x < -1 || y < -1 || x >= sw || y >= sh) return 0;
    final int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
    final double fx = x - x0, fy = y - y0;
    final int c00 = px(src, sw, sh, x0, y0), c10 = px(src, sw, sh, x0 + 1, y0);
    final int c01 = px(src, sw, sh, x0, y0 + 1), c11 = px(src, sw, sh, x0 + 1, y0 + 1);
    int r = 0;
    for (int s = 0; s < 32; s += 8) {
      final double a = ((c00 >>> s) & 255) * (1 - fx) + ((c10 >>> s) & 255) * fx;
      final double b = ((c01 >>> s) & 255) * (1 - fx) + ((c11 >>> s) & 255) * fx;
      r |= ((int) (a * (1 - fy) + b * fy + 0.5) & 255) << s;
    }
    return r;
  }

  private static int px(int[] src, int sw, int sh, int x, int y) { return x < 0 || y < 0 || x >= sw || y >= sh ? 0 : src[y * sw + x]; }

  // ------------------------------------------------------------------ 3x3 helpers

  static double[] apply(double[] m, double x, double y) {
    final double z = m[6] * x + m[7] * y + m[8];
    return new double[] {(m[0] * x + m[1] * y + m[2]) / z, (m[3] * x + m[4] * y + m[5]) / z};
  }

  static double[] mul(double[] a, double[] b) {
    final double[] c = new double[9];
    for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) {
      double s = 0;
      for (int k = 0; k < 3; k++) s += a[i * 3 + k] * b[k * 3 + j];
      c[i * 3 + j] = s;
    }
    return c;
  }

  static double[] inv(double[] m) {
    final double a = m[0], b = m[1], c = m[2], d = m[3], e = m[4], f = m[5], g = m[6], h = m[7], i = m[8];
    final double A = e * i - f * h, B = -(d * i - f * g), C = d * h - e * g;
    final double det = a * A + b * B + c * C;
    return new double[] {A / det, -(b * i - c * h) / det, (b * f - c * e) / det, B / det, (a * i - c * g) / det,
                         -(a * f - c * d) / det, C / det, -(a * h - b * g) / det, (a * e - b * d) / det};
  }
}
