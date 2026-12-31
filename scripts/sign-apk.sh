#!/usr/bin/env bash
# Signs DownloadSort with the project key. Makes downloadsort-app-<name>.apk.
# Usage: scripts/sign-apk.sh <downloadsort.apk> <name>
# Needs SIGNING_KEYSTORE_BASE64 and SIGNING_KEYSTORE_PASSWORD. The key is PhotoSort's, so its alias is "photosort".
set -euo pipefail
: "${SIGNING_KEYSTORE_BASE64:?No signing key. See docs/RELEASING.md}" "${SIGNING_KEYSTORE_PASSWORD:?No password. See docs/RELEASING.md}"
tools=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
dir=$(mktemp -d); trap 'rm -rf "$dir"' EXIT
(umask 077; echo "$SIGNING_KEYSTORE_BASE64" | base64 -d > "$dir/key")
out="downloadsort-app-$2.apk"
"$tools/zipalign" -P 16 -f 4 "$1" "$dir/aligned.apk"
"$tools/apksigner" sign --ks "$dir/key" --ks-key-alias photosort --ks-pass env:SIGNING_KEYSTORE_PASSWORD \
  --v4-signing-enabled false --out "$out" "$dir/aligned.apk"
"$tools/apksigner" verify --print-certs "$out" | grep "SHA-256"
sha256sum "$out"
