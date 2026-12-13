# Waterloo 200: rights and release checklist

| Item | Answer |
|---|---|
| Game, designer, publisher, year | Waterloo 200, Emanuele Santandrea, Vento Nuovo Games, 2015 (Rules Manual second edition, 2021) |
| In print? | Sold by the publisher: https://ventonuovo.ventonuovo.net (Napoleonic Wars) |
| Publisher's Vassal policy (link) | None published: no Vento Nuovo fan, Vassal or electronic-module terms found (web search, 2026-12-02 and 2026-12-12), so "Reusing this module" says to ask Vento Nuovo Games. The art comes from a Waterloo v1.0.0 Vassal module (Vassal 3.2.13, 2015) whose description reads "VentoNuovo Games" and whose info page was written by Filip Labarque, credited in the rules for game development. |
| Permission for a public module (who, when, link to the email) | None yet. Private use only until Mark has it. |
| Art used, and its source | Mapboard (Map.jpg), block stickers, Initiative Disc faces, Turn marker and the two player aid pages, all from the v1.0.0 module, unchanged. Kept out of git (`ART_DIR`, default `art-private/`); originals in the project's files at `waterloo200/art-original/`. |
| Rules PDF in the module? (only with permission) | No rule book since v0.35.10 (core-rules "About, Start Screen and Privacy", Mark 13 Dec 2026): Help > Rules opens the publisher's own copies on its download page https://ventonuovo.net/download-waterloo (English, Italian, French, Spanish). The Player Aid PDF is still carried (player aids may stay). |
| Sounds, fonts, icons: sources and licences | No sounds. Block backs, control cubes, the Pools board and toolbar icons are drawn by `src/art.py` (DejaVu Sans for lettering). |

## Before a public release
- [ ] Permission in hand (or the publisher's published policy covers it), quoted above
- [ ] `module/LICENSE.txt` and `module/CREDITS.txt` complete; "unofficial, not endorsed by" line present
- [ ] No rules PDF or scans shipped without permission
- [ ] `./build.sh` passes; played by hand in Vassal 3.8.0 and the newest 3.8.x, including online
- [ ] Game Library page text from `module/DESCRIPTION.md`
