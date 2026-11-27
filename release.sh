#!/usr/bin/env bash
# Publishes the version set in app/build.gradle.kts: builds the signed APK, tags and pushes the code,
# then creates the GitHub release that installed apps pick up as an update.
# Usage: bash release.sh "notes shown on the release page"
set -e
cd "$(dirname "$0")"
version=$(sed -nE 's/^\s*versionName = "(.*)"/\1/p' app/build.gradle.kts)
repo=$(sed -nE 's/^epyc\.updateRepo=(.*)/\1/p' gradle.properties)
[ -n "$(git status --porcelain)" ] && { echo "Commit your changes first."; exit 1; }
./gradlew -q dist
git push origin HEAD
gh release create "v$version" "dist/EPYC-Jelly-$version.apk" --repo "$repo" --title "EPYC Jelly $version" --notes "${1:-Corrections et améliorations.}"
