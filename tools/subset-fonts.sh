#!/usr/bin/env bash
# Keeps only Hebrew (with nikud and teamim), basic Latin and punctuation in the bundled fonts,
# which makes the APK smaller. Run in CI before the build; the fonts in git stay whole.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
python3 -m pip install --quiet fonttools
U="U+0020-007E,U+00A0-00FF,U+0591-05FF,U+FB1D-FB4F,U+2000-206F,U+20AA,U+25CC"
for dir in "$ROOT/app/src/main/assets/fonts" "$ROOT/app/build/siddur/fonts"; do
  [ -d "$dir" ] || continue
  for f in "$dir"/*.ttf "$dir"/*.otf; do
    [ -f "$f" ] || continue
    # their licences reserve the names for the unchanged fonts: these stay whole
    case "$(basename "$f")" in EzraSIL*|KeterYG*) continue;; esac
    if pyftsubset "$f" --unicodes="$U" --layout-features='*' --notdef-outline --output-file="$f.sub" 2>/dev/null; then
      mv "$f.sub" "$f"
    else
      rm -f "$f.sub"; echo "warning: kept $(basename "$f") whole" >&2
    fi
  done
  du -sh "$dir"
done
