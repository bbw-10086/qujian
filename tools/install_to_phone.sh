#!/bin/bash
# 装到真机（自动跳过模拟器）
set -euo pipefail
cd "$(dirname "$0")/.."

ADB="$HOME/Library/Android/sdk/platform-tools/adb"
PKG=com.pickup.qujian

SERIAL=$("$ADB" devices | awk '/\tdevice$/{print $1}' | grep -v '^emulator' | head -1)
if [ -z "${SERIAL:-}" ]; then
  echo "没检测到手机。"
  echo "检查：① 数据线插的是数据线不是纯充电线 ② 开发者选项里 USB 调试已打开 ③ 手机上弹出的「允许 USB 调试」点了允许"
  "$ADB" devices -l
  exit 1
fi

echo "设备: $SERIAL"
"$ADB" -s "$SERIAL" install -r 取件.apk
"$ADB" -s "$SERIAL" shell pm grant "$PKG" android.permission.RECEIVE_SMS 2>/dev/null || true
"$ADB" -s "$SERIAL" shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS 2>/dev/null || true
"$ADB" -s "$SERIAL" shell am start -n "$PKG/.MainActivity" >/dev/null
echo "装好了，已打开。"
