#!/usr/bin/env bash
# Installs DownloadSort on a running emulator and runs the device tests in order.
# Usage: scripts/emulator-tests.sh <output folder>
set -uo pipefail
out=${1:-build/emulator}; mkdir -p "$out"
pkg=uk.daviduk.downloadsort
apks=app/build/outputs/apk
adb install -r $apks/debug/app-debug.apk || exit 1
adb install -r $apks/androidTest/debug/app-debug-androidTest.apk || exit 1
adb shell svc power stayon true
adb shell settings put system screen_off_timeout 1800000
# A slow emulator's own apps can freeze while starting, and the "isn't responding" box covers
# ours. Hide those boxes and close any that is already open. A crash in our app still fails
# its test, because the screen it waits for never shows.
adb shell settings put global hide_error_dialogs 1
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null
adb shell am force-stop com.google.android.apps.nexuslauncher
adb shell appops set --uid $pkg MANAGE_EXTERNAL_STORAGE allow
adb shell pm grant $pkg android.permission.POST_NOTIFICATIONS
adb logcat -c

fail=0
# run <test> <seconds>
run() {
  local log="$out/${1//#/-}.txt"
  echo "::group::$1"
  timeout "$2" adb shell am instrument -w -e class "$pkg.$1" $pkg.test/androidx.test.runner.AndroidJUnitRunner | tee "$log"
  echo "::endgroup::"
  if grep -q "^OK (" "$log"; then echo "PASS $1"; else echo "::error::FAILED $1"; fail=1; fi
}
run ScreenTest#step1_noInternet 120
run ScreenTest#step2_lastProblemLeavesOutFileNames 180
run ScanTest 420
run ScreenTest#step3_scanAndLook 240
adb shell locksettings set-pin 1234
run ScreenTest#step4_lockAndScreenshotBlock 180

# The build for the phone is shrunk, which the tests above do not cover. Check that it starts.
echo "::group::The shrunk build starts"
adb shell am force-stop $pkg
adb install -r $apks/beta/app-beta.apk || fail=1
adb shell am start -W -n $pkg/.MainActivity
shown=
for _ in 1 2 3 4 5 6 7 8 9 10; do
  sleep 2
  adb shell uiautomator dump /sdcard/window.xml >/dev/null 2>&1
  if adb shell cat /sdcard/window.xml | grep -q "Unlock DownloadSort"; then shown=yes; break; fi
done
echo "::endgroup::"
if [ -n "$shown" ] && [ -n "$(adb shell pidof $pkg)" ]; then echo "PASS the shrunk build starts"; else echo "::error::FAILED the shrunk build did not start"; fail=1; fi
adb shell locksettings clear --old 1234

adb pull /sdcard/Android/data/$pkg/files/shots "$out/" >/dev/null 2>&1
adb logcat -d > "$out/logcat.txt"
grep -E "DownloadSortTest" "$out/logcat.txt" | sed 's/^.*DownloadSortTest: //'
echo "Freezes and crashes in our app:"; grep -E "ANR in uk.daviduk|FATAL EXCEPTION" -A2 "$out/logcat.txt" || echo none
exit $fail
