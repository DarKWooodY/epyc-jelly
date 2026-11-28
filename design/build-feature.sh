#!/usr/bin/env bash
# Draws the feature graphic of the store listing (1024 x 500) once per language of the listing.
# Usage: bash design/build-feature.sh    → store/visuels/banniere-1024x500[-fr|-es|-de].png (no suffix: English)
set -e
HERE="$(cd "$(dirname "$0")" && pwd)"
OUT="$HERE/../store/visuels"
CHROME="${CHROME:-/c/Program Files/Google/Chrome/Application/chrome.exe}"
WIN_HERE="$(cygpath -m "$HERE")"
draw() { # suffix tagline
  sed "s|Ta médiathèque, comme au cinéma|$2|" "$HERE/store_feature.svg" > "$HERE/.feature.svg"
  "$CHROME" --headless=new --disable-gpu --hide-scrollbars --allow-file-access-from-files \
    --force-device-scale-factor=1 --window-size=1024,500 \
    --screenshot="$(cygpath -m "$OUT/banniere-1024x500$1.png")" "file:///${WIN_HERE// /%20}/.feature.svg" >/dev/null 2>&1
  rm "$HERE/.feature.svg"
}
draw ""    "Your library, like the movies"
draw "-fr" "Ta médiathèque, comme au cinéma"
draw "-es" "Tu biblioteca, como en el cine"
draw "-de" "Deine Mediathek, wie im Kino"
echo "feature graphics drawn"
