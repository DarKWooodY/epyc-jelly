#!/usr/bin/env bash
# Rebuilds the pictures of the developer account "Dodo Epyc Apps" from the SVG files next to this script.
set -e
HERE="$(cd "$(dirname "$0")" && pwd)"
OUT="$HERE/../../store/dodo-epyc-apps"
CHROME="${CHROME:-/c/Program Files/Google/Chrome/Application/chrome.exe}"
WIN_HERE="$(cygpath -m "$HERE")"
mkdir -p "$OUT"
shot() { # svg width height output
  "$CHROME" --headless=new --disable-gpu --hide-scrollbars --allow-file-access-from-files \
    --default-background-color=00000000 --force-device-scale-factor=1 --window-size="$2,$3" \
    --screenshot="$(cygpath -m "$OUT/$4")" "file:///${WIN_HERE// /%20}/$1" >/dev/null 2>&1
}
shot dodo_icon.svg 512 512 icone-512.png
shot dodo_header.svg 4096 2304 entete-4096x2304.png
shot dodo_mark.svg 512 512 dodo-transparent-512.png
shot kofi_cover.svg 1800 600 kofi-couverture-1800x600.png
echo "dodo assets rebuilt"
