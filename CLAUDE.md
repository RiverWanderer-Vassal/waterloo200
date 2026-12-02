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
- <rules, rulings and conventions that apply only to this game: with dates and sources>
