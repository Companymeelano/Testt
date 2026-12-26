#!/usr/bin/env bash
set -euo pipefail

APK="app/build/outputs/apk/unified/debug/app-unified-debug.apk"
PACKAGE="ir.meelano.visitor.debug"
ACTIVITY="$PACKAGE/ir.meelano.android.MainActivity"
PREFERENCES="shared_prefs/meelano_android_direct_sql.xml"
LOG_FILE="${RUNNER_TEMP:-/tmp}/sql-onboarding-emulator.log"
CURRENT_PHASE="initialize"

: > "$LOG_FILE"
exec > >(tee -a "$LOG_FILE") 2>&1

phase() {
  CURRENT_PHASE="$1"
  printf '[SQL onboarding smoke] %s\n' "$CURRENT_PHASE"
}

fail() {
  local message="$1"
  printf 'FAIL: %s\n' "$message" >&2
  printf '::error title=SQL onboarding smoke::%s (phase: %s)\n' "$message" "$CURRENT_PHASE" >&2
  exit 1
}

report_on_exit() {
  local status=$?
  trap - EXIT
  if (( status != 0 )); then
    local summary="SQL onboarding smoke failed during ${CURRENT_PHASE} (exit code ${status})."
    printf '::error title=SQL onboarding smoke::%s\n' "$summary" >&2
    if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then
      {
        printf '## SQL onboarding emulator smoke test failed\n\n'
        printf '%s\n\n' "$summary"
        printf 'Diagnostic log: `%s`\n' "$LOG_FILE"
      } >> "$GITHUB_STEP_SUMMARY" || true
    fi
  fi
  exit "$status"
}
trap report_on_exit EXIT

if [[ ! -s "$APK" ]]; then
  fail "Unified debug APK is missing: $APK"
fi

phase "prepare a clean install"
adb wait-for-device
adb uninstall "$PACKAGE" >/dev/null 2>&1 || true
if ! adb install "$APK"; then
  fail "Could not install the unified debug APK for package $PACKAGE"
fi
adb shell pm clear "$PACKAGE" >/dev/null
adb shell am force-stop "$PACKAGE"
adb shell am start -W -n "$ACTIVITY"

capture_ui() {
  adb shell rm -f /sdcard/sql-onboarding-window.xml >/dev/null 2>&1 || true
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
  local visible
  visible="$(printf '%s' "$ui" | python3 -c '
import sys
import xml.etree.ElementTree as ET
try:
    root = ET.fromstring(sys.stdin.read())
    values = []
    for node in root.iter("node"):
        value = node.attrib.get("text") or node.attrib.get("content-desc")
        if value and value not in values:
            values.append(value)
    print(" | ".join(values)[:1200])
except Exception:
    print("<accessibility tree unavailable>")
' 2>/dev/null || true)"
  fail "Timed out waiting for accessible UI text '$wanted'; visible UI text: ${visible:-<empty>}"
}

phase "verify the first-run wizard appears before login"
wizard_ui="$(wait_for_text 'راه‌اندازی اتصال پایگاه داده')"
for expected in 'نشانی داخل شبکه (LAN)' 'نشانی اینترنتی (WAN)' 'بعداً'; do
  if [[ "$wizard_ui" != *"$expected"* ]]; then
    fail "The first-run wizard did not expose expected text: $expected"
  fi
done

phase "locate and choose Later"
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
if [[ -z "$later_coordinates" ]]; then
  fail "Could not determine the Later button coordinates"
fi
read -r later_x later_y <<< "$later_coordinates"
adb shell input tap "$later_x" "$later_y"

phase "verify the login screen and SQL setup shortcut return"
login_ui="$(wait_for_text 'پیکربندی اتصال SQL Server')"
if [[ "$login_ui" == *"راه‌اندازی اتصال پایگاه داده"* ]]; then
  fail "Choosing Later did not dismiss the SQL setup dialog"
fi
# This shortcut exists only on the login screen; some login form labels can be outside
# the accessibility dump's visible bounds on compact emulator profiles.

phase "verify the deferred setup flags are persisted"
if ! prefs_xml="$(adb exec-out run-as "$PACKAGE" cat "$PREFERENCES" 2>/dev/null | tr -d '\r')"; then
  fail "Could not read the SQL setup preferences after choosing Later"
fi
if ! printf '%s' "$prefs_xml" | python3 -c '
import sys
import xml.etree.ElementTree as ET
root = ET.fromstring(sys.stdin.read())
values = {node.attrib.get("name"): node.attrib.get("value") for node in root}
assert values.get("sql_startup_pair_setup_prompted_v1") == "true", "startup prompt claim was not persisted"
assert values.get("sql_startup_pair_setup_pending_v1") == "true", "deferred setup shortcut flag was not preserved"
'; then
  fail "The startup-prompt claim or deferred-setup flag was not persisted"
fi

echo "PASS: fresh unified install showed the LAN/WAN SQL wizard before login; choosing Later restored login, preserved the setup shortcut, and left setup pending."
