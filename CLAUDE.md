# Waterloo 200 Vassal module: notes for Claude

Generated-from-source Vassal module, made from the core template. Read first:
- `docs/core-rules.md`: the rules for every module (building, logs, player text, art, delivery, workflow).
  A core file: to change a rule, change it in the core repo and sync.
- `README.md`: layout, build and tests. `docs/handover.md`: current state and decisions (keep it up to date
  at the end of each piece of work). `docs/copyright.md`: rights.

## Core files and game files
Files listed in `core-files.txt` come from the core repo (`core` in `module.json`); `.core-version` says
which core commit they match. Don't edit them here: change them in core (the core thread), then run
`tools/sync-core.sh` in this repo, rebuild, and open a pull request. Everything else is this game's.
`tools/sync-core.sh --check` says whether this repo is behind core; run it at the start of a thread.

## This game
- Rules source: Waterloo 200 Rules Manual, second edition (Vento Nuovo, 2021), and the two player aid pages. No
  errata found; the publisher posts a FAQ (https://ventonuovo.net/w200_faq.doc, found 2026-12-13, not yet reviewed). Cite the rule number in every "Rules check" line and code comment.
- Enforcement: check, warn and log, never block (Mark, 2026-12-02).
- Publisher art: `./build.sh` fetches it from the private repo RiverWanderer-Vassal/art-vento-nuovo
  (`waterloo-200/art`, `"art"` in module.json); `ART_DIR` or `art-private/` win when present. Without it, placeholders.
- Areas are named for players as "Area N (Place)"; the internal id of the Bois de Chantelet is `104B`.
- The tests drive the rules code through `Engine.act(action, args...)` and `Engine.moveTo(piece, areaId)` by
  reflection; keep those two entry points.
- Rulings and readings so far: see `docs/handover.md`.
