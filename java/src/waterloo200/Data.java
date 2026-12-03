package waterloo200;

import VASSAL.build.GameModule;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The game's fixed data, read from the module (w200/areas.txt and w200/units.csv, written by src/build.py from
 * data/areas.json and data/units.csv): the 115 Areas of the map and the 116 blocks.
 */
public final class Data {

  /** An Area of the map (rules 1.0 to 1.7). */
  public static final class Area {
    public final String id;          // internal id: the printed number, "104B" for the Bois de Chantelet
    public final String label;       // the number printed on the map
    public final String title;       // what players see: "Area 52 (Château de Goumont)"
    public final char terrain;       // G green, Y yellow, R red, B black (1.1)
    public final int bonus;          // Terrain Bonus (6.2.3.1.4)
    public final int stack;          // units per Side (1.3); 99 for the Black Areas
    public final boolean victory;    // Victory Area (1.6)
    public final String chemin;      // Chemin Creux: the British Corps colour that may appear there, or "" (1.7)
    public final char start;         // F, B or P: who controls it when the game starts (1.5.1, 4.0)
    public final int x, y;           // centre of the Area's circle on the map image
    public final List<String> adj;   // adjacent Areas
    public final List<String> icons; // setup and reinforcement icons: "Forange-INF", "red-CAV", "SL-napoleon"...
    public final java.awt.Point[] spots;  // where blocks go: [0] the holder's, [1] the side contesting it
    public final java.awt.Point[] slots;  // the places for blocks, side by side within the Area's outline

    Area(String[] f) {
      id = f[0]; label = f[1]; title = f[2]; terrain = f[3].charAt(0); bonus = Integer.parseInt(f[4]);
      stack = Integer.parseInt(f[5]); victory = "Y".equals(f[6]); chemin = "-".equals(f[7]) ? "" : f[7];
      start = f[8].charAt(0); x = Integer.parseInt(f[9]); y = Integer.parseInt(f[10]);
      adj = Collections.unmodifiableList(Arrays.asList(f[11].split(",")));
      icons = "-".equals(f[12]) ? Collections.emptyList() : Collections.unmodifiableList(Arrays.asList(f[12].split(",")));
      final String[] sp = f[13].split(";");
      spots = new java.awt.Point[sp.length];
      for (int i = 0; i < sp.length; i++) {
        final String[] xy = sp[i].split(",");
        spots[i] = new java.awt.Point(Integer.parseInt(xy[0]), Integer.parseInt(xy[1]));
      }
      final String[] sl = (f.length > 14 ? f[14] : f[13]).split(";");
      slots = new java.awt.Point[sl.length];
      for (int i = 0; i < sl.length; i++) {
        final String[] xy = sl[i].split(",");
        slots[i] = new java.awt.Point(Integer.parseInt(xy[0]), Integer.parseInt(xy[1]));
      }
    }

    /** MP to enter (1.2): green 1, yellow and red 2. Black Areas are Prussian deployment Areas: 1. */
    public int cost() { return terrain == 'Y' || terrain == 'R' ? 2 : 1; }
    public boolean black() { return terrain == 'B'; }
    /** How many icons of this kind the Area has ("Forange-INF"). */
    public int icons(String key) { int n = 0; for (String i : icons) if (i.equals(key)) n++; return n; }
    @Override public String toString() { return title; }
  }

  /** A block (3.0 to 3.10). */
  public static final class Unit {
    public final String id;          // the sticker image name, e.g. "France-013"
    public final String faction;     // French, British, Prussian
    public final String name;
    public final String type;        // INF CAV FA HA TL SL
    public final String corps;       // Corps colour; "none" for the Strategic Leaders
    public final int mp;             // printed Movement Allowance (English cavalry and British leaders 5)
    public final String lang;        // E, G, D for the British (OR 6.0); "" otherwise
    public final int[] strength;     // per step, full strength first; leaders' Heart and the artillery Pawn are 1
    public final int[] hits;         // hits needed to take each step: 1 black, 2 white, 3 red or Heart (3.5)
    public final boolean heartOrPawn[];  // the last step is a Heart (leaders) or a Pawn (artillery)
    public final String designation;

    Unit(String[] f) {
      id = f[0]; faction = f[1]; name = f[2]; type = f[3]; corps = f[4]; mp = Integer.parseInt(f[5]);
      lang = f[6]; designation = f[8];
      final String[] s = f[7].split(",");
      strength = new int[s.length];
      hits = new int[s.length];
      heartOrPawn = new boolean[s.length];
      for (int i = 0; i < s.length; i++) {
        final String t = s[i];
        if ("H".equals(t)) { strength[i] = 1; hits[i] = 3; heartOrPawn[i] = true; }
        else if ("P".equals(t)) { strength[i] = 1; hits[i] = 1; heartOrPawn[i] = true; }
        else {
          strength[i] = Integer.parseInt(t.substring(0, t.length() - 1));
          final char c = t.charAt(t.length() - 1);
          hits[i] = c == 'W' ? 2 : (c == 'R' ? 3 : 1);    // B dots, S stars, C cannonballs: 1 hit
        }
      }
    }

    public int steps() { return strength.length; }
    public boolean leader() { return "TL".equals(type) || "SL".equals(type); }
    public boolean artillery() { return "FA".equals(type) || "HA".equals(type); }
    public boolean combat() { return "INF".equals(type) || "CAV".equals(type); }
    public boolean cavalry() { return "CAV".equals(type); }
    public boolean allied() { return !"French".equals(faction); }
    public String side() { return allied() ? "Allies" : "French"; }
    public char fac() { return faction.charAt(0); }
    public boolean brunswick() { return "British-001".equals(id) || "British-043".equals(id) || "British-044".equals(id); }
    /** The map icon this block deploys on: "Forange-INF", "red-ART", "brunswick-CAV", "pblue-TL", "SL-napoleon". */
    public String icon() {
      if ("SL".equals(type)) return "SL-" + java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFD)
                                               .replaceAll("[^A-Za-z]", "").toLowerCase();
      final String t = artillery() ? "ART" : type;
      if (brunswick()) return "brunswick-" + t;
      return ("French".equals(faction) ? "F" : ("Prussian".equals(faction) ? "p" : "")) + corps + "-" + t;
    }
    /** Strategic or Tactical Value / Artillery Value at a step: the Heart and the Pawn give 0 (3.9.3, 3.10.2). */
    public int value(int step) { return heartOrPawn[step] ? 0 : strength[step]; }
    @Override public String toString() { return name; }
  }

  public static final Map<String, Area> AREAS = new LinkedHashMap<>();
  public static final Map<String, Unit> UNITS = new LinkedHashMap<>();

  private Data() { }

  public static synchronized void load() {
    if (!AREAS.isEmpty()) return;
    try {
      for (String line : read("w200/areas.txt")) {
        if (line.isEmpty()) continue;
        final Area a = new Area(line.split("\\|", -1));
        AREAS.put(a.id, a);
      }
      boolean head = true;
      for (String line : read("w200/units.csv")) {
        if (head) { head = false; continue; }
        if (line.isEmpty()) continue;
        final Unit u = new Unit(csv(line));
        UNITS.put(u.id, u);
      }
    }
    catch (IOException e) {
      throw new IllegalStateException("Waterloo 200 data missing from the module", e);
    }
  }

  /** The Area with this title (a map Zone name), or null. */
  public static Area byTitle(String title) {
    if (title == null) return null;
    for (Area a : AREAS.values()) if (a.title.equals(title)) return a;
    return null;
  }

  static List<String> read(String path) throws IOException {
    final List<String> out = new ArrayList<>();
    try (InputStream in = GameModule.getGameModule().getDataArchive().getInputStream(path);
         BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
      String l;
      while ((l = r.readLine()) != null) out.add(l.trim());
    }
    return out;
  }

  /** One line of a simple CSV (fields may be quoted, with "" for a quote). */
  static String[] csv(String line) {
    final List<String> out = new ArrayList<>();
    final StringBuilder cur = new StringBuilder();
    boolean q = false;
    for (int i = 0; i < line.length(); i++) {
      final char c = line.charAt(i);
      if (q) {
        if (c == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') { cur.append('"'); i++; }
        else if (c == '"') q = false;
        else cur.append(c);
      }
      else if (c == '"') q = true;
      else if (c == ',') { out.add(cur.toString()); cur.setLength(0); }
      else cur.append(c);
    }
    out.add(cur.toString());
    return out.toArray(new String[0]);
  }
}
