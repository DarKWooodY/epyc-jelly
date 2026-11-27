#!/usr/bin/env bash
# Rebuilds every logo asset of EPYC Jelly from design/jelly_logo.py (Blender) and the SVG layouts (Chrome).
# Usage: bash design/build-assets.sh [--render]   (--render re-runs the Blender renders, a few minutes)
set -e
HERE="$(cd "$(dirname "$0")" && pwd)"
RES="$HERE/../app/src/main/res"
BLENDER="${BLENDER:-/c/Program Files/Blender Foundation/Blender 5.3/blender.exe}"
CHROME="${CHROME:-/c/Program Files/Google/Chrome/Application/chrome.exe}"
WIN_HERE="$(cygpath -m "$HERE")"

if [ "$1" = "--render" ]; then
  "$BLENDER" -b --factory-startup -P "$WIN_HERE/jelly_logo.py" -- "$WIN_HERE/render" still 1024
  "$BLENDER" -b --factory-startup -P "$WIN_HERE/jelly_logo.py" -- "$WIN_HERE/render" anim 360 36
  cp "$HERE/render/logo.png" "$HERE/logo.png"
  cp "$HERE/render/logo_sheet.png" "$RES/drawable-nodpi/jelly_sheet.png"
fi

shot() { # svg width height output
  "$CHROME" --headless=new --disable-gpu --hide-scrollbars --allow-file-access-from-files \
    --default-background-color=00000000 --force-device-scale-factor=1 --window-size="$2,$3" \
    --screenshot="$(cygpath -m "$4")" "file:///${WIN_HERE// /%20}/$1" >/dev/null 2>&1
}
mkdir -p "$RES/drawable-xxxhdpi" "$RES/drawable-xhdpi" "$RES/mipmap-xxxhdpi" "$RES/drawable-nodpi"
shot tv_banner.svg 640 360 "$RES/drawable-xhdpi/tv_banner.png"
# Same banner at twice the density, for launchers drawn in 4K
"$CHROME" --headless=new --disable-gpu --hide-scrollbars --allow-file-access-from-files --default-background-color=00000000 --force-device-scale-factor=2 --window-size=640,360 --screenshot="$(cygpath -m "$RES/drawable-xxxhdpi/tv_banner.png")" "file:///${WIN_HERE// /%20}/tv_banner.svg" >/dev/null 2>&1
shot icon_foreground.svg 432 432 "$RES/mipmap-xxxhdpi/ic_launcher_foreground.png"
echo "assets rebuilt"
