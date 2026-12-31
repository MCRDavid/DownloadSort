#!/usr/bin/env bash
# Checks the finished APK, not just the build's manifest: permissions as Android will read them,
# not debuggable, and no bundled Android framework classes (Play Protect blocks those).
# Usage: scripts/check-apk.sh <downloadsort.apk>
set -euo pipefail
tools=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
asked=$("$tools/aapt2" dump permissions "$1"); echo "$asked"
if grep -E "INTERNET|ACCESS_NETWORK_STATE|ACCESS_WIFI_STATE" <<<"$asked"; then echo "::error::DownloadSort asks for network access"; exit 1; fi
if grep REQUEST_INSTALL_PACKAGES <<<"$asked"; then echo "::error::Play Protect blocks apps that ask to install others"; exit 1; fi
manifest=$("$tools/aapt2" dump xmltree --file AndroidManifest.xml "$1")
if grep -E "debuggable.*=true" <<<"$manifest"; then echo "::error::This APK is debuggable. Play Protect blocks those"; exit 1; fi
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
unzip -q -o "$1" 'classes*.dex' -d "$tmp"
found=$(for d in "$tmp"/classes*.dex; do "$tools/dexdump" "$d" | grep "Class descriptor"; done | grep "'Landroid/" | grep -v "'Landroid/support/" || true)
if [ -n "$found" ]; then head <<<"$found"; echo "::error::The APK bundles Android framework classes"; exit 1; fi
echo "The APK passed."
