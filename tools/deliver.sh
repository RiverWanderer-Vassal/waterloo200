#!/bin/bash
# CORE FILE: comes from the core repo via tools/sync-core.sh. Change it in core, not in a module repo.
# Delivers the built .vmod to the delivery folder, one in, one out:
#   <deliver dir>/<Name>.vmod            the module, same file name every time (replaced in place)
#   <deliver dir>/<Name>-v<version>.txt  the stub: version, date, checksum and the Previous version
# The old stub is removed when the new one is written, so the folder always holds one module and one stub.
# Refuses to replace a .vmod that Vassal (or anything else) has open: close it first.
# Also copies assets/ into <deliver dir>/assets/, so every asset is saved twice (repo and delivery folder).
#
# Usage: tools/deliver.sh [deliver dir]
#   default: $DELIVER_DIR, else "deliverDir" in module.json
# Never point this at Dropbox for development builds: Dropbox is only for files shared externally.
set -euo pipefail
cd "$(dirname "$0")/.."
read -r NAME VERSION CFGDIR < <(python3 -c "import json; c=json.load(open('module.json')); print(c['name'].replace(' ',''), c['version'], c.get('deliverDir') or '-')")
DIR=${1:-${DELIVER_DIR:-$CFGDIR}}
[ "$DIR" != "-" ] && [ -n "$DIR" ] || { echo "no delivery folder: pass one, set DELIVER_DIR, or set deliverDir in module.json"; exit 2; }
DIR=${DIR/#\~/$HOME}
case "$DIR" in *[Dd]ropbox*) [ "${ALLOW_DROPBOX:-0}" = 1 ] || { echo "refusing to deliver into Dropbox (external sharing only). ALLOW_DROPBOX=1 to override, only when asked."; exit 2; };; esac
SRC="dist/${NAME}_v${VERSION}.vmod"
[ -f "$SRC" ] || { echo "no $SRC: run ./build.sh first"; exit 1; }
mkdir -p "$DIR"
DEST="$DIR/$NAME.vmod"

if [ -f "$DEST" ] && command -v lsof >/dev/null && lsof "$DEST" >/dev/null 2>&1; then
  echo "NOT DELIVERED: $DEST is open (in Vassal?). Close it and run this again."; exit 1
fi

OLD=$(ls "$DIR/$NAME"-v*.txt 2>/dev/null | head -1 || true)
PREV=none
[ -n "$OLD" ] && PREV=$(basename "$OLD" .txt | sed "s/^$NAME-v//")
[ "$PREV" = "$VERSION" ] && PREV=$(sed -n 's/^Previous: //p' "$OLD")   # a rebuild of the same version

cp "$SRC" "$DEST.part" && mv -f "$DEST.part" "$DEST"
SUM=$( (shasum -a 256 "$DEST" 2>/dev/null || sha256sum "$DEST") | cut -d' ' -f1)
STUB="$DIR/$NAME-v$VERSION.txt"
{
  echo "Module: $NAME.vmod"
  echo "Version: $VERSION"
  echo "Built: $(date '+%Y-%m-%d %H:%M %Z')"
  echo "SHA-256: $SUM"
  echo "Previous: $PREV"
  echo
  echo "Changes (module/CHANGELOG.txt):"
  awk 'NR>1 && /^v[0-9]/{exit} {print}' module/CHANGELOG.txt
} > "$STUB.part"
mv -f "$STUB.part" "$STUB"
for s in "$DIR/$NAME"-v*.txt; do [ "$s" = "$STUB" ] || rm -f "$s"; done

if [ -d assets ] && [ -n "$(ls -A assets | grep -v '^README.md$' || true)" ]; then
  mkdir -p "$DIR/assets"
  rsync -a --exclude README.md assets/ "$DIR/assets/" 2>/dev/null || cp -R assets/. "$DIR/assets/"
fi
echo "DELIVERED: $DEST (v$VERSION, previous $PREV); stub $(basename "$STUB")"
