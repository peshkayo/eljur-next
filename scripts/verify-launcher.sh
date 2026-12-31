#!/usr/bin/env bash
set -euo pipefail
app=dev.eljurx.debug
mkdir -p verification
sleep 12
adb shell settings put global hide_error_dialogs 1
adb shell settings put global anr_show_background 0
adb shell wm size 720x1600
adb shell wm density 280
sleep 5
adb shell input keyevent 82
adb shell svc wifi disable
adb shell svc data disable
adb install -r app/build/outputs/apk/debug/app-debug.apk

assert_alias() {
    local expect="dev.eljurx.LauncherIcon$1"
    for i in {1..5}; do
        activities=$(adb shell cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -p "$app")
        aliases=$(grep -oE 'dev\.eljurx\.LauncherIcon(Book|XBook|Calendar|Notebook)' <<< "$activities" | sort -u || true)
        if [[ "$aliases" == "$expect" ]]; then
            echo "Exactly one launcher alias: $expect"
            return 0
        fi
        sleep 2
    done
    echo "Expected exactly one launcher alias $expect; actual: $aliases"
    return 1
}

dump() {
    adb shell uiautomator dump /sdcard/eljurx-check.xml >/dev/null 2>&1 || return 1
    adb shell cat /sdcard/eljurx-check.xml > /tmp/eljurx-check.xml
}
find_coord() {
    python3 - "$1" <<'PY'
import sys, re, xml.etree.ElementTree as ET
try:
    root=ET.parse('/tmp/eljurx-check.xml').getroot()
    for n in root.iter('node'):
        if sys.argv[1] in (n.get('text'),n.get('content-desc')):
            a,b,c,d=map(int,re.findall(r'\d+',n.get('bounds','')))
            if a<c and b<d:
                print((a+c)//2,(b+d)//2)
                raise SystemExit(0)
except (OSError,ET.ParseError,ValueError): pass
raise SystemExit(1)
PY
}
tap_label() {
    local name="$1" coords
    for i in {1..8}; do
        if dump && coords=$(find_coord "$name"); then
            adb shell input tap $coords
            sleep 2
            return 0
        fi
        sleep 2
    done
    echo "Not visible: $name"
    adb shell cat /sdcard/eljurx-check.xml || true
    adb logcat -d -s AndroidRuntime:E | tail -80 || true
    return 1
}
scroll_to() {
    local name="$1"
    for i in {1..10}; do
        if dump && find_coord "$name" >/dev/null; then return 0; fi
        adb shell input swipe 360 1250 360 650 450
        sleep 1
    done
    echo "Cannot scroll to $name"
    return 1
}
open_settings() {
    tap_label "Настройки"
    scroll_to "Иконка приложения"
    scroll_to "Книга"
}
assert_alias Book
adb shell am start -W -n "$app/dev.eljurx.ui.CaptureActivity"
sleep 8
adb shell am force-stop com.google.android.apps.nexuslauncher || true
adb shell am start -W -n "$app/dev.eljurx.LauncherIconBook" --activity-single-top
open_settings
adb exec-out screencap -p > verification/01-icon-picker.png
tap_label "EljurX"
assert_alias XBook
# Verify persisted package-manager state and that the selected icon launches MainActivity.
adb shell am force-stop "$app"
adb shell am start -W -n "$app/dev.eljurx.LauncherIconXBook"
open_settings
tap_label "Календарь"
assert_alias Calendar
# Some launchers close the task when its old entry is disabled. Relaunch each new alias.
adb shell am force-stop "$app"
adb shell am start -W -n "$app/dev.eljurx.LauncherIconCalendar"
open_settings
tap_label "Блокнот"
assert_alias Notebook
adb shell am force-stop "$app"
adb shell am start -W -n "$app/dev.eljurx.LauncherIconNotebook"
open_settings
tap_label "Книга"
assert_alias Book
adb shell am force-stop "$app"
adb shell am start -W -n "$app/dev.eljurx.LauncherIconBook"
open_settings
scroll_to "Версия 1.0.0"
adb exec-out screencap -p > verification/02-version.png
echo "Settings UI and all four launcher switches verified."
