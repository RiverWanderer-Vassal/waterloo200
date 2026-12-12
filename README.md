# Waterloo 200: Vassal module

A [Vassal](https://vassalengine.org) module for **Waterloo 200**, generated from source: the art, the
layout and the module itself are built by scripts, so a change is an edit and a rebuild, and every build is
tested headlessly against real Vassal.

Waterloo 200 (Vento Nuovo Games, 2015; second-edition rules 2021), with the rules built in: random deployment,
Impulses and turns, movement and Line of Communication checks, a Battle calculator, Reorganization,
Reinforcements, the Prussian arrivals, Area control and victory. The publisher art comes from the private art repo
named in `module.json` (or `ART_DIR` / `art-private/`); without it the build draws placeholders. See `docs/handover.md`.

## Build
    ./build.sh               # compile custom code against Vassal 3.8.0, write dist/<Name>_v<version>.vmod,
                             # run the checks and the tests on 3.8.0 and 3.8.4
    ./build.sh --no-tests    # build only
    ./build.sh --plain       # without the custom code: a plain Vassal module
    tools/deliver.sh         # copy the build to the delivery folder: same file name, one version stub
    tools/sync-core.sh       # bring the core files up to date with the core repo (--check: only report)

Needs python3 with Pillow (`pip install pillow`), a JDK 17 or later, and Vassal 3.8.x. `tools/vassal-lib.sh`
finds Vassal (`$VASSAL_LIB`, then `~/vassal/VASSAL-3.8.*` if 3.8.4 or newer, then a Vassal app in /Applications on a Mac) or
downloads the Linux build of 3.8.4 (the current release) into `~/vassal`. On Linux the tests run under `xvfb-run`.

## Layout
| Path | What it is |
|---|---|
| `module.json` | name, short name, Java package, version, description, `VassalVersion`, player sides, `deliverDir`, `core` (the core repo) |
| `core-files.txt`, `.core-version` | which files belong to the core repo, and which core commit they match |
| `src/layout.py` | sizes, positions and names shared by the art and the module |
| `src/build.py` | **the module**: pieces, maps, zones, toolbar; writes `buildFile.xml`, `moduledata` and the .vmod |
| `src/vmod.py` | helpers for the buildFile's components (maps, boards, grids, dice, turn tracker...) and packing |
| `src/seq.py` | Vassal's SequenceEncoder and trait encodings in Python (Marker, Layer, Send To Location, Report Action, Trigger, Can Rotate, Non-Rectangular, Calculated Property) |
| `src/art.py` | placeholder art; real art from `assets/` or `$ART_DIR` replaces it file by file |
| `assets/` | art you may commit (see `assets/README.md`) |
| `help/index.html` | the in-module "How to use this module" page |
| `java/src/waterloo200/` | the rules code (`Engine`, `Battle`, `Game`, `Ops`, `Data`, `RulesMover`, `Rules`, `Overlay`), compiled for Java 11 and packed into the .vmod |
| `data/` | `areas.json` (the 115 Areas) and `units.csv` (the 116 blocks) |
| `test/Check.java`, `test/CheckRules.java` | the game's headless checks: pieces by their key commands, then a game played through the rules code; each action's log line is checked |
| `test/VassalTest.java` | (core) loads the .vmod as Vassal does, starts a game; helpers for `Check` |
| `tools/` | `vassal-lib.sh`, `jdk-check.sh` (no JDK internals), `deprecation-check.sh` (no deprecated Vassal API), `deliver.sh` (delivery with a version stub) |
| `module/` | `LICENSE.txt`, `CREDITS.txt`, `CHANGELOG.txt` (all shipped in the .vmod), `DESCRIPTION.md` |
| `docs/` | `core-rules.md` (core: rules for every module), `handover.md` (state and decisions), `copyright.md` (permission and release checklist) |
| `.github/` | build-and-test workflow, release tagging on merge, PR template |

## Core and modules
This template is also the **core repo** (`RiverWanderer-Vassal/vassal-module-core`). Each game is its own
repo, made with `new-module.sh`. The files in `core-files.txt` (build script, tools, `seq.py`, `vmod.py`,
`VassalTest.java`, `docs/core-rules.md`, workflows) belong to core: change them in core, then run
`tools/sync-core.sh` in each module repo, rebuild, and open a pull request. Everything else belongs to the
game. The sync refuses to overwrite a core file that was edited in the module: move that change to core.

`out/` (work files, `out/snapshot.png` of the test game) and `dist/` (the .vmod) are not in git.

## First steps for a new game
1. Fill in `module.json` (`deliverDir` defaults to iCloud Drive/Claude Vassal Development/<SHORT>; never Dropbox), `module/LICENSE.txt`, `module/CREDITS.txt` and `docs/copyright.md` (who owns the
   game, and whether you may publish a module).
2. Put the real map and counter art in `assets/` (or `ART_DIR`) and set the sizes in `src/layout.py`.
3. Replace the example pieces in `src/build.py` with the game's, and the example checks in `test/Check.java`.
   Keep a Report Action on every command (logs are essential), wording places descriptively, never by grid square.
   For a trait `seq.py` doesn't have yet: make it in the Vassal editor, save, and copy its encoding from the
   saved `buildFile.xml` into a new helper.
4. Delete `java/` if the module needs no custom code.
5. `./build.sh`, then open `dist/*.vmod` in Vassal and play it; `tools/deliver.sh` when it's ready for Mark.

## Delivery and releases
Development builds: bump `version`, add a `module/CHANGELOG.txt` line, `./build.sh`, `tools/deliver.sh`. The
delivery folder keeps one `<Name>.vmod` (replaced in place, never while it is open in Vassal) and one stub
`<Name>-v<version>.txt` with the checksum and a `Previous:` line; it also gets a copy of `assets/`.

Releases: as above, then merge a pull request whose
description has a line `Release: vX.Y.Z`: the `release-tag` workflow tags the merge and makes a GitHub Release.

## Licence
The source code in this repository is under the GNU Lesser General Public License 2.1 (`LICENSE`), like
RiverWanderer-Vassal/vassal-base (Mark, 2026-12-10). The publisher's art, rule books and texts are not part of it:
they are not in this repository, are fetched from a private art repository at build time, and stay under their
owners' terms (see `module/LICENSE.txt` and `docs/copyright.md`).

## Reusing this module
Thinking of reusing material from this module? Vento Nuovo Games' content in it (the art, map, blocks, the game's
names and the rules text) belongs to Vento Nuovo Games, which has published no fan or electronic-module terms that we
could find. Ask Vento Nuovo Games (ventonuovo.net) before reusing any of it. This module's code is under the licence
set out in LICENSE (GNU Lesser General Public License 2.1).
