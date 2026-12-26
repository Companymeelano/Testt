#!/usr/bin/env bash
set -euo pipefail

APK="app/build/outputs/apk/unified/debug/app-unified-debug.apk"
PACKAGE="ir.meelano.visitor.debug"
ACTIVITY="$PACKAGE/ir.meelano.android.MainActivity"
PREFERENCES="shared_prefs/meelano_android_direct_sql.xml"

if [[ ! -s "$APK" ]]; then
  echo "Unified debug APK is missing: $APK" >&2
  exit 1
fi

adb wait-for-device
adb uninstall "$PACKAGE" >/dev/null 2>&1 || true
adb install "$APK"
adb shell pm clear "$PACKAGE" >/dev/null
adb shell am force-stop "$PACKAGE"
adb shell am start -W -n "$ACTIVITY"

capture_ui() {
  adb shell uiautomator dump /sdcard/sql-onboarding-window.xml >/dev/null 2>&1 || true
  adb exec-out cat /sdcard/sql-onboarding-window.xml 2>/dev/null | tr -d '\r' || true
}

wait_for_text() {
  local wanted="$1"
  local attempt ui
  for attempt in $(seq 1 60); do
    ui="$(capture_ui)"
    if [[ "$ui" == *"$wanted"* ]]; then
      printf '%s' "$ui"
      return 0
    fi
    sleep 1
  done
  echo "Timed out waiting for accessible UI text: $wanted" >&2
  printf '%s\n' "$ui" >&2
  exit 1
}

wizard_ui="$(wait_for_text 'راه‌اندازی اتصال پایگاه داده')"
for expected in 'نشانی داخل شبکه (LAN)' 'نشانی اینترنتی (WAN)' 'بعداً'; do
  if [[ "$wizard_ui" != *"$expected"* ]]; then
    echo "The first-run wizard did not expose expected text: $expected" >&2
    exit 1
  fi
done

later_coordinates="$(printf '%s' "$wizard_ui" | python3 -c '
import re
import sys
import xml.etree.ElementTree as ET
root = ET.fromstring(sys.stdin.read())
for node in root.iter("node"):
    if node.attrib.get("text") == "بعداً" or node.attrib.get("content-desc") == "بعداً":
        match = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.attrib.get("bounds", ""))
        if match:
            x1, y1, x2, y2 = map(int, match.groups())
            print((x1 + x2) // 2, (y1 + y2) // 2)
            break
else:
    raise SystemExit("Could not locate the Later button bounds in the accessibility tree")
')"
read -r later_x later_y <<< "$later_coordinates"
adb shell input tap "$later_x" "$later_y"

login_ui="$(wait_for_text 'پیکربندی اتصال SQL Server')"
if [[ "$login_ui" == *"راه‌اندازی اتصال پایگاه داده"* ]]; then
  echo "The Later action did not dismiss the SQL setup dialog." >&2
  exit 1
fi
if [[ "$login_ui" != *"نام کاربری پخش درخشان"* ]]; then
  echo "The login screen was not restored after choosing Later." >&2
  exit 1
fi

prefs_xml="$(adb exec-out run-as "$PACKAGE" cat "$PREFERENCES" 2>/dev/null | tr -d '\r')"
printf '%s' "$prefs_xml" | python3 -c '
import sys
import xml.etree.ElementTree as ET
root = ET.fromstring(sys.stdin.read())
values = {node.attrib.get("name"): node.attrib.get("value") for node in root}
assert values.get("sql_startup_pair_setup_prompted_v1") == "true", "startup prompt claim was not persisted"
assert values.get("sql_startup_pair_setup_pending_v1") == "true", "deferred setup shortcut flag was not preserved"
'

echo "PASS: fresh unified install showed the LAN/WAN SQL wizard before login; choosing Later restored login, preserved the setup shortcut, and left setup pending."
