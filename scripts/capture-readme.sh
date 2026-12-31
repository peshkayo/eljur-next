#!/usr/bin/env bash
set -euo pipefail
mkdir -p docs/screenshots
sleep 12
# A lightweight viewport keeps the software renderer responsive (411 dp wide).
adb shell settings put global hide_error_dialogs 1
adb shell settings put global anr_show_background 0
adb shell wm size 720x1600
adb shell wm density 280
sleep 5
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell input keyevent 82
adb shell svc wifi disable
adb shell svc data disable
adb install -r app/build/outputs/apk/debug/app-debug.apk
app=dev.eljurx.debug
activity=dev.eljurx.ui.MainActivity
adb shell am start -W -n "$app/dev.eljurx.ui.CaptureActivity"
sleep 8
# Pixel Launcher can ANR after resolution changes on a cold CI emulator.
adb shell am force-stop com.google.android.apps.nexuslauncher || true
adb shell am start -W -n "$app/$activity" --activity-single-top
capture() {
    local name=$1 expected=$2
    for i in {1..18}; do
        sleep 2
        adb shell uiautomator dump /sdcard/eljurx-window.xml >/dev/null 2>&1 || continue
        if grep -Fq "$expected" <<< "$(adb shell cat /sdcard/eljurx-window.xml)"; then
            adb exec-out screencap -p > "docs/screenshots/$name.png"
            test -s "docs/screenshots/$name.png"
            return 0
        fi
    done
    adb shell cat /sdcard/eljurx-window.xml || true
    adb logcat -d -s AndroidRuntime:E ActivityManager:W | tail -120 || true
    echo "Expected demo content not visible: $expected"
    return 1
}
capture 01-home "Демо-ученик"
adb shell am start -W -n "$app/$activity" -a "$app.OPEN_SCHEDULE" --activity-single-top
capture 02-schedule "Квадратные уравнения"
adb shell am start -W -n "$app/$activity" -a "$app.OPEN_HOMEWORK" --activity-single-top
capture 03-homework "Решить квадратные уравнения"
adb shell am start -W -n "$app/$activity" -a "$app.OPEN_MARKS" --activity-single-top
capture 04-marks "Самостоятельная работа"
adb shell am start -W -n "$app/$activity" -a "$app.OPEN_MESSAGES" --activity-single-top
capture 05-messages "Школьная олимпиада"
