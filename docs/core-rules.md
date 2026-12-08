# Core rules for every module

CORE FILE (from the core repo, kept up to date by `tools/sync-core.sh`: change it in core, not here).
These hold for every game. The game's own notes are in `CLAUDE.md`; the project memory holds the same
rules with their reasons.

## Building
- **The module is generated.** Change `src/build.py` / `src/layout.py` and rebuild; never hand-edit
  `buildFile.xml` or edit the .vmod in the Vassal editor except to learn an encoding.
- **Every build runs the tests:** `./build.sh` must end `BUILD OK` with `ALL OK` from `Check`. Add a check
  to `test/Check.java` for every key command or behaviour you add. Look at `out/snapshot.png` after layout changes.
- **Vassal version:** `vassalVersion` in `module.json` is the oldest version players may use (3.8.0). Custom
  code compiles against exactly that version, so it can't use anything newer; the tests run on it and on the
  current release (3.8.4, `WANT` in `tools/vassal-lib.sh`: raise it when a new 3.8.x comes out).
- **Custom code:** standard Java (`java.*`, `javax.*`) and Vassal's public API only, never `sun.*`,
  `jdk.internal.*` or `com.sun.*` (Vassal runs modules on its own bundled Java); nothing Vassal marks
  deprecated (players would see "Obsolete Custom Code"). `build.sh` checks both. The module must still load
  and play by hand without the custom code (`./build.sh --plain`).
- **Headless tests:** run game setup on the EDT (off it, setup can deadlock with the chat log); a modal dialog
  hangs a headless run, so `Check` turns off the log-file prompts and has a 2-minute watchdog. Give a piece the
  `Properties.SNAPSHOT` before a key press (as `Check.key` does), or Report Actions can't name it.
- **Tests never touch the player's Vassal folder:** the test JVM gets `-DVASSAL.conf`/`-DVASSAL.cache` under
  `out/vassal/` (`VassalTest` falls back to a temp folder), since the tests change prefs such as the log-file prompts.
- **Help pages:** Vassal's Help menu reads a zip at `help/<title, spaces as _>`, not loose files; `vmod.pack()`
  makes it from `help/`, and `VassalTest` checks each Help page opens.

## What players see
- **Logs are essential.** Every game action reports in the chat log (a Report Action, `seq.report`), so a
  .vlog is a full record of the game that can be replayed and analysed. `Check.logged` tests it; a new
  command without a report line is not finished.
  Moves by hand count too: Vassal reports every move on the same map with the map's `moveWithinFormat`, so
  core's maps say "moves from <place> to <place>" and leave out a shuffle within one place
  (`onlyReportChangedLocation`); `VassalTest` checks every map, and `move(piece, point)` returns the line.
- **No grid coordinates in player text** (chat reports, captions, help, notes): name places descriptively
  ("the left-flank redoubt", "Eliminated box"). `$location$` is for debugging only. When talking to Mark,
  name a square by its letter-number coordinate (e.g. C8), never an internal col,row pair.
- **Wrap, never truncate.** Text in windows, labels, tooltips and charts wraps or the box grows; never cut
  it off with "…" or clip it.
- **"Vassal"**, not "VASSAL", in all prose. Code identifiers (`VASSAL.build...`, `VASSAL_LIB`) stay as they are.
- **The game's own spellings and terms** in on-screen text.
- **Originals always available.** When the module carries a translated asset (rule book, player aid, help
  page, chart), it also offers the original-language version, through a standard option: the Help menu
  lists every version it carries, each labelled with its language, the player's language first. A
  translation never hides or replaces anything in the original.
- **No loss of quality** in any image or sound without Mark's OK: no lossy re-saves, no resizing of source
  art in packaging. Any change players would notice is a red flag: ask first.

## Reporting problems and test reports (Mark, 2026-12-06)
- **No GitHub account needed, ever.** Every module has **Help > Report an issue or request**, and every report
  goes through the report service (fairplay-service `POST /reports`, then `/reports/{id}/submit`), which opens
  the issue on the public `RiverWanderer-Vassal/vassal-module-issues`. The module carries no secret. A GitHub
  form may be offered as a second route, never the only one.
- **Test reports, one stop.** When a player closes a game, or the module or Vassal crashes, the module asks
  whether to send a test report. Not when a game is closed with no actions taken. The prompt has a box for a
  summary or further comments on the play test and an optional email; if the player confirms, it sends at
  once, with nothing more to do. Testers never quote versions or attach logs by hand.
- **Once per game** (Mark, 2026-12-06: "once one player reports, stop prompting (per game)"). When any player
  sends the game's test report, no one is asked again for that game: the sender's module puts a logged line in
  the game (so every client, and a reopened save or log, knows it went) and keeps a record of games sent on
  the computer. The report's title carries the game's log name, so copies from other players join one issue.
- **One issue holds everything logged:** the full game log (`.vlog` and chat, from the game's log folder, as a
  zip), module, Vassal, Java and computer versions, turn and phase, the crash trace if any, every `#comment`
  line, and the player's summary. Kind `test` on the service (labels `mod: <module>`, `test-report`, `via-relay`).
- **The email** is remembered on the computer, sent to the service privately and never put in the issue. The
  in-game `#comment` bubble has no email field.
- **When it can't be sent,** the report is saved beside the game's logs (`Reports/`) and the player is told
  where. The tests switch sending off (`-D<package>.reportRelay=off`) and never show a modal prompt.
- **The code is core's** (`java/src/vmcore`: `Reports`, `ReportForm`, `TestReport`, with `GameLogs`); the game
  supplies only a `vmcore.Reports.Host` (the template's `GameReports`: id, names, where the game stands,
  categories, texts in the player's language) and installs it in its `addTo`, after `GameLogs`. Its `build.py`
  packs the code with `vmod.custom_code(OUT, WORK, PKG)`. `test/CheckReports.java` checks it in every build.
- **A new module is registered with the service** before its first delivery: one `MODULES` line in
  fairplay-service `src/reports.js` (id = the module's `reportId` in `module.json`), its labels in
  vassal-module-issues `labels.yml` and `categories.yml`. `new-module.sh` prints both. Mark deploys the service.

## Vassal fixes (custom code standing in for Vassal, to be removed)
Where Vassal itself falls short of a standard and Mark has proposed the fix to Vassal, core carries the same
behaviour as module code until a Vassal release has it. Each fix lives in `java/src/vmcore/vassalfix/`, isolated
and marked `VASSAL FIX, TO BE REMOVED`, with the Vassal pull request it stands in for; nothing else uses it.
- **About and the Mac Dock icon** (Mark, 2026-12-08: "include this custom fix to vassal About... standards and mac
  desktop icons in our vassal module design as an isolated custom code fix- to be removed if vassal ever implements
  it in core"). From Mark's Vassal PRs [15381](https://github.com/vassalengine/vassal/pull/15381) (About screen
  rationalisation) and [15385](https://github.com/vassalengine/vassal/pull/15385) (the module's icon in the Dock):
  - **One About for the module, where the system puts it:** on a Mac the application menu's About opens the
    module's About (not Vassal's); on Windows and Linux "About <module>" is the last item of Help. The About
    Screen's own Help item is hidden, so there is never a second About for the module; the module's About shows
    Vassal's version, so the Player needs no About Vassal of its own.
  - **The About box follows the system:** the module's About picture (scaled down only if over 640 x 480, for the
    box alone) above its name in bold and the lines: version, Additional module info, extensions. Mac: a panel with
    no title or buttons, closed by its close button, Esc or Cmd-W. Windows: modal, OK. Linux: modeless, Close.
    Choosing About again brings an open one to the front.
  - **Vassal's badge at the bottom right of every About window** (Mark, 2026-12-08: "the about standard should
    include a small Vassal icon and the small text Vassal Engine (version) in the bottom right of the about
    window"): Vassal's logo at 16 px and "Vassal Engine 3.8.4" in small text; a click opens that release's page on
    GitHub. A game with its own About page adds `VassalFix.vassalBadge(colour)` at its bottom right. This one is
    Mark's own standard, not in his Vassal PRs.
  - **The module's own icon in the Mac Dock:** its About picture on a rounded tile (Apple's grid) with Vassal's
    badge. A nearly square picture fills the tile; any other is shown whole over a blurred copy of itself, so a
    box cover's title is never cut. A module with no About picture, or only a copy of Vassal's splash, gets a tile
    of game pieces in a colour of its own (the same every time).
  - **The module's name, not "java", in the Mac Dock** (Mark, 2026-12-08: "self-launching modules might be the answer
    here, as it seems that the Vassal Module Manager - as it stands - is what is obstructing resolution"). The Dock
    labels a Player by its program file, java, whatever `-Xdock:name` says (checked on Mark's iMac). So the Player
    restarts itself once, as the module loads, through a link named after the module
    (`~/Library/Application Support/Vassal Modules/dock/<name>/<name>`, to the same java, same arguments, plus
    `-Dvmcore.dockNamed=1`), and halts once the copy is up (`DockName`, from cc-ue-core's). Costs a few seconds at
    opening, and the Module Manager no longer knows the module is open. Skipped off a Mac, headless, on Mark's own
    Vassal build (it names the Dock itself), when turned off in Preferences > General ("Show the module's name in the
    Mac Dock"), and after a failed copy (a `failed` file beside the link, with `console.log`). Every step logs a
    "Vassal fix:" line to Vassal's errorLog.
- **How a game uses it:** keep the About Screen in the buildFile (`V.documentation(x, about_image=...)`), so the
  module still has an About without the custom code (`./build.sh --plain`), and call it **first** in the game's `addTo`:
  `if (vmcore.vassalfix.VassalFix.install(null)) return;` (the standard About box), or `install(MyAbout::open)`
  for a game that draws its own About page (it still gets the placement and the Dock). When it returns true the
  Player is about to halt for the Dock name's restart, so nothing else may be set up (no logs, no reports). `test/CheckVassalFix.java`
  (run by `VassalTest`) checks it in every build and fails until the game calls it.
- **To remove** (when Vassal has both PRs and `vassalVersion` is at least that release): delete
  `java/src/vmcore/vassalfix/`, `test/CheckVassalFix.java` and its line in `VassalTest`, their lines in
  `core-files.txt`, this section, and the `VassalFix.install` line in each game's `addTo`. Check the open PRs
  when raising `WANT` in `tools/vassal-lib.sh`.

## Art and files
- **Assets are saved twice:** in the repo (`assets/`, or `ART_DIR` for art that may not be committed) and in
  the delivery folder (`tools/deliver.sh` copies `assets/`). Never leave a made or fixed asset only in `out/`.
- Commit only art you may share. Publisher scans stay out of git (`ART_DIR`).
- **Delivery:** `tools/deliver.sh` puts the build in the delivery folder (`deliverDir` in `module.json`) under
  the same file name every time, with one stub `<Name>-v<version>.txt` beside it (version, checksum, a
  `Previous:` line); the old stub goes when the new one arrives (one in, one out).
- **Never overwrite an open .vmod.** `deliver.sh` refuses if the file is open; ask Mark to close it in Vassal.
- **Game logs folder:** a module that saves game logs automatically writes them to
  `Documents/Vassal Module Logs/<game>/`, one folder per game holding its `.vlog` and `<name> chat.txt`
  (Mark, 2026-12-03; C&C modules keep their own folder). The tests point it under `out/`, never Mark's
  real Documents folder.
- **Dropbox is only for files shared externally** (the release copy players download). Development builds,
  source bundles and work files never go there; a release copy goes to Dropbox only when Mark asks.
- Delete work files you made on Mark's machine once they are no longer needed.

## Workflow
- A branch and pull request per change, test results in the description; a release PR carries
  `Release: vX.Y.Z`. Give links to PRs, issues and branches whenever you mention them.
- Bump the version and add a `module/CHANGELOG.txt` line with every build that is delivered.
- Don't distribute the module publicly until `docs/copyright.md` says it may be.
