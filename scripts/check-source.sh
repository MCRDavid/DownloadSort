#!/usr/bin/env bash
# Rules that are easier to check in the source than in the finished app.
set -euo pipefail
if grep -rnE "keepScreenOn|KEEP_SCREEN_ON|SCREEN_(DIM|BRIGHT)_WAKE_LOCK|FULL_WAKE_LOCK" app/src; then echo "::error::Nothing may keep the screen on"; exit 1; fi
if git ls-files | grep -iE '\.(tflite|litertlm|onnx|task|apk|aab|jks|keystore)$'; then echo "::error::Models, APKs and keys are never committed"; exit 1; fi
if grep -rnE '^\s*(-\s+)?uses:' .github/workflows | grep -vE '@[0-9a-f]{40}( |$)'; then echo "::error::Pin every action to an exact commit"; exit 1; fi
if grep -rnE '\.lastModified\(\)' app/src/main core/src/main; then echo "::error::Use Look.unchanged or Look.list: File.lastModified() drops the thousandths of a second on Android"; exit 1; fi
echo "The source passed."
