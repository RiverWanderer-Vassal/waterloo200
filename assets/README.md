# assets/

Art the build uses in place of its placeholders: a file here with the same name as a picture in
`src/layout.py` (`board.jpg`, `about.png`, the counter images, the toolbar icons) is used as it is.

Only commit art you own or may share. Publisher scans and other art you may not commit stay outside git:
put them in `art-private/` (ignored) or anywhere else, and build with `ART_DIR=/that/folder ./build.sh`.
ART_DIR wins over assets/.

`sounds/`: the wooden-piece sounds, made by `src/sounds.py` (no recordings); the build puts them in the module.
