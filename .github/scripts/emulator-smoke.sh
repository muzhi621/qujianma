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

echo "=== 主界面截图（空状态） ==="
adb exec-out screencap -p > "$ROOT/main-ui.png" 2>/dev/null
ls -l "$ROOT/main-ui.png" 2>&1

echo "=== seed demo data（通过 run-as + sqlite3 注入 4 条，用于验证列表项浅色样式） ==="
cat > "$ROOT/seed.sql" <<'SQL'
INSERT OR IGNORE INTO pickup_items (code, station, brand, received_at, picked, picked_at, fingerprint) VALUES
 ('8-1-2210','京东快递·前台','京东',1767010000000,0,NULL,'8-1-2210|京东快递·前台'),
 ('12-9-1234','菜鸟驿站·阳光花园店','菜鸟',1767000000000,0,NULL,'12-9-1234|菜鸟驿站·阳光花园店'),
 ('A3-5-8821','丰巢快递柜·东门','拼多多',1766980000000,0,NULL,'A3-5-8821|丰巢快递柜·东门'),
 ('6-2-4056','菜鸟驿站·阳光花园店','淘宝',1766900000000,1,1766920000000,'6-2-4056|菜鸟驿站·阳光花园店');
SQL
adb push "$ROOT/seed.sql" /data/local/tmp/seed.sql 2>&1 | tail -1
adb shell "cat /data/local/tmp/seed.sql | run-as com.example.pickupwidget sqlite3 databases/pickup_items.db" 2>&1 | head -5
adb shell "run-as com.example.pickupwidget sqlite3 databases/pickup_items.db 'select _id,code,picked from pickup_items;'" 2>&1 | head -8
adb shell am force-stop com.example.pickupwidget
adb shell am start -W -n com.example.pickupwidget/.ui.MainActivity 2>&1 | tail -4
sleep 4
echo "=== 主界面截图（有数据） ==="
adb exec-out screencap -p > "$ROOT/main-ui-list.png" 2>/dev/null
ls -l "$ROOT/main-ui-list.png" 2>&1
echo "=== 注入后 crash buffer ==="
adb logcat -b crash -d 2>&1 | tail -40

echo "=== appwidget providers（系统是否识别到两个小部件） ==="
adb shell dumpsys appwidget 2>&1 | grep -i -B3 -A10 "pickupwidget" | head -140

echo "=== appwidget provider 计数 ==="
adb shell dumpsys appwidget 2>&1 | grep -c "com.example.pickupwidget"

echo "=== manifest receivers ==="
adb shell dumpsys package com.example.pickupwidget 2>&1 | grep -i -A3 "APPWIDGET_UPDATE" | head -40

exit 0
