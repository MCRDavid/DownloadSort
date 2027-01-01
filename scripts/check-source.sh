#!/usr/bin/env bash
# Rules that are easier to check in the source than in the finished app.
set -euo pipefail
if grep -rnE "keepScreenOn|KEEP_SCREEN_ON|SCREEN_(DIM|BRIGHT)_WAKE_LOCK|FULL_WAKE_LOCK" app/src; then echo "::error::Nothing may keep the screen on"; exit 1; fi
if git ls-files | grep -iE '\.(tflite|litertlm|onnx|task|apk|aab|jks|keystore)$'; then echo "::error::Models, APKs and keys are never committed"; exit 1; fi
if grep -rnE '^\s*(-\s+)?uses:' .github/workflows | grep -vE '@[0-9a-f]{40}( |$)'; then echo "::error::Pin every action to an exact commit"; exit 1; fi
if grep -rnE '\.lastModified\(\)' app/src/main core/src/main; then echo "::error::Use Look.unchanged or Look.list: on Android, File.lastModified() has thousandths of a second and the listing does not, so the two never match"; exit 1; fi
if grep -rnE 'getPackageArchiveInfo|getInstalled(Packages|Applications)|<queries' app/src/main; then echo "::error::This app does not open installers or look up other apps: see docs/DESIGN.md"; exit 1; fi
if grep -rnE 'java\.util\.zip|java\.util\.jar|ZipFile|ZipInputStream' app/src/main core/src/main; then echo "::error::This app does not open zips, or Play Protect blocks it: see docs/DESIGN.md"; exit 1; fi
echo "The source passed."
