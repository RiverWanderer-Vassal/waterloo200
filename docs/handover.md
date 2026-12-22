# Waterloo 200: handover

Status on 9 December 2026:
- **Version:** v0.35.12 (`module.json`). Latest .vmod: `dist/` after `./build.sh`. Delivered
  copy: built in the cloud, so it went to the project's files (`waterloo200/delivery/`) with its stub; it reaches
  `iCloud Drive/Claude Vassal Development/Waterloo200` (Mark: full name, not W200; no hidden files there) when Mark copies it or a session on his Mac runs `tools/deliver.sh`.
  No release copy.
- **Source art:** the publisher's art (from the Waterloo v1.0.0 module Mark uploaded) is in the private art repo
  RiverWanderer-Vassal/art-vento-nuovo, path `waterloo-200/art` (`"art"` in `module.json`, core 26114d7): `./build.sh`
  fetches it into `~/.cache/vassal-module-art` and checks it against MANIFEST.sha256; `tools/get-art.sh` updates it.
  Copies: project files `waterloo200/art-original/images/` (+ `rules/`). `ART_DIR` or `art-private/` still win when
  present. Without access to the art repo the build draws placeholders (as on GitHub). See `docs/copyright.md`.

## Decisions and rulings
- 2026-12-02: rules enforcement is "check, warn and log, allow": breaches are written to the chat log as
  "Rules check (rule): ..." and never blocked (Mark, decision card).
- 2026-12-02: setup follows the map's icons (rule 4.0: "1 unit per icon"). The rules say the French Reserve Pool
  holds "18 Infantry and 1 Guard Artillery"; the icons leave 11 infantry, 7 cavalry and 1 Guard artillery (19
  either way). Mark confirmed the icons on 2026-12-02 ("icons sounds right"): 11 + 7 = 18, so the rules'
  "18 Infantry" likely counts infantry and cavalry together.
- 2026-12-02: after a Battle the defenders are concealed; the attackers stay revealed only if the Area is still
  contested (6.2.3.1.10), so when the Area is cleared they are concealed too (our reading).
- 2026-12-02: OR 6.0 Languages: -1 per language beyond the first, at most -2; British Leaders and Artillery count
  as English (our reading of "for each different language").
- 2026-12-02: a block reduced at its last step is eliminated (3.6); Leaders and Artillery in a battle Area take
  hits like any unit; only committed Artillery outside the Area is reduced for firing (3.10.1).
- 2026-12-02: Mark asked for guidance on how to play (next step) and a tutorial: What next? plus a step-by-step
  Tutorial window (not a Vassal .vlog, whose saved piece definitions would go stale with each rebuild).
- 2026-12-02: Mark asked for a 3D isometric view with block depth in proportion, keeping 2D as an option, area
  mouse-overs, and limited tilt and rotate. The board can't tilt (Vassal draws a flat image and dragging and
  clicking depend on it), so tilt and rotate change only how the blocks are drawn. Mark: blocks stand on edge;
  size 16 x 16 x 8 mm (the rules and the publisher's pages give none; Mark's figure). Mark then asked for true
  proportion and an outline on every piece: the blocks are a parallel (axonometric) projection of the box, bearing
  45 degrees from the chosen corner, elevation 30/45/60 (tilt); the sticker is laid on the long face. All pieces
  carry the rules trait, which draws the outline.
- 2026-12-02: Mark: "the 3d views are a terrible waste of time. instead Offer the flat, standing perspective and
  standing isometric views that CCN UE offers ... CCN is able to amend this choice during a game." The 3D block
  drawing is gone. The main map is `W200Map` (a Vassal Map): Flat, Standing perspective (the CCN UE "tilted
  battlefield" camera from cc-ue-core TiltView: 1.45 board widths away, 45 degrees, 22-80 with Alt + wheel) and
  Standing isometric (CCN UE has none in its code: the same tilt as a parallel projection, every piece one size).
  The board picture is warped once per zoom/camera/view region; pieces are drawn upright at their tilted place;
  a window point on a standing piece maps back to that piece's own map point, so clicks, drags, menus and the
  mouse-over viewer work. Viewed from the south (the French side), as CCN views from the player's baseline.
- 2026-12-02: Mark: blind draws from a Vassal deck show the drawn piece before the draw completes (and it can be
  silently reverted); fix with an extra mask, as in his Jour de Gloire modules; for Waterloo 200, the blocks in the
  Reserve Pools. Each block has a second Mask ("... block in the Reserve Pool", inside the side's mask), set by
  code to a side nobody plays while the block is in a pool deck (`Ops.poolMask`): on by `Ops.toPool` and the
  block's "Return to the Reserve Pool" command, off by `Ops.place`/`toArrivals` and, for a block moved by hand,
  by `RulesMover` (now on both maps). Vassal's deck clears a drawn piece's mask, so a block leaving a pool is
  concealed again. (The Jour de Gloire modules weren't in reach; this follows Mark's description.)
- 2026-12-02: Mark on v0.3.0: the Area panel smeared into a row of cut-off copies across the map (Swing's blit
  scrolling copies the panel, which stays put in the window): the main map's viewport now uses SIMPLE_SCROLL_MODE.
  Mark: "I want to see 3d cube and blocks in iso-metric and perspective views; the angle onto a block should be per
  GMT style standards": `Solid` draws, in the standing views only, each block's top and right side behind its face
  and the control cubes as cubes, in the CCN UE block pictures' cabinet projection (depth at half length, 30
  degrees up; ccnapoleonics-ue BoardCanvas ART_THETA). Cubes and rings are drawn under the pieces there.
  Real-window check: a scratch harness opens the player window at 1440 x 875 under xvfb, hovers, scrolls and
  screenshots (not in the repo).
- 2026-12-02: Mark asked for a rules-enforced mode ("buttons etc guiding me through the game - the touchstone here
  is BGA Memoir 44"). Plan: https://claude.ai/artifact/1EzDBQ5CPtY9rVbWo3VND9 (v0.4 bar, mode switch, refusal;
  v0.5 click-to-move with legal Areas lit; v0.6 battle window; v0.7 the rest and Undo). Mark: go ahead; a game can
  leave enforced mode; hand dragging allowed but rules enforced; solitaire: the bar follows the side to move.
  v0.4.0: global property `Mode` (Enforced by default, or Free). `Engine.check` also records each breach in
  `Engine.FIRED`; `Engine.vet` takes back (Command.getUndoCommand) and does not send an action that fired a check
  when enforced, and tells `Bar.refused`. Vetted: every `Engine.act` action except
  view/next/tutorial/options/control/mode, `Engine.moveTo`, `RulesMover` drags (both maps), `Rules.keyEvent` on
  blocks. `Bar` is a panel in the main map's layered pane (alignment 0/0 for Vassal's InsetLayout, wrapping text,
  WrapLayout buttons), refreshed twice a second from the game properties; it offers only the legal choices and its
  prompt is `Guide.next()`.
- Tests and saved prefs: `CheckRules.views()` selects Flat before measuring, since headless tests read the real
  Vassal prefs (the iMac had W200_View saved as a standing view).
- 2026-12-03: Mark: "rather than stacking blocks distribute them sensibly within their area". build.py `slots(a)`
  writes the places for blocks in each Area (a grid 92 apart inside the outline, clear of the circle; looser
  grids for small Areas) as field 15 of areas.txt (`Data.Area.slots`). `Ops.place` puts a block in the free slot
  nearest the side's spot; `Ops.tidy` (from `RulesMover`) moves a hand-dropped block to the free slot nearest the
  drop. A full Area (10 small Areas have fewer than 2 x stack slots) shifts the extra block 22 px per block there.
- 2026-12-03: Mark: "As a new player, I need help to understand what 'activate a leader' requires me to do ...
  walk through all steps at the level of detail required by such a player". `Coach` writes three paragraphs (what
  it means / what to do now / why) for each step, from the Rules Manual (3.9.1, 6.0 to 6.4), naming this game's
  leaders, Areas and movers; shown under the bar's prompt, pref `W200_Coach`, "Less help"/"More help" button.
- 2026-12-03: synced core 352bf15 (Help zip packed by `V.pack`, tests with their own prefs home); the local Help
  zip in build.py is gone.
- 2026-12-03: Mark: "a yellow cube marks the turn on the turn track; dead blocks lie flat (and in perspective in
  the perspective view)". The Turn Marker is `turn_cube.png` (always made by art.py, 42 px; the publisher's
  Marker.png is not the turn marker), drawn with `Solid.cube` in the standing views. `W200Map.lying(p)`: a block
  on the main map outside every Area (the Morale tracks) is drawn by `W200Map.flat` through the local affine of
  the tilt, raised by its 8 mm thickness with the near edge showing; `componentToMap` finds lying pieces at the
  board point.

- 2026-12-03: Mark asked for solitaire bots: "One for the French designed to attack, and one for the British and
  allies designed largely to defend (except for Cavalry) until the Prussians arrive and the French start to waver -
  then the British attack". No published automaton for Waterloo 200 was found, so `Bot` is designed from the Rules
  Manual (design posted to Mark in the bots thread). Global property `Bot` (French, Allies, both) and `BotAllies`
  (Defend, then Attack). The bot plays through the same entry points as a player (`Engine.act`, `Engine.moveTo`, a
  reveal through `Engine.vet`), with `Engine.mySide()` answering "Solitaire" while it acts (`Bot.acting`), so it runs
  in the Vassal of whoever plays against it. It sees only its side's view (a concealed enemy block counts 3). Each
  candidate is scored, swung about 20% at random, and picked among the best three; a posture roll per Impulse shifts
  the margin it wants (French +1, Prussians +1, British +2; bold -1, cautious +1). Allied switch: Prussians on the map
  and `Bot.WAVER` (4) French units eliminated; a counter-attack on lost Victory Areas whenever the French hold more of
  them. Moves are checked again just before each step (room, LOC at the destination as `Engine.movementChecks` does,
  Tactical Range and MP), so a plan overtaken by its own earlier moves skips a step rather than break a rule.
  Engine additions: actions `bot`, `botStep` (tests), `skipReorg` (a faction may decline to reorganize, 6.4);
  `Bot.beforeBattle` calls the Chemin Creux reserve when a bot plays. Fixed on the way: a Strategic Action for
  Reinforcements by the Allies before Blücher arrives was refused in the enforced mode (the Prussian draw fired a
  check): each Faction whose Strategic Leader is at his HQ now draws, the others are skipped.
  Bot-against-bot, 60 games (`W200_BOT_GAMES=30 ./build.sh`): no step refused; Allies won 37, French 23; games end
  from turn 1 to turn 5, most by a Morale collapse. Mark merged PR #12; v0.5.0 delivered to iCloud, then rebuilt
  with its CHANGELOG entry (module/CHANGELOG.txt, missed in #12).

- 2026-12-03: Mark on v0.5.0: in standing perspective he could not get the top of the board on screen; then "please
  ensure consistency" for Flat too. The prompt bar lies over the top of the map window (about 220 px with beginner
  help): `W200Map.topInset` gives the map's scroll pane an empty viewport border as tall as the bar (kept in step by
  a listener on the bar), so in every view the map shows below the bar; the Area panel no longer adds the bar's
  height. Check: `CheckRules.views`, the viewport starts below the bar in each view. Mark: eliminated blocks lying on
  the Morale tracks were "missing their right edges": `W200Map.flat` draws both side faces before the top (the one
  turned away falls under the top). `-Dw200.pictureZoom=1.0` with `-Dw200.pictures=DIR` (via JAVA_TOOL_OPTIONS)
  draws the view pictures at full size.
- 2026-12-03: Mark asked whether the bot plays "to one block short of victory (going by the board)". The board's
  Morale tracks have boxes 10 to 1 and then a Sudden Death box, so the 10th eliminated unit fills box 1 and the game
  ends with the Sudden Death box empty. The rules say ten (How to win A.2; 6.2.3.1.9: "Once 10 ... units have been
  eliminated ... the game ends"); the module follows the rules text, for both sides, bot or not. Mark: "I get it now
  ... no need to change the track laying or the chat" (no change).

- 2026-12-03: Mark: "Can I have Allies view if I am playing allies?" Stock Vassal has only a board "reversible" at
  setup, for everyone, with the pieces left in place; so it is done in the map code (v0.6.0). `View.SIDES` (pref
  `W200_SeenFrom`, View menu): the side I play (default; Allies, British or Prussian roster sides see it turned), the
  French side, the Allied side. `Tilt.setup(..., flat, turned)` turns the board half round before the camera; the
  Flat view seen from the north is drawn by the same camera as a flat "tilt", so `W200Map.custom()` (tilted or
  turned) picks the custom drawing and coordinates, `tilted()` only the standing look. Pieces stay upright for the
  viewer; depth order reverses; blocks lying on the tracks turn with the board. The map is redrawn when the side
  played changes. Check: `CheckRules.views`, each view from the Allied side.

- 2026-12-03: Mark: "the pointer and orientation standards from CCUE core and CCN UE would be useful". Source:
  cc-ue-core `docs/standards.md` ("The pointer"; "the player's own side is always at the bottom", done in v0.6.0).
  `Pointer.java` is a copy of cc-ue-core `ccue.ui.Pointer` (package and property names changed only; keep it in step);
  `PointerLink` wires it to Vassal: a command sent to the others (never logged) for the live pointer, a logged one
  for each flash (with whether another player was connected; pref `W200_PointerInLogs`), the board as fractions of
  the map through the map's camera, the hand's edge from the side (French south, Allies north, against
  `View.turned()`), its outline the side's wood colour. A candidate for vassal-module-core (raised with the
  coordinator). Check: `CheckRules.pointer`.
- 2026-12-03: Mark: "trackpad / mouse zoom controls should work - right? They do not." Vassal's Zoomer zooms on the
  wheel with Cmd only on a Mac, in steps, and scrolls too. `W200Map.zoomAt`: Ctrl or Cmd + wheel zooms smoothly
  (x1.12 a notch, 0.2 to 1.4) about the pointer; `ownWheel` takes the Zoomer's listener off the map. Check:
  `CheckRules.zoom`.
- 2026-12-03: Mark: "jerking the map between turns or actions is very annoying". The bar's height changed with each
  prompt and the map (below it since v0.5.1) moved with it. `Bar.layout` keeps the tallest height for the width and
  help setting; `W200Map.topInset` scrolls by the change so the board stays put. Check: "the map stays put".

- 2026-12-03: Mark: "initiative disc is an on board thing (space at each end on the track) ... the pieces and draw bag
  for reinforcements on the main screen to the side of the table and stacks of prussians on or near their turn
  track entry places ? no separate window" (v0.8.0). The board picture is now `table.png` (art.py `table`): Map.jpg's
  pixels pasted unchanged into a lossless PNG with the table drawn to its right (about 22 MB; Map.jpg itself is not
  in the module). layout.py: `SIDE_BOXES` (absolute map units, x from `BOARD_W`), `PRUSSIAN_CORPS_TURN` and
  `PRUSSIAN_WAIT_X`, `DISC_AT`. The "Pools and Losses" map is gone; the Reserve Pool decks are on the main map;
  `Game.pools()` returns the main map. `Game.Block.onMap()` now means on the board: not `Game.offBoard` (x >=
  `Game.BOARD_W`, or the Prussians' waiting rectangle by the Turn Track). `Engine.discTo` moves the disc in
  `passDisc` (regions "Initiative Disc, French end" / "Allies end" in the Tracks zone). `W200Map` draws a Deck as
  one piece lying on the table. Old saved games do not load. Checks: `Check` (Pirch, Zieten, one map),
  `CheckRules.disc`.

- 2026-12-03: Mark (v0.8.0): "uppmost most blocks not drawn", then "use the available space on the player mats ...
  the blocks not just stacked at one end but laid out for good player access", and "initiative dice should be 3d in
  the 3d modes!" (v0.8.1). layout.py: `SLOT` (104), `MAT_TITLE`, `MAT_PAD`, `mat_slots`, a `prussian_setup` mat
  with `prussian_row(turn)` rows (zones "Prussian ... Corps (...), arriving on turn N"); build.py `laid_out` puts
  each block on its own place, a Corps per row unless it fits whole after a one-place gap. `Ops.freePlace` puts a
  Reinforcement drawn on the first empty place of its mat (same SLOT numbers: keep them in step). The Turn Track
  waiting rectangle is gone (`Game.offBoard` is x >= BOARD_W only). `W200Map.flat` still draws any stack lying off
  the Areas as a pile (`onPile` for clicks). The disc lies (`lying`), drawn by `W200Map.disc`: a 5 mm wooden rim
  and the face clipped round. Checks: `Check` "each waiting block lies on its own" (and with -Dw200.pictures a
  start picture, view-9.png), `CheckRules` click on a waiting Prussian block.

- 2026-12-03: Mark: "have the deployement window like a plalyer hand. Once deployment is done ... the remaindar
  concisely as draw areas at the board edge", "the player hands can be separate per side", and "If Prussians losses
  don't count for morale they can be kept under an icon by the board edge - moueover to reveal them" (v0.10.0).
  `Hand` (a Drawable on W200Map) draws the band: the blocks in the zones "British/French Army, not yet deployed"
  (`Hand.whose`: French -> French, Allies/British -> British, Prussian/observer -> none, solo -> actor's, else the
  other). Those blocks keep a place of their own in the strip's hidden places (layout.py `HAND_KEYS`, `hand_slots`,
  HAND_STEP 20; `Ops.freePlace` the same), never drawn there; `W200Map.componentToMap` turns a click on a band block
  into its place (`handPick`) and `findPiece` returns it, and never a hand block otherwise. The Flat view's pieces are
  now drawn by `W200Map.flatPieces` (Vassal's own loop, less the hand). The strip: `SIDE_W` 420; Prussians arriving
  are one stack per corps (`prussian_pile`), drawn as the top block with a `badge`; Prussian losses go to the region
  "Prussian Eliminated" (one stack), drawn as `lostIcon`. Checks: `CheckRules.hands`, `Check` (Pirch eliminated and
  back); with -Dw200.pictures, `hand-flat.png`, `hand-standing.png`, `hand-drawn.png` (`Hand.seen` for a window not
  on a screen).

- 2026-12-03: Mark: "if the destimate is not allowed, show a no entry sign ... show the allowed places - which work
  for click as well. if no battle from the allowed space or no activiation allow (used all MP) show a symbol for those
  things too" (v0.11.0). `Engine.judge(block, area)` tries a move as the move would be checked (`movementChecks`,
  `arrivalChecks`, new `setupChecks` 4.0) with nothing logged (`dry`), and gives a `Verdict`: allowed, the reasons,
  and the signs (stop: enemy there, 3.8; noBattle: no Battle this Impulse from there, 6.2.3 limit, support only for
  an activated TL above Heart or Artillery that can reveal, beside enemy, 3.9.5.4, 3.10.1, isolated 6.4.1;
  noActivation: Artillery with < 1 MP left to reveal, 3.10.1, or a TL in Activation where enemy are, 3.9.1).
  `Moves` (W200Map) lights the allowed Areas (zone polygons) under the pieces and draws the signs (cc-ue-core
  MoveSigns' shapes: Stop, No Battle; ours: No Activation, a horseshoe struck through; No Entry at the pointer while
  dragging, from `W200Map.dragOver`); a plain click on a lit Area off any piece moves the picked block
  (`Engine.moveTo`). Only the viewer's own blocks (`Moves.mine`). Found on the way: since the Pools board went onto
  the main map, a block placed from beside the board skipped every check (`Move.off` now marks it): Reinforcements
  were not checked and "Arriving" never emptied; hand placements at setup had no check at all.
- 2026-12-03: Mark: "Battles - you seem to allow multiple rounds of battle. is that correct?" No: 6.2.3.1.10 "Battle
  lasts for 1 round only". The rules code already refused a second battle in an Area (FIRED 6.2.3.1.10) but the
  dialog still offered it; `Engine.battleAreas()` (contested, not in "Battles") now feeds the dialog and the bar
  (v0.12.1). Control cubes: 1.5 "A player controls an Area if he is the only player to have units in the Area";
  1.5.2 places a cube "when an Area switches control". `Overlay.marks` now draws a cube only on an empty or contested
  Area (Mark: an Area with one side's units is controlled by definition); stored control is unchanged. His "end of
  impulse capacity check seems to include cubes or dead blocks": `stackingChecks` counts only blocks standing in
  each Area's zone (no cubes; Morale tracks and the strip are not Areas; checked no Area zone covers the tracks);
  asked Mark for the Area and the log line.
- 2026-12-03: Mark, the same day: mouse-over only on blocks, cubes and Area badges, with six refinements he agreed
  (delay 0.5 s, quiet while acting, hidden blocks stay hidden, Shift for any Area, panel clear of the pointer, the
  bars and the buttons, the hover reveals of the strip kept). `Overlay.badgeAt` (circle 52 px, the control cube);
  `CounterDetailViewer` filter Block, Cube, TurnMarker, delay 500. Initiative: `Overlay.initiative` greys the
  portrait (Wellington at 123,103 r 50; Napoleon 125,3449 r 54) of the side without the Disc. Disc, Turn cube and
  control cubes are refused in `RulesMover` while rules are enforced (Mark: "consistency"); free in free play.
  Map buttons (`Buttons`): CCN's set where it fits: zoom in/out (`W200Map.zoomStep`), whole board (`zoomFit`),
  picture (Vassal's ImageSaver), comment (a #comment chat line), welcome; no LOS, battlefield window or film.
  Welcome window: `Intro` (first game start per computer, pref `W200_IntroSeen`; tests set -Dw200.test=true).
  Scarlet British (212,33,26: `View.SCARLET`, block backs, cubes, wood); Accessibility menu: `W200_ColourBlind`
  (British orange 232,128,16 and striped, drawn by `Rules.draw`; lit places yellow with a keyline) and
  `W200_Sounds`. Sounds: `src/sounds.py` makes `assets/sounds/pick|place|remove.wav` (synthesised, no recordings; in the
  repo, the vmod and, by deliver.sh, the delivery folder), played by `Sounds` on this computer only. Checks: `CheckRules.moves` (lit = judged allowed,
  refusals have reasons, a click moves, buttons, badge), setup lit places, the disc; pictures moves-*.png and
  welcome.png with -Dw200.pictures.

- 2026-12-03: Mark: "add discord integration and help me establish an icon on discord for that". Done as cc-ue-core's
  standard ("Discord status", core v0.50.0): `DiscordStatus` (the glue) and `waterloo200.discord` (cc-ue-core's
  `ccue.discord` at 00e90b2, only the package changed; fix bugs in both). Shared Discord application "Vassal"
  (1575791165649715240, Mark's account); picture key `waterloo200` (the splash letterboxed to 1024 x 1024; file in
  the project's files at `waterloo200/discord/` and iCloud `Waterloo200/Discord/`), uploaded by Mark in the
  Developer Portal (a file upload can't be done from here). Lines: "Waterloo 200"; "Opening a game", "Setting up",
  "Solo [vs the bot] · Turn N (times)", "Online · N players" / "Online vs names" (Everything only), "· Game over",
  "Reviewing a log". Preference "Show on my Discord status" on the Waterloo 200 tab (keys as UE; the battle level is
  "The game and the turn"). No buttons (private module; the C&C Discord's Find a game isn't for this game). The
  app had no `vassal` badge asset on 3 Dec 2026 (the UE modules ask for it too). Tests set -DVASSAL.discord=false so
  a run never changes the tester's status; `CheckDiscord` checks the lines and one status through the transport to
  a stand-in Discord socket.
- 2026-12-03: Mark: "i will need a suitably sized icon (box covered derived) for the game (png)". The box cover is
  splash.jpg (the same picture as the box on BoardGameGeek, game 169366). `src/discord_icon.py` makes
  `waterloo200.png` from it: the title band over the field with Napoleon, square, in the cover's black frame, 1024 x
  1024, only cropped and resized. Out of git (publisher art); in the project's files `waterloo200/discord/` and iCloud
  `Waterloo200/Discord/`. It replaced the first, letterboxed version before Mark uploaded either.

- 2026-12-03: Mark: "add rule book. support vassal languages. find non-english rule book(s) and player aids", and
  "always provide a standard option to view assets in their original language" (now core-rules.md, core a816dee).
  Help > Rules (`RuleBooks`, after cc-ue-core `ccue.vassal.RuleBooks`): every book in `data/rulebooks.csv` whose PDF
  is in `$ART_DIR/rules/` is copied byte for byte to `rules/` in the module (not `images/`, which Vassal tiles) and
  listed in `w200/rulebooks.txt`; the menu lists them all, each labelled with its language in that language, the
  player's Vassal language first, then the originals; an original is marked "original" once a translation is carried.
  Opened in the computer's PDF viewer from a temporary copy made once a session. Carried: the publisher's English
  Rules Manual (2nd edition, 2021, 12 pages) and Player Aid (3 pages: the two aid pages and the Initiative Disc), from
  Mark's uploads; kept in the project's files at `waterloo200/art-original/rules/` (`rules-en.pdf`, `aid-en.pdf`).
  (A second 2-page aid upload is the same two pages at print size with bleed; not carried.) Without ART_DIR the build
  carries no book and there is no Rules menu. Check: `CheckRuleBooks`.
  Non-English sources found (web, 3 Dec 2026), none with a licence or permission to redistribute: Italian rules, first
  edition 2015, the publisher's own text (goblins.net, "Waterloo.pdf", (c) Ventonuovo Games 2015); Spanish rules,
  intro and player aids, a fan translation of the 2015 rules by "tostador" (labsk.net topic 154441, files on Box). The
  2015 box listed English, German, French, Spanish and Italian, but no German or French files were found online.
  Not bundled: waiting for Mark (permission from Vento Nuovo and the translator).
- 2026-12-03: translations, Mark's choice "Everything, in stages" (decision card). Stage 1 (done): Vassal's own
  translation (Preferences > General > User Interface Language) in Vassal's ten languages (da de es fr it ja ko nl pl
  zh): `VASSAL.i18n.Language` with one `Translation` per language, `Module_<lang>.properties` written by build.py from
  `data/i18n/strings.tsv` (English and its ten translations, one row per text; Vassal's own wording reused for the deck
  and zoom commands) and `data/i18n/keys.tsv` (the keys players may read, made by `test/I18nKeys.java`: run
  `java -cp "out/test:$LIB/*" I18nKeys dist/<vmod> data/i18n/keys.tsv` after changing the buildFile's buttons, windows
  or piece commands). Translated: toolbar buttons and tooltips, Player Aids tabs, About, Notes, Markers, the Retire
  button, the Reserve Pool deck commands, zoom, the map's move lines, block commands (Eliminate, Lose/Regain a step,
  Return to the Reserve Pool, Reveal or conceal, Rotate), the disc, Turn Marker, control cubes and hidden block names.
  Never translated: names Vassal or the rules code look things up by (maps, zones, regions, decks, windows, leaders'
  names) and the Report Action log formats (they mix in English values such as the faction; stage 2). Vassal applies
  a translation at load in the Player only (Launcher calls `Localization.translate()`; the headless tests don't):
  `CheckI18n` checks every key exists and sample words; a scratch run with `Locale=it` in the test prefs and
  `Localization.translate()` showed the toolbar in Italian. Stage 2 (to do, after the bots thread's PR #23 merges):
  the rules code's words (Waterloo 200 menu, prompt bar, beginner help, Tutorial, Help page, chat log lines, the
  Rules menu's title) through a string table keyed by Vassal's language. Chat lines are sent as text, so each player
  reads the sender's language unless logs become keyed messages: decide that in stage 2.
- 2026-12-03: translations stage 2, part A (v0.13.0): `Tr` (`Tr.t(key, args...)`, `Tr.side(name)`) reads
  `w200/i18n/<lang>.properties` (UTF-8, from `data/i18n/ui/`) in Vassal's language; English in `en.properties`, a
  missing key falls back to English. build.py refuses a `Tr.t` key with no English, a translation key English lacks,
  or different `{n}` placeholders. Done: welcome window (`Intro`), the bar's buttons and set-up prompt, the hand's
  caption, the map buttons' tips and comment dialog, the Preferences labels, Help > Rules. Preference choices (View,
  Seen from, pointer flashes) stay English: they are stored values. Still English: `Guide.next()` (the bar's
  prompt), `Coach`, the Tutorial, `Overlay`, the Waterloo 200 menu and dialogs (`Engine`, `Bot`), chat log lines.
  `CheckI18n.code` checks Italian and the fallback through `Tr.forced`. Also: art-private needs `aid-1.jpg` and
  `aid-2.jpg` (copies of "AID page-001/002.jpg") or the build draws placeholder aids.
- 2026-12-03: Help > About (v0.14.0; Mark: "about - publisher, designer, module history - original by, this one
  by..." and "button link to publisher website"): `About.java` replaces Vassal's AboutScreen (since v0.34.16 kept
  in build.py but hidden). Placed (since v0.34.16 by core's `vmcore.vassalfix`): the application menu's About on a Mac, the last Help item elsewhere.
  Sections: the game (Emanuele Santandrea, Vento Nuovo Games 2015, second edition 2021), credits from the Rules
  Manual, the module's history (Waterloo v1.0.0, 2015, by Filip Labarque with Vento Nuovo Games' permission, from
  its BITE_Info page; this one by Mark Benson, generated from source with Claude), rights (unofficial line). The
  Publisher's website button opens https://ventonuovo.net/ (checked 3 Dec 2026). Keys `about.*` in all 11 tables.
  `CheckI18n.about` checks the names, Italian, the URL, the picture, and saves `out/about-en.png`/`about-ja.png`.

- Pick sound softened (v0.12.1; Mark, 3 Dec 2026: "the click on block sounds is too harsh. soften it off"):
  `src/sounds.py` pick is now ~1 kHz (was 2.35 kHz), 3.5 ms onset, darker contact noise, peak 0.22 (was 0.45).
  place.wav and remove.wav unchanged.
- Wheel scrolling fixed (v0.12.1; Mark, 3 Dec 2026: "scroll wheel is not working for the map"): since v0.7.0 the map
  removes Vassal's wheel listeners and handed plain wheel events on to the viewport, where they were lost. `W200Map.pan`
  now moves the viewport itself (36 px a notch, as CCN UE; Shift across). Test: CheckRules `zoom()`, "wheel, <view>".
- **Game logs, indexed chat, where the chat sits** (v0.15.0; Mark, 3 Dec 2026: "add UE logfile an video functions.
  detach chat/battle notes"; the C&C UE standard, cc-ue-core docs/standards.md "Games logged one folder each", "Chat
  index and saved chat", "Where the chat sits"). In `java/src/vmcore`, a package with nothing of Waterloo in it, so
  that vassal-module-core can take it whole once Mark is happy with it in play (the core thread's ask, 3 Dec 2026):
  `GameLogs` (every game logged to `<logs folder>/W200-<French>Vs<Allies>-<yymmdd><NN>/` with `... chat.txt` beside
  it; written in the background a moment after each change, at once when the game closes; Preferences: Log every
  game, Logs folder), `ChatLog` and `LogSaver` (from cc-ue-core, unchanged), `ChatDock` (takes Vassal's chat out of
  the split pane above the map and hands it to `ChatPlace`, from cc-ue-core: below, right, left, own window, typing
  line; kept on this computer; buttons on the chat's heading and Preferences > Waterloo 200). Chat index
  `[t<Turn>.<phase 0-4>.<log step>]` (`Engine.position`). Default logs folder `Documents/Vassal Module Logs/Waterloo
  200` (`GameLogs.PARENT`; Mark chose it, 3 Dec 2026, for all his non-C&C modules; the core thread records it). The tests log under
  `out/logs` (`-Dvmcore.logs`). Tests: `CheckVmcore` (apart from the game's checks).
  "Battle notes": Waterloo has no such window; read as the chat (where the battle reports land).

- **Make a video of a game** (v0.17.0; Mark, 3 Dec 2026: "add UE ... video functions"; the C&C UE films: cc-ue-core
  docs/standards.md "Films at 1440p", "Battle film title card", "A film carries its module and version"). In
  `java/src/vmcore`: `FilmMaker` (menu item, log chooser, size and pace, the progress window, ffmpeg finder) starts
  `VlogFilm` in a Java process of its own (Vassal's own classpath plus the .vmod, `-Dvmcore.film=true`), which loads
  the module as Vassal does (its own temporary Vassal folders), opens the log, steps through it with Vassal's Step
  forward, draws the whole main map into the frame after each step with the step's chat lines in a strip, and hands
  the frames to `vmcore.film.FilmRun` (cc-ue-core's film running order, copied unchanged into `vmcore/film`: titles,
  the game, result, credits, subtitles, sound, mux). The film sees both armies (side Solitaire) in the player's view;
  the hand and the map buttons are not drawn in a film (`Hand`, `Buttons` check `vmcore.film`); GameLogs does not
  log a film's replay. The game's words: `Engine.filmWords` (title, sides, players and date from the log's name,
  result from the global property Result, credits, the move sound). **ffmpeg** comes from the player's computer:
  the path chosen (kept in java.util.prefs `w200/film`), `-Dvmcore.ffmpeg`, the PATH, then Homebrew, /usr/local and
  the usual places; Mark's Macs need `brew install ffmpeg` (the module says so when it is missing). Next steps if
  Mark wants them: animations of the moves, a highlights cut, a battlefield tour, music.
- 2026-12-03: translations stage 2, part B (v0.18.0): `Guide.next(bar)` (keys `guide.*`; `{m}` is "Waterloo 200 >"
  before a menu item or nothing on the bar, `{c}` the invitation to choose; replaces Bar's old string-replace hack),
  `Coach` (keys `coach.*`, `colour.*`), and the Waterloo 200 menu's own items (keys `menu.*`; the guide and coach name
  items with the same words). Side names go in as "({0})" or "strona {0}" where a language's article would change
  with the side (Italian, German, Polish). Strategic Values read "as many as your Strategic Value (4 British, 4
  Prussian)". Still English: Tutorial steps, Overlay, dialogs, Bot menu, vmcore (GameLogs' chat lines, ChatPlace
  labels via its Strings hook), chat log lines (parts C and D).
- 2026-12-03: translations stage 2, part C (v0.19.0): the Tutorial (`Guide.Step` holds
  an id; title and text are keys `tut.<id>.title` / `.text`, the window `tut.*`) and the Area mouse-over panel
  (`Overlay.describe` and `icon`, keys `area.*`; `area.icon` takes {0} side, {1} colour, {2} type so each language
  orders them). Shared log lines stay English: `Tr.en(key)` gives the English for the "Tutorial, step N" line.
  Keys built at run time (tut.<id>, area.<type>) are made outside `Tr.t(...)`, because build.py's key check reads
  only literal keys. Still English: dialogs, Bot menu, vmcore texts, chat log lines (part D); Help page (part E).
- 2026-12-03: translations stage 2, part D (v0.20.0): Engine's dialogs (keys `dlg.*`; side lists show `Tr.side`
  and the choice is matched by position, `Engine.sideNames`), optional rules (`opt.OR*`, `Engine.optionName`), private
  messages (`tell.*`), the situation and isolated reports (`report.*`, `impulse.*`, `phase.*`), and Bot.java's menu,
  bar choices and prompt (`bot.*`). Decided: the shared chat log (Ops.log lines, rule checks' reasons, results) stays
  English for every player, so one log reads the same for all and the tests and log tools keep working. Still English:
  the rule checks' reasons after "Not allowed", vmcore texts (GameLogs' chat lines, ChatPlace labels), Help page (part E).
- 2026-12-03: translations stage 2, part E (v0.21.0): the Help page in ten languages, `help/<lang>/index.html`
  (help/README.md). `HelpPage.install()` points the Browser Help File's starting page at the player's language at
  startup; each translation links to `../index.html` and the English lists them. `src/build.py` makes the help zip
  itself with folder entries (Vassal 3.8.0 does not create the folders; core's `V.help_zips` writes no folder entries:
  worth fixing in core) and says which translations have fewer or more sections than the English. When the English
  page changes, update the translations. Still English: rule checks' reasons, vmcore texts, the shared chat log.

- 2026-12-03: Mark's first game log checked (v0.21.0, "W200-MarkBVsMarkB-26120301", turn 1, his French vs the
  Allied bot; his comments: "Need more walkthrough game help - like how leaders are activate" and "The 'not allowed'
  stop at turn end seems impossible to clear"). Found and fixed (v0.22.0):
  **The .vlog lost most of the game.** VASSAL's `BasicLogger.LogCommand` constructor strips the subcommands of the
  command it wraps (`stripSubCommands`); VASSAL writes a log once, but `vmcore.LogSaver` writes after every step, so
  from the second write every earlier action kept only its first part (deployment, reveals, activations, battle
  losses gone; the log replayed a different game). `LogSaver.keepParts` notes each command's `seq` list (reflection)
  before the log is made and puts them back after, in `write` and `writeNow`. cc-ue-core's LogSaver has the same code
  (told the coordinator). Check: `CheckVmcore`, a two-part action kept after two writes.
  **The stop at the end of the Impulse** was right on the rules (Areas 54 and 58 held 5 French units each, Leaders and
  Artillery count as units, 3.0; Papelotte and La Haie Sainte 3 each, limit 2) but came after the Battles, when
  nothing may move. 6.2.2: "Units can overstack during movement, but not at the end." Now: the bar lists the Areas
  over the limit while moving (`Engine.overLimit`, keys `guide.overArea`/`guide.overstack`); the first Battle of an
  Impulse is the end of movement and checks stacking (`Engine.overstacked`, refused when enforced); `endImpulse`
  checks stacking only if no Battle was fought. Mark had eliminated Nogues, Domon and Huber by hand to get past it:
  with the rules enforced, `Rules.blockKey` now refuses a step lost/regained or an elimination by hand once deployed
  (3.5, 3.6; free play allows it). The elimination report names the Area left (`$OldZone$`), not "(Tracks)".
  Found on the way: `Rules.keyEvent` cleared `Engine.FIRED` when the rules code itself pressed a key on a block
  mid-action (a battle: shift-ctrl-F12 on a block), so the battle's own checks never refused it; it now puts the
  outer checks back. Checked and right: every Battle's OF, DF, FR, losses and hit allocation (6.2.3.1.4 to .8), the
  limit of 4 Tactical Leaders (6.2.1), engagements per leader. Not changed: Milhaud revealed, concealed and revealed
  again logs "is activated" twice (counted once). The "stacking counts cubes or dead blocks" report: not seen; the
  checks counted only blocks in Areas.

- 2026-12-04: Mark on v0.22.0: "The module is still letting me exceed the stacking limit and then challenging me
  later, causing the game to break", and "no undo when I accidentally activate (reveal) a block before moving it"
  (v0.23.0). Stacking: `movementChecks` now checks the destination's Stacking Limit for each move (1.3; 6.2.2 allows
  overstacking during movement, but the module moves a block in one step, so refusing the move only changes the order:
  move a unit out first); `judge` therefore shows No Entry on a full Area. The checks at the first Battle and at the end
  of the Impulse use `Engine.note` (logged, never refused), so a stack left by free play, a hand placement or an old
  save can never stop the game. Undo: `Bar.addUndo` offers "Undo the last action" (key `bar.undo`) whenever Vassal's
  own undo is enabled, enforced or free play; it runs the BasicLogger's undoAction (logged "UNDO:" for everyone).
  Vassal's undo was there all along on the toolbar; Mark did not find it. (Replaced in v0.35.0 by the core's Undo and Redo: see 2026-12-09.)

- 2026-12-04: Mark asked for the sources of the About page's module history. Checked: the Vassal library page
  (https://vassalengine.org/library/projects/Waterloo_200) lists owner "flupperdeflup", publisher VentoNuovo Games,
  2015, and names no one else and no permission; Filip Labarque's name comes only from the v1.0.0 module's info page,
  which he signed. That Info page (in Waterloo_v1.0.0.vmod) also says the module is presented with VentoNuovo's
  permission, so About now says so and attributes it to that page (v0.23.1; `CheckI18n` checks the wording). Do not
  credit "Brendan2628", the library's 2020 uploader: he only re-uploaded it. "flupperdeflup" is probably Labarque
  (inference only). The permission was Labarque's, not ours: a public release still needs VentoNuovo's OK.
  "Second edition, 2021" stands: the Rules Manual PDF's title is "Waterloo Rules Manual Final Second Edition", made 25 April 2021, (c) 2021 on every page.

- 2026-12-04 (v0.24.0): Mark asked for Reveal "as a prompt" when a block is moved or clicked, at a legal point and only
  while its benefit is unused. `Engine.canActivate(b)` decides (TL: own Tactical Action, before any non-TL unit of the
  side has moved, 1 MP left, no enemy, in LOC, under the SV count, 3.9.1, 6.2.1; Artillery: own Tactical Action
  before Combat, in an activated TL's range so it may move, 1 MP left, no enemy, above Pawn Level, 3.10.1, 6.2.2).
  `Bar.addReveals` offers a button for each selected block (Vassal's KeyBuffer; a moved block stays selected) in both
  modes; `Bar.reveal` runs `Ops.reveal` + `Engine.revealed` through `vet`, as the bots do. Strategic Leaders (only in
  Reorganization) and the Grande Batterie optional rule are not offered.

- 2026-12-04 (v0.24.0, same PR): the Resolve a Battle dialog lights its Area (`Moves.battleArea`, drawn in place of the
  picked block's places) and lists `Engine.revealable(area, side)` as "Reveal ... now" boxes (artillery boxes also
  commit it; `battleRevealing`). Revealed blocks in an Area (`W200Map.laidDown`) are drawn with `flat()` in the
  standing views, before the standing blocks of their stack, and are found there by a click; in the Flat view
  `Rules.draw` outlines them in Okabe-Ito yellow (240, 228, 66) on a dark keyline (Mark chose: flat in 3D, outline in
  Flat, colour-blind safe). Reorganize asks which TLs get the SV's steps (`Bar.reorganize`, `act("reorganize", f,
  "id,id")`; default `restorePlan`, most reduced first; the bots keep the default). Mark's questions answered: a Pass
  allows no Combat at all, even in Areas already contested (6.3). Area 54/41 polygons fixed at the road (top right of
  54), checked against Map.jpg.

- 2026-12-04 (v0.25.0): Mark asked for Battles both players can follow, with each side adjusting its own blocks. Rules:
  Showdown reveals all units in the Area (6.2.3.1.3). The loser, then the winner, applies losses, and the controlling
  player chooses within strongest-first and shielding (6.2.3.1.7). Then the defenders are concealed (6.2.3.1.10).
  - Code: `Battle.apply` is split into `showdown`, `losses(loser, hits)` and `finish`. `Battle.play(units, order)`
    checks a chosen hit order, and `Battle.choices` lists the distinct legal outcomes, the default first.
  - `Engine.battleStaged` (actions "showdown", "losses" [ids], "endBattle") keeps the step in the global property
    `BattleOn` ("Area|attacker|committed|FR|loser hits|winner hits|stage"). Stages are loser, winner and end.
    `Bar.actor` follows the stage.
  - The bar shows the step to the side whose turn it is, and Undo to the side that just took its hits while the
    other has not acted.
  - The bots take their hits at once (`botBattleSteps`, and `Bot.doStep` when `BattleOn` is set). Bot battles, and
    the tests' "battle" action, are still fought in one go.
  - The battle dialog (`battleRevealing`) uses the staged path.
  - "reset" (`Engine.resetImpulse`, shown while `canReset`) puts blocks back at their start Area from `Moved`,
    conceals activations and restores `Control` from `ControlStart` (saved at the start of each Impulse). It is
    allowed until the first Battle.

- 2026-12-04 (v0.26.0): `Moved` entries are now "id:start;spent", with the MP spent this Impulse (`Engine.spent()`).
  - `movementChecks(b, start, from, spentBefore, to, ...)` prices the move from where the block is now and checks
    spent plus cost against the allowance. The allowance's Movement Boosting is still judged at the start. A block
    that engaged (enemy in `from`, not its start) must stop (3.8). Back to the start clears its entry.
  - `judge`, `revealed` and `canActivate` use the spent MP.
  - Reset buttons: "Back to the start of this phase" (`reset(true)`: non-TL moves and ActivatedArt; Control from
    `ControlMove`, saved when the Movement Phase begins) and "Back to the start of this Impulse" (`reset(false)`),
    with Vassal's Undo for single actions.
  - Mark asked that French cubes never go on French-start Areas. Checked: his game of 4 Dec put French cubes only on
    Areas north of the red line or the Ohain stream (60, 45, 61, 46, 43, 29), which `areas.json` and the board
    both make British. 1.5.2 already drops the cube when an Area returns to its first owner. Rule 2.0 (rules summary)
    says Prussians and British take empty Areas from each other, so black cubes can appear on British Areas: asked
    Mark whether he wants that changed.

- 2026-12-04 (v0.27.0): `BattleOn` now has 9 fields. Field 8 is the Showdown summary (`Battle.summary()`, with
  newlines saved as ~). Field 9 is what the loser took, set when he takes his hits. The losses dialog
  (`Bar.takeHits`) shows the summary to both sides and the loser's losses to the winner only. Rule 6.2.3.1.7: the
  loser applies losses first, then the winner, so the loser never sees the winner's choice and the winner does see
  the loser's.

- 2026-12-04 (v0.28.0): Mark's game was stuck. Two Heart Level Leaders were activated, units moved and fought, and
  then the 6.2 check in `endImpulse` refused End the Impulse for good. Rule 6.2.1 is now checked by `heartCheck()`
  when the Movement Phase begins (first non-TL move or Artillery activation) and at the first Battle. `canActivate`
  and `revealed` stop a Heart Level Leader from taking the last free activation (`freeActivations`) when none
  above Heart Level is activated. In `endImpulse` the check is now a `note` (logged, never refused). This follows
  the stacking fix: never refuse at the end of the Impulse what nothing can put right. Mark (4 Dec): keep rule 2.0
  for Prussian and British control, because the rules take precedence over his suggestions.

- 2026-12-04 (v0.29.0): dialog text uses `Bar.wrapped(text, width)`, an HTML JLabel that reports its wrapped height.
  A JTextArea measured its height before its width was known, so the losses dialog cut off its buttons. `Bar.fit`
  scrolls a panel taller than 3/4 of the screen. `dlg.hits.ask1` is the 1-hit text. `battleLosses` and `battle`
  call `endBattle()` as soon as the stage is "end", at Mark's request. The "end" stage and the End the Battle button
  are kept only for saves made before v0.29.0.

- 2026-12-04 (v0.30.0): the bar's refresh key (`Bar.refresh`) now includes `undoable()` (whether Vassal's Undo is
  enabled) and the revealed state of each selected block. Mark reported that Undo wasn't offered after a selected
  Leader was revealed by accident. No headless test could reproduce the stale bar, because the tests rebuild the bar
  each time.

- 2026-12-04 (v0.31.0): `movementChecks` called `Game.inLoc(b, before, st)`, which uses `b.area()`, the
  destination, because the block has already moved. It now calls `Game.inLoc(b, start, before, st)`. Mark couldn't
  make his Pass move: replaying his log (W200-MarkBVsOpen-26120403) headlessly showed every French unit in its LOC.
  To replay a .vlog headlessly: `VassalTest.start(vmod)`, then `getGameState().loadGameInForeground(file)`, then
  call the private `BasicLogger.step()` until `isReplaying()` is false.

- 2026-12-08 (v0.34.16): synced core 04c3361 (PRs 10 and 11): core's isolated Vassal fix (`vmcore.vassalfix`, to be
  removed when Vassal has Mark's PRs 15381 and 15385; see core-rules "Vassal fixes"). `Engine.addTo` calls
  `VassalFix.install(About::open)`: it places Waterloo's own About page (Mac application menu, last Help item
  elsewhere) and sets the Mac Dock icon. `About.java` lost its own placement code. The About Screen is back in
  build.py (title "About Waterloo 200", splash.jpg), hidden by the fix, so a plain build still has an About and the
  Dock icon has its picture; `CheckI18n.about` now expects one About Screen.

- 2026-12-08 (v0.34.17): synced core c546033 (PR 12), from Mark's questions on v0.34.16: the Dock icon shows a
  landscape cover whole over a blurred copy (the cover had lost its W; the art was never corrupt, its stencil title is
  the publisher's), `DockName` renames the Player process on a Mac (untested on a Mac at sync time), and Mark's About
  standard: Vassal's small logo and "Vassal Engine <version>" at the bottom right of every About. `About.java` adds
  `VassalFix.vassalBadge` under its buttons.

- 2026-12-08 (v0.34.18): synced core be5303c (PR 14): `DockName` removed (tried on Mark's iMac: the Dock labels the
  Player "java" after its program file; a module can't change that). The Vassal fix logs "Vassal fix:" lines to the
  errorLog. sync-core.sh doesn't delete core files that core dropped: DockName.java was removed by hand.

- 2026-12-08 (v0.34.19, superseding v0.34.18, which was never delivered): synced core cf1b0b2 (PR 15): `DockName` is back
  as a self-restart (ported from cc-ue-core, tested on Mark's iMac), pref "Show the module's name in the Mac Dock".
  `VassalFix.install(About::open)` is now the first line of `Engine.addTo` and returns true when this Player is about
  to halt for the named copy; `removeFrom` returns at once when `addTo` stopped early.

- 2026-12-09 (v0.34.20): synced core 0e7be03: the Vassal fixes come from RiverWanderer-Vassal/vassal-base (v0.1.1,
  `java/src/vbase/`); `Engine.addTo` calls `vbase.vassalfix.VassalFix.install(About::open)`. build.sh fails unless each
  test run prints ALL OK (on a Mac the older Dock-name restart could cut headless tests short; cloud builds were not
  affected). Built in the cloud; not yet delivered to iCloud.

## Module
- **Data:** `data/areas.json` (115 Areas traced from the map: polygon, circle centre, terrain, Terrain Bonus,
  stacking, Victory Areas, Chemin Creux, start control, adjacency, setup icons) and `data/units.csv` (116 blocks:
  type, Corps, MP, language, strength and hit colour per edge, top-right-bottom-left). The build writes them into
  the module as `w200/areas.txt` and `w200/units.csv` for the rules code, with two block spots per Area.
- **Maps:** Main Map (the mapboard; one Zone per Area named "Area 52 (Château de Goumont)"; a Tracks zone with
  the Morale and Turn boxes); since v0.8.0 the Reserve Pools, the not-yet-deployed boxes, Prussian Eliminated and
  reminders are on the table beside the board on the same map (formerly a second map, "Pools and Losses"). Map quirks: no Areas 98 and 99, Area 117 exists, "104" printed twice
  (the Bois de Chantelet is `104B`).
- **Blocks:** traits outermost first: the rules trait (custom), Report Actions (reduce, restore, reveal, eliminate,
  to pool), Calculated Properties (LogName, Shown, Strength), Restricted (owning sides), Trigger (Ctrl+V to the
  mask's Ctrl+H), Send To (Eliminate: first free Morale box or Prussian Eliminated slot; Reserve Pool), Can Rotate
  (4 facings, Ctrl+R counter-clockwise, Ctrl+T back), Mask (owner French or Allies), Marker properties.
- **Rules code** (`java/src/waterloo200`): `Data` (areas and units), `Game` (state from pieces and global
  properties: control, LOC, Tactical Range, cheapest legal path), `Ops` (reveal, conceal, set step, eliminate,
  pool, place), `Battle` (OF, DF, FR, IL, hit allocation, Showdown and after), `Engine` (toolbar menu, Impulses,
  checks, deployment, reinforcements, Prussian arrivals, reorganization, victory), `RulesMover` (checks after each
  drag, on both maps; the Reserve Pool mask), `Rules` (the block trait; draws the outline), `View` (the per-player
  view Preferences: view, camera height, Area info, hints), `W200Map` + `Tilt` (the main map's Flat and Standing
  views), `LastMoved` (last-moved highlight in every view), `Overlay` (control cubes,
  contested rings and the Area mouse-over panel, `Overlay.describe(area)`), `Guide` (What next? from the game state,
  and the Tutorial: a scripted first turn played through `Engine.act`/`moveTo`; units are found at run time as
  deployment is random), `Bot` (the solitaire bots: plan per Impulse, one step a tick, `Bot.Planner`),
  `W200CommandEncoder`.
  State is in global properties (Turn, Initiative, ImpulseSide, Impulse, Phase, Passes, Control, ContestedStart,
  Activated, ActivatedArt, Moved, Battles, Options, Deployed, Prussians, Reorganized, Arriving, Result).
- **Toolbar:** the "Waterloo 200" menu (see `help/index.html`), Player Aids, Pools, Notes.

## Tests
- Charts are built at load and a failure only shows a dialog: `Check` counts the built Chart components
  (the v0.1.0 bug: `zoomStart` is a 1-based index, not a zoom factor).
- `Check`: 116 blocks by faction, start places, concealment, reduce and restore with their logs, elimination to
  the Morale track in order, the Reserve Pool; then `CheckRules` (with the custom code): deployment counts and
  places, fog of war per side, a Tactical Action with activations, an over-long move flagged, a Battle with exact
  OF/DF/FR/losses, elimination at minimum, the mandatory-battle check, Deactivation, two passes, Reorganization
  with Reinforcements, the turn marker, the turn 3 Prussian arrival and Sudden Death; the mouse-over text of
  several Areas; the Reserve Pool mask (drawn by hand, put back, reinforcements); the three views (`CheckRules.views`:
  round trip of map points, a click on the upper part of a standing block finds it, perspective vs isometric sizes,
  camera limits; `-Dw200.pictures=DIR` writes a picture of each view). Before that, `CheckRules.tutorial` plays the
  whole Tutorial from a new game (each step logged, none breaking a rule, What next? at four points), then starts
  a new game for the rest. The checks run on the Swing
  event thread (Vassal's piece index is updated there; off it, the tests were flaky).
- `CheckBot`: a whole bot-against-bot game in the enforced mode (no step refused, no error, the log written to
  `out/bot-game.log`), then the player's French against the Allied bot through the British switch to the attack and
  the bar while the bot plays. `W200_BOT_GAMES=n ./build.sh` plays n more games and prints who won.
- `CheckVmcore`: a game logged to its own folder under `out/logs`, the log a Vassal saved game, the chat saved
  beside it with each line's index, the log let go when the game closes; the chat in each of its five places; a
  short film of that log made by `VlogFilm` in its own process (skipped where ffmpeg is missing).
- `CheckDiscord`: the Discord status lines for each state and level, and one status sent through the transport to a
  stand-in Discord socket (handshake with the Vassal application id, then SET_ACTIVITY).
- Builds that pass: `ART_DIR=art-private ./build.sh`, the same without art (placeholders), and `--plain`.

- 2026-12-04 (v0.32.0): all fixes from Fable's review "Waterloo 200: game flow and UI review" (Claude Doc
  https://claude.ai/artifact/6MT4hGPWnzBxeWN3jgYqZx). Rulings and readings, told to Mark:
  - Losses (6.2.3.1.7): "strongest unit(s) must be reduced first", so hits can't be spread over equal white-dot
    units to absorb both. `Battle.play` refuses a hit on another unit while one has partial hits pending.
  - Strategic Action (6.1 A): at most 1 new engagement per Side, at most 1 Battle per Faction (`engagementLimit`,
    `battleLimit`).
  - Artillery in a Strategic Action (Mark, 4 Dec: "Yes, as one of the units moved"): it counts against the SV.
  - LOC (6.4.1 "friendly-controlled", 2.0 British and Prussians friendly): `Game.reach` crosses ally Areas.
  - A Leader's 1 MP reserve applies only when activating (`Engine.activating`: Tactical Action or Reorganization).
  New global properties: `CheminAsk` (area|committed while the British answer the Chemin Creux question),
  `CheminDone` (Areas where it was asked this Impulse) and `LastBy` (who made the last action, for Undo).
  `Ops.noUndoPast()` calls `BasicLogger.blockUndo(1)` after a Showdown or a random draw. Two catch-all zones
  ("Beside the board", "the board, outside the Areas") come last on the board, so Vassal never reports "offboard".

- 2026-12-04 (v0.32.1): Mark's log W200-MarkBVsOpen-26120405, replayed: Milhaud moved from Area 29 to 58 with all 3
  French activations used, and the 3.9.1 refusal named no one. `movementChecks` now refuses an unactivated Tactical
  Leader's move when he can't be activated. `check(rule, msg, mine)` logs msg but shows mine (with the name of the
  player's own concealed block) in the bar. Move logging: Vassal reports a move on one map with the Map's
  moveWithinFormat, and the core template's "$pieceName$ moves within $location$ *" named only the end Area.
  Core fixed the format in `src/vmod.py` (v0.32.2).
  `Bar.addReveals` keeps offering the last Leader clicked, and any Leader moved but not revealed.

- 2026-12-04 (v0.32.2): synced core e00f5fd (core PRs 6 and 7). The move report format and the Help zip with
  language folders are core's now: `W200Map`'s format override and `build.py`'s own Help zip step are gone.

- 2026-12-04 (v0.32.3): the map's Zoomer is `ZoomKeys` (a Zoomer that takes its three buttons off the map toolbar,
  at Mark's request); its translation keys in `data/i18n/keys.tsv` are `..ZoomKeys.`. Zoom levels and keys unchanged.

- 2026-12-04 (v0.33.0): Mark: the British bot is "abysmal... does it ever actually attack? 10:0". His log
  W200-MarkBVsOpen-26120405: the Allied bot made 4 attacks to his 25, passed 7 times, and lost 10 units to none (Sudden
  Death on turn 3). Causes in `Bot`: in defence only cavalry could attack (`cavOnly`), a Tactical Action needed a
  score of 6 and charged 5 a Leader, the British wanted +2, and nothing moved a unit one step from death. Changes:
  `Planner.swing` scores a battle by units eliminated and steps lost on each side (`Battle.allocate`, the winner's
  share by 6.2.3.1.6; a concealed block counts as average), own losses weighted more once 6 or more are gone; the
  British attack with every arm on their side of the line (an Area that started British, or a fight already on)
  or where the French are revealed, with cavalry only elsewhere; margin +1 on their side, +2 beyond; the line's loss
  from units leaving (`need`) is charged; Tactical Action threshold 4 and Leader cost 3 for all; `gain` sends a unit
  at minimum strength out of `danger`. Mark's next game (W200-OpenVsMarkB-26120401, he played the Allies): Uxbridge
  rode round the French and killed Napoleon, alone in Rossomme, in 3 Impulses. Legal: a Leader is a unit and takes
  control of an empty Area he enters (1.5); Uxbridge's Tactical Range is his Tactical Value (3.9.5.2) and English
  cavalry have 5 MP (3.7.1). The French bot had moved Napoleon's guard out because the garrison rule counted
  Napoleon as a unit. Now garrisons count Combat Units (`cus`); `guard` keeps a Combat Unit with each Strategic
  Leader (Napoleon, Wellington), adds guards by `shortfall` (enemy within 2 Areas, half within 4, plus 6 for a
  Leader and a battery, against the units and the Terrain Bonus there); Reinforcements are placed there first and
  not called while `hqThreatened`; targets within 2 Areas of the Strategic Leader score +8 (+20 in his Area).
  Measured with `test/BotLab.java` (a developer's tool, not in the build: `java ... BotLab <vmod> <games>`; 0 games
  runs the raid check alone; keep each run under 2 minutes, VassalTest's watchdog), 240 games each, French bot v
  Allied bot: Allies won 52% before, 70% after; British attacks 6.5 a game, now 8.8; units lost a game British 8.4
  to 6.9, French 6.7 to 8.5; British 10-0 collapses 30 in 209, now 1 in 240. `CheckBot` checks that the British
  attack in the bot game, and `guardNapoleon` replays the raid (Napoleon alone, two British cavalry next door).

- 2026-12-04 (v0.33.1): the bot section of the Help page translated to match v0.33.0 in all 10 languages.

- 2026-12-04 (v0.34.0): the Activation Phase comes before the Movement Phase (6.2: the phases are played in order;
  6.2.1, 6.2.2). Mark: "don't allow movement of units until leader activation is completed? have a specific button
  (or auto transition once the limit of leader activation is used). Also, clicking on a leader should initiate
  tactical action". New property `Moving` (true once the Movement Phase has begun; cleared by a new Impulse and a
  reset). In a Tactical Action, until then only Leaders move or are revealed: a unit's move or an Artillery reveal is
  refused in enforced mode ("the Activation Phase comes first") and starts the Movement Phase in free play and for
  the bots. The bar offers "Start the Movement Phase" (`act("startMovement")`) once a Leader is activated; the last
  activation the Strategic Value allows starts it by itself. The 3.9.1 heart-level check runs at that start. With no
  Impulse chosen, selecting one's own concealed Tactical Leader offers "Tactical Action: activate <Leader>", and
  revealing him (Ctrl+V) starts a Tactical Action with him activated (3.9.1: only a Tactical Action activates
  Tactical Leaders). A plain click or drag does not start one (a drag may be a mistake; Undo is on the bar).
  Also: the bot reveals a battery only when `Engine.canActivate` allows it (it could leave its Leader's Tactical
  Range on the way: 1 BotLab game in 15 was refused, on main too); BotLab prints the steps refused per game.

- 2026-12-04 (v0.34.1; v0.34.2 adds both to the players' CHANGELOG): the losses dialog shows the blocks taking the hits, drawn as they stand on the map
  (`Bar.blockIcon`, 72 px on their side's wood), each with what the selected outcome does to it (eliminated,
  loses a step, absorbs hits, no loss; border red, orange, blue or grey, with the words), updated as the choice
  changes. Mark: "display them (in their current state) in the selection window".

- 2026-12-04 (v0.34.3): Mark's game (log W200-MarkBVsOpen-26120407, played on v0.32.0): Drouot moved 56 to 55 to be
  activated with three Leaders activated, then Milhaud was revealed as the fourth (SV 4); heartCheck then refused each
  Battle, unnamed. Now `Engine.pendingLeaders` (moved, unrevealed TLs of the side) count as activations: the move of
  another TL and the reveal of another are refused with his name once activated + pending reach the SV, and the
  automatic Movement Phase waits while one is pending. Losses: `Bar.distinct` merges outcomes alike on the board (the
  same units reduced and eliminated, whoever absorbs the rest); one outcome alone is taken at once with a message
  window (Mark: "absorb a number of hits (such as makes no difference) ... and say so in the popup").

- 2026-12-04 (v0.34.4): Mark: "click on the leader (a second time) and get that activation prompt right there on the
  piece" and "allow a move to be taken back". `W200Map` notes a plain left press on a block already selected; on its
  release (not dragged, under 5 px) `Bar.pieceMenu` shows a popup by the piece with the bar's choices tagged for that
  block (`Choice.on`): Tactical Action with him, activate, reveal Artillery, take the move back. `Bar.addTakeBacks`
  offers "Take the move back" for a selected own block in `Engine.moved()`, until the Combat Phase or a Battle; it
  moves the block to its start Area (Engine treats a return to the start as no move). Not for a revealed TL/battery.

- 2026-12-04 (v0.34.5): Mark's crash at Reorganize (NullPointerException in `Bar.reorganize`): `Engine.restorable`
  took an eliminated TL lying on the Morale track (on the map, `area()` null). Now it needs an Area. Test: d'Erlon,
  reduced, put on the French Morale track, is not restorable (fails without the fix).

- 2026-12-04 (v0.34.6): Mark (playing the Allies v the French bot) thought the Allies went first. They don't (2.1, 4.0:
  the French start with the Disc and play the first Impulse); the French bot's first Impulse called Reinforcements
  (6.1 B) and placed none, since every icon is filled at the start (5.0), and both bots repeated it 3 times a game.
  `Bot.wantsReinforcements` now needs room for at least 2 pool units (`Planner.placeFor`). `Bot.move` skips an Area
  holding the other Allied faction (2.0; one BotLab game in 40 was refused). BotLab, 40 games: Allies won 33.

- 2026-12-05 (v0.34.7): Mark's game (Allies v French bot, turn 1 Reorganization): after the British drew
  Reinforcements he put one back in the pool by hand; `Arriving` still held it, so `Bar.actor()` stayed "Allies", the
  bar gave him nothing and the French bot never reorganized. `Engine.waitingArrivals()` (in `Arriving`, off the map,
  not in a pool) now decides; `act("doneArriving", side)` sends a side's waiting blocks back to the pool, offered on
  the bar ("Done placing Reinforcements ...", free play too) and used by `Bot.placeArrival` when none has a place.

- 2026-12-06 (v0.34.8): Mark: "a leader's activation can be taken back immediately, and not require restarting the
  entire impulse". `act("deactivate", id)` (`Engine.takeBackActivation`): conceals the Leader, removes him from
  `Activated`, clears `Moving`; allowed while `canTakeBackActivation` (Tactical, Impulse phase, no Battle, no
  ActivatedArt, no non-Leader of the side moved). `Bar.addTakeBackActivations` offers it on the piece (selected) and on
  the bar (last activated). A Leader who moved can then use "Take the move back".

- 2026-12-06 (v0.34.9): Mark: "block sounds needs to be a little softer and more tap of wood". `src/sounds.py`:
  each sound a wooden tap (overtones near a wooden bar's 1 : 2.76 : 5.4, rounder onset, darker and quieter contact
  noise), lower peaks (pick 0.16, place 0.42, remove 0.42; were 0.22, 0.8, 0.75). Same 44.1 kHz, 16-bit.
- 2026-12-06 (v0.34.9): Help > Report an issue or request (Mark: "no github account required is the requirement").
  `ReportForm.java`, modelled on Weimar XE's: categories (rules, moves, battle, bot, screen, install, other, request),
  sent as kind problem or request to the report service (https://dice.commandsandcolors.workers.dev, repo
  RiverWanderer-Vassal/fairplay-service, module id `Waterloo200`), which opens an issue on the public
  vassal-module-issues with labels "mod: Waterloo 200", "vendor: Vento Nuovo Games", "designer: Emanuele Santandrea".
  The service must list Waterloo200 (src/reports.js and wrangler.jsonc MODULES) and be deployed (`npm run deploy`,
  Mark's Cloudflare login); until then the service answers "unknown module" and the form saves the report in
  Documents/Vassal Module Logs/Waterloo 200/Reports and copies it to the clipboard. Email kept in preferences
  (waterloo200/report), never in the issue. Window in the player's language, the report in English.
- 2026-12-06 (v0.34.14): Mark: "check for outstanding issues from the review and fix". Every item of the game flow
  and UI review of 4 December (H1-H4, M1-M10, L1-L9) was run again on v0.34.9 with probes: all fixed already except
  four leftovers, fixed here. (1) `Engine.endTurn()` in the Reorganization Phase is refused (6.4) until
  `reorganizationDue()` is empty (French and British, and the Prussians once Blücher is on the map): the menu's End
  the Turn used to skip them. (2) `Engine.needsLeader()`: in a Tactical Action with no Leader above Heart activated
  the bar leaves out End the Impulse (always refused, 6.2) when another way on is offered, and the refusal names the
  open one (Make this Impulse a Pass, or Back to the start of this Impulse). (3) `endImpulse()` sets Phase back to
  Impulse when it was Combat. (4) `Engine.reinforcementHasPlace(side)` (a dry run of `arrivalChecks` over the pool)
  and `Bar.placeOk`: Strategic Action: Reinforcements asks first (`dlg.noPlace`) when no pool unit could be placed;
  the player may still play it. Tests: `CheckRules.leftovers()`. Left as it is on purpose: Ctrl+V by hand reveals
  your own blocks outside an activation with no refusal (needed for the optional rules played by hand; Undo exists).
  `tools/sync-core.sh --check` could not run in the cloud session (no access to the core repo there).
- 2026-12-06 (v0.34.14): four points seen while the testers' video was recorded (passed on by the coordinator), each
  confirmed in the code and fixed. (1) `Bar`: the refusal line is cleared whenever the game's state (`gameNow()`)
  differs from the state when it was shown (`refusedAt`); a forced refresh (after a bar button) never cleared it.
  `gameNow()` now also holds Moving, Initiative, Result and Control. (2) `Coach.tactical`: rules enforced, the
  activation text shows only while `Engine.inActivation()`; after the first Battle (or Phase Combat) with nothing due
  it lists the Battles that may be fought, or `coach.combat.none`. (3) `Engine.controlBack(block)`: global property
  `ControlBy` (Area:block pairs) records whose move holds each Area taken this Impulse; a block moved back to where it
  began gives its empty Areas back to their holder in `ControlStart` unless another block's move holds them. Reset
  with the Impulse and by the two resets. (4) `Intro`: the body is a `Scrollable` that tracks the view's width, its
  rows are HTML editor panes laid out by `Body.rows()`, no sideways scroll bar; the old labels had `width:520px`,
  which Swing draws at 1.3 times that, wider than the window. Tests: `controlBack()`, `welcomeWraps()` and two lines
  in `enforced()`.

- 2026-12-06: Mark asked for a short video introducing the module to testers, then "produce the video". Script and
  shot list: Claude Doc https://claude.ai/artifact/Jniz2sFgS2o2T77y1FeCvh. Video (4 min, 1080p, synthetic British
  voice, captions) recorded on v0.34.9, then again on v0.34.14 (Mark: say "eighteen-fifteen"; the form sends version and logs) in the cloud and saved to iCloud Waterloo200/Video; how it was made and how to
  remake it: `video/tester-guide/`. Reporting route: Help > Report an issue or request (no GitHub account); reports go
  to the public RiverWanderer-Vassal/vassal-module-issues, which lists Waterloo 200 since its PR #101.
  Seen while recording, not yet checked: a refused move's red "Not allowed" line stays on the bar after later actions;
  the bar's "What it means" text can lag the phase (Movement Phase text during a Battle and the bot's Impulse); the
  Welcome window scrolls sideways at 1920x1080 (text cut at the right edge); after "Take the move back" a control cube
  may stay on the Area the block passed through.

- 2026-12-06 (v0.34.11; v0.34.10 is the review thread's): reports carry the game's logs (Mark: "if they use the
  report-an-issue link it should include the full logs"). `ReportForm.logsFolder()` = the current log's folder, else the
  newest game folder under the logs folder; `zipLogs` zips its files but pictures (pass 2, if over the service's 5 MB:
  only .vlog/.txt/.md; else none, and the issue says so); uploaded as "Waterloo 200 game logs.zip" (PUT with the
  report's x-upload-token) before submit. The issue links it publicly; the form says so. Tick box to leave it out.
  Saved reports keep the zip beside them. Test: CheckI18n.report with a local stand-in service.

- 2026-12-06 (v0.34.13; v0.34.12 is the review thread's): test report on closing a game or after a crash (Mark: "one stop shop ... prompt to report
  to github when they close a game or the game crashes. Except games that end normally (close) with no actions taken
  ... a single github issue (test report)"; "a prompt - with opportunity to enter email address ... and any summary").
  Made core-ready at the core thread's request (it lifts them into every module): `vmcore.Reports` (seam
  `Reports.Host`, English defaults, transport, zip, save), `vmcore.ReportForm` (Help > Report, moved from
  waterloo200), `vmcore.TestReport` (2 s snapshot of GameLogs steps/log/where; asks on close when steps > 0 and not
  already reported; wraps the default uncaught-exception handler, asks once per game for an error with our classes in
  the trace; kind "test", title "[waterloo200] Test report: <log name>" so every player's copy joins one issue; fields
  summary, #comment lines from the chat files, game state, environment, trace; zip private). The game side is
  `waterloo200.W200Reports`. Per game, once one player sends, no one is asked again (Mark): TestReport.REPORTED
  (prefs reportedGames, last 200) and a `vmcoreTestReport\t<game>\t<who>\t<issue>` command to the others (logged while
  the game is open). No window under test (w200.test) or headless. The #comment bubble never had an email field.

- 2026-12-06 (v0.34.15): synced core a7eb976. vmcore Reports, ReportForm, TestReport, GameLogs, ChatLog, LogSaver and
  LogNames are now CORE files (change them through the core thread); test/CheckReports.java runs in every build;
  module.json has a "report" block (service id, vendor, designer; tools/register-reports.py).

- 2026-12-09 (v0.35.0): Undo and Redo follow the core's rules (Mark: "undo and redo follow the core rules established
  by ccue, including buttons ... those should apply universally"; core 777e2e0, vassal-base v0.2.0 `vbase.undo`,
  docs/core-rules.md "Undo and Redo"). `waterloo200.Steps`: wraps the BasicLogger's `logOutput` list once (a
  `Recorder`), so EVERY logged command is recorded into a `VassalSteps` whatever made it (bar, drag, piece menu, bot,
  the other player's step). Side of a step: from the other player if Vassal's server connection decoded it (a
  `VASSAL.chat.*` frame on the stack); the bot's side via `Steps.as(side, ...)` in `Bot`; otherwise `Steps.me()`
  (French/Allies; Solitaire with no bot = null, no limit; Solitaire with one bot = the side the bot does not play;
  observer = watching). Revealed: `Ops.noUndoPast()` (Showdown 6.2.3.1.3, `Ops.random` draws, a block drawn by hand
  from a Reserve Pool) flags the next logged step; `Engine.vet` forgets the flag when it refuses an action. Chat-only
  and pointer commands (nothing to take back) are not steps. Our reading, kept from Mark's 4 Dec ask: revealing your
  OWN block (activating a Leader) is not a reveal to the opponent's disadvantage, so it can be undone. The pair sits
  at the right of the bar's button row (`Bar.row`/`undoRedo`); the bar's buttons are `vbase.ui.ReadableButton`;
  keys via `UndoRedo.keys` (main window and windows it owns); Vassal's toolbar Undo claimed (`claimVassalUndo`).
  "Undo the last action" (`bar.undo`, all languages) is gone; the `ui.undo.*`/`ui.redo.*` English is in
  `data/i18n/ui/en.properties` for the translations thread. Reset the Impulse/phase are unchanged (forward actions,
  only before the first Battle, so never past a Showdown). Tests: `CheckRules.coreUndo` (button, hover, never
  logged, Redo, new step clears Redo, observer, other side's step, reveal, Vassal's undo, Solitaire);
  the tests' own `act()` results are never logged, so `CheckRules.unsent()` forgets their draws; `out/bar-undo.png`
  is a picture of the bar with the pair.

- 2026-12-09 (v0.35.1): Discord status through the shared `vbase.discord` (core f9f76ca, vassal-base v0.3.0; core-rules
  "Discord status"; asked by the multiplayer thread for Mark's "multiplayer support ... discord integration" for every
  module). `waterloo200.DiscordStatus` and `waterloo200.discord` are gone; `waterloo200.DiscordHost` gives name, asset
  `waterloo200`, prefs tab View.TAB, settingUp = not Deployed, bot, over = Phase Over, turn "Turn N (hh:mm to hh:mm)".
  Same preference key and levels, so settings carry over. The entries above about `DiscordStatus` describe the old
  copy. `CheckDiscord` now checks vbase.discord's lines and transport through DiscordHost.

- 2026-12-09 (v0.35.2): Fair Play draws (core 0c1ecb0, vassal-base v0.4.0 `vbase.fair`; core-rules "Fair Play dice";
  asked by the multiplayer thread for Mark's "multiplayer support (fairplay ...)"). `FairHost`: service module
  "Waterloo200" (in the service's MODULES), label "Waterloo, 18 June 1815", prefs tab View.TAB, `secure()` default (two
  or more people seated). Every game draw is `Ops.random(what, list)`: an action's first draw is one
  `FairPlay.roll(what, 1, n)`, its further draws come from `roll.more()`; `Engine.act` calls `Ops.newAction()` and
  `Ops.withRolls(c)` puts the roll's command first and its note in the log (dropped with a refused action). Each draw
  marks the step revealed for Undo. Not through Fair Play: the bot's own decisions (Bot.rng, Vassal's RNG; bot games
  are never secured) and a block drawn by hand from a Reserve Pool deck (Vassal's deck shuffle). `CheckFair` tests
  solo (nothing extra) and two people seated (roll first, note, travels as text).

- 2026-12-09 (v0.35.3): turn-based play (core 9661a96, vassal-base v0.5.0 `vbase.room`; core-rules "Turn-based play";
  the multiplayer thread for Mark). `RoomHost`: seats French and Allies, `awaiting()` = `Bar.actor()` (French before
  deployment; in Reorganization with no actor, the Initiative holder, who ends the turn; null when Phase is Over),
  turn = the Turn property, bot = any bot side. `DiscordHost.turnBased()` = `TurnBased.status()`. Steps now listens
  through `vbase.room.LogTap` (one tap on BasicLogger.logOutput for every user) and counts a command applied by the room
  (`TurnBased.execute` on the stack) as the other player's, like one from Vassal's server (`VASSAL.chat.*`).
  `test/CheckTurnBased.java` (core) checks the tap; room play needs a local service (TEST_PROPS, see core-rules).

- 2026-12-09 (v0.35.4): synced core c655bc7 (vassal-base v0.6.1). Steps uses `TurnBased.applying()` in place of the
  stack-frame check for room commands, and still records them as the other player's step. `vbase.hands` arrived with
  the sync and isn't used: Waterloo 200 has no card hands.

- 2026-12-09 (v0.35.5): synced core 6008707 (vassal-base v0.10.0). The Discord options ("Turn-based games…", "Sign in
  with Discord…") now come from vbase in Vassal's Tools menu. Waterloo 200 had no Discord menu items of its own, and its
  translations had no tb.* keys, so nothing needed removing. vbase.hands and vbase.sealed came with the sync and aren't
  used.
- 2026-12-09 (v0.35.6): synced core 26114d7: the art comes from the private art repo (art-vento-nuovo,
  waterloo-200/art) set in `module.json`. A build from it matches the art-private build file for file (same 2
  placeholders as before). No change in play.
- 2026-12-10 (v0.35.7): synced core 02df49f (base v0.12.0). Engine.addTo starts vbase.badge.PendingBadge with key
  "waterloo200" after the Vassal fix; removeFrom stops it. The sync also brings report-files.yml (test reports' log zips
  to the private branch test-reports: `git fetch origin test-reports`; needs Actions secrets RELAY_ADMIN_TOKEN and
  ISSUES_TOKEN, Mark's to set).
- 2026-12-12 (v0.35.8): synced core 4180739. "Reusing this module" (core-rules, Mark 2026-12-12) in README.md and
  module/LICENSE.txt: Vento Nuovo has no published fan terms (docs/copyright.md), so it says to ask them; the code is
  LGPL 2.1 (LICENSE.txt's old "personal, non-commercial" line for the code replaced to match).
- 2026-12-13 (v0.35.9): synced core b8e0ae8 (vassal-base v0.14.0). Fair Play needs Discord sign-in (Mark, 13 Dec);
  vbase rolls locally and logs "not secured" when not signed in, offers the sign-in window, and reports bans in chat.
  No module code changed.
- 2026-12-13 (v0.35.10): synced core 5bf8feb (vassal-base v0.15.0, vbase.about). The standard About
  (GameAbout.java, replaces About.java): images/about.png is the box art with a version band (src/build.py); notice
  with no policy line (Vento Nuovo has none); Find a copy = its shop page; Credits = Tr about.game/credits/history;
  Privacy features: secure dice, reports, test reports, turn-based, Discord status. Help > Rules: the rule books are
  links to the publisher's own copies (data/rulebooks.csv url column; https://ventonuovo.net/download-waterloo has EN,
  IT, FR, ES); rules-en.pdf is no longer carried; aid-en.pdf still is. That download page also has a FAQ
  (https://ventonuovo.net/w200_faq.doc), not yet checked against our rulings. No Start Screen in Waterloo 200.
- 2026-12-20 (v0.35.11): synced core 296c247 (PRs 58, 61): every PieceSlot has its own gpid (the Markers window's
  control cubes now take x.slot_gpid()); refused test-report zips are kept and said in "Report sent".
- 2026-12-22 (v0.35.12): synced core 22c974d (base v0.22.0): Tools > Anyone up for a game? (vbase.room AskForGame)
  appears by itself; RoomHost.text gives its ask.* words from data/i18n/ui room.ask.* (all 11 languages; other room
  words stay English); Privacy date 22 December 2026. Asking is switched off until the dice service 0.6.39 is deployed.

## Open items
- Mark: play-test in Vassal (the rules checks and the Battle log especially) and say what to change.
- Not automated, played by hand: optional rules 1.0, 3.0, 4.0, 5.0, 7.0; who chooses which Tactical Leaders to
  restore (the code restores the most reduced first); placing hits by player choice (the code places them by the
  strongest-first rule; correct by hand with Ctrl+R/Ctrl+T).
- Permission from Vento Nuovo before any public release.
