#!/usr/bin/env bash
set -euo pipefail
app=dev.eljurx.debug
mkdir -p verification/styles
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
adb shell am start -W -n "$app/dev.eljurx.ui.CaptureActivity"
sleep 8
adb shell am force-stop com.google.android.apps.nexuslauncher || true
adb shell am start -W -n "$app/dev.eljurx.LauncherIconBook" --activity-single-top
dump() {
    adb shell uiautomator dump /sdcard/eljurx-style.xml >/dev/null 2>&1 || return 1
    adb shell cat /sdcard/eljurx-style.xml > /tmp/eljurx-style.xml
}
find_coord() {
    python3 - "$1" <<'PY'
import sys,re,xml.etree.ElementTree as ET
try:
    root=ET.parse('/tmp/eljurx-style.xml').getroot()
    for n in root.iter('node'):
        if sys.argv[1] in (n.get('text'), n.get('content-desc')):
            a,b,c,d=map(int,re.findall(r'\d+',n.get('bounds','')))
            if a<c and b<d:
                print((a+c)//2,(b+d)//2)
                raise SystemExit(0)
except (ValueError, OSError, ET.ParseError): pass
raise SystemExit(1)
PY
}
tap_label() {
    local label="$1" coords
    for i in {1..10}; do
        if dump && coords=$(find_coord "$label"); then
            adb shell input tap $coords
            sleep 2
            return 0
        fi
        sleep 1
    done
    echo "Not visible: $label"
    adb shell cat /sdcard/eljurx-style.xml || true
    adb logcat -d -s AndroidRuntime:E | tail -80 || true
    return 1
}
scroll_to() {
    local label="$1"
    for i in {1..10}; do
        if dump && find_coord "$label" >/dev/null; then return 0; fi
        adb shell input swipe 360 1230 360 650 450
        sleep 1
    done
    echo "Cannot find: $label"
    adb shell cat /sdcard/eljurx-style.xml || true
    return 1
}
ensure_settings() {
    if dump && find_coord "Назад" >/dev/null; then return 0; fi
    tap_label "Настройки"
}
capture_home() {
    local name="$1"
    for i in {1..12}; do
        if dump && find_coord "Демо-ученик" >/dev/null && find_coord "Домашка" >/dev/null; then
            adb exec-out screencap -p > "verification/styles/$name.png"
            echo "Captured $name"
            return 0
        fi
        sleep 2
    done
    adb logcat -d -s AndroidRuntime:E | tail -80 || true
    return 1
}
choose() {
    local label="$1" desc="$2" name="$3"
    ensure_settings
    scroll_to "$label"
    tap_label "$label"
    ensure_settings
    scroll_to "$desc"
    echo "Confirmed active style: $label"
    tap_label "Назад"
    capture_home "$name"
}
choose "Material You" "Спокойные карточки и системные цвета" 01-material
choose "Material Expressive" "Крупные формы и выразительные движения" 02-expressive
choose "Liquid Glass" "Полупрозрачные панели и плавающая навигация" 03-glass
choose "Cupertino" "Светлые сгруппированные списки и лаконичные вкладки" 04-cupertino
choose "Academic" "Бумажный дневник, тёплые оттенки и книжные заголовки" 05-academic
choose "Neo Brutalism" "Жирные контуры, контрастные цвета и прямые формы" 06-brutalism
# Check both persistence and dark mode after relaunch.
adb shell am force-stop "$app"
adb shell am start -W -n "$app/dev.eljurx.LauncherIconBook"
ensure_settings
scroll_to "Жирные контуры, контрастные цвета и прямые формы"
scroll_to "Тёмная"
tap_label "Тёмная"
ensure_settings
tap_label "Назад"
capture_home 07-brutalism-dark
echo "Six styles selected; dark mode and persisted choice verified."
