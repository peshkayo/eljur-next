#!/usr/bin/env bash
set -euo pipefail
mkdir -p docs/screenshots
adb shell wm size 1080x2400
adb shell wm density 420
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
capture() {
    local name=$1 expected=$2
    for i in {1..12}; do
        sleep 2
        adb shell uiautomator dump /sdcard/eljurx-window.xml >/dev/null 2>&1 || continue
        if grep -Fq "$expected" <<< "$(adb shell cat /sdcard/eljurx-window.xml)"; then
            adb exec-out screencap -p > "docs/screenshots/$name.png"
            test -s "docs/screenshots/$name.png"
            return 0
        fi
    done
    adb shell cat /sdcard/eljurx-window.xml || true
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
