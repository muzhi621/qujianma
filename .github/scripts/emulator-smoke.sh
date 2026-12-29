#!/usr/bin/env bash
# 在模拟器上安装并启动主界面，抓取崩溃堆栈、截图，并确认桌面小部件已被系统识别
# （由 android-emulator-runner 逐行调用，因此必须独立成文件）
set +e

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
APK="$ROOT/PickupWidget/app/build/outputs/apk/debug/app-debug.apk"

echo "APK=$APK"
ls -l "$APK"

echo "=== install ==="
adb install -r "$APK" 2>&1 | tail -3

adb logcat -c
echo "=== am start ==="
adb shell am start -W -n com.example.pickupwidget/.ui.MainActivity 2>&1 | tail -12
sleep 10

echo "=== pid ==="
adb shell pidof com.example.pickupwidget || echo "PROCESS_NOT_RUNNING"

echo "=== crash buffer ==="
adb logcat -b crash -d 2>&1 | tail -150

echo "=== filtered logcat ==="
adb logcat -d -v brief 2>&1 | grep -E "AndroidRuntime|FATAL EXCEPTION|pickupwidget|ActivityTaskManager.*pickupwidget|WindowManager.*pickupwidget" | tail -150

echo "=== resumed activity ==="
adb shell dumpsys activity activities 2>&1 | grep -E "mResumedActivity|topResumedActivity" | head -5

echo "=== crash file (app private files) ==="
adb shell run-as com.example.pickupwidget cat files/last_crash.txt 2>&1 | head -80

echo "=== 主界面截图 ==="
adb exec-out screencap -p > "$ROOT/main-ui.png" 2>/dev/null
ls -l "$ROOT/main-ui.png" 2>&1

echo "=== appwidget providers（系统是否识别到两个小部件） ==="
adb shell dumpsys appwidget 2>&1 | grep -i -B3 -A10 "pickupwidget" | head -140

echo "=== appwidget provider 计数 ==="
adb shell dumpsys appwidget 2>&1 | grep -c "com.example.pickupwidget"

echo "=== manifest receivers ==="
adb shell dumpsys package com.example.pickupwidget 2>&1 | grep -i -A3 "APPWIDGET_UPDATE" | head -40

exit 0
