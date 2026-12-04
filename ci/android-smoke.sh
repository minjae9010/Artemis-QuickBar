#!/usr/bin/env bash
set -euo pipefail

package=com.limelight.artemisquickbar.debug
outputs=app/build/outputs/apk/nonRoot_game
debug_apk="$outputs/debug/app-nonRoot_game-debug.apk"
release_apk="$outputs/release/app-nonRoot_game-release-unsigned.apk"
tools="${ANDROID_HOME:?}/build-tools/36.0.0"
artifacts="${RUNNER_TEMP:-/tmp}/quickbar-smoke"
mkdir -p "$artifacts"
trap 'adb logcat -d -t 1200 > "$artifacts/logcat.txt" || true' EXIT

"$tools/apksigner" verify "$debug_apk"
"$tools/aapt2" dump packagename "$debug_apk" | grep -Fx "$package"
"$tools/aapt2" dump packagename "$release_apk" | grep -Fx com.limelight.artemisquickbar
adb install -r "$debug_apk"
adb logcat -c
adb shell am start -W -n "$package/com.limelight.PcView" | tr -d '\r' | tee "$artifacts/startup.txt"
grep -Fx 'Status: ok' "$artifacts/startup.txt"

dump() {
  adb shell uiautomator dump /sdcard/quickbar-smoke.xml >/dev/null &&
    adb exec-out cat /sdcard/quickbar-smoke.xml > "$1"
}

for attempt in {1..8}; do
  if dump "$artifacts/home.xml" && grep -Fq 'id/settingsButton' "$artifacts/home.xml"; then
    break
  fi
  sleep 2
done
read -r x y < <(python3 - "$artifacts/home.xml" <<'PY'
import re
import sys
import xml.etree.ElementTree as ET

for node in ET.parse(sys.argv[1]).iter("node"):
    if node.get("resource-id", "").endswith(":id/settingsButton"):
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.attrib["bounds"]))
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
else:
    raise SystemExit("QuickBar settings button not found on the computer list")
PY
)
adb shell input tap "$x" "$y"

for attempt in {1..8}; do
  if dump "$artifacts/settings.xml" && grep -Fq 'text="Search settings"' "$artifacts/settings.xml"; then
    adb shell pidof "$package"
    adb logcat -b crash -d > "$artifacts/crashes.txt"
    if grep -Fq "Process: $package," "$artifacts/crashes.txt"; then
      exit 1
    fi
    exit 0
  fi
  sleep 2
done
echo 'The streaming settings screen did not load.' >&2
exit 1
