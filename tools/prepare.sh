#!/usr/bin/env bash
# Makes the app's prayer data (not stored in git):
#   app/build/siddur/data/   texts, day flags, extras list   (packed in the APK as assets/data)
#   app/build/siddur/fonts/  Ezra SIL                          (assets/fonts)
#   app/build/golden/        what the Siduron plugin itself shows, for the unit tests
# from the Siduron plugin for Otzaria at a fixed commit, so every build has the same texts.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
REPO="Y-PLONI/siduron_plugin"
COMMIT="d2ddf318dc21d5ebb2b42c411dabcdbc753141ba"
SRC="$ROOT/build/siduron-$COMMIT"
OUT="$ROOT/app/build/siddur"

if [ ! -f "$SRC/js/services.js" ]; then
  t="$(mktemp -d)"
  curl -fsSL --retry 4 -o "$t/s.tar.gz" "https://codeload.github.com/$REPO/tar.gz/$COMMIT"
  mkdir -p "$t/x" && tar -xzf "$t/s.tar.gz" -C "$t/x"
  rm -rf "$SRC"; mkdir -p "$(dirname "$SRC")"
  mv "$t/x"/*/ "$SRC"
  rm -rf "$t"
fi

rm -rf "$OUT/data" "$ROOT/app/build/golden"
node "$ROOT/tools/data/build.js" "$SRC" "$OUT/data" "$ROOT/app/build/golden"
rm -f "$OUT/data/omer.json"

# Ezra SIL (SIL Open Font License), a font Tefilon users know.
mkdir -p "$OUT/fonts"
if [ ! -f "$OUT/fonts/EzraSIL.ttf" ] || [ ! -f "$OUT/fonts/EzraSIL-OFL.txt" ]; then
  t="$(mktemp -d)"
  if curl -fsSL --retry 3 -o "$t/ezra.zip" "https://software.sil.org/downloads/r/ezra/EzraSIL-2.51.zip" \
     && unzip -q -o "$t/ezra.zip" -d "$t/x"; then
    f="$(find "$t/x" -iname 'SILEOT.ttf' -o -iname 'EzraSIL*.ttf' | head -1)"
    [ -n "$f" ] && cp "$f" "$OUT/fonts/EzraSIL.ttf"
    # the licence travels with the font
    l="$(find "$t/x" -iname 'OFL*.txt' ! -iname '*FAQ*' -o -iname 'license*.txt' | head -1)"
    [ -n "$l" ] && cp "$l" "$OUT/fonts/EzraSIL-OFL.txt" && grep -i -m4 "copyright\|reserved font" "$l" || echo "warning: no licence file with Ezra SIL" >&2
  fi
  rm -rf "$t"
  [ -f "$OUT/fonts/EzraSIL.ttf" ] && echo "font: Ezra SIL" || echo "warning: Ezra SIL not downloaded" >&2
fi
du -sh "$OUT/data" "$OUT/fonts"
